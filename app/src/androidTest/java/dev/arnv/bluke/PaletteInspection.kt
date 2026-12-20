package dev.arnv.bluke

import android.content.SharedPreferences
import android.os.Build
import com.materialkolor.PaletteStyle

/** Local emulator gallery. Restore even absent preferences after a failed capture. */
internal fun visitPalettes(prefs: SharedPreferences, phone: Boolean = false, capture: (String) -> Unit) {
    val original = prefs.all
    try {
        for (dynamic in listOf(false, true)) {
            if (dynamic && Build.VERSION.SDK_INT < 31) continue
            for (mode in (if (phone) 2 else 1)..3) for (style in PaletteStyle.entries) {
                val name = when (style.name) {
                    "TonalSpot" -> "Tonal Spot"
                    "FruitSalad" -> "Fruit Salad"
                    else -> style.name
                }
                prefs.edit().putString("palette_style", name).putBoolean("dynamic_color", dynamic)
                    .putInt("accent_color_index", 0).putInt("theme_mode", minOf(mode, 2))
                    .putBoolean("high_contrast_mode", mode == 3).apply()
                capture("palette-${if (dynamic) "system" else "blue"}-$mode-${style.name}")
            }
        }
    } finally {
        val restore = prefs.edit()
        for (key in listOf("palette_style", "dynamic_color", "accent_color_index", "theme_mode", "high_contrast_mode")) {
            when (val value = original[key]) {
                is Boolean -> restore.putBoolean(key, value)
                is String -> restore.putString(key, value)
                is Int -> restore.putInt(key, value)
                else -> restore.remove(key)
            }
        }
        restore.apply()
    }
}
