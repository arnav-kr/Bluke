package dev.arnv.bluke.ui

internal enum class ModifierMode {
    HOLD, ONCE, TOGGLE;

    fun transition(code: Int, down: Boolean, active: Collection<Int>): Boolean? {
        if (code !in 0xe0..0xe7 || this == HOLD) return down.takeIf { it != (code in active) }
        return if (down) code !in active else null
    }

    fun consumed(active: Collection<Int>): List<Int> =
        if (this == ONCE && active.all { it in 0xe0..0xe7 }) active.toList() else emptyList()

    companion object {
        fun read(prefs: android.content.SharedPreferences) =
            entries.getOrNull(prefs.getInt("modifier_mode", 0)) ?: HOLD
    }
}

internal fun cycleLayout(local: Boolean, active: Collection<Int>) =
    local && active.isNotEmpty() && active.all { it == 0xe1 || it == 0xe5 }
