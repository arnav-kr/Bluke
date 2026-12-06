package dev.arnv.bluke.i18n

import java.util.Locale

/**
 * Languages the app ships with. [SYSTEM] follows the device language.
 */
enum class AppLanguage(val storageValue: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    SIMPLIFIED_CHINESE("zh-CN"),
    TRADITIONAL_CHINESE("zh-TW");

    val locale: Locale
        get() = when (this) {
            SYSTEM -> Locale.getDefault()
            ENGLISH -> Locale.ENGLISH
            SIMPLIFIED_CHINESE -> Locale.SIMPLIFIED_CHINESE
            TRADITIONAL_CHINESE -> Locale.TRADITIONAL_CHINESE
        }

    companion object {
        fun fromStorage(value: String?): AppLanguage =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}
