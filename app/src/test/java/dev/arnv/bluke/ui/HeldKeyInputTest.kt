package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class HeldKeyInputTest {
    @Test fun releasingPercentCannotReleaseTheShiftRailOrAnotherPercent() {
        val events = mutableListOf<Pair<Int, Boolean>>()
        val input = HeldKeyInput { key, pressed -> events += key to pressed }
        input.update(0xE1, true)
        input.update(0xE1, true)
        input.update(0x34, true)
        input.update(0x34, false)
        input.update(0xE1, false)
        assertEquals(listOf(0xE1 to true, 0x34 to true, 0x34 to false), events)
        input.update(0xE1, false)
        assertEquals(0xE1 to false, events.last())
        input.releaseAll()
        assertEquals(4, events.size)
    }

    @Test fun disposalReleasesKeysOnceAndLateGestureCleanupIsHarmless() {
        val events = mutableListOf<Pair<Int, Boolean>>()
        val input = HeldKeyInput { key, pressed -> events += key to pressed }
        input.update(0xE1, true)
        input.update(0x34, true)
        input.releaseAll()
        input.update(0x34, false)
        input.update(0xE1, false)
        assertEquals(listOf(0xE1 to true, 0x34 to true, 0x34 to false, 0xE1 to false), events)
    }
}
