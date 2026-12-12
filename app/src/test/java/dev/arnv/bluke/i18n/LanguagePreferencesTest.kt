package dev.arnv.bluke.i18n

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ApplicationProvider
import dev.arnv.bluke.BlukeActivity
import dev.arnv.bluke.R
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LanguagePreferencesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    @After
    fun resetLocale() {
        LanguagePreferences.set(AppLanguage.SYSTEM)
        preferences.edit().clear().commit()
    }

    @Test
    fun pickerUsesAndroidXAndLeavesKeyboardPreferencesUntouched() {
        val controller = Robolectric.buildActivity(BlukeActivity::class.java)
        controller.get().setTheme(R.style.Theme_MyApplication)
        controller.setup()
        try {
            preferences.edit().putString("host_layout", "fr")
                .putString("palette_style", "Monochrome").commit()
            LanguagePreferences.set(AppLanguage.TRADITIONAL_CHINESE)
            assertEquals("zh-Hant", AppCompatDelegate.getApplicationLocales().toLanguageTags())
            assertEquals("fr", preferences.getString("host_layout", null))
            assertEquals("Monochrome", preferences.getString("palette_style", null))
            LanguagePreferences.set(AppLanguage.SYSTEM)
            assertTrue(AppCompatDelegate.getApplicationLocales().isEmpty)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun importsPrototypePreferenceOnlyOnce() {
        preferences.edit().putString("app_language", "zh-TW").commit()
        val controller = Robolectric.buildActivity(BlukeActivity::class.java)
        controller.get().setTheme(R.style.Theme_MyApplication)
        controller.setup()
        try {
            assertEquals(AppLanguage.TRADITIONAL_CHINESE, LanguagePreferences.get())
            assertFalse(preferences.contains("app_language"))
            LanguagePreferences.set(AppLanguage.ENGLISH)
            LanguagePreferences.migrateLegacyPreference(context)
            assertEquals(AppLanguage.ENGLISH, LanguagePreferences.get())
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
