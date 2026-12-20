package dev.arnv.bluke

import androidx.core.graphics.drawable.toDrawable
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import dev.arnv.bluke.i18n.LanguagePreferences

/** AndroidX applies the app locale consistently to every Compose activity. */
open class BlukeActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val night = when (prefs.getInt("theme_mode", 0)) {
            1 -> false
            2 -> true
            else -> resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        // Cover the first frame before Compose resolves the wallpaper palette.
        val background = when {
            !night -> 0xFFFFF8FF.toInt()
            prefs.getBoolean("high_contrast_mode", false) -> android.graphics.Color.BLACK
            else -> 0xFF141218.toInt()
        }
        window.setBackgroundDrawable(background.toDrawable())
        LanguagePreferences.migrateLegacyPreference(this)
    }
}
