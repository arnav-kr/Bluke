package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteControlPreferencesTest {
    @Test
    fun touchpadSpeedIncludesSlowPrecisionStepsAndWraps() {
        assertEquals(0.5f, nextTouchpadSpeed(0.25f))
        assertEquals(1f, nextTouchpadSpeed(0.5f))
        assertEquals(1.5f, nextTouchpadSpeed(1f))
        assertEquals(3f, nextTouchpadSpeed(2.5f))
        assertEquals(0.25f, nextTouchpadSpeed(5f))
    }

    @Test
    fun touchpadSpeedClimbsInHalfStepsUpToFiveTimes() {
        var speed = 2.5f
        val seen = mutableListOf<Float>()
        while (seen.size < 5) {
            speed = nextTouchpadSpeed(speed)
            seen += speed
        }
        assertEquals(listOf(3f, 3.5f, 4f, 4.5f, 5f), seen)
        // Nothing above 5x, and the step after it is the slowest one again.
        assertEquals(0.25f, nextTouchpadSpeed(speed))
    }

    @Test
    fun aSavedSpeedBetweenStepsMovesToTheNextStepUp() {
        assertEquals(2f, nextTouchpadSpeed(1.75f))
        assertEquals(0.25f, nextTouchpadSpeed(7f))
    }

    @Test
    fun unknownModifierPositionFallsBackToOff() {
        assertEquals(TouchpadModifierPosition.OFF, TouchpadModifierPosition.fromPreference("future"))
        assertEquals(TouchpadModifierPosition.LEFT, TouchpadModifierPosition.OFF.next())
        assertEquals(TouchpadModifierPosition.LEFT, TouchpadModifierPosition.fromPreference("both"))
    }
}
