package dev.arnv.bluke.ui

const val HARDWARE_VOLUME_REMOTE_PREFERENCE = "media_hardware_volume_remote"
const val TOUCHPAD_MODIFIER_POSITION_PREFERENCE = "touchpad_modifier_position"

enum class TouchpadModifierPosition(val preferenceValue: String, val displayName: String) {
    OFF("off", "Modifiers off"),
    LEFT("left", "Modifiers left"),
    RIGHT("right", "Modifiers right"),
    ;

    fun next(): TouchpadModifierPosition = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromPreference(value: String?): TouchpadModifierPosition =
            if (value == "both") LEFT
            else entries.firstOrNull { it.preferenceValue == value } ?: OFF
    }
}

// Shared by pointer and scroll speed in Touchpad, Multimedia and Default modes: each tap moves to
// the next step and the last step wraps back to the slowest.
private val touchpadSpeedSteps =
    listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4f, 4.5f, 5f)

fun nextTouchpadSpeed(current: Float): Float =
    touchpadSpeedSteps.firstOrNull { it > current + 0.01f } ?: touchpadSpeedSteps.first()
