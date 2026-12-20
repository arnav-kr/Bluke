package dev.arnv.bluke

import android.content.Context
import android.os.Build
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BlukeJourneyTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(20_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onFirst().assertIsDisplayed()
    }

    private fun text(id: Int) = hasText(app.getString(id))

    @org.junit.Before fun requireEmulator() {
        check(Build.FINGERPRINT.contains("generic") || Build.HARDWARE in setOf("ranchu", "goldfish")) {
            "Use a disposable emulator"
        }
        check(app.hasBluetoothPermissions()) { "Install with -g on the test emulator" }
    }

    @Test fun phoneKeyboardSettingsAndRemapping() {
        val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val prior = prefs.getString("ime_navigation_keys", null)
        val rows = prefs.getString("ime_key_bar_rows", null)
        try {
            prefs.edit().remove("ime_navigation_keys").remove("ime_key_bar_rows").apply()
            val intent = android.content.Intent(app, KeyboardSettingsActivity::class.java)
                .putExtra("phone_keyboard", true).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<KeyboardSettingsActivity>(intent).use { scenario ->
                await(text(R.string.ui_phone_keyboard))
                await(text(R.string.ui_extra_keys)).performClick()
                await(hasTestTag("phone_keyboard_key_up")).performClick()
                ui.onNodeWithTag("pick_f2").performScrollTo().performClick()
                await(hasTestTag("phone_keyboard_key_f2"))
                scenario.recreate()
                await(hasTestTag("phone_keyboard_key_f2"))
                await(hasTestTag("save_key_rows_btn")).performClick()
                await(text(R.string.ui_extra_keys)).performClick()
                await(hasTestTag("phone_keyboard_key_f2"))
            }
        } finally {
            prefs.edit().putString("ime_navigation_keys", prior).putString("ime_key_bar_rows", rows).apply()
        }
    }

    @Test fun keyboardChoicesSurviveRecreation() {
        val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val old = prefs.getInt("modifier_mode", 0)
        val space = prefs.getInt("space_mode", 0)
        try {
            ActivityScenario.launch(KeyboardSettingsActivity::class.java).use { scenario ->
                ui.onNode(text(R.string.mod_keys)).performScrollTo().performClick()
                await(text(R.string.mod_once) and hasAnyAncestor(isDialog())).performClick()
                ui.waitForIdle()
                ui.onNode(text(R.string.space_shortcut)).performScrollTo().performClick()
                await(text(R.string.space_remote) and hasAnyAncestor(isDialog())).performClick()
                ui.waitForIdle()
                scenario.recreate()
                ui.onNode(text(R.string.mod_once)).performScrollTo().assertIsDisplayed()
                ui.onNode(text(R.string.space_remote)).performScrollTo().assertIsDisplayed()
                check(prefs.getInt("modifier_mode", -1) == 1 && prefs.getInt("space_mode", -1) == 1)
            }
        } finally {
            prefs.edit().putInt("modifier_mode", old).putInt("space_mode", space).apply()
        }
    }

    @Test fun settingsSurviveActivityRecreation() {
        val screens = listOf(
            SettingsActivity::class.java to R.string.ui_settings,
            LanguageActivity::class.java to R.string.ui_language,
            LookAndFeelActivity::class.java to R.string.ui_look_feel,
            DarkThemeActivity::class.java to R.string.ui_dark_theme,
            KeyboardLayoutsActivity::class.java to R.string.ui_keyboard_layouts,
            KeyboardThemesActivity::class.java to R.string.ui_keyboard_themes,
            KeyboardSettingsActivity::class.java to R.string.ui_keyboard,
            ControllerSettingsActivity::class.java to R.string.ui_controller,
            BehaviorActivity::class.java to R.string.ui_controls_connection,
            QuickCycleActivity::class.java to R.string.ui_input_mode_cycle,
            SoundPacksActivity::class.java to R.string.ui_key_sounds,
            HelpActivity::class.java to R.string.ui_help_guide,
            AboutActivity::class.java to R.string.ui_about,
            LicensesActivity::class.java to R.string.ui_licenses,
        )
        for ((activity, title) in screens) {
            ActivityScenario.launch(activity).use { scenario ->
                await(text(title))
                scenario.recreate()
                await(text(title))
            }
        }
    }

    @Test fun onboardNavigateToLanguageAndReturnToSettings() {
        ActivityScenario.launch(OnboardingActivity::class.java).use {
            await(text(R.string.ui_let_s_start)).performClick()
            await(text(R.string.ui_continue)).performClick()
            await(text(R.string.ui_let_s_go) and isEnabled()).performClick()
            await(hasContentDescription(app.getString(R.string.ui_settings))).performClick()
            check(app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE).getBoolean("has_seen_onboarding", false))
            await(text(R.string.ui_language)).performClick()
            await(text(R.string.ui_follow_system))
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            await(text(R.string.ui_look_feel))
        }
    }
}
