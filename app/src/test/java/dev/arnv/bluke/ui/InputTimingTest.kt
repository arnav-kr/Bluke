package dev.arnv.bluke.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InputTimingTest {
    @Test fun precisionAndFastSwipesScaleWithTime() {
        assertEquals(1f, pointerGain(1f, .5f, 10))
        assertEquals(1.75f, pointerGain(1f, 6f, 10))
        assertEquals(pointerGain(1f, 3f, 10), pointerGain(1f, 6f, 20))
        for (speed in touchpadSpeedSteps) {
            val gains = (0..1000).map { pointerGain(speed, it / 100f, 10) }
            assertTrue(gains.zipWithNext().all { (a, b) -> a <= b && b <= 3f })
            assertEquals(speed, pointerGain(speed, 100f, 0))
            assertEquals(speed, pointerGain(speed, 100f, 200))
        }
    }

    @Test fun idlePulseRespectsDragAndOutstandingReports() {
        val budget = dev.arnv.bluke.bluetooth.MouseReportBudget()
        val gate = dev.arnv.bluke.bluetooth.InputWarmth
        assertTrue(gate.due(1000, 1000, 0, 0))
        assertFalse(gate.due(1150, 1000, 1100, 1000))
        assertFalse(gate.due(61000, 1000, 1000, 60000))
        assertTrue(gate.due(61000, 1000, 60000, 1000))
        assertTrue(gate.due(3600000, 1000, 1000, 3599920, sustained = true))
        assertFalse(gate.due(3600000, 1000, 3599990, 3599920, sustained = true))
        for (mask in listOf(1, 0)) {
            val report = byteArrayOf(mask.toByte(), 0, 0, 0, 0)
            assertTrue(budget.reserve(1, report))
            assertFalse(budget.idleAndReleased(1))
            budget.begin(report)
            budget.complete()
            assertEquals(mask == 0, budget.idleAndReleased(1))
        }
    }

    @Test fun stickCentersAndTriggerEdgesSurviveBatching() {
        val router = ForwardedInput()
        fun state(x: Float, rx: Float = 0f, trigger: Float = 0f): Int {
            assertTrue(router.axes(4, x, 0f, rx, 0f, 0f, 0f, trigger, null))
            return router.edgeState()
        }
        val rest = state(0f)
        val left = state(.1f)
        assertNotEquals(rest, left)
        assertEquals(left, state(.9f))
        val both = state(.9f, .8f)
        assertNotEquals(left, both)
        assertNotEquals(both, state(.9f, .8f, .4f))
        assertNotEquals(state(.9f, .8f, .4f), state(.9f, .8f, .8f))
        assertEquals(rest, state(0f))
    }

    @Test fun controllerImmediateLatestReleaseAndCancel() = runTest {
        val pacer = StickPacer(this) { testScheduler.currentTime }
        val sent = mutableListOf<Int>()
        var pose = 1
        fun move(edge: Boolean = false) = pacer.submit(edge) { sent += pose }
        move()
        assertEquals(listOf(1), sent)
        repeat(7) { advanceTimeBy(1); pose++; move() }
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(1, 8), sent)
        pose = 9
        move()
        pose = 0
        move(true)
        advanceTimeBy(20)
        assertEquals(listOf(1, 8, 0), sent)
        move()
        pose = 10
        move()
        pacer.cancel()
        advanceUntilIdle()
        assertFalse(pacer.pending)
        assertEquals(0, sent.last())
    }

    @Test fun pointerOneHourAtOneKhzKeepsDistanceAndRate() {
        val pacer = PointerPacer()
        var distance = 0f
        var frames = 0
        val emit: (Int, Float, Float) -> Unit = { _, x, _ -> distance += x; frames++ }
        repeat(3600) { second ->
            repeat(1000) { tick -> pacer.move(second * 1000L + tick, 0, 1f, 0f, emit) }
            assertEquals((second + 1) * 125, frames)
        }
        pacer.flush(3600000L, emit)
        assertEquals(3600000f, distance)
        assertNull(pacer.deadline)
    }

    @Test fun trackpadLargeDiagonalSwipesPreserveDistanceAndDrag() {
        for (x in listOf(-2032, -128, 0, 1, 127, 128, 1930)) for (y in -255..255) {
            var sx = 0
            var sy = 0
            sendTouchpadDelta(1, x, y) { mask, a, b, wheel ->
                assertEquals(1, mask.toInt())
                assertEquals(0, wheel.toInt())
                assertTrue(a.toInt() != -128 && b.toInt() != -128)
                sx += a
                sy += b
            }
            assertEquals(x, sx)
            assertEquals(y, sy)
        }
    }

    @Test fun keyboardOverlappingDevicesDoNotAccumulateHeldKeys() {
        val input = ForwardedInput()
        val held = mutableSetOf<Int>()
        val send: (Int, Boolean) -> Unit = { key, down ->
            assertTrue(if (down) held.add(key) else held.remove(key))
        }
        repeat(100000) {
            input.key(1,225,true,send)
            input.key(2,225,true,send)
            input.key(1,4,true,send)
            input.key(1,225,false,send)
            assertTrue(225 in held)
            input.key(1,4,false,send)
            input.key(2,225,false,send)
            assertTrue(held.isEmpty())
        }
    }
}
