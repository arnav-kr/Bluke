package dev.arnv.bluke.i18n

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object LanguagePreferences {
    fun get(): AppLanguage = AppLanguage.fromStorage(
        AppCompatDelegate.getApplicationLocales().toLanguageTags()
    )

    fun set(language: AppLanguage) {
        AppCompatDelegate.setApplicationLocales(
            LocaleListCompat.forLanguageTags(
                if (language == AppLanguage.SYSTEM) "" else language.storageValue
            )
        )
    }

    /** Import the prototype's preference once, preserving an existing platform choice. */
    fun migrateLegacyPreference(context: Context) {
        val preferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        if (!preferences.contains("app_language")) return
        val legacy = preferences.getString("app_language", null)
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            set(AppLanguage.fromStorage(legacy))
        }
        if (!AppCompatDelegate.getApplicationLocales().isEmpty || AppLanguage.fromStorage(legacy) == AppLanguage.SYSTEM)
            preferences.edit().remove("app_language").apply()
    }
}
