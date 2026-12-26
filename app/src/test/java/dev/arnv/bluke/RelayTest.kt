package dev.arnv.bluke

import dev.arnv.bluke.bluetooth.*
import dev.arnv.bluke.ui.ForwardedInput
import org.junit.Assert.*
import org.junit.Test

class RelayTest {
    @Test fun queuedPointerMotionPreservesDistanceAndBoundaries() {
        val a = byteArrayOf(1, 62, -50, 0, 0)
        assertTrue(mergePointerMotion(a, byteArrayOf(1, 65, -10, 0, 0)))
        for (b in listOf(byteArrayOf(1, 1, 0, 0, 0), byteArrayOf(1, 0, 1, 0, 0),
            byteArrayOf(0, 0, -1, 0, 0), byteArrayOf(1, 0, -1, 1, 0),
            byteArrayOf(1, 0, -1, 0, 1), byteArrayOf(1, 0, 0, 0, 0))) {
            assertFalse(mergePointerMotion(a, b))
            assertArrayEquals(byteArrayOf(1, 127, -60, 0, 0), a)
        }
        assertFalse(mergePointerMotion(ByteArray(5), byteArrayOf(0, 2, 3, 0, 0)))
    }

    private val board = InputPart(1, "Compact Keyboard Input", 10, 12, true, false, false)
    private val media = board.copy(id = 2, name = "Compact Keyboard Consumer Control", keyboard = false)

    @Test fun relativePointerChangesKeepCompositeIdentity() {
        val other = android.view.InputDevice.SOURCE_KEYBOARD or android.view.InputDevice.SOURCE_JOYSTICK or android.view.InputDevice.SOURCE_DPAD
        val pointer = other or android.view.InputDevice.SOURCE_MOUSE
        assertEquals(pointer, captureStableSources(other or android.view.InputDevice.SOURCE_MOUSE_RELATIVE))
        assertEquals(pointer, captureStableSources(pointer))
        assertNotEquals(pointer, captureStableSources(other))
        assertNotEquals(pointer, captureStableSources(android.view.InputDevice.SOURCE_MOUSE_RELATIVE))
    }

    @Test fun pointerAndMacroBankUsePointerOwnerWithoutLosingKeys() {
        val bank = board.copy(name = "Wireless Gaming Mouse")
        val pointer = media.copy(name = "Wireless Gaming Mouse Consumer Control", mouse = true)
        for (parts in listOf(listOf(bank, pointer), listOf(pointer, bank))) {
            val result = groupInputs(parts)
            assertEquals(InputGroup(2, bank.name, true, true, false), result[1])
            assertEquals(result[1], result[2])
        }
        assertEquals(2, groupInputs(listOf(bank, pointer.copy(product = 33))).values.distinct().size)
    }

    @Test fun complementaryInterfacesShareSelectionInEitherOrder() {
        for (parts in listOf(listOf(board, media), listOf(media, board))) {
            val result = groupInputs(parts)
            assertEquals(InputGroup(1, "Compact Keyboard", false, true, false), result[1])
            assertEquals(result[1], result[2])
        }
    }
    @Test fun neverGuessBetweenTwoIdenticalBoards() {
        val parts = listOf(board, media, board.copy(id = 3))
        assertEquals(setOf(1, 3), groupInputs(parts).keys)
        assertEquals(3, groupInputs(parts)[3]?.owner)
        assertEquals(setOf(1), groupInputs(listOf(board, media.copy(product = 44))).keys)
    }
    @Test fun filterSyntheticInterfacesAndKeepRealOnes() {
        val parts = listOf("uinput", "uinput-fpc", "Bluetooth uinput 2", "Virtual Mouse", "USB Keyboard")
        assertEquals(setOf(4), groupInputs(parts.mapIndexed { i, name -> board.copy(id = i, name = name) }).keys)
    }
    @Test fun sourceFlagsAloneDoNotClaimTheControllerSlot() {
        val mouse = InputEvidence(true, true, 0, true, false, 3)
        val keyboard = InputEvidence(false, true, 4, true, false, 2)
        val control = InputEvidence(false, true, 0, true, false, 0)
        val controller = InputEvidence(false, false, 0, true, true, 4)
        assertTrue(mouse.pointer && !mouse.pad && !mouse.keyboard)
        assertTrue(keyboard.keyboard && !keyboard.pad)
        assertFalse(control.pad || control.keyboard)
        assertTrue(controller.pad)
    }
    @Test fun mouseAndMediaEndpointShareOneRow() {
        val pointer = board.copy(name = "Compact Mouse", mouse = true, keyboard = false)
        val parts = listOf(pointer, media.copy(name = "Compact Consumer Control"))
        assertEquals(setOf(InputGroup(1, "Compact Mouse", true, false, false)), groupInputs(parts).values.toSet())
    }
    @Test fun auxiliaryButtonBankDoesNotBecomeAnotherController() {
        val groups = groupInputs(listOf(board.copy(name = "Compact Keyboard"), media.copy(pad = true)))
        assertEquals(1, groups.values.distinct().size)
        assertFalse(groups.getValue(2).pad)
    }
    @Test fun concurrentKeyboardPointerAndControllerOwners() {
        val input = ForwardedInput()
        val keys = RelayKeys()
        val reports = mutableListOf<ByteArray>()
        fun key(device: Int, usage: Int, down: Boolean) = input.key(device, usage, down) { code, pressed ->
            reports += keys.update(code, pressed)
        }
        key(1, 224, true)
        key(2, 224, true)
        assertEquals(1, input.mouseButtons(3, 1))
        assertTrue(input.button(4, 0, true))
        key(1, 4, true)
        assertEquals(3, input.mouseButtons(5, 2))
        assertFalse(input.button(6, 1, true))
        key(1, 224, false)
        key(1, 4, false)
        assertArrayEquals(byteArrayOf(1, 0, 4, 0, 0, 0, 0, 0), reports[1])
        assertEquals(2, input.mouseButtons(3, 0))
        input.pad { buttons, _, _, _, _, _ -> assertEquals(1, buttons) }
        key(2, 224, false)
        assertArrayEquals(neutralReports()[1], reports.last())
        assertEquals(0, input.mouseButtons(5, 0))
        assertTrue(input.button(4, 0, false))
        input.pad { buttons, hat, x, y, rx, ry ->
            assertArrayEquals(neutralReports()[3], buildGamepadReport(buttons, hat, x, y, rx, ry))
        }
    }

    @Test fun compositeKeyboardKeepsKnobAndPointer() {
        val combined = board.copy(mouse = true, keyboard = false)
        val learned = combined.observed(setOf(ObservedInput.Keyboard, ObservedInput.Media))
        val groups = groupInputs(listOf(learned, media))
        assertTrue(groups[1]!!.keyboard && groups[1]!!.mouse)
        assertEquals(groups[1], groups[2])
        assertFalse(combined.observed(setOf(ObservedInput.Media)).keyboard)
        assertTrue(board.copy(pad = true).observed(setOf(ObservedInput.Pointer)).let { it.mouse && !it.pad })
    }

    @Test fun laggingSenderKeepsLatestPoseAndOrderedEdges() {
        val budget = PendingPadReport()
        fun report(x: Float = 0f, mask: Int = 0, hat: Int = 0, trigger: Float = 0f) =
            buildGamepadReport(mask, hat, x, 0f, 0f, 0f, leftTrigger = trigger)
        val first = report()
        assertFalse(budget.replaceOrQueue(1, first))
        repeat(10000) { assertTrue(budget.replaceOrQueue(1, report(it / 9999f))) }
        assertArrayEquals(report(1f), first)
        budget.begin(first)
        assertFalse(budget.replaceOrQueue(1, report()))
        assertArrayEquals(report(1f), first)
        for (edge in listOf(report(mask = 1), report(), report(hat = 4), report(),
            report(trigger = .1f), report(trigger = .6f), report(trigger = 1f), report())) {
            assertFalse(budget.replaceOrQueue(1, edge))
        }
        budget.barrier()
        assertFalse(budget.replaceOrQueue(1, report(.2f)))
        assertFalse(budget.replaceOrQueue(2, report(.3f)))
    }
}
