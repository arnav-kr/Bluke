package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultKeyboardModelTest {
    private fun rows(layer: DefaultKeyboardLayer) = defaultKeyboardRows(layer)

    private fun keyById(id: String, layer: DefaultKeyboardLayer = DefaultKeyboardLayer.LETTERS) =
        rows(layer).flatten().first { it.id == id }

    private fun press(keyCode: Int) = DefaultHidEvent(keyCode, isPress = true)

    private fun release(keyCode: Int) = DefaultHidEvent(keyCode, isPress = false)

    private fun startOf(row: List<DefaultKeyDef>, id: String): Float {
        var offset = 0f
        for (key in row) {
            if (key.id == id) return offset
            offset += key.weight
        }
        error("no key $id in row")
    }

    // --- Layout -------------------------------------------------------------------------------

    @Test
    fun bothLayersHaveSixRowsSoTheKeyboardNeverChangesHeight() {
        assertEquals(6, rows(DefaultKeyboardLayer.LETTERS).size)
        assertEquals(6, rows(DefaultKeyboardLayer.SYMBOLS).size)
    }

    @Test
    fun functionRowIsEscF1ToF12AndDeleteOnBothLayers() {
        val expectedLabels = listOf("Esc") + (1..12).map { "F$it" } + "Del"
        DefaultKeyboardLayer.entries.forEach { layer ->
            val row = rows(layer)[0]
            assertEquals(expectedLabels, row.map { it.label })
            assertEquals(KeyboardLayouts.KEY_ESC, row.first().keyCode)
            assertEquals(KeyboardLayouts.KEY_F1, row[1].keyCode)
            assertEquals(KeyboardLayouts.KEY_F12, row[12].keyCode)
            assertEquals(KeyboardLayouts.KEY_DELETE, row.last().keyCode)
        }
    }

    @Test
    fun everyRowBelowTheFunctionRowIsElevenUnitsWide() {
        DefaultKeyboardLayer.entries.forEach { layer ->
            rows(layer).drop(1).forEachIndexed { index, row ->
                val width = row.sumOf { it.weight.toDouble() }.toFloat()
                assertEquals("$layer row ${index + 1}", DEFAULT_KEYBOARD_ROW_UNITS, width, 0.0001f)
            }
        }
    }

    @Test
    fun keyIdsAreUniqueWithinALayer() {
        DefaultKeyboardLayer.entries.forEach { layer ->
            val ids = rows(layer).flatten().filter { it.kind != DefaultKeyKind.SPACER }.map { it.id }
            assertEquals("$layer", ids.size, ids.toSet().size)
        }
    }

    @Test
    fun upArrowSitsDirectlyAboveDownArrowOnBothLayers() {
        DefaultKeyboardLayer.entries.forEach { layer ->
            val rows = rows(layer)
            assertEquals(
                "$layer",
                startOf(rows[4], "up"),
                startOf(rows[5], "down"),
                0.0001f,
            )
            // Left and right flank Down, forming the inverted T.
            assertEquals(startOf(rows[5], "down") - 1f, startOf(rows[5], "left"), 0.0001f)
            assertEquals(startOf(rows[5], "down") + 1f, startOf(rows[5], "right"), 0.0001f)
        }
    }

    @Test
    fun layerToggleIsInTheSamePlaceOnBothLayers() {
        val letters = rows(DefaultKeyboardLayer.LETTERS)[5]
        val symbols = rows(DefaultKeyboardLayer.SYMBOLS)[5]
        assertEquals("?123", letters.first().label)
        assertEquals("ABC", symbols.first().label)
        assertEquals(DefaultKeyKind.LAYER_TOGGLE, letters.first().kind)
        assertEquals(DefaultKeyKind.LAYER_TOGGLE, symbols.first().kind)
    }

    @Test
    fun navigationAndEditingKeysUseTheRightHidCodes() {
        assertEquals(KeyboardLayouts.KEY_TAB, keyById("tab").keyCode)
        assertEquals(KeyboardLayouts.KEY_CAPSLOCK, keyById("caps").keyCode)
        assertEquals(KeyboardLayouts.KEY_INSERT, keyById("ins").keyCode)
        assertEquals(KeyboardLayouts.KEY_HOME, keyById("home").keyCode)
        assertEquals(KeyboardLayouts.KEY_END, keyById("end").keyCode)
        assertEquals(KeyboardLayouts.KEY_PAGEUP, keyById("pgup").keyCode)
        assertEquals(KeyboardLayouts.KEY_PAGEDOWN, keyById("pgdn").keyCode)
        assertEquals(KeyboardLayouts.KEY_PRINTSCREEN, keyById("prtsc").keyCode)
        assertEquals(KeyboardLayouts.KEY_BACKSPACE, keyById("bksp").keyCode)
        assertEquals(KeyboardLayouts.KEY_ENTER, keyById("enter").keyCode)
        assertEquals(KeyboardLayouts.KEY_UP, keyById("up").keyCode)
        assertEquals(KeyboardLayouts.KEY_DOWN, keyById("down").keyCode)
        assertEquals(KeyboardLayouts.KEY_LEFT, keyById("left").keyCode)
        assertEquals(KeyboardLayouts.KEY_RIGHT, keyById("right").keyCode)
    }

    @Test
    fun everyPrintableAsciiCharacterCanBeTypedFromOneLayerOrTheOther() {
        val reachable = mutableSetOf<Pair<Int, Boolean>>()
        DefaultKeyboardLayer.entries.forEach { layer ->
            rows(layer).flatten().filter { it.kind == DefaultKeyKind.CHARACTER }.forEach { key ->
                reachable += key.keyCode to key.needsShift
                // Letters are capitalised with Shift or Caps Lock.
                if (key.isLetter) reachable += key.keyCode to true
            }
        }
        for (code in 0x20..0x7E) {
            val stroke = requireNotNull(hidKeyStrokeFor(code.toChar()))
            assertTrue("cannot type '${code.toChar()}'", (stroke.keyCode to stroke.shift) in reachable)
        }
    }

    @Test
    fun lettersFollowShiftAndCapsLockButOtherKeysDoNot() {
        val a = keyById("char_a")
        assertEquals("a", a.displayLabel(uppercase = false))
        assertEquals("A", a.displayLabel(uppercase = true))
        assertEquals("1", keyById("char_1", DefaultKeyboardLayer.SYMBOLS).displayLabel(uppercase = true))
        assertEquals("Esc", keyById("esc").displayLabel(uppercase = true))
    }

    // --- Arrow keys ---------------------------------------------------------------------------

    @Test
    fun allFourArrowsAreDrawnFromTheSameIconTurnedToFaceTheirDirection() {
        DefaultKeyboardLayer.entries.forEach { layer ->
            assertEquals("$layer", ArrowDirection.UP, keyById("up", layer).arrow)
            assertEquals("$layer", ArrowDirection.DOWN, keyById("down", layer).arrow)
            assertEquals("$layer", ArrowDirection.LEFT, keyById("left", layer).arrow)
            assertEquals("$layer", ArrowDirection.RIGHT, keyById("right", layer).arrow)
            // No other key is drawn as an arrow.
            val arrows = rows(layer).flatten().filter { it.arrow != null }.map { it.id }
            assertEquals("$layer", setOf("up", "down", "left", "right"), arrows.toSet())
            assertEquals("$layer", 4, arrows.size)
        }
    }

    @Test
    fun arrowIconsTurnClockwiseInQuarterTurnsFromUp() {
        assertEquals(0f, ArrowDirection.UP.degrees, 0f)
        assertEquals(90f, ArrowDirection.RIGHT.degrees, 0f)
        assertEquals(180f, ArrowDirection.DOWN.degrees, 0f)
        assertEquals(270f, ArrowDirection.LEFT.degrees, 0f)
    }

    // --- One-tap shortcuts --------------------------------------------------------------------

    @Test
    fun aShortcutHoldsItsModifiersAroundTheKeyAndReleasesThemInReverse() {
        assertEquals(
            listOf(
                press(KeyboardLayouts.MOD_LCTRL),
                press(KeyboardLayouts.MOD_LSHIFT),
                press(KeyboardLayouts.KEY_S),
                release(KeyboardLayouts.KEY_S),
                release(KeyboardLayouts.MOD_LSHIFT),
                release(KeyboardLayouts.MOD_LCTRL),
            ),
            shortcutEvents(listOf(KeyboardLayouts.MOD_LCTRL, KeyboardLayouts.MOD_LSHIFT), KeyboardLayouts.KEY_S),
        )
    }

    @Test
    fun lockPcIsWindowsPlusL() {
        assertEquals(
            listOf(
                press(KeyboardLayouts.MOD_LWIN),
                press(KeyboardLayouts.KEY_L),
                release(KeyboardLayouts.KEY_L),
                release(KeyboardLayouts.MOD_LWIN),
            ),
            lockPcEvents(HostLayouts.byId("us")),
        )
    }

    @Test
    fun altTabIsAltPlusTab() {
        assertEquals(
            listOf(
                press(KeyboardLayouts.MOD_LALT),
                press(KeyboardLayouts.KEY_TAB),
                release(KeyboardLayouts.KEY_TAB),
                release(KeyboardLayouts.MOD_LALT),
            ),
            altTabEvents(),
        )
    }

    @Test
    fun showDesktopIsWindowsPlusD() {
        assertEquals(
            listOf(
                press(KeyboardLayouts.MOD_LWIN),
                press(KeyboardLayouts.KEY_D),
                release(KeyboardLayouts.KEY_D),
                release(KeyboardLayouts.MOD_LWIN),
            ),
            showDesktopEvents(HostLayouts.byId("us")),
        )
    }

    @Test
    fun everyShortcutLeavesNothingHeldOnTheHost() {
        HostLayouts.ALL.forEach { layout ->
            listOf(lockPcEvents(layout), altTabEvents(), showDesktopEvents(layout)).forEach { events ->
                val held = mutableSetOf<Int>()
                events.forEach { if (it.isPress) held += it.keyCode else held -= it.keyCode }
                assertTrue("${layout.id}: still held $held", held.isEmpty())
            }
        }
    }

    @Test
    fun shortcutLettersFollowTheHostLayoutBecauseWindowsReadsThemByLetter() {
        val fr = HostLayouts.byId("fr")
        // On AZERTY the "a" letter sits where QWERTY has "q"; "l" and "d" stay where they were.
        assertEquals(KeyboardLayouts.KEY_Q, hostLetterKeyCode(fr, 'a'))
        assertEquals(KeyboardLayouts.KEY_L, hostLetterKeyCode(fr, 'l'))
        assertEquals(KeyboardLayouts.KEY_D, hostLetterKeyCode(fr, 'd'))
        assertEquals(KeyboardLayouts.KEY_A, hostLetterKeyCode(HostLayouts.byId("us"), 'a'))
    }

    // --- Sticky modifiers ---------------------------------------------------------------------

    @Test
    fun firstTapArmsAModifierAndHoldsItOnTheHost() {
        val change = StickyModifiers().onModifierTap(StickyModifier.CTRL, nowMillis = 1_000)
        assertEquals(ModifierState.ONE_SHOT, change.state.ctrl)
        assertEquals(listOf(press(KeyboardLayouts.MOD_LCTRL)), change.events)
    }

    @Test
    fun aQuickSecondTapLocksTheModifierWithoutSendingAnythingNew() {
        val first = StickyModifiers().onModifierTap(StickyModifier.ALT, nowMillis = 1_000)
        val second = first.state.onModifierTap(StickyModifier.ALT, nowMillis = 1_000 + MODIFIER_DOUBLE_TAP_MILLIS)
        assertEquals(ModifierState.LOCKED, second.state.alt)
        assertTrue(second.events.isEmpty())
    }

    @Test
    fun tappingALockedModifierReleasesIt() {
        val first = StickyModifiers().onModifierTap(StickyModifier.ALT, nowMillis = 1_000)
        val locked = first.state.onModifierTap(StickyModifier.ALT, nowMillis = 1_100)
        val third = locked.state.onModifierTap(StickyModifier.ALT, nowMillis = 5_000)
        assertEquals(ModifierState.OFF, third.state.alt)
        assertEquals(listOf(release(KeyboardLayouts.MOD_LALT)), third.events)
    }

    @Test
    fun aSlowSecondTapCancelsInsteadOfLocking() {
        val first = StickyModifiers().onModifierTap(StickyModifier.WIN, nowMillis = 1_000)
        val second = first.state.onModifierTap(
            StickyModifier.WIN,
            nowMillis = 1_000 + MODIFIER_DOUBLE_TAP_MILLIS + 1,
        )
        assertEquals(ModifierState.OFF, second.state.win)
        assertEquals(listOf(release(KeyboardLayouts.MOD_LWIN)), second.events)
    }

    @Test
    fun aDoubleTapOnlyCountsOnTheSameModifier() {
        var mods = StickyModifiers().onModifierTap(StickyModifier.CTRL, nowMillis = 1_000).state
        mods = mods.onModifierTap(StickyModifier.SHIFT, nowMillis = 1_100).state
        assertEquals(ModifierState.ONE_SHOT, mods.ctrl)
        assertEquals(ModifierState.ONE_SHOT, mods.shift)
        // Ctrl was not the last modifier tapped, so this is a slow tap and cancels it.
        mods = mods.onModifierTap(StickyModifier.CTRL, nowMillis = 1_200).state
        assertEquals(ModifierState.OFF, mods.ctrl)
        assertEquals(ModifierState.ONE_SHOT, mods.shift)
    }

    @Test
    fun clearingAModifierReleasesItOnTheHost() {
        val armed = StickyModifiers().onModifierTap(StickyModifier.CTRL, nowMillis = 0).state
        val cleared = armed.clear(StickyModifier.CTRL)
        assertEquals(ModifierState.OFF, cleared.state.ctrl)
        assertEquals(listOf(release(KeyboardLayouts.MOD_LCTRL)), cleared.events)
        // Clearing something that is already off sends nothing.
        assertTrue(cleared.state.clear(StickyModifier.CTRL).events.isEmpty())
    }

    @Test
    fun activeListsOnlyTheModifiersThatAreOn() {
        var mods = StickyModifiers()
        assertTrue(mods.active().isEmpty())
        mods = mods.onModifierTap(StickyModifier.SHIFT, nowMillis = 0).state
        mods = mods.onModifierTap(StickyModifier.CTRL, nowMillis = 10_000).state
        assertEquals(
            listOf(
                StickyModifier.CTRL to ModifierState.ONE_SHOT,
                StickyModifier.SHIFT to ModifierState.ONE_SHOT,
            ),
            mods.active(),
        )
    }

    @Test
    fun releaseAllCoversEveryModifierAndOnlyReleases() {
        val events = releaseAllModifierEvents()
        // The four on-screen modifiers, plus AltGr, which host layouts use for some symbols.
        assertEquals(
            StickyModifier.entries.map { it.keyCode } + KeyboardLayouts.MOD_RALT,
            events.map { it.keyCode },
        )
        assertTrue(events.none { it.isPress })
    }

    // --- Key presses --------------------------------------------------------------------------

    @Test
    fun aPlainKeyJustPressesAndReleases() {
        val h = keyById("char_h")
        val down = keyDown(h, StickyModifiers())
        assertEquals(listOf(press(KeyboardLayouts.KEY_H)), down.events)
        assertFalse(down.addedShift)
        assertEquals(listOf(release(KeyboardLayouts.KEY_H)), keyUp(h, down.addedShift))
    }

    @Test
    fun oneShotShiftIsReleasedRightAfterTheKeyGoesDown() {
        val h = keyById("char_h")
        val armed = StickyModifiers().onModifierTap(StickyModifier.SHIFT, nowMillis = 0).state
        val down = keyDown(h, armed)
        // The host sees Shift+H, then Shift lifts while H is still held, so a fast "He" stays "He".
        assertEquals(
            listOf(press(KeyboardLayouts.KEY_H), release(KeyboardLayouts.MOD_LSHIFT)),
            down.events,
        )
        assertEquals(ModifierState.OFF, down.state.shift)
        assertEquals(listOf(release(KeyboardLayouts.KEY_H)), keyUp(h, down.addedShift))
    }

    @Test
    fun lockedModifiersStayHeldAcrossKeys() {
        val c = keyById("char_c")
        var mods = StickyModifiers().onModifierTap(StickyModifier.CTRL, nowMillis = 0).state
        mods = mods.onModifierTap(StickyModifier.CTRL, nowMillis = 100).state
        assertEquals(ModifierState.LOCKED, mods.ctrl)

        repeat(2) {
            val down = keyDown(c, mods)
            assertEquals(listOf(press(KeyboardLayouts.KEY_C)), down.events)
            mods = down.state
            assertEquals(ModifierState.LOCKED, mods.ctrl)
        }
    }

    @Test
    fun severalOneShotModifiersAllReleaseAfterTheKey() {
        val del = keyById("del")
        var mods = StickyModifiers().onModifierTap(StickyModifier.CTRL, nowMillis = 0).state
        mods = mods.onModifierTap(StickyModifier.ALT, nowMillis = 10_000).state
        val down = keyDown(del, mods)
        assertEquals(
            listOf(
                press(KeyboardLayouts.KEY_DELETE),
                release(KeyboardLayouts.MOD_LCTRL),
                release(KeyboardLayouts.MOD_LALT),
            ),
            down.events,
        )
        assertTrue(down.state.active().isEmpty())
    }

    @Test
    fun aShiftedSymbolBringsItsOwnShiftForAsLongAsItIsHeld() {
        val bang = keyById("char_!", DefaultKeyboardLayer.SYMBOLS)
        val down = keyDown(bang, StickyModifiers())
        assertEquals(
            listOf(press(KeyboardLayouts.MOD_LSHIFT), press(KeyboardLayouts.KEY_1)),
            down.events,
        )
        assertTrue(down.addedShift)
        assertEquals(
            listOf(release(KeyboardLayouts.KEY_1), release(KeyboardLayouts.MOD_LSHIFT)),
            keyUp(bang, down.addedShift),
        )
    }

    @Test
    fun aShiftedSymbolDoesNotAddASecondShiftWhenShiftIsLocked() {
        val bang = keyById("char_!", DefaultKeyboardLayer.SYMBOLS)
        var mods = StickyModifiers().onModifierTap(StickyModifier.SHIFT, nowMillis = 0).state
        mods = mods.onModifierTap(StickyModifier.SHIFT, nowMillis = 100).state
        val down = keyDown(bang, mods)
        assertEquals(listOf(press(KeyboardLayouts.KEY_1)), down.events)
        assertFalse(down.addedShift)
        assertEquals(listOf(release(KeyboardLayouts.KEY_1)), keyUp(bang, down.addedShift))
    }

    @Test
    fun aShiftedSymbolAfterOneShotShiftUsesThatShiftThenReleasesIt() {
        val bang = keyById("char_!", DefaultKeyboardLayer.SYMBOLS)
        val armed = StickyModifiers().onModifierTap(StickyModifier.SHIFT, nowMillis = 0).state
        val down = keyDown(bang, armed)
        assertEquals(
            listOf(press(KeyboardLayouts.KEY_1), release(KeyboardLayouts.MOD_LSHIFT)),
            down.events,
        )
        assertFalse(down.addedShift)
    }

    // --- Host layouts -------------------------------------------------------------------------

    @Test
    fun usHostLayoutLeavesEveryCharacterKeyWhereItWas() {
        val us = HostLayouts.byId("us")
        DefaultKeyboardLayer.entries.forEach { layer ->
            rows(layer).flatten().filter { it.kind == DefaultKeyKind.CHARACTER }.forEach { key ->
                val adapted = key.forHostLayout(us)
                assertEquals("'${key.char}' moved on US", key.keyCode, adapted.keyCode)
                assertEquals("'${key.char}' shift changed on US", key.needsShift, adapted.needsShift)
                assertFalse(adapted.needsAltGr)
            }
        }
    }

    @Test
    fun frenchHostLayoutPressesThePositionThatTypesTheLegend() {
        val fr = HostLayouts.byId("fr")
        // On AZERTY the "a" legend is the Q position, and digits need Shift.
        assertEquals(KeyboardLayouts.KEY_Q, keyById("char_a").forHostLayout(fr).keyCode)
        assertFalse(keyById("char_a").forHostLayout(fr).needsShift)
        val one = keyById("char_1", DefaultKeyboardLayer.SYMBOLS).forHostLayout(fr)
        assertEquals(KeyboardLayouts.KEY_1, one.keyCode)
        assertTrue(one.needsShift)
    }

    @Test
    fun nonCharacterKeysIgnoreTheHostLayout() {
        val fr = HostLayouts.byId("fr")
        val esc = keyById("esc")
        assertEquals(esc, esc.forHostLayout(fr))
        val ctrl = keyById("mod_ctrl")
        assertEquals(ctrl, ctrl.forHostLayout(fr))
    }

    @Test
    fun altGrKeysHoldRightAltAroundTheKey() {
        val key = DefaultKeyDef(
            id = "char_x",
            label = "x",
            kind = DefaultKeyKind.CHARACTER,
            keyCode = KeyboardLayouts.KEY_2,
            needsAltGr = true,
        )
        val down = keyDown(key, StickyModifiers())
        assertEquals(
            listOf(press(KeyboardLayouts.MOD_RALT), press(KeyboardLayouts.KEY_2)),
            down.events,
        )
        assertTrue(down.addedAltGr)
        assertEquals(
            listOf(release(KeyboardLayouts.KEY_2), release(KeyboardLayouts.MOD_RALT)),
            keyUp(key, down.addedShift, down.addedAltGr),
        )
    }
}
