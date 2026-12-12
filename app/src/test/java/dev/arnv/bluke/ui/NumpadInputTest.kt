package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NumpadInputTest {
    @Test fun digitsUseKeypadUsagesOnEveryHostLayout() {
        for (layout in HostLayouts.ALL) {
            for (digit in 1..9) {
                assertEquals(listOf(0x58 + digit), NumpadInput.keysFor(digit.toString(), layout))
            }
            assertEquals(listOf(0x62), NumpadInput.keysFor("0", layout))
        }
    }

    @Test fun operatorsAndEnterUseTheExistingDescriptorRange() {
        val expected = mapOf("/" to 0x54, "*" to 0x55, "-" to 0x56, "+" to 0x57,
            "Enter" to 0x58, "." to 0x63, "Num" to 0x53)
        expected.forEach { (label, usage) ->
            assertEquals(listOf(usage), NumpadInput.keysFor(label, HostLayouts.byId("fr")))
        }
    }

    @Test fun percentUsesTheHostLayoutInsteadOfTypingFive() {
        assertEquals(listOf(0xE1, 0x22), NumpadInput.keysFor("%", HostLayouts.byId("us")))
        assertEquals(listOf(0xE1, 0x34), NumpadInput.keysFor("%", HostLayouts.byId("fr")))
    }

    @Test fun equalsUsesTheHostLayoutWithoutExtendingTheDescriptor() {
        assertEquals(listOf(0x2E), NumpadInput.keysFor("=", HostLayouts.byId("fr")))
        for (layout in HostLayouts.ALL) {
            for (label in listOf("%", "=")) {
                val keys = NumpadInput.keysFor(label, layout)
                assertTrue(keys.isNotEmpty())
                assertTrue(keys.all { it <= 0x65 || it in 0xE0..0xE7 })
            }
        }
    }

    @Test fun unknownLabelsCannotTypeASpace() {
        assertTrue(NumpadInput.keysFor("unknown", HostLayouts.DEFAULT).isEmpty())
    }
}
