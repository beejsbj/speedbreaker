package dev.burooj.speedbreaker.presentation

import androidx.compose.ui.MotionDurationScale
import org.junit.Assert.assertEquals
import org.junit.Test

class RevealDelayTest {
    @Test fun reflectionDelayFollowsComposeDurationScale() {
        assertEquals(150L, revealDelayMs(150, null))
        for ((factor, expected) in listOf(0f to 0L, 0.5f to 75L, 1f to 150L, 10f to 1_500L)) {
            val scale = object : MotionDurationScale {
                override val scaleFactor = factor
            }
            assertEquals(expected, revealDelayMs(150, scale))
        }
    }
}
