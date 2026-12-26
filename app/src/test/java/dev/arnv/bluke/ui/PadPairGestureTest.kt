package dev.arnv.bluke.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class PadPairGestureTest {
    @Test fun pinchRejectsBoundaryNoiseButTracksReversals() {
        for (density in listOf(1f, 2.75f, 4f)) for (sign in listOf(-1, 1)) {
            val pair = PadPairGesture(density)
            fun sample(delta: Float): Int {
                val radius = (100f + sign * delta / 2) * density
                return pair.update(Offset(-radius, 0f), Offset(radius, 0f), 1f).zoom
            }
            assertEquals(0, sample(0f))
            assertEquals(sign, sample(12f))
            repeat(100) {
                assertEquals(0, sample(11.5f))
                assertEquals(0, sample(12.5f))
            }
            assertEquals(2 * sign, sample(36f))
            assertEquals(0, sample(34f))
            assertEquals(-sign, sample(32f))
            assertEquals(-2 * sign, sample(0f))
            assertEquals(-sign, sample(-12f))
            pair.reset()
            assertEquals(0, sample(42f))
        }
    }
}
