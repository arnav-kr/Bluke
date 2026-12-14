package dev.arnv.bluke.bluetooth

import dev.arnv.bluke.R

/** Standard usages from the USB HID Consumer usage page (0x0C). */
enum class ConsumerControl(
    val usageId: Int,
    val shortcutLabel: String,
    val actionLabel: Int,
) {
    MUTE(0x00E2, "F1", R.string.ui_mute),
    VOLUME_DOWN(0x00EA, "F2", R.string.ui_volume_down),
    VOLUME_UP(0x00E9, "F3", R.string.ui_volume_up),
    PREVIOUS_TRACK(0x00B6, "F4", R.string.ui_previous),
    PLAY_PAUSE(0x00CD, "F5", R.string.ui_play_pause),
    NEXT_TRACK(0x00B5, "F6", R.string.ui_next),
    BRIGHTNESS_DOWN(0x0070, "F7", R.string.ui_brightness_down),
    BRIGHTNESS_UP(0x006F, "F8", R.string.ui_brightness_up),
    SLEEP(0x0032, "F12", R.string.ui_sleep),
}

fun buildConsumerControlReport(control: ConsumerControl?): ByteArray {
    val usage = control?.usageId ?: 0
    return byteArrayOf(
        (usage and 0xFF).toByte(),
        ((usage ushr 8) and 0xFF).toByte(),
    )
}
