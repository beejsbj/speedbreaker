package dev.burooj.speedbreaker.observation

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class WindowObservationReaderTest {
    private val service = object : AccessibilityService() {
        override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
        override fun onInterrupt() = Unit
    }
    private val reader = WindowObservationReader(service)
    private val empty = VisibleWindows(emptySet(), emptyMap())

    @Test fun unfocusedPipKeepsItsIdBesideOrdinaryAppsAndSystemWindows() {
        val visible = read(
            100,
            window(0, "video", pip = true),
            window(1, "other"),
            window(2, "settings"),
            window(3, null, type = AccessibilityWindowInfo.TYPE_INPUT_METHOD),
            window(4, "system", type = AccessibilityWindowInfo.TYPE_SYSTEM),
            window(5, "overlay", type = AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY),
        )
        assertEquals(setOf("video", "other", "settings"), visible.packages)
        assertEquals(mapOf("video" to 0), visible.pipOnly)
        assertEquals(mapOf("video" to 7), read(101, window(7, "video", pip = true)).pipOnly)
        assertEquals(VisibleWindows(setOf("video"), emptyMap()), read(102, window(7, "video")))
    }

    @Test fun mixedOrMultipleWindowsOfOnePackageCannotProvePipInEitherOrder() {
        val pip = window(3, "video", pip = true)
        val normal = window(4, "video")
        val secondPip = window(5, "video", pip = true)
        val ordinary = VisibleWindows(setOf("video"), emptyMap())
        assertEquals(ordinary, read(100, pip, normal))
        assertEquals(ordinary, read(101, normal, pip))
        assertEquals(ordinary, read(102, pip, secondPip))
        assertEquals(ordinary, read(103, normal, pip, secondPip))
        assertEquals(ordinary, read(104, window(-1, "video", pip = true)))
    }

    @Test fun aPartialReadOrConflictingIdRetainsVisiblePackagesWithoutClaimingPip() {
        val pip = window(7, "video", pip = true)
        assertEquals(mapOf("video" to 7), read(100, pip).pipOnly)
        val ordinary = VisibleWindows(setOf("video"), emptyMap())
        assertEquals(ordinary, read(101, pip, window(8, null)))
        assertEquals(ordinary, read(102, window(8, ""), pip))
        assertEquals(VisibleWindows(setOf("video", "other"), emptyMap()), read(103, pip, window(7, "other")))
        assertEquals(VisibleWindows(setOf("other"), emptyMap()), read(104, window(8, null), window(9, "other")))
    }

    @Test fun entirelyEmptyReadsHoldTheWholeSnapshotForAtMost750ms() {
        val visible = read(100, window(7, "video", pip = true), window(8, "other"))
        assertEquals(visible.copy(cached = true), read(200, window(8, null)))
        assertEquals(visible.copy(cached = true), read(850))
        assertEquals(empty, read(851))
    }

    @Test fun clearingVisibilityPreventsAStaleUnlockMatchButPreservesNavigationHistory() {
        read(100, window(7, "video", pip = true))
        reader.noteWindows(100)
        reader.clearWindowCache()
        assertEquals(empty, read(101))
        assertTrue(reader.isApplicationTransition(7, 101))
        assertEquals(mapOf("video" to 8), read(102, window(8, "video", pip = true)).pipOnly)
    }

    private fun read(now: Long, vararg windows: AccessibilityWindowInfo): VisibleWindows {
        shadowOf(service).setWindows(windows.toList())
        return reader.visibleWindows(now)
    }

    @Suppress("DEPRECATION") // obtain() is available on API 26.
    private fun window(
        id: Int,
        owner: String?,
        pip: Boolean = false,
        type: Int = AccessibilityWindowInfo.TYPE_APPLICATION,
    ): AccessibilityWindowInfo = AccessibilityWindowInfo.obtain().also { window ->
        val shadow = shadowOf(window)
        shadow.setId(id)
        shadow.setType(type)
        shadow.setPictureInPicture(pip)
        if (owner != null) shadow.setRoot(AccessibilityNodeInfo.obtain().apply { packageName = owner })
    }
}
