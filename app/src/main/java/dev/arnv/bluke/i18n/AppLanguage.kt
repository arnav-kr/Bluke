package dev.arnv.bluke.i18n

import java.util.Locale

/** Add a resource directory and one entry here to offer another UI language. */
enum class AppLanguage(val storageValue: String, val nativeName: String? = null) {
    SYSTEM(""),
    ENGLISH("en", "English"),
    FRENCH("fr", "Français"),
    ITALIAN("it", "Italiano"),
    JAPANESE("ja", "日本語"),
    HINDI("hi", "हिन्दी"),
    GERMAN("de", "Deutsch"),
    RUSSIAN("ru", "Русский"),
    SPANISH("es", "Español"),
    PORTUGUESE("pt", "Português"),
    SIMPLIFIED_CHINESE("zh-Hans", "简体中文"),
    TRADITIONAL_CHINESE("zh-Hant", "繁體中文");

    companion object {
        fun fromStorage(value: String?): AppLanguage {
            val locale = Locale.forLanguageTag(value.orEmpty().substringBefore(','))
            val tag = when (locale.language) {
                "zh" -> when {
                    locale.script == "Hant" -> "zh-Hant"
                    locale.script == "Hans" -> "zh-Hans"
                    locale.country in setOf("TW", "HK", "MO") -> "zh-Hant"
                    else -> "zh-Hans"
                }
                else -> locale.toLanguageTag()
            }
            return entries.firstOrNull { it.storageValue.equals(tag, ignoreCase = true) }
                ?: entries.firstOrNull { it.storageValue == locale.language }
                ?: SYSTEM
        }
    }
}
