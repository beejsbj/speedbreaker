package dev.burooj.speedbreaker.presentation

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.burooj.speedbreaker.enforcement.Breaker
import dev.burooj.speedbreaker.enforcement.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class BreathAnnouncementsTest {
    @get:Rule val compose = createComposeRule()
    private val start = 5_000L
    private val now = mutableStateOf(start)
    private val redirects = mutableStateOf(emptyList<RedirectDestination>())
    private val replies = mutableListOf<String>()
    private lateinit var view: View
    private val provider get() = checkNotNull(view.accessibilityNodeProvider)

    @Test fun openingMinimum() = checkStatus(Trigger.OPENING, 8)
    @Test fun openingDefault() = checkStatus(Trigger.OPENING, 12)
    @Test fun openingLong() = checkStatus(Trigger.OPENING, 30)
    @Test fun checkInMinimum() = checkStatus(Trigger.CONTINUOUS, 8)
    @Test fun checkInDefault() = checkStatus(Trigger.CONTINUOUS, 12)
    @Test fun checkInLong() = checkStatus(Trigger.CONTINUOUS, 30)
    @Test fun scrolledOpening() = checkScrolled(Trigger.OPENING, 12)
    @Test fun scrolledCheckIn() = checkScrolled(Trigger.CONTINUOUS, 30)

    private fun show(trigger: Trigger, seconds: Int, compact: Boolean = false) {
        compose.setContent {
            view = LocalView.current
            Box(if (compact) Modifier.requiredSize(320.dp, 220.dp) else Modifier) {
                BreakerOverlay(
                    breaker = Breaker("test.target", trigger, start, seconds),
                    targetLabel = "Test target",
                    nowElapsedMs = now.value,
                    pauseTokensLeft = 2,
                    pauseResetLabel = "resets tomorrow",
                    pauseAvailable = true,
                    redirects = redirects.value,
                    motionEnabled = false,
                    onChoice = { error("Time requests must not select a choice") },
                )
            }
        }
        compose.runOnIdle {
            val manager = shadowOf(checkNotNull(view.context.getSystemService(AccessibilityManager::class.java)))
            manager.setEnabled(true)
            manager.setTouchExplorationEnabled(true)
            // Capture the one-shot replies at the window boundary, before any speech service.
            (view.parent as ViewGroup).accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onRequestSendAccessibilityEvent(
                    host: ViewGroup, child: View, event: AccessibilityEvent,
                ): Boolean {
                    if (event.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT) {
                        replies += event.text.single().toString()
                    }
                    return super.onRequestSendAccessibilityEvent(host, child, event)
                }
            }
        }
    }

    private fun regionId() = compose.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion),
        useUnmergedTree = true,
    ).assertIsDisplayed().fetchSemanticsNode().id

    private fun checkRegion(id: Int, expected: String?) {
        assertEquals(id, regionId())
        compose.onNode(isFocused()).assertDoesNotExist()
        compose.runOnIdle {
            // The Android provider prunes clipped nodes even when the Compose query finds them.
            val region = checkNotNull(provider.createAccessibilityNodeInfo(id))
            assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, region.liveRegion)
            assertEquals(0, region.childCount)
            assertEquals(expected, region.stateDescription?.toString())
        }
    }

    private fun checkStatus(trigger: Trigger, seconds: Int) {
        show(trigger, seconds)
        val duration = seconds * 1_000L
        val region = regionId()
        val timer = compose.onNodeWithContentDescription("Breath timer").fetchSemanticsNode().id
        checkRegion(region, null)
        // Let several ticks pass before exploring the orb, then wait again before activating it.
        compose.runOnIdle { now.value = start + 3_000 }
        compose.runOnIdle {
            assertTrue(provider.performAction(timer, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
        }
        fun checkAt(elapsedMs: Long, expected: String?) {
            compose.runOnIdle { now.value = start + elapsedMs }
            checkRegion(region, expected)
            compose.runOnIdle {
                val orb = checkNotNull(provider.createAccessibilityNodeInfo(timer))
                assertTrue(orb.isAccessibilityFocused)
                assertEquals("Breath timer", orb.contentDescription)
                assertNull(orb.stateDescription)
                assertNull(orb.text)
                val click = orb.actionList.single { it.id == AccessibilityNodeInfo.ACTION_CLICK }
                assertEquals("Check remaining time", click.label)
            }
        }
        fun request() = compose.runOnIdle {
            assertTrue(provider.performAction(timer, AccessibilityNodeInfo.ACTION_CLICK, null))
        }
        checkAt(6_001, null)
        assertTrue(replies.isEmpty())
        request()
        val first = "${seconds - 6} seconds remaining"
        assertEquals(listOf(first), replies)
        checkAt(7_999, null)
        compose.onNodeWithText("Leave").assertDoesNotExist()
        compose.onNodeWithText("Continue").assertDoesNotExist()

        val unlocked = "Choices are available. Continue unlocks when the breath ends."
        val complete = if (seconds == 8) {
            "Breath complete. Choices are available, including Continue."
        } else {
            "Breath complete. Continue is available."
        }
        checkAt(8_000, if (seconds == 8) complete else unlocked)
        compose.onNodeWithText("Leave").assertIsEnabled()
        if (seconds > 8) {
            compose.assertContinueCountdown("Continue in ${seconds - 8}s")
            val button = compose.onNodeWithText("Continue").fetchSemanticsNode().id
            compose.runOnIdle {
                val disabled = checkNotNull(provider.createAccessibilityNodeInfo(button))
                assertFalse(disabled.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK })
            }
            checkAt(9_000, unlocked)
            checkAt(duration - 1, unlocked)
            compose.assertContinueCountdown("Continue in 1s")
            assertEquals(listOf(first), replies)
            request()
            assertEquals(listOf(first, "1 second remaining"), replies)
            checkAt(duration, complete)
        }
        compose.onNodeWithText("Continue").assertIsEnabled()
        checkAt(duration + 1_000, complete)
        request()
        assertEquals("Breath complete", replies.last())
    }

    private fun checkScrolled(trigger: Trigger, seconds: Int) {
        val destinations = listOf(RedirectDestination("test.notes", "Notes"))
        redirects.value = destinations
        now.value = start + 8_000
        show(trigger, seconds, compact = true)
        val region = regionId()
        val header = compose.onNodeWithText(if (trigger == Trigger.OPENING) "Opening" else "Checking in")
        val notes = compose.onNodeWithText("Notes")
        val oldId = notes.performScrollTo().assertIsDisplayed().fetchSemanticsNode().id
        header.assertIsNotDisplayed()
        // Remove and restore the list so this also exercises new nodes, not just recomposition.
        compose.runOnIdle { redirects.value = emptyList() }
        notes.assertDoesNotExist()
        compose.runOnIdle { redirects.value = destinations }
        assertNotEquals(oldId, notes.performScrollTo().assertIsDisplayed().fetchSemanticsNode().id)
        header.assertIsNotDisplayed()
        checkRegion(region, "Choices are available. Continue unlocks when the breath ends.")
        compose.runOnIdle { now.value = start + seconds * 1_000L }
        header.assertIsNotDisplayed()
        checkRegion(region, "Breath complete. Continue is available.")
        compose.onNodeWithText("Continue").performScrollTo().assertIsDisplayed().assertIsEnabled()
        assertTrue(replies.isEmpty())
    }
}

// Check the actual rendered string independently of the stable label spoken on focus.
internal fun ComposeTestRule.assertContinueCountdown(expected: String) {
    onNodeWithText("Continue").assertIsNotEnabled()
    onNodeWithText("Continue", useUnmergedTree = true)
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            val layouts = mutableListOf<TextLayoutResult>()
            assertTrue(getLayout(layouts))
            assertEquals(expected, layouts.single().layoutInput.text.text)
        }
}
