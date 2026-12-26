package dev.arnv.bluke.ui

import dev.arnv.bluke.R

const val HARDWARE_VOLUME_REMOTE_PREFERENCE = "media_hardware_volume_remote"
const val TOUCHPAD_MODIFIER_POSITION_PREFERENCE = "touchpad_modifier_position"

enum class TouchpadModifierPosition(val preferenceValue: String, val displayName: Int) {
    OFF("off", R.string.ui_modifiers_off),
    LEFT("left", R.string.ui_modifiers_left),
    RIGHT("right", R.string.ui_modifiers_right),
    ;

    fun next(): TouchpadModifierPosition = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromPreference(value: String?): TouchpadModifierPosition =
            if (value == "both") LEFT
            else entries.firstOrNull { it.preferenceValue == value } ?: OFF
    }
}

internal val touchpadSpeedSteps = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 2.5f)

fun nextTouchpadSpeed(current: Float): Float =
    touchpadSpeedSteps.firstOrNull { it > current + 0.01f } ?: touchpadSpeedSteps.first()

internal enum class SideVolume(val title: Int) {
    OFF(R.string.side_off),
    MULTIMEDIA(R.string.ui_only_while_multimedia_is_open),
    ALL(R.string.side_all);

    fun routes(mode: Int, active: Boolean, connected: Boolean) = active && connected &&
        (this == ALL || this == MULTIMEDIA && mode == InputMode.MEDIA_PRESENTATION.id)

    companion object {
        const val KEY = "side_volume_scope"
        fun read(prefs: android.content.SharedPreferences): SideVolume {
            val scope = prefs.getString(KEY, null)
            return entries.find { it.name == scope }
                ?: if (scope == null && prefs.getBoolean(HARDWARE_VOLUME_REMOTE_PREFERENCE, false)) MULTIMEDIA else OFF
        }
    }
}

// Low-speed control stays linear. A smooth gain curve avoids a jump at the
// threshold and uses dp/s so it engages consistently across display densities.
internal fun pointerGain(base: Float, distanceDp: Float, elapsedMs: Long): Float {
    val speed = if (base.isFinite()) base.coerceIn(.25f, 2.5f) else 1f
    if (elapsedMs !in 1L..80L || !distanceDp.isFinite()) return speed
    val t = ((distanceDp * 1000f / elapsedMs - 90f) / 510f).coerceIn(0f, 1f)
    return speed + minOf(.75f * speed, 3f - speed) * t * t * (3f - 2f * t)
}
