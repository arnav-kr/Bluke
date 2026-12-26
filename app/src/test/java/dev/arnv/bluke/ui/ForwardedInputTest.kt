package dev.arnv.bluke.ui

import android.view.KeyEvent
import dev.arnv.bluke.*
import dev.arnv.bluke.bluetooth.GamepadDpadOutputMode
import dev.arnv.bluke.bluetooth.buildGamepadReport
import org.junit.Assert.*
import org.junit.Test

class ForwardedInputTest {
    private val router = ForwardedInput()

    @Test fun overlayRequiresSameSessionAndSameAttachedDevices() {
        val devices = mapOf(8 to "mouse", 4 to "keyboard")
        val ticket = RelayResume(5L, devices, 100L)
        assertTrue(ticket.matches(5L, devices, 150L))
        assertFalse(ticket.matches(6L, devices, 150L))
        assertFalse(ticket.matches(null, devices, 150L))
        assertFalse(ticket.matches(5L, devices + (8 to "new"), 150L))
        assertFalse(ticket.matches(5L, devices - 4, 150L))
        assertFalse(ticket.matches(5L, devices, 3101L))
    }

    @Test fun compositeChecksUseOwnersAndIgnoreMediaOnly() {
        val group = InputGroup(1, "Desk", false, true, false)
        val groups = mapOf(1 to group, 2 to group, 3 to InputGroup(3, "Desk", true, false, false))
        assertTrue(groups.checkedOwners(mapOf(2 to setOf(ObservedInput.Media))).isEmpty())
        assertEquals(setOf(1, 3), groups.checkedOwners(mapOf(2 to setOf(ObservedInput.Keyboard), 3 to setOf(ObservedInput.Pointer))))
    }

    @Test fun defaultTriggersPreservePressureAndCrossButtonThresholdInEveryMode() {
        for (mode in GamepadDpadOutputMode.entries) for (left in listOf(0f, .49f, .5f, .51f, 1f))
            for (right in listOf(0f, .49f, .5f, .51f, 1f)) {
                router.axes(1, 0f, 0f, 0f, 0f, 0f, 0f, left, right, AccessoryOptions.Default.digital)
                router.pad { buttons, hat, x, y, rx, ry ->
                    val report = buildGamepadReport(buttons, hat, x, y, rx, ry, mode, router.triggerL, router.triggerR)
                    val field = if (mode == GamepadDpadOutputMode.ANDROID) report[1].toInt() else report[0].toInt() ushr 6
                    assertEquals(left > .5f, field and 1 != 0)
                    assertEquals(right > .5f, field and 2 != 0)
                    assertEquals((left * 255 + .5f).toInt(), report[14].toInt() and 255)
                    assertEquals((right * 255 + .5f).toInt(), report[15].toInt() and 255)
                }
            }
    }

    @Test fun keyboardsReleaseOnlyAfterLastOwnerAndRespectRollover() {
        val events = mutableListOf<Pair<Int, Boolean>>()
        fun key(d: Int, k: Int, down: Boolean) = router.key(d,k,down) { u,p -> events.add(u to p) }
        key(1,4,true)
        key(2,4,true)
        key(1,4,false)
        key(1,4,false)
        assertEquals(listOf(4 to true), events)
        key(2,4,false)
        assertEquals(4 to false, events.last())
        for (k in 4..10) key(1,k,true)
        key(1,224,true)
        assertEquals(9,events.size)
        assertEquals(224 to true, events.last())
        assertEquals(51,physicalUsage(KeyEvent.KEYCODE_SEMICOLON))
        assertEquals(98,physicalUsage(KeyEvent.KEYCODE_NUMPAD_0))
    }

    @Test fun oneControllerOwnsHatAndButtons() {
        assertTrue(router.button(2,12,true))
        assertFalse(router.button(3,0,true))
        assertTrue(router.axes(2,.01f,-2f,1f,0f,1f,0f,.8f,.2f, synthesize = true))
        router.pad { buttons, hat, x, y, _, _ ->
            assertEquals(64,buttons)
            assertEquals(9,hat)
            assertEquals(.01f,x,0f)
            assertEquals(-1f,y,0f)
        }
    }

    @Test fun capturedAndAbsoluteMotionDoNotJumpOrDoubleCount() {
        val position = MousePosition()
        fun delta(x: Float, y: Float, relative: Boolean, dx: Float, dy: Float): Pair<Float, Float> {
            position.update(x, y, relative, dx, dy)
            return position.dx to position.dy
        }
        assertEquals(0f to 0f, delta(400f, 100f, false, 0f, 0f))
        assertEquals(-6f to 2f, delta(394f, 102f, false, 0f, 0f))
        assertEquals(10f to 4f, delta(400f, 102f, false, 10f, 4f))
        assertEquals(3f to -1f, delta(3f, -1f, true, 0f, 0f))
        assertEquals(0f to 0f, delta(400f, 102f, false, 0f, 0f))
    }

    @Test fun analogValuesSurviveDigitalTriggerAndChord() {
        router.axes(1,0f,0f,0f,0f,0f,0f,.25f,.75f)
        for (button in listOf(0,3,6,7)) router.button(1,button,true)
        router.pad { mask,_,_,_,_,_ -> assertEquals(201,mask) }
        router.button(1,7,false)
        router.pad { mask,_,_,_,_,_ -> assertEquals(73,mask) }
        assertEquals(.25f,router.triggerL)
        assertEquals(.75f,router.triggerR)
    }

    @Test fun highRateMotionIsBoundedAndKeepsDistanceAndEdges() {
        val pacer = PointerPacer()
        val sent = mutableListOf<Triple<Int, Float, Float>>()
        val emit: (Int, Float, Float) -> Unit = { mask, x, y -> sent.add(Triple(mask, x, y)) }
        repeat(1000) { pacer.move(it.toLong(), 0, 1f, -.5f, emit) }
        assertEquals(125, sent.size)
        pacer.move(1000, 1, 0f, 0f, emit)
        assertEquals(1000f, sent.sumOf { it.second.toDouble() }.toFloat())
        assertEquals(-500f, sent.sumOf { it.third.toDouble() }.toFloat())
        assertEquals(1, sent.last().first)
        pacer.move(1001, 1, 4f, 0f, emit)
        pacer.move(1002, 0, 0f, 0f, emit)
        assertEquals(listOf(Triple(1,4f,0f), Triple(0,0f,0f)), sent.takeLast(2))
        pacer.move(1003, 0, 3f, 0f, emit)
        assertEquals(1010L, pacer.deadline)
        pacer.reset()
        pacer.flush(1010, emit)
        assertEquals(Triple(0,0f,0f), sent.last())
    }

    @Test fun compactTriggerEdgesSurviveWithNoDigitalButtonEvents() {
        for ((level, expected) in listOf(0f to 0, .5f to 0, .51f to 192, 1f to 192, 0f to 0)) {
            router.axes(1,0f,0f,0f,0f,0f,0f,level,level,true)
            router.pad { mask,_,_,_,_,_ -> assertEquals(expected,mask) }
        }
    }

    @Test fun liveTriggerChangeRetainsHeldButtonsAndStickPosition() {
        router.axes(1,.7f,0f,0f,0f,0f,0f,.75f,.1f)
        router.button(1,0,true)
        for (enabled in listOf(true, false, true)) {
            router.updateDigitalTriggers(enabled)
            router.pad { mask,_,x,_,_,_ ->
                assertEquals(if (enabled) 65 else 1, mask)
                assertEquals(.7f, x)
            }
        }
    }

    @Test fun movingASecondMouseDoesNotReleaseTheFirst() {
        assertEquals(1, router.mouseButtons(1, 1))
        assertEquals(1, router.mouseButtons(2, 0))
        assertEquals(3, router.mouseButtons(2, 2))
        assertEquals(2, router.mouseButtons(1, 0))
        assertEquals(0, router.mouseButtons(2, 0))
    }

    @Test fun rapidMacroSequencePreservesRealKeyEdges() {
        val events = mutableListOf<Pair<Int, Boolean>>()
        val sequence = listOf(224 to true, 225 to true, 4 to true, 4 to false, 4 to true,
            4 to false, 225 to false, 224 to false)
        repeat(100) {
            sequence.forEach { (key, down) ->
                router.key(1, key, down) { usage, pressed -> events += usage to pressed }
            }
        }
        assertEquals(List(100) { sequence }.flatten(), events)
    }

    @Test fun fractionalAndLargeMouseDeltasPreserveTotals() {
        val reports = mutableListOf<List<Int>>()
        repeat(2) {
            router.mouse(9,150.5f,-.5f,.5f,-.5f) { a,b,c,d,e ->
                reports.add(listOf(a,b,c,d,e).map { it.toInt() })
            }
        }
        assertEquals(4,reports.size)
        assertEquals(listOf(36,301,-1,1,-1), (0..4).map { i -> reports.sumOf { it[i] } })
    }
}
