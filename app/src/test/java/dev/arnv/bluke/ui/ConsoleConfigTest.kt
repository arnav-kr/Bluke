package dev.arnv.bluke.ui

import org.junit.Assert.*
import org.junit.Test

class ConsoleConfigTest {
    @Test fun nintendoMovesLabelsAndTheirLogicalButtonsTogether() {
        val xbox = CONSOLES.first { it.id == "xbox_series" }
        val nintendo = CONSOLES.first { it.id == "nintendo_switch_pro" }
        val xboxButtons = listOf(xbox.faceTop, xbox.faceRight, xbox.faceBottom, xbox.faceLeft)
            .associate { it.label to it.mappingId }
        val nintendoButtons = listOf(nintendo.faceTop, nintendo.faceRight, nintendo.faceBottom, nintendo.faceLeft)
        assertEquals(listOf("X", "A", "B", "Y"), nintendoButtons.map { it.label })
        nintendoButtons.forEach { assertEquals(xboxButtons[it.label], it.mappingId) }
        assertTrue(nintendo.leftStickAboveDpad)
        assertFalse(nintendo.hasTouchpad)
        assertEquals(4, nintendoButtons.map { it.mappingId }.toSet().size)
    }
}
