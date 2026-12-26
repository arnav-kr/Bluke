package dev.arnv.bluke.ui

import android.view.KeyEvent.*

internal fun physicalUsage(code: Int): Int? = when (code) {
    in KEYCODE_A..KEYCODE_Z -> 4 + code - KEYCODE_A
    in KEYCODE_1..KEYCODE_9 -> 30 + code - KEYCODE_1
    KEYCODE_0 -> 39
    KEYCODE_SPACE -> 44
    KEYCODE_MINUS -> 45
    KEYCODE_EQUALS -> 46
    KEYCODE_LEFT_BRACKET -> 47
    KEYCODE_RIGHT_BRACKET -> 48
    KEYCODE_BACKSLASH -> 49
    KEYCODE_SEMICOLON -> 51
    KEYCODE_APOSTROPHE -> 52
    KEYCODE_GRAVE -> 53
    KEYCODE_COMMA -> 54
    KEYCODE_PERIOD -> 55
    KEYCODE_SLASH -> 56
    KEYCODE_CAPS_LOCK -> 57
    KEYCODE_SYSRQ -> 70
    KEYCODE_SCROLL_LOCK -> 71
    KEYCODE_BREAK -> 72
    KEYCODE_NUM_LOCK -> 83
    KEYCODE_NUMPAD_DIVIDE -> 84
    KEYCODE_NUMPAD_MULTIPLY -> 85
    KEYCODE_NUMPAD_SUBTRACT -> 86
    KEYCODE_NUMPAD_ADD -> 87
    KEYCODE_NUMPAD_ENTER -> 88
    in KEYCODE_NUMPAD_1..KEYCODE_NUMPAD_9 -> 89 + code - KEYCODE_NUMPAD_1
    KEYCODE_NUMPAD_0 -> 98
    KEYCODE_NUMPAD_DOT -> 99
    KEYCODE_CTRL_LEFT -> 224
    KEYCODE_SHIFT_LEFT -> 225
    KEYCODE_ALT_LEFT -> 226
    KEYCODE_META_LEFT -> 227
    KEYCODE_CTRL_RIGHT -> 228
    KEYCODE_SHIFT_RIGHT -> 229
    KEYCODE_ALT_RIGHT -> 230
    KEYCODE_META_RIGHT -> 231
    else -> PhoneKeyboardBridge.androidKeyToHid(code)
}

internal fun controllerBit(code: Int) = when (code) {
    KEYCODE_BUTTON_A -> 0
    KEYCODE_BUTTON_B -> 1
    KEYCODE_BUTTON_X -> 2
    KEYCODE_BUTTON_Y -> 3
    KEYCODE_BUTTON_L1 -> 4
    KEYCODE_BUTTON_R1 -> 5
    KEYCODE_BUTTON_L2 -> 6
    KEYCODE_BUTTON_R2 -> 7
    KEYCODE_BUTTON_SELECT -> 8
    KEYCODE_BUTTON_START -> 9
    KEYCODE_BUTTON_THUMBL -> 10
    KEYCODE_BUTTON_THUMBR -> 11
    KEYCODE_DPAD_UP -> 12
    KEYCODE_DPAD_DOWN -> 13
    KEYCODE_DPAD_LEFT -> 14
    KEYCODE_DPAD_RIGHT -> 15
    KEYCODE_BUTTON_MODE -> 16
    else -> null
}

internal class ForwardedInput {
    private val keys = mutableMapOf<Int, MutableSet<Int>>()
    private val mouseOwners = mutableMapOf<Int, Int>()
    var heldButtons = 0
        private set
    private var padDevice: Int? = null
    private var buttons = 0
    private var hat = 0
    private var triggers = 0
    var triggerL: Float? = null
        private set
    var triggerR: Float? = null
        private set
    private val sticks = FloatArray(4)
    private val remainder = FloatArray(4)

    fun key(device: Int, usage: Int, pressed: Boolean, send: (Int, Boolean) -> Unit) {
        if (pressed) {
            if (usage < 224 && usage !in keys && keys.keys.count { it < 224 } >= 6) return
            val owners = keys.getOrPut(usage) { mutableSetOf() }
            if (owners.add(device) && owners.size == 1) send(usage, true)
        } else {
            val owners = keys[usage] ?: return
            if (owners.remove(device) && owners.isEmpty()) {
                keys.remove(usage)
                send(usage, false)
            }
        }
    }

    fun button(device: Int, bit: Int, down: Boolean): Boolean {
        if (padDevice != null && padDevice != device) return false
        padDevice = device
        buttons = if (down) buttons or (1 shl bit) else buttons and (1 shl bit).inv()
        return true
    }

    fun axes(device: Int, x: Float, y: Float, rx: Float, ry: Float, hx: Float, hy: Float, lt: Float?, rt: Float?, synthesize: Boolean = false): Boolean {
        if (padDevice != null && padDevice != device) return false
        padDevice = device
        fun stick(v: Float) = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
        sticks[0] = stick(x)
        sticks[1] = stick(y)
        sticks[2] = stick(rx)
        sticks[3] = stick(ry)
        hat = (if (hx < -.5f) 4 else if (hx > .5f) 8 else 0) or
            (if (hy < -.5f) 1 else if (hy > .5f) 2 else 0)
        triggerL = lt?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
        triggerR = rt?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
        updateDigitalTriggers(synthesize)
        return true
    }

    fun updateDigitalTriggers(synthesize: Boolean) {
        triggers = if (!synthesize) 0 else (if ((triggerL ?: 0f) > .5f) 64 else 0) or (if ((triggerR ?: 0f) > .5f) 128 else 0)
    }

    fun edgeState(): Int {
        fun pressure(value: Float?) = when {
            value == null || value <= 0f -> 0
            value <= .5f -> 1
            value < 1f -> 2
            else -> 3
        }
        val leftCenter = if (sticks[0] == 0f && sticks[1] == 0f) 1 shl 12 else 0
        val rightCenter = if (sticks[2] == 0f && sticks[3] == 0f) 1 shl 13 else 0
        return hat or triggers or (pressure(triggerL) shl 8) or (pressure(triggerR) shl 10) or leftCenter or rightCenter
    }

    fun pad(send: (Int, Int, Float, Float, Float, Float) -> Unit) {
        send((buttons and 0xf000.inv()) or triggers, ((buttons ushr 12) and 15) or hat,
            sticks[0], sticks[1], sticks[2], sticks[3])
    }

    fun mouseButtons(device: Int, state: Int): Int {
        val buttons = state and 31
        if ((mouseOwners[device] ?: 0) == buttons) return heldButtons
        if (buttons == 0) mouseOwners.remove(device) else mouseOwners[device] = buttons
        heldButtons = mouseOwners.values.fold(0) { mask, held -> mask or held }
        return heldButtons
    }

    fun mouse(mask: Int, x: Float, y: Float, wheel: Float, pan: Float,
              send: (Byte, Byte, Byte, Byte, Byte) -> Unit) {
        fun delta(i: Int, v: Float): Int {
            val sum = remainder[i] + (if (v.isFinite()) v.coerceIn(-2032f, 2032f) else 0f)
            remainder[i] = sum - sum.toInt()
            return sum.toInt()
        }
        var dx = delta(0, x)
        var dy = delta(1, y)
        var dw = delta(2, wheel)
        var dh = delta(3, pan)
        do {
            val a = dx.coerceIn(-127,127)
            val b = dy.coerceIn(-127,127)
            val c = dw.coerceIn(-127,127)
            val d = dh.coerceIn(-127,127)
            send((mask and 31).toByte(), a.toByte(), b.toByte(), c.toByte(), d.toByte())
            dx -= a
            dy -= b
            dw -= c
            dh -= d
        } while (dx != 0 || dy != 0 || dw != 0 || dh != 0)
    }
}

/** Feed one summed displacement per Android event. Only motion may wait for a
 * trailing send. Button edges, scrolling and other input flush it in order. */
internal class PointerPacer(private val intervalMs: Long = 8L) {
    private var next = 0L
    private var x = 0f
    private var y = 0f
    private var buttons = 0
    var deadline: Long? = null
        private set

    fun move(now: Long, mask: Int, dx: Float, dy: Float, emit: (Int, Float, Float) -> Unit) {
        if (mask != buttons) {
            flush(now, emit)
            buttons = mask
            next = now + intervalMs
            emit(mask, dx, dy)
            return
        }
        x += dx
        y += dy
        if (now >= next || kotlin.math.abs(x) >= 127 || kotlin.math.abs(y) >= 127) {
            flush(now, emit)
        } else if (x != 0f || y != 0f) deadline = next
    }

    fun flush(now: Long, emit: (Int, Float, Float) -> Unit) {
        deadline = null
        if (x == 0f && y == 0f) return
        val dx = x
        val dy = y
        x = 0f
        y = 0f
        next = now + intervalMs
        emit(buttons, dx, dy)
    }

    fun reset(mask: Int = 0) {
        deadline = null
        next = 0L
        x = 0f
        y = 0f
        buttons = mask
    }
}

/** Pointer capture reports relative X/Y. Uncaptured mice report screen coordinates. */
internal class MousePosition {
    private var previousX = 0f
    private var previousY = 0f
    private var known = false
    var dx = 0f
        private set
    var dy = 0f
        private set

    fun update(x: Float, y: Float, relative: Boolean, axisX: Float, axisY: Float) {
        val hasAxes = axisX != 0f || axisY != 0f
        dx = when {
            hasAxes -> axisX
            relative -> x
            known -> x - previousX
            else -> 0f
        }
        dy = when {
            hasAxes -> axisY
            relative -> y
            known -> y - previousY
            else -> 0f
        }
        previousX = x
        previousY = y
        known = !relative
    }
}
