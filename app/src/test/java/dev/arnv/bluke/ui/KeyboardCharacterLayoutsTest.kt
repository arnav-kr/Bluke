package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardCharacterLayoutsTest {
    @Test
    fun azertyChangesLegendsWithoutChangingPhysicalHidUsages() {
        val keys = KeyboardLayouts.getLayout(
            KeyboardLayoutType.OBLIVION_75,
            KeyboardCharacterLayout.FRENCH_AZERTY,
        ).flatten()

        val physicalQ = keys.single { it.physicalKeyCode == KeyboardLayouts.KEY_Q }
        val physicalA = keys.single { it.physicalKeyCode == KeyboardLayouts.KEY_A }
        val physicalSemicolon = keys.single { it.physicalKeyCode == KeyboardLayouts.KEY_SEMICOLON }
        assertEquals("A", physicalQ.legend)
        assertEquals(KeyboardLayouts.KEY_Q, physicalQ.keyCode)
        assertEquals("Q", physicalA.legend)
        assertEquals(KeyboardLayouts.KEY_A, physicalA.keyCode)
        assertEquals("M", physicalSemicolon.legend)
        assertEquals(KeyboardLayouts.KEY_SEMICOLON, physicalSemicolon.keyCode)
    }

    @Test
    fun qwertzAndDvorakUsePhysicalPositions() {
        val qwertz = KeyboardLayouts.getLayout(
            KeyboardLayoutType.OBLIVION_75,
            KeyboardCharacterLayout.GERMAN_QWERTZ,
        ).flatten()
        val dvorak = KeyboardLayouts.getLayout(
            KeyboardLayoutType.OBLIVION_75,
            KeyboardCharacterLayout.DVORAK,
        ).flatten()

        assertEquals("Z", qwertz.single { it.physicalKeyCode == KeyboardLayouts.KEY_Y }.legend)
        assertEquals(KeyboardLayouts.KEY_Y, qwertz.single { it.physicalKeyCode == KeyboardLayouts.KEY_Y }.keyCode)
        assertEquals("Y", qwertz.single { it.physicalKeyCode == KeyboardLayouts.KEY_Z }.legend)
        assertEquals("'", dvorak.single { it.physicalKeyCode == KeyboardLayouts.KEY_Q }.legend)
        assertEquals(KeyboardLayouts.KEY_Q, dvorak.single { it.physicalKeyCode == KeyboardLayouts.KEY_Q }.keyCode)
        assertEquals("A", dvorak.single { it.physicalKeyCode == KeyboardLayouts.KEY_A }.legend)
    }

    @Test
    fun everyGeometryPreservesHidPositionsAndStyleIds() {
        for (geometry in KeyboardGeometry.entries) {
            val original = KeyboardLayouts.getLayout(geometry).flatten()
            for (layout in KeyboardCharacterLayout.entries) {
                val rendered = KeyboardLayouts.getLayout(geometry, layout).flatten()
                assertEquals(original.map { it.styleId }, rendered.map { it.styleId })
                assertEquals(original.map { it.physicalKeyCode }, rendered.map { it.keyCode })
            }
        }
    }

    @Test
    fun shiftedFrenchDigitsAndGermanPunctuationAgreeWithTheHost() {
        fun key(layout: KeyboardCharacterLayout, usage: Int) =
            KeyboardLayouts.getLayout(KeyboardGeometry.COMPACT_75, layout).flatten().single { it.keyCode == usage }
        val two = key(KeyboardCharacterLayout.FRENCH_AZERTY, KeyboardLayouts.KEY_2)
        assertEquals("é", two.legend)
        assertEquals("2", two.shiftedLegend)
        assertEquals("Ü", key(KeyboardCharacterLayout.GERMAN_QWERTZ, KeyboardLayouts.KEY_LBRACKET).legend)
        assertEquals("?", key(KeyboardCharacterLayout.FRENCH_AZERTY, KeyboardLayouts.KEY_M).shiftedLegend)
    }

    @Test
    fun unknownPreferenceSafelyFallsBackToQwerty() {
        assertEquals(
            KeyboardCharacterLayout.US_QWERTY,
            KeyboardCharacterLayout.fromPreference("future_layout"),
        )
    }

    @Test
    fun russianJcukenUsesStandardLegendsAndPhysicalHidUsages() {
        val keys = KeyboardLayouts.getLayout(
            KeyboardLayoutType.OBLIVION_75,
            KeyboardCharacterLayout.RUSSIAN_JCUKEN,
        ).flatten()

        val physicalQ = keys.single { it.physicalKeyCode == KeyboardLayouts.KEY_Q }
        val physicalA = keys.single { it.physicalKeyCode == KeyboardLayouts.KEY_A }
        val physicalSlash = keys.single { it.physicalKeyCode == KeyboardLayouts.KEY_SLASH }
        assertEquals("Й", physicalQ.legend)
        assertEquals(KeyboardLayouts.KEY_Q, physicalQ.keyCode)
        assertEquals("Ф", physicalA.legend)
        assertEquals(KeyboardLayouts.KEY_A, physicalA.keyCode)
        assertEquals(".", physicalSlash.legend)
        assertEquals(",", physicalSlash.shiftedLegend)
        assertEquals(KeyboardLayouts.KEY_SLASH, physicalSlash.keyCode)
    }

    @Test
    fun nextCyclesThroughEveryTypingLayout() {
        assertEquals(
            KeyboardCharacterLayout.FRENCH_AZERTY,
            KeyboardCharacterLayout.US_QWERTY.next(),
        )
        assertEquals(
            KeyboardCharacterLayout.US_QWERTY,
            KeyboardCharacterLayout.RUSSIAN_JCUKEN.next(),
        )
    }
}
