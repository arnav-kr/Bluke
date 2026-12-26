package dev.arnv.bluke

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-port-xhdpi", sdk = [36])
class LanguageScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun traditionalChinesePickerFitsANarrowScreen() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(app.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags("zh-Hant"))
        val localized = app.createConfigurationContext(config)
        compose.setContent {
            CompositionLocalProvider(LocalContext provides localized) {
                MyApplicationTheme { LanguageSettingsScreen(onBack = {}) }
            }
        }
        compose.onNodeWithText("繁體中文").assertExists()
        compose.onNodeWithText("English").assertExists()
        compose.onRoot().captureRoboImage("src/test/screenshots/language-traditional.png")
    }
}
