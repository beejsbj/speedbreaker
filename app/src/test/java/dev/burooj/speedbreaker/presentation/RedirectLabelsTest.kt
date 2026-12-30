package dev.burooj.speedbreaker.presentation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import dev.burooj.speedbreaker.enforcement.Breaker
import dev.burooj.speedbreaker.enforcement.Choice
import dev.burooj.speedbreaker.enforcement.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class RedirectLabelsTest {
    @get:Rule val compose = createComposeRule()

    private val gallery = listOf("Kindle", "Notes", "Duolingo", "Maps")
    private val similar = listOf("Work", "Home", "Family", "Travel").map { "Community reading journal for $it" }

    @Test fun ordinaryLabelsStayInOneRow() = checkLabels(gallery, 1f, rows = 1)
    @Test fun largeGalleryLabelsFitInPairs() = checkLabels(gallery, 1.6f, rows = 2)

    @Test
    @Config(qualifiers = "w320dp-h568dp-port-xxhdpi")
    fun narrowPortraitLarge() = checkLabels(similar, 1.6f, rows = 4)

    @Test
    @Config(qualifiers = "w320dp-h568dp-port-xxhdpi")
    fun narrowPortraitLargest() = checkLabels(similar, 2f, rows = 4)

    @Test
    @Config(qualifiers = "w600dp-h320dp-land-xxhdpi")
    fun shortLandscapeLarge() = checkLabels(similar, 1.6f, rows = 4)

    @Test
    @Config(qualifiers = "w600dp-h320dp-land-xxhdpi")
    fun shortLandscapeLargest() = checkLabels(similar, 2f, rows = 4)

    private fun checkLabels(labels: List<String>, scale: Float, rows: Int) {
        val destinations = labels.mapIndexed { index, label -> RedirectDestination("test.app$index", label) }
        val choices = mutableListOf<Choice>()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                BreakerOverlay(
                    breaker = Breaker("test.target", Trigger.OPENING, 0, 12),
                    targetLabel = "Target",
                    nowElapsedMs = 8_000L,
                    pauseTokensLeft = 2,
                    pauseResetLabel = "resets tomorrow",
                    pauseAvailable = true,
                    redirects = destinations,
                    motionEnabled = false,
                    onChoice = { choices += it },
                )
            }
        }
        compose.onNodeWithText("Leave").performScrollTo().assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Continue in 4s").assertIsNotEnabled()
        val positions = labels.map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot }
        assertEquals(rows, positions.distinctBy { it.y }.size)
        assertEquals(positions, positions.sortedWith(compareBy({ it.y }, { it.x })))

        for (label in labels) {
            val tile = compose.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertIsEnabled()
            assertEquals("Open $label", tile.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
            // Semantics alone still expose the entire string when the last word is ellipsized.
            compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    val results = mutableListOf<TextLayoutResult>()
                    assertTrue(getLayout(results))
                    val layout = results.single()
                    assertFalse(label, layout.hasVisualOverflow)
                    assertFalse(label, layout.isLineEllipsized(layout.lineCount - 1))
                }
            tile.performClick()
        }
        compose.runOnIdle { assertEquals(destinations.map { Choice.Redirect(it.packageName) }, choices) }
    }
}
