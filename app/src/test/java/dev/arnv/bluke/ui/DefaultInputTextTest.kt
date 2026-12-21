package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultInputTextTest {
    @Test
    fun lettersAndDigitsMapToUsKeys() {
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_A), hidKeyStrokeFor('a'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_Z), hidKeyStrokeFor('z'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_A, shift = true), hidKeyStrokeFor('A'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_1), hidKeyStrokeFor('1'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_9), hidKeyStrokeFor('9'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_0), hidKeyStrokeFor('0'))
    }

    @Test
    fun whitespaceMapsToSpaceEnterAndTab() {
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_SPACE), hidKeyStrokeFor(' '))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_ENTER), hidKeyStrokeFor('\n'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_TAB), hidKeyStrokeFor('\t'))
    }

    @Test
    fun shiftedSymbolsUseTheirBaseKey() {
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_1, shift = true), hidKeyStrokeFor('!'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_2, shift = true), hidKeyStrokeFor('@'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_0, shift = true), hidKeyStrokeFor(')'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_MINUS, shift = true), hidKeyStrokeFor('_'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_SLASH, shift = true), hidKeyStrokeFor('?'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_APOSTROPHE, shift = true), hidKeyStrokeFor('"'))
        assertEquals(HidKeyStroke(KeyboardLayouts.KEY_BACKSLASH, shift = true), hidKeyStrokeFor('|'))
    }

    @Test
    fun unshiftedPunctuationHasNoShift() {
        listOf('-', '=', '[', ']', '\\', ';', '\'', '`', ',', '.', '/').forEach { c ->
            val stroke = hidKeyStrokeFor(c)
            assertTrue("missing key for '$c'", stroke != null)
            assertFalse("'$c' should not need shift", stroke!!.shift)
        }
    }

    @Test
    fun everyPrintableAsciiCharacterHasAKey() {
        for (code in 0x20..0x7E) {
            assertTrue("no key for '${code.toChar()}'", hidKeyStrokeFor(code.toChar()) != null)
        }
    }

    @Test
    fun charactersWithoutAKeyAreSkipped() {
        assertNull(hidKeyStrokeFor('é'))
        assertNull(hidKeyStrokeFor('ह'))
        assertNull(hidKeyStrokeFor("😀"[0]))
        assertNull(hidKeyStrokeFor('\u200B'))
    }
}
