package dev.arnv.bluke

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import dev.arnv.bluke.i18n.LanguagePreferences

/** AndroidX applies the app locale consistently to every Compose activity. */
open class BlukeActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguagePreferences.migrateLegacyPreference(this)
    }
}
