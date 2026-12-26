package dev.arnv.bluke.ui

import android.content.SharedPreferences

/** Standard keypad usages fit the existing keyboard descriptor. */
internal object NumpadInput {
    private val keypadUsages = mapOf(
        "1" to 0x59, "2" to 0x5A, "3" to 0x5B,
        "4" to 0x5C, "5" to 0x5D, "6" to 0x5E,
        "7" to 0x5F, "8" to 0x60, "9" to 0x61, "0" to 0x62,
        "." to 0x63, "/" to 0x54, "*" to 0x55, "-" to 0x56,
        "+" to 0x57, "Enter" to 0x58, "Num" to 0x53, "⌫" to 0x2A
    )

    /** Press in order and release in reverse, including any required symbol modifiers. */
    fun keysFor(label: String, layout: HostLayouts.HostLayout): List<Int> {
        keypadUsages[label]?.let { return listOf(it) }
        if (label != "%" && label != "=") return emptyList()
        val stroke = layout.direct[label.single()] ?: return emptyList()
        return buildList {
            if (stroke.shift) add(KeyboardLayouts.MOD_LSHIFT)
            if (stroke.altGr) add(KeyboardLayouts.MOD_RALT)
            add(stroke.keyCode)
        }
    }

    fun hostLayout(preferences: SharedPreferences): HostLayouts.HostLayout {
        val explicit = preferences.getString(HOST_LAYOUT_PREFERENCE, null)
        if (explicit != null) return HostLayouts.byId(explicit)
        // Existing installations may only have selected a matching character layout.
        val layout = KeyboardCharacterLayout.fromPreference(
            preferences.getString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, null)
        )
        return when (layout) {
            KeyboardCharacterLayout.FRENCH_AZERTY -> HostLayouts.byId("fr")
            KeyboardCharacterLayout.GERMAN_QWERTZ -> HostLayouts.byId("de")
            else -> HostLayouts.byId(layout.preferenceValue)
        }
    }
}
