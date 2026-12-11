package dev.arnv.bluke

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import dev.arnv.bluke.i18n.AppLanguage
import dev.arnv.bluke.i18n.LanguagePreferences

/**
 * Base activity that applies the in-app language to its context and recreates
 * itself when the user picks a different language, so every screen in the back
 * stack picks up the change as it becomes visible again.
 */
open class BlukeActivity : ComponentActivity() {
    private var appliedLanguage: AppLanguage? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguagePreferences.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedLanguage = LanguagePreferences.get(this)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        val current = LanguagePreferences.get(this)
        val applied = appliedLanguage
        if (applied != null && current != applied) {
            appliedLanguage = current
            recreate()
        }
    }
}
