package dev.burooj.speedbreaker.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import dev.burooj.speedbreaker.enforcement.Breaker
import dev.burooj.speedbreaker.enforcement.Trigger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class BreathAnnouncementsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun openingMinimum() = checkStatus(Trigger.OPENING, 8)
    @Test fun openingDefault() = checkStatus(Trigger.OPENING, 12)
    @Test fun openingLong() = checkStatus(Trigger.OPENING, 30)
    @Test fun checkInMinimum() = checkStatus(Trigger.CONTINUOUS, 8)
    @Test fun checkInDefault() = checkStatus(Trigger.CONTINUOUS, 12)
    @Test fun checkInLong() = checkStatus(Trigger.CONTINUOUS, 30)

    private fun checkStatus(trigger: Trigger, seconds: Int) {
        val start = 5_000L
        val duration = seconds * 1_000L
        val now = mutableStateOf(start)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BreakerOverlay(
                breaker = Breaker("test.target", trigger, start, seconds),
                targetLabel = "Test target",
                nowElapsedMs = now.value,
                pauseTokensLeft = 2,
                pauseResetLabel = "resets tomorrow",
                pauseAvailable = true,
                redirects = emptyList(),
                motionEnabled = false,
                onChoice = {},
            )
        }

        // Matching any live region also catches a second announcer on the countdown or controls.
        val region = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion),
            useUnmergedTree = true,
        )
        val initialId = region.fetchSemanticsNode().id
        val label = if (trigger == Trigger.OPENING) "Opening" else "Checking in"
        fun checkAt(elapsedMs: Long, expected: String?) {
            compose.runOnUiThread { now.value = start + elapsedMs }
            compose.mainClock.advanceTimeByFrame()
            val node = region.assertIsDisplayed().assertTextEquals(label).fetchSemanticsNode()
            assertEquals(initialId, node.id)
            assertEquals(LiveRegionMode.Polite, node.config[SemanticsProperties.LiveRegion])
            assertEquals(expected, node.config.getOrNull(SemanticsProperties.StateDescription))
            compose.onNode(isFocused()).assertDoesNotExist()
        }

        checkAt(0, null)
        compose.onNodeWithContentDescription("Breathing. ${seconds}s remaining").assertExists()
        checkAt(7_999, null)
        compose.onNodeWithText("Leave").assertDoesNotExist()
        compose.onNodeWithText("Continue", substring = true).assertDoesNotExist()

        val unlocked = "Choices are available. Continue unlocks when the breath ends."
        val complete = if (seconds == 8) {
            "Breath complete. Choices are available, including Continue."
        } else {
            "Breath complete. Continue is available."
        }
        checkAt(8_000, if (seconds == 8) complete else unlocked)
        compose.onNodeWithText("Leave").assertIsEnabled()
        if (seconds > 8) {
            compose.onNodeWithText("Continue in ${seconds - 8}s").assertIsNotEnabled()
            checkAt(9_000, unlocked)
            checkAt(duration - 1, unlocked)
            compose.onNodeWithContentDescription("Breathing. 1s remaining").assertExists()
            compose.onNodeWithText("Continue in 1s").assertIsNotEnabled()
            checkAt(duration, complete)
        }
        compose.onNodeWithText("Continue").assertIsEnabled()
        checkAt(duration + 1_000, complete)
    }
}
