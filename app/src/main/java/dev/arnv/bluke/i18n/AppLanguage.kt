package dev.arnv.bluke.i18n

import java.util.Locale

enum class AppLanguage(val storageValue: String) {
    SYSTEM(""),
    ENGLISH("en"),
    SIMPLIFIED_CHINESE("zh-Hans"),
    TRADITIONAL_CHINESE("zh-Hant");

    companion object {
        fun fromStorage(value: String?): AppLanguage {
            val locale = Locale.forLanguageTag(value.orEmpty().substringBefore(','))
            return when (locale.language) {
                "en" -> ENGLISH
                "zh" -> when {
                    locale.script == "Hant" -> TRADITIONAL_CHINESE
                    locale.script == "Hans" -> SIMPLIFIED_CHINESE
                    locale.country in setOf("TW", "HK", "MO") -> TRADITIONAL_CHINESE
                    else -> SIMPLIFIED_CHINESE
                }
                else -> SYSTEM
            }
        }
    }
}
