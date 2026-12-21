package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadEdgeMotionTest {
    // A 1000 x 2000 px pad. Edge strip 24 px, armed after pushing 4 px, glides at 1000 px/s
    // after 150 ms, so every number below can be checked by hand.
    private val width = 1000f
    private val height = 2000f

    private fun motion() = TouchpadEdgeMotion(
        zonePx = 24f,
        armTravelPx = 4f,
        speedPxPerSecond = 1000f,
        startDelayMillis = 150L,
    )

    private fun TouchpadEdgeMotion.at(x: Float, y: Float, t: Long) = onPointer(x, y, width, height, t)

    @Test
    fun aFingerInTheMiddleOfThePadNeverGlides() {
        val m = motion()
        m.at(500f, 1000f, 0)
        m.at(600f, 1100f, 10)
        m.at(700f, 1200f, 20)
        assertFalse(m.isArmed)
        assertEquals(EdgeDelta(0f, 0f), m.step(1_000))
    }

    @Test
    fun pushingIntoTheRightEdgeGlidesRightAfterTheStartDelay() {
        val m = motion()
        m.at(500f, 1000f, 0)
        m.at(900f, 1000f, 100)
        assertFalse("not in the strip yet", m.isArmed)
        m.at(990f, 1000f, 200) // inside the strip (from x = 976), pushing outward
        assertTrue(m.isArmed)
        assertEquals("still inside the start delay", 0f, m.step(350).dx, 0f)
        assertEquals(16f, m.step(366).dx, 0.001f)
        assertEquals(16f, m.step(382).dx, 0.001f)
        assertEquals("no vertical glide", 0f, m.step(398).dy, 0f)
    }

    @Test
    fun theLeftAndTopEdgesGlideTheOtherWay() {
        val left = motion()
        left.at(500f, 1000f, 0)
        left.at(10f, 1000f, 100)
        assertTrue(left.isArmed)
        assertEquals(-50f, left.step(300).dx, 0.001f) // armed at 100, glide from 250: 50 ms

        val top = motion()
        top.at(500f, 1000f, 0)
        top.at(500f, 10f, 100)
        assertTrue(top.isArmed)
        assertEquals(-50f, top.step(300).dy, 0.001f)
    }

    @Test
    fun aCornerGlidesOnBothAxesAtOnce() {
        val m = motion()
        m.at(500f, 1000f, 0)
        m.at(995f, 1995f, 100)
        val step = m.step(300)
        assertEquals(50f, step.dx, 0.001f)
        assertEquals(50f, step.dy, 0.001f)
    }

    @Test
    fun aFingerThatLandsInTheStripAndRestsDoesNotArmEvenWithJitter() {
        // For example a press in the click area along the bottom of the pad.
        val m = motion()
        m.at(500f, 1990f, 0)
        for (i in 1..40) {
            m.at(500f, if (i % 2 == 0) 1990f else 1991f, i * 10L)
        }
        assertFalse(m.isArmed)
        assertEquals(0f, m.step(10_000).dy, 0f)
    }

    @Test
    fun aFingerThatLandsInTheStripArmsOnceItActuallyPushesOutward() {
        val m = motion()
        m.at(500f, 1990f, 0)
        m.at(500f, 1992f, 10)
        assertFalse(m.isArmed)
        m.at(500f, 1995f, 20) // 5 px outward in total: armed at 20 ms, glides from 170 ms
        assertTrue(m.isArmed)
        assertEquals(150f, m.step(320).dy, 0.001f)
    }

    @Test
    fun glidingStopsTheMomentTheFingerLeavesTheStrip() {
        val m = motion()
        m.at(500f, 1000f, 0)
        m.at(990f, 1000f, 100)
        assertTrue(m.isArmed)
        m.at(900f, 1000f, 400) // back toward the middle
        assertFalse(m.isArmed)
        assertEquals(0f, m.step(500).dx, 0f)
    }

    @Test
    fun pullingBackFromTheEdgeInsideTheStripDisarms() {
        val m = motion()
        m.at(500f, 1000f, 0)
        m.at(985f, 1000f, 100)
        assertTrue(m.isArmed)
        m.at(983f, 1000f, 110) // a 2 px wobble keeps it armed
        assertTrue(m.isArmed)
        m.at(978f, 1000f, 120) // 7 px back in total: gone
        assertFalse(m.isArmed)
    }

    @Test
    fun slidingAlongAnEdgeWithoutPushingIntoItDoesNotArm() {
        val m = motion()
        m.at(990f, 1000f, 0) // lands in the right-hand strip
        m.at(990f, 1100f, 10)
        m.at(990f, 1200f, 20)
        assertFalse(m.isArmed)
        assertEquals(EdgeDelta(0f, 0f), m.step(1_000))
    }

    @Test
    fun aFingerDraggedPastTheBorderOfThePadStillCounts() {
        val m = motion()
        m.at(500f, 1000f, 0)
        m.at(1040f, 1000f, 100) // x beyond the 1000 px pad
        assertTrue(m.isArmed)
        assertEquals(50f, m.step(300).dx, 0.001f)
    }

    @Test
    fun aQuickFlickIntoTheEdgeThatIsOverBeforeTheDelayNeverMoves() {
        val m = motion()
        m.at(500f, 1000f, 0)
        m.at(995f, 1000f, 30)
        assertTrue(m.isArmed)
        assertEquals(0f, m.step(100).dx, 0f)
        assertEquals(0f, m.step(170).dx, 0f)
        m.reset() // finger lifted
        assertFalse(m.isArmed)
        assertEquals(0f, m.step(400).dx, 0f)
    }

    @Test
    fun resetForgetsTheOldPositionSoAStaleSampleIsNotAPush() {
        val m = motion()
        m.at(500f, 1000f, 0)
        m.reset() // second finger landed, then lifted
        m.at(995f, 1000f, 500) // first sample afterwards only records the position
        assertFalse(m.isArmed)
        m.at(995f, 1000f, 510)
        assertFalse(m.isArmed)
    }

    @Test
    fun glideStepsAddUpWhateverTheTimerRhythm() {
        val coarse = motion()
        val fine = motion()
        listOf(coarse, fine).forEach {
            it.at(500f, 1000f, 0)
            it.at(995f, 1000f, 100) // armed at 100 ms, so gliding from 250 ms
        }
        var fineTotal = 0f
        var t = 116L
        while (t <= 596L) {
            fineTotal += fine.step(t).dx
            t += 16L
        }
        val coarseTotal = coarse.step(100).dx + coarse.step(300).dx + coarse.step(596).dx
        // 1000 px/s from 250 ms to 596 ms is 346 px, however often it is sampled.
        assertEquals(346f, coarseTotal, 0.01f)
        assertEquals(346f, fineTotal, 0.01f)
    }

    @Test
    fun aSmallPadStillHasAMiddle() {
        val m = TouchpadEdgeMotion(zonePx = 24f, armTravelPx = 4f, speedPxPerSecond = 1000f)
        // 30 px wide: the strip is capped at a third of the width, 10 px, so the middle stays free.
        m.onPointer(15f, 15f, 30f, 30f, 0)
        m.onPointer(15f, 16f, 30f, 30f, 10)
        assertFalse(m.isArmed)
    }
}
