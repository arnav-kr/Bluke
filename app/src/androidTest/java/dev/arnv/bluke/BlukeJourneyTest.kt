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

    private fun await(matcher: SemanticsMatcher, scroll: Boolean = false): SemanticsNodeInteraction {
        // There can be no Compose root between finishing one Activity and resuming the next.
        ui.waitUntil(20_000) {
            ui.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        val node = ui.onAllNodes(matcher).onFirst()
        if (scroll) node.performScrollTo()
        return node.assertIsDisplayed()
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
        val prior = prefs.getString("ime_key_bar_layout", null)
        val legacy = prefs.getString("ime_navigation_keys", null)
        val rows = prefs.getString("ime_key_bar_rows", null)
        try {
            prefs.edit().remove("ime_key_bar_layout").remove("ime_navigation_keys").remove("ime_key_bar_rows").apply()
            val intent = android.content.Intent(app, KeyboardSettingsActivity::class.java)
                .putExtra("phone_keyboard", true).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<KeyboardSettingsActivity>(intent).use { scenario ->
                await(text(R.string.ui_phone_keyboard))
                await(text(R.string.ui_extra_keys)).performClick()
                var current = "up"
                for (replacement in listOf("f2", "f3", "up", "f2")) {
                    await(hasTestTag("phone_keyboard_key_$current")).performClick()
                    ui.onNodeWithTag("key_search").performScrollTo().performTextInput(replacement)
                    ui.onNodeWithTag("pick_$replacement").performScrollTo().performClick()
                    await(hasTestTag("phone_keyboard_key_$replacement"))
                    current = replacement
                }
                ui.onNodeWithTag("manage_rows").performScrollTo().performClick()
                repeat(2) { ui.onNodeWithTag("more_slots").performScrollTo().performClick() }
                ui.onNodeWithText(app.getString(R.string.keys_done)).performClick()
                ui.onNodeWithTag("phone_keyboard_key_f2").performScrollTo().performClick()
                ui.onNodeWithTag("key_widen").assertIsNotEnabled()
                ui.onNodeWithContentDescription(app.getString(R.string.keys_next)).performScrollTo().performClick()
                ui.onNodeWithTag("key_widen").performScrollTo().performClick()
                ui.onNodeWithTag("key_widen").performScrollTo().performClick()
                ui.onNodeWithTag("key_narrow").performScrollTo().performClick()
                ui.onNodeWithText(app.getString(R.string.keys_done)).performScrollTo().performClick()
                scenario.recreate()
                ui.onNodeWithTag("phone_keyboard_key_f2").performScrollTo().assertIsDisplayed()
                await(hasTestTag("save_key_rows_btn")).performClick()
                await(text(R.string.ui_extra_keys)).performClick()
                ui.onNodeWithTag("gap_0_7").performScrollTo().assertIsDisplayed()
                val wide = ui.onNodeWithTag("phone_keyboard_key_f2").performScrollTo().fetchSemanticsNode().boundsInRoot
                val normal = ui.onNodeWithTag("phone_keyboard_key_esc").performScrollTo().fetchSemanticsNode().boundsInRoot
                check(wide.width > 1.8f * normal.width)
                captureSettings("SavedSlotsActivity")
            }
        } finally {
            prefs.edit().putString("ime_key_bar_layout", prior).putString("ime_navigation_keys", legacy).putString("ime_key_bar_rows", rows).apply()
        }
    }

    @Test fun keyboardChoicesSurviveRecreation() {
        val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val old = prefs.getInt("modifier_mode", 0)
        val space = prefs.getInt("space_mode", 0)
        try {
            ActivityScenario.launch(KeyboardSettingsActivity::class.java).use { scenario ->
                ui.onNode(text(R.string.ui_caps_lock)).performScrollTo().performClick()
                await(text(R.string.ui_host_controlled)).assertIsDisplayed()
                instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
                await(text(R.string.ui_caps_lock)).assertIsDisplayed()
                ui.onNode(text(R.string.mod_keys)).performScrollTo().performClick()
                await(text(R.string.mod_once)).performClick()
                await(text(R.string.mod_once) and isSelected()).assertExists()
                await(hasContentDescription(app.getString(R.string.ui_back))).performClick()
                ui.waitForIdle()
                ui.onNode(text(R.string.space_shortcut)).performScrollTo().performClick()
                await(text(R.string.space_remote)).performClick()
                await(text(R.string.space_remote) and isSelected()).assertExists()
                await(hasContentDescription(app.getString(R.string.ui_back))).performClick()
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

    // Local emulator snapshots of public settings screens only. No device list or diagnostic logs.
    private fun captureSettings(name: String) {
        if (InstrumentationRegistry.getArguments().getString("inspectSettings") != "true") return
        ui.waitForIdle()
        android.os.SystemClock.sleep(600)
        val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try {
            app.openFileOutput("review-$name.png", Context.MODE_PRIVATE).use {
                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { bitmap.recycle() }
    }

    @Test fun settingsSurviveActivityRecreation() {
        val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val previous = prefs.getBoolean("high_contrast_mode", false)
        val inspect = InstrumentationRegistry.getArguments().getString("inspectSettings") == "true"
        try {
            if (inspect) prefs.edit().putBoolean("high_contrast_mode",
                InstrumentationRegistry.getArguments().getString("fullDark") == "true").apply()
            if (inspect && InstrumentationRegistry.getArguments().getString("palettes") == "true") {
                capturePalettes(prefs)
                return
            }
            inspectScreens()
            if (inspect) {
                ActivityScenario.launch(SettingsActivity::class.java).use {
                    await(text(R.string.ui_look_feel)).performClick()
                    await(text(R.string.ui_palette_style)).performScrollTo().performClick()
                    await(text(R.string.ui_vibrant))
                    captureSettings("PaletteActivity")
                }
                ActivityScenario.launch(KeyboardThemesActivity::class.java).use {
                    await(hasText(app.getString(R.string.ui_create_from_s, "").trim(), substring = true)).performClick()
                    await(text(R.string.ui_theme_name))
                    captureSettings("ThemeEditorActivity")
                    await(hasContentDescription(app.getString(R.string.preview_in))).performClick()
                    await(hasContentDescription(app.getString(R.string.preview_out)))
                    captureSettings("ZoomedThemeActivity")
                }
                val intent = android.content.Intent(app, KeyboardSettingsActivity::class.java)
                    .putExtra("phone_keyboard", true).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                ActivityScenario.launch<KeyboardSettingsActivity>(intent).use {
                    await(text(R.string.ui_phone_keyboard))
                    captureSettings("PhoneSettingsActivity")
                    ui.onNode(text(R.string.ui_extra_keys)).performScrollTo().performClick()
                    await(hasTestTag("save_key_rows_btn"))
                    captureSettings("PhoneEditorActivity")
                }
            }
        } finally {
            if (inspect) prefs.edit().putBoolean("high_contrast_mode", previous).apply()
        }
    }

    private fun capturePalettes(prefs: android.content.SharedPreferences) {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            await(text(R.string.ui_language))
            visitPalettes(prefs) { name -> captureSettings(name) }
        }
    }

    private fun inspectScreens() {
        val screens = listOf(
            DeveloperOptionsActivity::class.java to R.string.ui_developer_options_title,
            SettingsActivity::class.java to R.string.ui_settings,
            LanguageActivity::class.java to R.string.ui_language,
            KeyboardLayoutsActivity::class.java to R.string.ui_keyboard_layouts,
            KeyboardThemesActivity::class.java to R.string.ui_keyboard_themes,
            KeyboardSettingsActivity::class.java to R.string.ui_keyboard,
            ControllerSettingsActivity::class.java to R.string.ui_controller,
            BehaviorActivity::class.java to R.string.ui_behavior,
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
                captureSettings(activity.simpleName)
                if (activity == HelpActivity::class.java) {
                    ui.onNode(text(R.string.assist_service)).performScrollTo().assertIsDisplayed()
                    ui.onNodeWithTag("help_check").performScrollTo().performClick()
                    ui.waitUntil(12000) { ui.onAllNodesWithTag("help_result").fetchSemanticsNodes().isNotEmpty() }
                }
            }
        }
    }

    @Test fun themeChoices() {
        val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val oldPalette = prefs.getString("palette_style", null)
        val oldMode = prefs.all["theme_mode"] as? Int
        val oldBlack = prefs.all["high_contrast_mode"] as? Boolean
        try {
            prefs.edit().putInt("theme_mode", 0).putBoolean("high_contrast_mode", false)
                .putString("palette_style", "Content").apply()
            ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
                await(text(R.string.ui_look_feel)).performClick()
                val modes = listOf(R.string.theme_auto, R.string.theme_light, R.string.theme_dark, R.string.ui_black)
                for (i in listOf(1, 2, 0, 3)) {
                    ui.onNode(text(R.string.theme_mode_title)).performScrollTo().performClick()
                    await(text(modes[i]) and hasAnyAncestor(isPopup())).performClick()
                    ui.waitForIdle()
                    check(prefs.getInt("theme_mode", -1) == minOf(i, 2))
                    check(prefs.getBoolean("high_contrast_mode", false) == (i == 3))
                    captureSettings("Mode${i}Activity")
                }
                scenario.recreate()
                await(text(R.string.ui_black))
                await(text(R.string.theme_mode_title)).performClick()
                captureSettings("BlackMenuActivity")
                androidx.test.espresso.Espresso.pressBack()
                androidx.test.espresso.Espresso.pressBack()
                await(text(R.string.ui_language))
                captureSettings("BlackHomeActivity")
                await(text(R.string.ui_look_feel)).performClick()
                ui.onNode(text(R.string.ui_palette_style)).performScrollTo().performClick()
                await(text(R.string.ui_vibrant) and hasAnyAncestor(isPopup())).performClick()
                androidx.test.espresso.Espresso.pressBack()
                await(text(R.string.ui_language))
                check(prefs.getString("palette_style", null) == "Vibrant")
                captureSettings("VibrantHomeActivity")
            }
        } finally {
            prefs.edit().apply {
                putString("palette_style", oldPalette)
                if (oldMode == null) remove("theme_mode") else putInt("theme_mode", oldMode)
                if (oldBlack == null) remove("high_contrast_mode") else putBoolean("high_contrast_mode", oldBlack)
            }.apply()
        }
    }

    @Test fun changeLanguageInPlace() {
        val languages = dev.arnv.bluke.i18n.LanguagePreferences
        val original = languages.get()
        ActivityScenario.launch(LanguageActivity::class.java).use { scenario ->
            lateinit var before: LanguageActivity
            scenario.onActivity { before = it }
            val originalTitle = before.getString(R.string.ui_language)
            try {
                await(hasText("Español")).performClick()
                await(hasText("Idioma"))
                scenario.onActivity {
                    check(before === it) { "Language screen recreated with flags ${before.changingConfigurations.toString(16)}" }
                }
                captureSettings("SpanishLanguageActivity")
            } finally {
                scenario.onActivity { languages.set(original) }
                await(hasText(originalTitle))
            }
        }
    }

    @Test fun editColorAndZoom() {
        ActivityScenario.launch(KeyboardThemesActivity::class.java).use {
            await(hasText(app.getString(R.string.ui_create_from_s, "").trim(), substring = true)).performClick()
            val name = await(text(R.string.ui_theme_name))
            name.performClick().assertIsFocused()
            ui.onNode(text(R.string.ui_live_preview)).performTouchInput { click(center) }
            name.assertIsNotFocused()
            ui.onAllNodes(hasSetTextAction()).assertCountEquals(1)
            captureSettings("EditorRestActivity")
            val group = ui.onNode(text(R.string.ui_alpha_keys))
            group.performScrollTo().performClick()
            await(text(R.string.ui_control_keys)).performClick()
            ui.onNode(text(R.string.ui_control_keys)).assertIsNotFocused()
            captureSettings("GroupClosedActivity")
            val key = hasContentDescription("P", ignoreCase = true)
            ui.onNode(key).performScrollTo().performClick().assertIsSelected()
            ui.onNode(key).performClick().assertIsNotSelected()
            ui.onNode(text(R.string.ui_control_keys)).assertExists()
            ui.onNode(key).performClick()
            ui.onNodeWithContentDescription(app.getString(R.string.preview_in)).performScrollTo()
            await(hasContentDescription(app.getString(R.string.preview_in))).performClick()
            val selected = await(key).assertIsSelected().fetchSemanticsNode().boundsInRoot
            val viewport = ui.onNodeWithTag("theme_preview").fetchSemanticsNode().boundsInRoot
            check(viewport.contains(selected.center))
            captureSettings("SelectedZoomActivity")
            await(hasContentDescription(app.getString(R.string.preview_out))).performClick()
            val label = app.getString(R.string.ui_key_color)
            val color = ui.onNodeWithText(label)
            val reset = ui.onNodeWithContentDescription(app.getString(R.string.reset_theme_color, label))
            color.performScrollTo()
            reset.assertIsNotEnabled()
            ui.onNodeWithText(app.getString(R.string.ui_key_text_color)).performScrollTo()
            captureSettings("ColorRowsActivity")
            color.performClick()
            await(hasTestTag("color_plane_$label")).performTouchInput { click(center) }
            ui.onNodeWithTag("color_sample").assertIsDisplayed()
            captureSettings("PickColorActivity")
            ui.onNode(hasText(app.getString(R.string.ui_cancel)) and hasAnyAncestor(isDialog())).performClick()
            reset.assertIsNotEnabled()
            color.performClick()
            await(text(R.string.ui_enter_a_precise_hex_value)).performClick()
            val field = ui.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
            field.performTextReplacement("#032")
            await(text(R.string.ui_done)).assertIsNotEnabled()
            field.performTextReplacement("#123456")
            await(text(R.string.ui_done)).assertIsEnabled().performClick()
            ui.waitUntil(5_000) { ui.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
            color.performScrollTo().assert(hasText("#123456", ignoreCase = true))
            reset.assertIsEnabled().performClick()
            reset.assertIsNotEnabled()
        }
    }

    // Optional real pack fixtures are placed in the disposable emulator's cache.
    private fun checkSoundFixtures() {
        val dir = java.io.File(app.cacheDir, "pack-fixtures")
        val archives = checkNotNull(dir.listFiles()).filter { it.extension == "zip" }
        check(archives.isNotEmpty())
        val repo = dev.arnv.bluke.sound.CustomSoundPackRepository(app)
        val original = repo.selectedPackId()
        try {
            for (archive in archives.sortedBy { it.name }) {
                val result = archive.inputStream().use(repo::importZip)
                check(result is dev.arnv.bluke.sound.SoundPackImportResult.Success) { "${archive.name}: $result" }
                val pack = result.pack
                try {
                    val expected = java.util.zip.ZipFile(archive).use { zip ->
                        org.json.JSONObject(zip.getInputStream(zip.getEntry("config.json")).bufferedReader().readText())
                            .getJSONObject("definitions")
                    }
                    check(pack.pressFiles.size == expected.length()) { "${archive.name} ${pack.pressFiles.size}" }
                    val ups = expected.keys().asSequence().count { expected.getJSONObject(it).getJSONArray("timing").length() == 2 }
                    check(pack.releaseFiles.size == ups)
                    check((pack.pressFiles.values + pack.releaseFiles.values).flatten().all { it.length() > 44 })
                    val engine = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
                    try {
                        ui.waitUntil(35_000) { engine.readyProfile() == dev.arnv.bluke.sound.customSoundProfileId(pack.id) }
                        val unique = (pack.pressFiles.values + pack.releaseFiles.values).flatten().distinct().size
                        check(engine.readySampleCount() == unique) { "${archive.name} loaded ${engine.readySampleCount()} of $unique" }
                        check(engine.playEdge(0, true))
                        check(engine.playEdge(4, true))
                        check(engine.playEdge(4, false) == pack.releaseFiles.containsKey(30)) { archive.name }
                    } finally { engine.release() }
                    android.util.Log.i("BlukePackQA", "${archive.name}: ${pack.pressFiles.size} down, $ups up")
                } finally { repo.deletePack(pack.id) }
            }
        } finally { repo.select(original) }
    }

    private fun measureKeySounds() {
        val engine = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        val original = engine.getCurrentSwitch()
        val times = mutableListOf<Long>()
        try {
            for (type in dev.arnv.bluke.sound.SwitchType.entries) {
                engine.changeSwitchType(type)
                ui.waitUntil(10_000) { engine.readyProfile() == dev.arnv.bluke.sound.builtInSoundProfileId(type) }
                for (code in listOf(4, 0x28, 0x2a, 0x2c, 0xe1, 7, 13, 24)) {
                    for (down in listOf(true, false)) {
                        val before = System.nanoTime()
                        check(engine.playEdge(code, down)) { "$type $code $down" }
                        times.add(System.nanoTime() - before)
                        android.os.SystemClock.sleep(20)
                    }
                }
            }
            times.sort()
            android.util.Log.i("BlukePackQA", "Dispatch in ns for ${times.size} edges: median ${times[times.size / 2]}, p95 ${times[times.size * 95 / 100]}, max ${times.last()}")
        } finally {
            engine.changeSwitchType(original)
            engine.release()
        }
    }

    @Test fun experimentsAreExplicitAndReversible() {
        val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val initial = prefs.experimentsEnabled()
        try {
            prefs.edit().remove(EXPERIMENTS).apply()
            check(!prefs.experimentsEnabled())
            ActivityScenario.launch(PassthroughActivity::class.java).use {
                await(text(R.string.pass_title))
                ui.onNode(text(R.string.pass_use_accessory)).assertDoesNotExist()
                ui.onNode(text(R.string.pass_active)).assertDoesNotExist()
                check(!prefs.experimentsEnabled())
            }
            for (expected in listOf(true, false)) {
                ActivityScenario.launch(SettingsActivity::class.java).use {
                    await(hasTestTag("settings_query")).performClick()
                    await(hasSetTextAction() and isFocused()).performTextReplacement("passthrough")
                    await(text(R.string.experiments_title) and hasClickAction()).performClick()
                    ui.waitUntil(5000) { prefs.experimentsEnabled() == expected }
                }
                check(prefs.experimentsEnabled() == expected)
            }
        } finally {
            prefs.edit().putBoolean(EXPERIMENTS, initial).apply()
        }
    }

    @Test fun previewWithoutSelectingSound() {
        if (InstrumentationRegistry.getArguments().getString("measureSounds") == "true") return measureKeySounds()
        if (InstrumentationRegistry.getArguments().getString("checkPacks") == "true") return checkSoundFixtures()
        val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        ActivityScenario.launch(SoundPacksActivity::class.java).use {
            val sample = dev.arnv.bluke.sound.SwitchType.entries[1].displayName
            val play = hasContentDescription(app.getString(R.string.sound_preview, sample))
            val stop = hasContentDescription(app.getString(R.string.stop_sound_preview, sample))
            await(play)
            await(hasContentDescription(app.getString(R.string.pack_help))).performClick()
            await(text(R.string.pack_instructions))
            captureSettings("SoundInfoActivity")
            await(text(R.string.ui_got_it)).performClick()
            val initial = prefs.all.toMap()
            await(play).performClick()
            await(stop).performClick()
            await(play)
            check(prefs.all == initial)
        }
    }

    @Test fun searchSettingsAndOpenNestedPage() {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            await(hasTestTag("settings_query")).performClick()
            val input = await(hasSetTextAction() and isFocused())
            input.performTextInput("no-such-setting-431")
            await(text(R.string.no_settings_found))
            input.performTextReplacement(app.getString(R.string.ui_palette_style))
            await(text(R.string.ui_palette_style) and hasClickAction() and !hasSetTextAction())
            for ((query, title, destination) in listOf(
                Triple("Mechvibes", R.string.ui_key_sound_packs, R.string.ui_import_pack),
                Triple("pointer speed", R.string.ui_touchpad, R.string.ui_button_mode),
                Triple(app.getString(R.string.ui_hex_color), R.string.ui_keyboard_themes, R.string.ui_built_in_themes),
            )) {
                input.performTextReplacement(query)
                await(text(title) and hasClickAction() and !hasSetTextAction()).performClick()
                await(text(destination), scroll = destination == R.string.ui_button_mode)
                await(hasContentDescription(app.getString(R.string.ui_back))).performClick()
                await(hasSetTextAction() and hasText(query))
            }
            input.performTextReplacement("OLED")
            await(text(R.string.theme_mode_title) and hasClickAction()).performClick()
            await(text(R.string.ui_black) and hasAnyAncestor(isPopup()))
            androidx.test.espresso.Espresso.pressBack()
            await(hasContentDescription(app.getString(R.string.ui_back))).performClick()
            await(hasSetTextAction() and hasText("OLED"))
            input.performTextReplacement(app.getString(R.string.ui_fidelity))
            await(text(R.string.ui_palette_style) and hasClickAction()).performClick()
            await(text(R.string.ui_monochrome))
            androidx.test.espresso.Espresso.pressBack()
            await(hasContentDescription(app.getString(R.string.ui_back))).performClick()
            await(hasSetTextAction() and hasText(app.getString(R.string.ui_fidelity)))
            input.performTextReplacement("caps")
            await(text(R.string.ui_caps_lock)).performClick()
            await(text(R.string.ui_host_controlled))
            await(hasContentDescription(app.getString(R.string.ui_back))).performClick()
            await(hasSetTextAction() and hasText("caps"))
            await(text(R.string.ui_caps_lock))
            await(hasContentDescription(app.getString(R.string.clear_settings_search))).performClick()
            await(text(R.string.ui_language))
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
