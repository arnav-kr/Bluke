package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadInputTest {
    @Test fun stickDragBackToCenterIsNotAClick() {
        for (density in 1..4) {
            val tap = StickTap(1000L, 8f * density)
            tap.move(7f * density)
            assertTrue(tap.isClick(1249L))
            assertTrue(!tap.isClick(1250L))
            tap.move(8f * density)
            tap.move(0f)
            assertTrue(!tap.isClick(1100L))
        }
    }

    @Test fun delayedStickReleaseCannotClearANewerPress() {
        val taps = StickPulses()
        val stale = taps.start(10)
        val right = taps.start(11)
        val newer = taps.start(10)
        assertTrue(!taps.finish(10, stale))
        assertTrue(taps.active(10))
        taps.cancel(10)
        assertTrue(!taps.finish(10, newer))
        assertTrue(taps.finish(11, right))
        assertTrue(!taps.finish(11, right))
        val beforeDisconnect = taps.start(11)
        taps.clear()
        assertTrue(!taps.finish(11, beforeDisconnect))
    }

    @Test
    fun visibleCardinalArmsNeverLeakADiagonal() {
        val size = 114f
        val center = size / 2f
        for (offset in -15..15) {
            assertEquals(1, determineDpadBit(center + offset, center - 30f, size, size))
            assertEquals(8, determineDpadBit(center + 30f, center + offset, size, size))
            assertEquals(2, determineDpadBit(center + offset, center + 30f, size, size))
            assertEquals(4, determineDpadBit(center - 30f, center + offset, size, size))
        }
    }

    @Test
    fun cornersProduceDiagonalsAndCenterIsNeutral() {
        val size = 114f
        assertEquals(0x05, determineDpadBit(10f, 10f, size, size))
        assertEquals(0x09, determineDpadBit(104f, 10f, size, size))
        assertEquals(0x06, determineDpadBit(10f, 104f, size, size))
        assertEquals(0x0A, determineDpadBit(104f, 104f, size, size))
        assertEquals(0, determineDpadBit(57f, 57f, size, size))
    }

    @Test
    fun nonSquareBoundsUseIndependentCenters() {
        assertEquals(1, determineDpadBit(100f, 20f, 200f, 100f))
        assertEquals(8, determineDpadBit(180f, 50f, 200f, 100f))
    }

    @Test
    fun everyReachableTouchProducesAValidMask() {
        val valid = setOf(0, 1, 2, 4, 5, 6, 8, 9, 10)
        for (x in 0..114 step 3) {
            for (y in 0..114 step 3) {
                assertTrue(determineDpadBit(x.toFloat(), y.toFloat(), 114f, 114f) in valid)
            }
        }
    }

    @Test
    fun nearestFaceButtonPicksOneButtonInsideAnOverlap() {
        val centers = listOf(
            FaceButtonCenter(3, 67f, 27f),
            FaceButtonCenter(1, 107f, 67f),
            FaceButtonCenter(0, 67f, 107f),
            FaceButtonCenter(2, 27f, 67f),
        )

        assertEquals(3, nearestFaceButton(67f, 27f, centers, 35f))
        assertEquals(1, nearestFaceButton(107f, 67f, centers, 35f))
        assertEquals(0, nearestFaceButton(67f, 107f, centers, 35f))
        assertEquals(2, nearestFaceButton(27f, 67f, centers, 35f))
    }

    @Test
    fun nearestFaceButtonNeverReturnsTwoButtonsFromOneThumb() {
        val centers = listOf(
            FaceButtonCenter(3, 67f, 27f),
            FaceButtonCenter(1, 107f, 67f),
            FaceButtonCenter(0, 67f, 107f),
            FaceButtonCenter(2, 27f, 67f),
        )

        val midpoint = nearestFaceButton(87f, 47f, centers, 35f)
        assertTrue(midpoint == 3 || midpoint == 1)
        assertEquals(null, nearestFaceButton(67f, 67f, centers, 35f))
    }

    @Test
    fun nearestFaceButtonRejectsTouchesOutsideTheRadius() {
        val centers = listOf(FaceButtonCenter(0, 67f, 67f))
        assertEquals(null, nearestFaceButton(67f, 110f, centers, 35f))
        assertEquals(0, nearestFaceButton(67f, 102f, centers, 35f))
    }
}
