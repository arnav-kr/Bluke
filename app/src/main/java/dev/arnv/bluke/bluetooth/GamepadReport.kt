package dev.arnv.bluke.bluetooth

import dev.arnv.bluke.R

internal const val GAMEPAD_HAT_NEUTRAL = 0x0F
internal const val GAMEPAD_DPAD_MODE_PREFERENCE = "gamepad_dpad_output_mode"
internal const val GAMEPAD_DPAD_FIRST_BUTTON_INDEX = 12
internal const val GAMEPAD_GUIDE_BUTTON_INDEX = 16
internal const val GAMEPAD_SHARE_BUTTON_INDEX = 17
internal const val GAMEPAD_TOUCHPAD_BUTTON_INDEX = 18
internal const val GAMEPAD_BUTTON_COUNT = 19
internal const val GAMEPAD_BUTTON_PADDING_BITS = 5
internal const val GAMEPAD_REPORT_SIZE_BYTES = 16
private const val GAMEPAD_DPAD_BUTTON_MASK = 0x0F shl GAMEPAD_DPAD_FIRST_BUTTON_INDEX

internal enum class GamepadDpadOutputMode(
    val preferenceValue: String,
    val label: String,
    val description: String,
) {
    NATIVE_HAT("native_hat", "Native", "Windows/Linux games · standard HID hat"),
    ANDROID("android", "Android", "Android games · Z/Rz right stick, Android buttons and HID hat. Switches live without reconnecting."),
    WEB_BUTTONS("web_buttons", "Web", "Browser games · D-pad buttons 12–15");

    val labelResource: Int
        get() = when (this) {
            NATIVE_HAT -> R.string.ui_native
            ANDROID -> R.string.ui_android
            WEB_BUTTONS -> R.string.ui_web
        }

    val descriptionResource: Int
        get() = when (this) {
            NATIVE_HAT -> R.string.ui_windows_linux_games_standard_hid_hat
            ANDROID -> R.string.ui_android_games_z_rz_right_stick_android_buttons_and_hid_hat_switches_live
            WEB_BUTTONS -> R.string.ui_browser_games_d_pad_buttons_12_15
        }

    fun next(): GamepadDpadOutputMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromPreference(value: String?): GamepadDpadOutputMode =
            entries.firstOrNull { it.preferenceValue == value } ?: NATIVE_HAT
    }
}

internal fun dpadMaskToHat(mask: Int): Int = when (mask and 0x0F) {
    0x01 -> 0 // up
    0x09 -> 1 // up-right
    0x08 -> 2 // right
    0x0A -> 3 // down-right
    0x02 -> 4 // down
    0x06 -> 5 // down-left
    0x04 -> 6 // left
    0x05 -> 7 // up-left
    else -> GAMEPAD_HAT_NEUTRAL
}

internal fun dpadMaskToButtonMask(mask: Int): Int =
    (mask and 0x0F) shl GAMEPAD_DPAD_FIRST_BUTTON_INDEX

// Canonical UI button indices -> Linux BTN_GAMEPAD offsets consumed by Android Generic.kl.
// Offsets 2 and 5 are BUTTON_C/Z, not X/Y; 12 is MODE and 13/14 are stick clicks.
private val androidButtonIndices = intArrayOf(0, 1, 3, 4, 6, 7, 8, 9, 10, 11, 13, 14)

internal fun androidGamepadButtonMask(buttonMask: Int): Int {
    var encoded = 0
    androidButtonIndices.forEachIndexed { source, destination ->
        if (buttonMask and (1 shl source) != 0) encoded = encoded or (1 shl destination)
    }
    if (buttonMask and (1 shl GAMEPAD_GUIDE_BUTTON_INDEX) != 0) encoded = encoded or (1 shl 12)
    // Preserve extras without inventing Android system actions for them.
    return encoded or (buttonMask and ((1 shl GAMEPAD_SHARE_BUTTON_INDEX) or (1 shl GAMEPAD_TOUCHPAD_BUTTON_INDEX)))
}

internal fun buildGamepadReport(
    buttonMask: Int,
    dpadMask: Int,
    leftX: Float,
    leftY: Float,
    rightX: Float,
    rightY: Float,
    dpadOutputMode: GamepadDpadOutputMode = GamepadDpadOutputMode.NATIVE_HAT,
    leftTrigger: Float? = null,
    rightTrigger: Float? = null,
): ByteArray {
    val buttonsWithoutDpad = buttonMask and GAMEPAD_DPAD_BUTTON_MASK.inv()
    val encodedButtonMask = when (dpadOutputMode) {
        GamepadDpadOutputMode.NATIVE_HAT -> buttonsWithoutDpad
        GamepadDpadOutputMode.ANDROID -> androidGamepadButtonMask(buttonsWithoutDpad)
        GamepadDpadOutputMode.WEB_BUTTONS -> buttonsWithoutDpad or dpadMaskToButtonMask(dpadMask)
    }
    val report = ByteArray(GAMEPAD_REPORT_SIZE_BYTES)
    report[0] = (encodedButtonMask and 0xFF).toByte()
    report[1] = ((encodedButtonMask ushr 8) and 0xFF).toByte()
    report[2] = ((encodedButtonMask ushr 16) and 0x07).toByte()
    report[3] = when (dpadOutputMode) {
        GamepadDpadOutputMode.NATIVE_HAT, GamepadDpadOutputMode.ANDROID -> dpadMaskToHat(dpadMask).toByte()
        GamepadDpadOutputMode.WEB_BUTTONS -> GAMEPAD_HAT_NEUTRAL.toByte()
    }

    // Keep Native/Web's original X/Y/Z/Rx values and offsets. Android games use
    // Z/Rz; Chromium on Android can prefer Rx over Z, so mirror right X to Rx.
    // The extra Rz field stays centered on desktop to avoid unintended input.
    val android = dpadOutputMode == GamepadDpadOutputMode.ANDROID
    // Avoid boxing five floats per input frame. Invalid samples must not peg a stick.
    fun writeAxis(index: Int, sample: Float) {
        val value = if (sample.isFinite()) sample else 0f
        val axis = ((value.coerceIn(-1f, 1f) + 1f) * 32767.5f)
            .toInt()
            .coerceIn(0, 65535)
        val offset = 4 + index * 2
        report[offset] = (axis and 0xFF).toByte()
        report[offset + 1] = ((axis ushr 8) and 0xFF).toByte()
    }
    writeAxis(0, leftX)
    writeAxis(1, leftY)
    writeAxis(2, rightX)
    writeAxis(3, if (android) rightX else rightY)
    writeAxis(4, if (android) rightY else 0f)
    fun pressure(value: Float?, bit: Int): Byte {
        val level = value ?: if ((buttonMask and (1 shl bit)) != 0) 1f else 0f
        return (level.coerceIn(0f, 1f) * 255f + .5f).toInt().toByte()
    }
    report[14] = pressure(leftTrigger, 6)
    report[15] = pressure(rightTrigger, 7)
    return report
}

internal data class MotorPulse(val weak: Int, val strong: Int, val durationMs: Long) {
    companion object {
        fun parse(data: ByteArray): MotorPulse? {
            if (data.size != 3) return null
            return MotorPulse(data[0].toInt() and 255, data[1].toInt() and 255,
                ((data[2].toInt() and 255) * 10L).coerceAtMost(1000L))
        }
    }
}


/** Only the newest unsent position matters. Keep button, hat and trigger edges in order. */
internal class PendingPadReport {
    private var generation = -1L
    private var tail: ByteArray? = null

    @Synchronized fun barrier() { tail = null }
    @Synchronized fun begin(report: ByteArray) {
        if (tail === report) tail = null
    }

    @Synchronized fun replaceOrQueue(epoch: Long, bytes: ByteArray): Boolean {
        val prior = tail
        if (prior != null && generation == epoch && replaceablePose(prior, bytes)) {
            bytes.copyInto(prior)
            return true
        }
        generation = epoch
        tail = bytes
        return false
    }
}

internal fun replaceablePose(a: ByteArray, b: ByteArray): Boolean {
    if (a.size != GAMEPAD_REPORT_SIZE_BYTES || b.size != a.size) return false
    for (i in 0..3) if (a[i] != b[i]) return false
    // Preserve initial pressure, crossing half travel, full press and release.
    fun zone(byte: Byte) = when (byte.toInt() and 255) {
        0 -> 0
        in 1..127 -> 1
        in 128..254 -> 2
        else -> 3
    }
    return zone(a[14]) == zone(b[14]) && zone(a[15]) == zone(b[15])
}
