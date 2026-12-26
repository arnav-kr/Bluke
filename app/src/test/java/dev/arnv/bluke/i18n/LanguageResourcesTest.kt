package dev.arnv.bluke.i18n

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import dev.arnv.bluke.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 36])
class LanguageResourcesTest {
    private fun context(tag: String): Context {
        val application = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(application.resources.configuration)
        configuration.setLocales(LocaleList.forLanguageTags(tag))
        return application.createConfigurationContext(configuration)
    }

    @Test
    fun chineseScriptResourcesResolveOnOldAndNewAndroid() {
        assertEquals("设置", context("zh-Hans").getString(R.string.ui_settings))
        assertEquals("設定", context("zh-Hant").getString(R.string.ui_settings))
    }

    @Test
    fun spanishAndPortugueseSupportRegionalTagsAndFormatting() {
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromStorage("es-MX"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromStorage("pt-BR"))
        assertEquals("Ajustes", context("es-ES").getString(R.string.ui_settings))
        assertEquals("Configurações", context("pt-PT").getString(R.string.ui_settings))
        assertEquals("¿Eliminar PC?", context("es-MX").getString(R.string.ui_delete_s, "PC"))
        assertEquals("Excluir PC?", context("pt-BR").getString(R.string.ui_delete_s, "PC"))
        assertEquals("1 dispositivo", context("es").resources.getQuantityString(R.plurals.ui_d_devices, 1, 1))
        assertEquals("2 dispositivos", context("pt").resources.getQuantityString(R.plurals.ui_d_devices, 2, 2))
    }

    @Test
    fun russianUsesRegionalTagsAndPluralForms() {
        assertEquals(AppLanguage.RUSSIAN, AppLanguage.fromStorage("ru-RU"))
        val ru = context("ru-RU")
        assertEquals("Настройки", ru.getString(R.string.ui_settings))
        for ((n, label) in mapOf(1 to "устройство", 2 to "устройства", 11 to "устройств", 21 to "устройство")) {
            assertEquals("$n $label", ru.resources.getQuantityString(R.plurals.ui_d_devices, n, n))
        }
    }

    @Test
    fun newLanguagesResolveRegionalTags() {
        val samples = mapOf("fr-CA" to "Paramètres", "it-IT" to "Impostazioni",
            "ja-JP" to "設定", "hi-IN" to "सेटिंग्स", "de-AT" to "Einstellungen")
        for ((tag, label) in samples) {
            assertEquals(tag.take(2), AppLanguage.fromStorage(tag).storageValue)
            assertEquals(label, context(tag).getString(R.string.ui_settings))
            assertEquals(true, context(tag).resources.getQuantityString(R.plurals.ui_d_devices, 2, 2).contains("2"))
        }
    }

    @Test
    fun unsupportedLanguageFallsBackToEnglish() {
        assertEquals("Settings", context("sv-SE").getString(R.string.ui_settings))
    }

    @Test
    fun formattingPreservesUserSuppliedNames() {
        assertEquals(
            "“Settings”已导入。",
            context("zh-Hans").getString(R.string.ui_s_is_already_imported, "Settings")
        )
    }

    @Test
    fun localeIdentityAcceptsBothScriptAndLegacyRegionTags() {
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, AppLanguage.fromStorage("zh-TW"))
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, AppLanguage.fromStorage("zh-HK"))
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, AppLanguage.fromStorage("zh-Hant"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromStorage("zh-Hans"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromStorage("zh-CN"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorage("system"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorage(""))
    }
}
