package dev.arnv.bluke.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import java.util.Locale

/**
 * Reads and applies the in-app language choice. The value lives in the same
 * "app_prefs" file the rest of the app already uses.
 */
object LanguagePreferences {
    const val PREFS_NAME = "app_prefs"
    const val PREFERENCE_KEY = "app_language"

    fun get(context: Context): AppLanguage =
        AppLanguage.fromStorage(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREFERENCE_KEY, null)
        )

    fun set(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(PREFERENCE_KEY, language.storageValue)
            .apply()
    }

    fun systemLocale(): Locale {
        val locales = Resources.getSystem().configuration.locales
        return if (locales.isEmpty) Locale.getDefault() else locales[0]
    }

    fun resolvedLocale(context: Context): Locale =
        when (val language = get(context)) {
            AppLanguage.SYSTEM -> systemLocale()
            else -> language.locale
        }

    /**
     * Wraps an activity base context so that Android resources and system
     * widgets use the selected language. Works on every supported API level.
     */
    fun wrap(context: Context): Context {
        val locale = resolvedLocale(context)
        Locale.setDefault(locale)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLocales(LocaleList(locale))
        return context.createConfigurationContext(configuration)
    }

    /**
     * The language used to look up UI strings. [AppLanguage.SYSTEM] is resolved
     * against the device language, mapping any Chinese variant to simplified or
     * traditional Chinese as appropriate.
     */
    fun translationLanguage(context: Context): AppLanguage {
        val selected = get(context)
        if (selected != AppLanguage.SYSTEM) return selected
        val locale = systemLocale()
        if (locale.language != "zh") return AppLanguage.ENGLISH
        return if (isTraditional(locale)) {
            AppLanguage.TRADITIONAL_CHINESE
        } else {
            AppLanguage.SIMPLIFIED_CHINESE
        }
    }

    private fun isTraditional(locale: Locale): Boolean {
        val script = locale.script
        if (script.equals("Hant", ignoreCase = true)) return true
        if (script.equals("Hans", ignoreCase = true)) return false
        return when (locale.country.uppercase(Locale.ROOT)) {
            "TW", "HK", "MO" -> true
            else -> false
        }
    }
}
