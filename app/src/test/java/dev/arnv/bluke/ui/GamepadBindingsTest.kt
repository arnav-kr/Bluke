package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadBindingsTest {
    @Test fun everyCombinationPreservesOtherButtonsAndSharedHolds() {
        val defaults = GamepadBindings { 0 }
        val custom = GamepadBindings { when (it) {
            0 -> 17 // A also holds LB
            1 -> 16 // B becomes LB
            2 -> 4096 // invalid, stay X
            else -> -1
        } }
        for (mask in 0..4095) {
            val raw = mask or 0x75000
            assertEquals(raw, defaults.report(raw))
            val expected = if (mask and 3 != 0) (raw and 2.inv()) or 16 else raw
            assertEquals(expected, custom.report(raw))
        }
        assertEquals(listOf(17, 17, 16, 0), listOf(1, 3, 2, 0).map(custom::report))
    }
}
