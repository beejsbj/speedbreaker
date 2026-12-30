package dev.burooj.speedbreaker.presentation

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.burooj.speedbreaker.enforcement.Breaker
import dev.burooj.speedbreaker.enforcement.Choice
import dev.burooj.speedbreaker.enforcement.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class BreathAnnouncementsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val choices = "Choices are available."
    private val complete = "Breath complete. Choices are available, including Continue."
    private val start = 5_000L
    private val now = mutableStateOf(start)
    private val redirects = mutableStateOf(emptyList<RedirectDestination>())
    private val replies = mutableListOf<String>()
    private val descriptions = mutableListOf<String>()
    private var textChanges = 0
    private lateinit var view: View
    private val provider get() = checkNotNull(view.accessibilityNodeProvider)

    @Test fun openingMinimum() = checkStatus(Trigger.OPENING, 8)
    @Test fun openingDefault() = checkStatus(Trigger.OPENING, 12)
    @Test fun openingLong() = checkStatus(Trigger.OPENING, 30)
    @Test fun checkInMinimum() = checkStatus(Trigger.CONTINUOUS, 8)
    @Test fun checkInDefault() = checkStatus(Trigger.CONTINUOUS, 12)
    @Test fun checkInLong() = checkStatus(Trigger.CONTINUOUS, 30)
    @Test fun delayedOpening() = checkDelayedUnlock(Trigger.OPENING, 12)
    @Test fun delayedCheckIn() = checkDelayedUnlock(Trigger.CONTINUOUS, 30)
    @Test fun attachedAfterMinimum() = checkInitialCompletion(Trigger.OPENING, 8)
    @Test fun attachedAfterLongBreath() = checkInitialCompletion(Trigger.CONTINUOUS, 30)
    @Test fun scrolledOpening() = checkScrolled(Trigger.OPENING, 12)
    @Test fun scrolledCheckIn() = checkScrolled(Trigger.CONTINUOUS, 30)

    @Before fun enableAccessibility() {
        // Compose needs an enabled service when capturing the initial accessibility tree.
        val app = RuntimeEnvironment.getApplication()
        val manager = shadowOf(checkNotNull(app.getSystemService(AccessibilityManager::class.java)))
        manager.setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    private fun show(
        trigger: Trigger,
        seconds: Int,
        compact: Boolean = false,
        onChoice: (Choice) -> Unit = { error("Time requests must not select a choice") },
    ) {
        val activity = compose.activity
        compose.runOnUiThread {
            // Listen before attachment so the first description event is observable.
            val host = ComposeView(activity)
            host.accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onRequestSendAccessibilityEvent(
                    host: ViewGroup, child: View, event: AccessibilityEvent,
                ): Boolean {
                    if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
                        event.contentChangeTypes and AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT != 0
                    ) textChanges++
                    if (event.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT) {
                        replies += event.text.single().toString()
                    } else if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
                        event.contentChangeTypes == AccessibilityEvent.CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION
                    ) {
                        descriptions += event.contentDescription.toString()
                    }
                    return super.onRequestSendAccessibilityEvent(host, child, event)
                }
            }
            host.setContent {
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
                        onChoice = onChoice,
                    )
                }
            }
            activity.setContentView(host)
        }
        compose.waitForIdle()
    }

    private fun regionIds() = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().map { it.id }

    private fun checkRegions(ids: List<Int>, expected: List<String?>) {
        assertEquals(ids, regionIds())
        assertEquals(expected.size, ids.distinct().size)
        compose.onNode(isFocused()).assertDoesNotExist()
        compose.runOnIdle {
            // The Android provider prunes clipped nodes even when the Compose query finds them.
            ids.forEachIndexed { index, id ->
                val region = checkNotNull(provider.createAccessibilityNodeInfo(id))
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, region.liveRegion)
                assertEquals(0, region.childCount)
                assertEquals(expected[index], region.contentDescription?.toString())
                assertEquals(expected[index] != null, region.isScreenReaderFocusable)
                assertNull(region.stateDescription)
            }
        }
    }

    private fun checkStatus(trigger: Trigger, seconds: Int) {
        show(trigger, seconds)
        val duration = seconds * 1_000L
        val regions = regionIds()
        val timer = compose.onNodeWithContentDescription("Breath timer").fetchSemanticsNode().id
        val locked = List(if (seconds == 8) 1 else 2) { null }
        checkRegions(regions, locked)
        // Let several ticks pass before exploring the orb, then wait again before activating it.
        compose.runOnIdle { now.value = start + 3_000 }
        compose.runOnIdle {
            assertTrue(provider.performAction(timer, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
        }
        fun checkAt(elapsedMs: Long, expected: List<String?>) {
            compose.runOnIdle { now.value = start + elapsedMs }
            checkRegions(regions, expected)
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
        checkAt(6_001, locked)
        assertTrue(replies.isEmpty())
        request()
        val first = "${seconds - 6} seconds remaining"
        assertEquals(listOf(first), replies)
        checkAt(7_999, locked)
        compose.onNodeWithText("Leave").assertDoesNotExist()
        compose.onNodeWithText("Continue").assertDoesNotExist()

        val unlocked = listOf(choices, null)
        val finished = if (seconds == 8) listOf(complete) else listOf(choices, complete)
        checkAt(8_000, if (seconds == 8) finished else unlocked)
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
            checkAt(duration, finished)
        }
        compose.onNodeWithText("Continue").assertIsEnabled()
        checkAt(duration + 1_000, finished)
        assertEquals(finished, descriptions)
        val earlier = if (seconds == 8) listOf(first) else listOf(first, "1 second remaining")
        // TalkBack may coalesce identical speech. Each explicit request still gets one event.
        request()
        assertEquals(earlier + "Breath complete", replies)
        request()
        assertEquals(earlier + listOf("Breath complete", "Breath complete"), replies)
    }

    @Test fun disabledContinueKeepsFocusWithoutSpeakingTheVisualCountdown() {
        now.value = start + 8_000
        val selected = mutableListOf<Choice>()
        show(Trigger.OPENING, 12) { selected += it }
        assertEquals(listOf(choices), descriptions)
        val button = compose.onNodeWithText("Continue").fetchSemanticsNode().id
        compose.runOnIdle {
            assertTrue(provider.performAction(button, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            textChanges = 0
        }
        for (remaining in 3 downTo 1) {
            compose.runOnIdle { now.value = start + (12 - remaining) * 1_000L }
            compose.assertContinueCountdown("Continue in ${remaining}s")
            compose.runOnIdle {
                assertTrue(checkNotNull(provider.createAccessibilityNodeInfo(button)).isAccessibilityFocused)
                assertEquals(0, textChanges)
                assertEquals(listOf(choices), descriptions)
                assertTrue(replies.isEmpty())
            }
        }
        compose.runOnIdle { now.value = start + 12_000 }
        assertEquals(button, compose.onNodeWithText("Continue").assertIsEnabled().fetchSemanticsNode().id)
        compose.runOnIdle {
            val enabled = checkNotNull(provider.createAccessibilityNodeInfo(button))
            assertTrue(enabled.isAccessibilityFocused)
            assertTrue(enabled.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK })
            assertTrue(selected.isEmpty())
            assertTrue(provider.performAction(button, AccessibilityNodeInfo.ACTION_CLICK, null))
            assertEquals(listOf(Choice.Continue), selected)
            assertEquals(listOf(choices, complete), descriptions)
        }
    }

    private fun checkInitialCompletion(trigger: Trigger, seconds: Int) {
        now.value = start + seconds * 1_000L
        val expected = if (seconds == 8) listOf(complete) else listOf(null, complete)
        // A replacement host has no earlier locked tree. Each host must emit exactly once.
        for (attachment in 1..2) {
            show(trigger, seconds)
            val regions = regionIds()
            checkRegions(regions, expected)
            compose.onNodeWithText("Continue").assertIsEnabled()
            assertEquals(List(attachment) { complete }, descriptions)
            compose.runOnIdle { now.value += 1_000L }
            checkRegions(regions, expected)
            assertEquals(List(attachment) { complete }, descriptions)
        }
        assertTrue(replies.isEmpty())
    }

    @Test fun adjacentGatesStillGiveTheFullCompletionMessage() {
        now.value = start + 7_999
        show(Trigger.CONTINUOUS, 9)
        compose.runOnIdle { now.value = start + 8_000 }
        compose.onNodeWithText("Continue").assertIsNotEnabled()
        assertEquals(listOf(choices), descriptions)
        compose.runOnIdle { now.value = start + 9_000 }
        compose.onNodeWithText("Continue").assertIsEnabled()
        assertEquals(listOf(choices, complete), descriptions)
    }

    private fun checkDelayedUnlock(trigger: Trigger, seconds: Int) {
        now.value = start + 7_999
        show(trigger, seconds)
        val regions = regionIds()
        checkRegions(regions, listOf(null, null))
        compose.onNodeWithText("Leave").assertDoesNotExist()
        compose.onNodeWithText("Continue").assertDoesNotExist()

        for (delay in listOf(1L, 1_000L)) {
            compose.runOnIdle { now.value = start + seconds * 1_000L + delay }
            checkRegions(regions, listOf(null, complete))
            assertEquals(listOf(complete), descriptions)
        }
        compose.onNodeWithText("Leave").assertIsEnabled()
        compose.onNodeWithText("Continue").assertIsEnabled()
        assertTrue(replies.isEmpty())
    }

    private fun checkScrolled(trigger: Trigger, seconds: Int) {
        val destinations = listOf(RedirectDestination("test.notes", "Notes"))
        redirects.value = destinations
        now.value = start + 8_000
        show(trigger, seconds, compact = true)
        assertEquals(listOf(choices), descriptions)
        val regions = regionIds()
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
        checkRegions(regions, listOf(choices, null))
        assertEquals(listOf(choices), descriptions)
        compose.runOnIdle {
            assertTrue(provider.performAction(regions.first(), AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
        }
        compose.runOnIdle { now.value = start + seconds * 1_000L }
        header.assertIsNotDisplayed()
        checkRegions(regions, listOf(choices, complete))
        compose.runOnIdle {
            assertTrue(checkNotNull(provider.createAccessibilityNodeInfo(regions.first())).isAccessibilityFocused)
        }
        assertEquals(listOf(choices, complete), descriptions)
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
