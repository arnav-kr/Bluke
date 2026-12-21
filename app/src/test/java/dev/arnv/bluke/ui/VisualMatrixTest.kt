package dev.arnv.bluke.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.*
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.*
import dev.arnv.bluke.ui.theme.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h800dp-port-mdpi", sdk = [36])
class VisualMatrixTest {
    @get:Rule val ui = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    // Snapshot stable results of clicks. Android draws its ripple on a separate clock.
    private fun SemanticsNodeInteraction.activate() =
        performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    private fun capture(name: String) {
        // Capture settled controls rather than a frame of the pressed ripple.
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        ui.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png")
    }

    private fun assertPhoneControls() {
        fun center(id: String) = ui.onNodeWithTag("phone_keyboard_key_$id").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center
        val up = center("up")
        val down = center("down")
        val left = center("left")
        val right = center("right")
        check(up.x == down.x && up.y < down.y)
        check(left.y == down.y && right.y == down.y && left.x < down.x && down.x < right.x)
        check(center("enter").x < left.x)
        check(center("backspace").let { it.x < left.x || it.y < up.y })
        check(center("home").x == left.x && center("home").y == up.y)
        check(center("end").x == right.x && center("end").y == up.y)
        val navigation = ui.onNodeWithTag("phone_toolbar_navigation").fetchSemanticsNode().boundsInRoot
        val actions = ui.onNodeWithTag("phone_toolbar_actions").fetchSemanticsNode().boundsInRoot
        check(navigation.right < actions.left && navigation.top == actions.top)
    }

    @Test fun helpColorPairsAndActionBoundaries() {
        fun ratio(a: Color, b: Color): Double {
            val x = a.luminance() + 0.05
            val y = b.luminance() + 0.05
            return maxOf(x, y) / minOf(x, y)
        }
        var dark by mutableStateOf(false)
        var scheme: androidx.compose.material3.ColorScheme? = null
        prefs.edit().putBoolean("dynamic_color", false).putInt("theme_mode", 0).commit()
        ui.setContent {
            MyApplicationTheme(darkTheme = dark) {
                val colors = androidx.compose.material3.MaterialTheme.colorScheme
                SideEffect { scheme = colors }
            }
        }
        for (night in listOf(false, true)) for (contrast in listOf(false, true)) {
            ui.runOnIdle {
                dark = night
                prefs.edit().putBoolean("high_contrast_mode", contrast).commit()
            }
            ui.runOnIdle {
                with(checkNotNull(scheme)) {
                    check(ratio(onSurface, surfaceContainer) >= 4.5)
                    check(ratio(onSurfaceVariant, surfaceContainer) >= 4.5)
                    check(ratio(onPrimary, primary) >= 4.5)
                    check(ratio(primary, surfaceContainer) >= 4.5)
                    check(ratio(onErrorContainer, errorContainer) >= 3)
                    check(ratio(onPrimaryContainer, primaryContainer) >= 4.5)
                    val styles = listOf("Tonal Spot", "Vibrant", "Expressive", "Rainbow", "Fruit Salad",
                        "Fidelity", "Content", "Neutral", "Monochrome")
                    for (seed in AccentColors) for (style in styles) {
                        with(palette(seed, style, night, contrast)) {
                            check(ratio(onSurfaceVariant, surface) >= 4.5) { "$seed $style unchecked" }
                            check(ratio(onSurface, surface) >= 4.5) { "$seed $style device" }
                            check(ratio(onErrorContainer, errorContainer) >= 4.5) { "$seed $style error" }
                            check(ratio(onPrimary, primary) >= 4.5) { "$seed $style primary" }
                            check(ratio(primary, surfaceContainer) >= 4.5) { "$seed $style surface" }
                            check(ratio(onPrimaryContainer, primaryContainer) >= 4.5) { "$seed $style container" }
                            check(ratio(onSecondary, secondary) >= 4.5) { style }
                            check(ratio(onSecondaryContainer, secondaryContainer) >= 4.5) { style }
                            check(ratio(onTertiary, tertiary) >= 4.5) { style }
                            check(ratio(onTertiaryContainer, tertiaryContainer) >= 4.5) { style }
                        }
                    }
                }
            }
        }
    }

    @Test @Config(qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
    fun switchesAcrossPalettes() {
        var mode by mutableIntStateOf(0)
        ui.setContent {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (style in com.materialkolor.PaletteStyle.entries) {
                    val scheme = palette(AccentColors.first(), style.name, mode > 0, mode == 2)
                    androidx.compose.material3.MaterialTheme(colorScheme = scheme) {
                        SettingsSegment(SettingsItemData(style.name, selected = true, onClick = {}, action = {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                SettingsSwitch(true)
                                SettingsSwitch(false)
                                androidx.compose.material3.Checkbox(true, null, colors = cycleColors(true))
                                androidx.compose.material3.RadioButton(true, null)
                            }
                        }), 0, 1)
                    }
                }
            }
        }
        for (index in 0..2) {
            ui.runOnIdle { mode = index }
            capture("switches-$index")
        }
    }

    @Test @Config(qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
    fun selectedDevicesAcrossPalettes() {
        var mode by mutableIntStateOf(0)
        ui.setContent {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (style in com.materialkolor.PaletteStyle.entries) {
                    val scheme = palette(AccentColors.first(), style.name, mode > 0, mode == 2)
                    androidx.compose.material3.MaterialTheme(colorScheme = scheme) {
                        DeviceRow("Laptop · ${style.name}", "00:11:22:33:44:55",
                            isConnected = true, bondState = android.bluetooth.BluetoothDevice.BOND_BONDED) {}
                    }
                }
            }
        }
        for (index in 0..2) {
            ui.runOnIdle { mode = index }
            capture("selected-laptop-$index")
        }
    }

    @Test @Config(qualifiers = "es-rES-w393dp-h852dp-port-mdpi")
    fun spanishChoicePage() = choicePage("es-light", false, false)

    @Test @Config(qualifiers = "pt-rBR-w412dp-h915dp-port-mdpi")
    fun portugueseChoicePage() = choicePage("pt-dark", true, false)

    @Test @Config(qualifiers = "en-rUS-w320dp-h640dp-port-mdpi")
    fun blackChoicePage() = choicePage("en-black", true, true)

    private fun choicePage(profile: String, night: Boolean, black: Boolean) {
        prefs.edit().putBoolean("dynamic_color", false).putBoolean("high_contrast_mode", black)
            .putInt("theme_mode", if (night) 2 else 1).commit()
        var selection by mutableIntStateOf(1)
        val choices = listOf(R.string.mod_hold, R.string.mod_once, R.string.mod_lock).map { app.getString(it) }
        ui.setContent {
            MyApplicationTheme {
                dev.arnv.bluke.ChoiceScreen(app.getString(R.string.mod_keys), app.getString(R.string.mod_hint),
                    choices, selection, { selection = it }, {})
            }
        }
        val rows = choices.map { ui.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        check(rows.all { it.left == 16f && it.right == rows.first().right && it.height >= 56f })
        check(rows.zipWithNext().all { (a, b) -> b.top > a.bottom })
        ui.onNodeWithText(choices[1]).assertIsSelected()
        capture("modifiers-$profile")
        ui.onNodeWithText(choices[0]).activate()
        ui.onNodeWithText(choices[0]).assertIsSelected()
        ui.onNodeWithText(choices[1]).assertIsNotSelected()
    }

    @Test @Config(qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
    fun settingsLight() = settingsHome("light", false, false)

    @Test @Config(qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
    fun settingsDark() = settingsHome("dark", true, false)

    @Test @Config(qualifiers = "es-rES-w412dp-h915dp-port-mdpi")
    fun settingsBlack() = settingsHome("black-es", true, true)

    private fun settingsHome(profile: String, night: Boolean, black: Boolean) {
        prefs.edit().putBoolean("dynamic_color", false).putBoolean("high_contrast_mode", black)
            .putInt("theme_mode", if (night) 2 else 1).commit()
        var destination: Int? = null
        ui.setContent {
            MyApplicationTheme { dev.arnv.bluke.SettingsHome(false, {}) { destination = it.title } }
        }
        ui.onNodeWithTag("settings_query").assertIsDisplayed()
        val rows = listOf(R.string.ui_language, R.string.ui_look_feel, R.string.ui_keyboard, R.string.ui_touchpad).map {
            ui.onNodeWithText(app.getString(it)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        check(rows.all { it.left == 16f && it.right == rows.first().right && it.height >= 72f })
        check(rows[1].top - rows[0].bottom == 4f)
        capture("settings-$profile")
        ui.onNodeWithText(app.getString(R.string.ui_keyboard)).activate()
        ui.runOnIdle { check(destination == R.string.ui_keyboard) }
    }

    @Test fun wholeSwitchRowUsesOneToggleAction() {
        var toggles = 0
        var enabled by mutableStateOf(false)
        ui.setContent {
            MyApplicationTheme {
                SettingsCardGroup(items = listOf(SettingsItemData(title = "Vibration", checked = enabled,
                    onCheckedChange = { toggles++; enabled = it })))
            }
        }
        ui.onNode(isToggleable()).assertIsOff().performTouchInput { click(percentOffset(.1f, .5f)) }
        ui.onNode(isToggleable()).assertIsOn().performTouchInput { click(percentOffset(.89f, .5f)) }
        ui.onNode(isToggleable()).assertIsOff()
        check(toggles == 2)
    }

    @Test fun colorPickerPreservesHueThroughGrayAndIgnoresAnotherFinger() {
        var color by mutableIntStateOf(android.graphics.Color.WHITE)
        ui.setContent {
            MyApplicationTheme {
                Column { VisualColorPicker("key", color) { color = it } }
            }
        }
        ui.onNodeWithTag("color_hue_key").performTouchInput { click(percentOffset(2f / 3f, .5f)) }
        val plane = ui.onNodeWithTag("color_plane_key")
        plane.performTouchInput {
            down(0, percentOffset(.9f, .1f))
            down(1, percentOffset(.05f, .9f))
            up(0)
            moveTo(1, center)
            up(1)
        }
        fun checkBlue() = ui.runOnIdle {
            check(android.graphics.Color.blue(color) > 200 && android.graphics.Color.red(color) < 40)
        }
        checkBlue()
        plane.performTouchInput { click(percentOffset(0f, .5f)) }
        ui.runOnIdle { check(android.graphics.Color.red(color) == android.graphics.Color.blue(color)) }
        plane.performTouchInput { click(percentOffset(.9f, .1f)) }
        checkBlue()
    }

    @Test fun allAccentsAllowWhiteButtonText() {
        for (accent in AccentColors) {
            val ink = palette(accent, "Tonal Spot", false, false).primary.luminance() + 0.05f
            check(1.05f / ink >= 4.5f)
            check((androidx.compose.material3.lightColorScheme().surfaceContainer.luminance() + 0.05f) / ink >= 4.5f)
        }
    }

    @Test fun shortcutEdgeStates() {
        val rows = ImeKeyBar.resolve(listOf(
            listOf("mod_ctrl", "mod_alt", "mod_shift", "esc", "tab", "del", "mod_super"),
            listOf("cut", "select_all", "find", "space"),
            listOf("mod_shift", "redo", "save", "mod_alt"),
        ))
        ui.setContent {
            Column {
                for (dark in listOf(false, true)) MyApplicationTheme(darkTheme = dark) {
                    Surface {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (state in listOf(ModifierLatch.State.ONCE, ModifierLatch.State.LOCKED)) {
                                Surface(shape = androidx.compose.material3.MaterialTheme.shapes.large,
                                    color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer) {
                                    Box(Modifier.padding(vertical = 3.dp)) {
                                        ShortcutRail(rows, mapOf(
                                            KeyboardLayouts.MOD_LCTRL to state, KeyboardLayouts.MOD_LALT to state,
                                            KeyboardLayouts.MOD_LSHIFT to state, KeyboardLayouts.MOD_LWIN to state,
                                        ), selectedRow = 1, selectedKey = 3) { _, _, _ -> }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        ui.onAllNodesWithTag("phone_keyboard_key_mod_ctrl").assertCountEquals(4)
        capture("shortcut-edge-states")
    }

    @Test fun liveSlotsPreserveWidthAndGapsCannotSendInput() {
        var taps = 0
        ui.setContent {
            MyApplicationTheme {
                ShortcutRail(ImeKeyBar.resolve(ImeKeyBar.deserialize("esc,~,tab:2,enter|mod_ctrl,mod_alt,left,right,backspace,del,cmd_paste|f1"))) { _, _, _ -> taps++ }
            }
        }
        fun bounds(id: String) = ui.onNodeWithTag("phone_keyboard_key_$id").fetchSemanticsNode().boundsInRoot
        val esc = bounds("esc")
        val tab = bounds("tab")
        check(tab.width == 2 * esc.width)
        check(bounds("f1").width == esc.width && bounds("f1").left == esc.left)
        check(bounds("cmd_paste").width == esc.width)
        check(bounds("left").left == tab.left && bounds("right").right == tab.right)
        check(bounds("backspace").left == bounds("enter").left)
        check(kotlin.math.abs(tab.left - esc.right - esc.width) <= 2f)
        ui.onRoot().performTouchInput {
            click(androidx.compose.ui.geometry.Offset((esc.right + tab.left) / 2f, esc.center.y))
        }
        ui.runOnIdle { check(taps == 0) }
        ui.onNodeWithTag("phone_keyboard_key_tab").performClick()
        ui.runOnIdle { check(taps == 1) }
        capture("shortcut-spans")
    }

    @Test fun fullShortcutEditor() {
        var saved: List<List<String>>? = null
        ui.setContent { MyApplicationTheme { ShortcutScreen(ImeKeyBar.DEFAULT_ROWS, {}) { rows -> saved = rows } } }
        capture("shortcut-editor")
        val editorRoot = ui.onNode(isRoot() and hasAnyDescendant(hasTestTag("shortcut_preview")))
        fun drag(from: String, to: String) {
            fun point(id: String) = ui.onNodeWithTag("phone_keyboard_key_$id").fetchSemanticsNode().boundsInRoot.center
            val start = point(from)
            val finish = point(to)
            editorRoot.performTouchInput { down(start) }
            ui.mainClock.advanceTimeBy(750)
            editorRoot.performTouchInput {
                advanceEventTime(750)
                moveTo(start + (finish - start) * 0.5f)
                moveTo(finish)
                up()
            }
            ui.onNodeWithTag("undo_keys").assertExists()
        }
        val full = (1..10).map { "f$it" }
        val sample = listOf(listOf("esc"), full)
        val first = KeySlot(0, 0)
        val across = KeySlot(1, 0)
        val swapped = moveShortcut(sample, first, across)
        check(swapped[0] == listOf("f1") && swapped[1] == listOf("esc") + full.drop(1))
        check(moveShortcut(swapped, first, across) == sample)
        check(moveShortcut(listOf(listOf("esc"), listOf("tab", ImeKeyBar.GAP)), first, KeySlot(1, 1)) == listOf(listOf("tab", "esc")))
        val duplicate = listOf(listOf("esc", "f1"), full)
        check(moveShortcut(duplicate, first, across) == duplicate)
        check(moveShortcut(duplicate, KeySlot(0, 1), across) == duplicate)
        check(moveShortcut(sample, first, KeySlot(1, 10)) == sample)
        check(removeShortcut(listOf(listOf("esc")), first) == listOf(listOf("esc")))
        check(removeShortcut(sample, first) == listOf(full))
        check(removeShortcut(listOf(listOf("esc:2", "tab")), first).single() == listOf("~", "~", "tab"))
        val esc = ui.onNodeWithTag("phone_keyboard_key_esc")
        val start = esc.fetchSemanticsNode().boundsInRoot.center
        val outside = start.copy(y = ui.onNodeWithTag("shortcut_preview").fetchSemanticsNode().boundsInRoot.bottom + 40f)
        for (finish in listOf("cancel", "return", "drop")) {
            editorRoot.performTouchInput { down(start) }
            ui.mainClock.advanceTimeBy(750)
            ui.onNodeWithTag("shortcut_drop_hint").assertIsDisplayed()
            editorRoot.performTouchInput { advanceEventTime(750); moveTo(outside) }
            ui.onNodeWithTag("shortcut_drag_key").assertIsDisplayed()
            editorRoot.performTouchInput {
                when (finish) {
                    "cancel" -> cancel()
                    "return" -> { moveTo(start); up() }
                    else -> up()
                }
            }
            if (finish == "drop") {
                esc.assertDoesNotExist()
                capture("shortcut-discard")
                ui.onNodeWithTag("gap_0_0").assertIsDisplayed()
                ui.onNodeWithTag("undo_keys").activate()
            } else ui.onNodeWithTag("undo_keys").assertDoesNotExist()
            esc.assertExists()
        }
        drag("esc", "tab")
        ui.onNodeWithTag("undo_keys").activate()
        drag("esc", "mod_shift")
        ui.onNodeWithTag("save_key_rows_btn").activate()
        ui.runOnIdle {
            check(saved!![1][1] == "esc" && "esc" !in saved!![0])
        }
        ui.onNodeWithTag("undo_keys").activate()
        ui.onNodeWithTag("phone_keyboard_key_mod_ctrl").activate()
        ui.onNodeWithTag("key_widen").assertIsNotEnabled()
        capture("shortcut-selected")
        ui.onNodeWithText(app.getString(R.string.keys_done)).activate()
        ui.onNodeWithTag("manage_rows").activate()
        ui.onNodeWithTag("fewer_slots").assertIsNotEnabled()
        ui.onNodeWithTag("more_slots").activate()
        ui.onNodeWithTag("fewer_slots").activate()
        repeat(2) { ui.onNodeWithTag("more_slots").activate() }
        ui.onNodeWithText(app.getString(R.string.keys_done)).activate()
        ui.onNodeWithTag("gap_0_7").performScrollTo().activate()
        capture("shortcut-picker")
        ui.onNodeWithText(app.getString(R.string.keys_navigation)).assertExists()
        ui.onNodeWithText(app.getString(R.string.keys_modifiers)).assertExists()
        ui.onNodeWithTag("pick_mod_cmd").performScrollTo().performClick()
        ui.onNodeWithTag("phone_keyboard_key_mod_cmd").performScrollTo().performClick()
        // Choosing a key already in this row swaps its previous location with Cmd.
        ui.onNodeWithTag("pick_mod_ctrl").performScrollTo().activate()
        ui.onNodeWithTag("save_key_rows_btn").activate()
        ui.runOnIdle { check(saved!![0][2] == "mod_cmd" && saved!![0][7] == "mod_ctrl") }
        ui.onNodeWithTag("phone_keyboard_key_mod_cmd").performScrollTo().activate()
        ui.onNodeWithTag("pick_f3").performScrollTo().activate()
        ui.onNodeWithTag("phone_keyboard_key_mod_cmd").assertDoesNotExist()
        ui.onNodeWithTag("phone_keyboard_key_f3").performScrollTo().activate()
        ui.onNodeWithTag("pick_mod_cmd").performScrollTo().activate()
        ui.onNodeWithTag("phone_keyboard_key_mod_cmd").performScrollTo().activate()
        ui.onNodeWithTag("pick_mod_ctrl").performScrollTo().activate()
        ui.onNodeWithTag("phone_keyboard_key_mod_cmd").performScrollTo().activate()
        ui.onNodeWithTag("key_widen").activate()
        ui.onNodeWithTag("key_narrow").activate()
        ui.onNodeWithTag("gap_0_8").assertExists()
        ui.onNodeWithTag("key_widen").activate()
        ui.onNodeWithContentDescription(app.getString(R.string.keys_prev)).performClick()
        ui.onNodeWithTag("phone_keyboard_key_up").performScrollTo().performClick()
        ui.onNodeWithTag("key_search").performTextInput("f1")
        ui.onNodeWithTag("pick_f1").performScrollTo().performClick()
        ui.onNodeWithTag("phone_keyboard_key_f1").assertExists()
        ui.onNodeWithTag("add_key_row_btn").activate()
        ui.onNodeWithTag("pick_mod_cmd").performScrollTo().activate()
        ui.onNodeWithTag("manage_rows").activate()
        capture("shortcut-rows")
        ui.onNodeWithTag("remove_row_2").performScrollTo().activate()
        ui.onNodeWithTag("remove_row_2").assertDoesNotExist()
        ui.onNodeWithTag("undo_keys").activate()
        ui.onNodeWithTag("remove_row_2").performScrollTo().activate()
        ui.onNodeWithText(app.getString(R.string.keys_done)).activate()
        ui.onNodeWithTag("save_key_rows_btn").performClick()
        ui.runOnIdle {
            check(saved!!.first().takeLast(2) == listOf("mod_cmd:2", "end"))
            check(saved!!.all { ImeKeyBar.columns(it) == 9 })
        }
    }

    @Test fun commandShortcutsUseTheSamePicker() {
        var saved: List<List<String>>? = null
        ui.setContent { MyApplicationTheme { ShortcutScreen(ImeKeyBar.DEFAULT_ROWS, {}) { saved = it } } }
        ui.onNodeWithTag("phone_keyboard_key_right").activate()
        ui.onNodeWithTag("key_search").performTextInput("cmd+")
        capture("apple-keys")
        ui.onNodeWithTag("pick_cmd_copy").performScrollTo().activate()
        check(saved == null)
        ui.onNodeWithTag("save_key_rows_btn").activate()
        ui.runOnIdle { check(saved!!.last().last() == "cmd_copy") }
    }

    @Test @Config(qualifiers = "en-rUS-w320dp-h640dp-port-mdpi")
    fun phoneKeyboardWithAppleShortcuts() {
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        ImeKeyBar.save(prefs, listOf(ImeKeyBar.APPLE_ROW) + ImeKeyBar.DEFAULT_ROWS)
        var connected by mutableStateOf(false)
        try {
            ui.setContent {
                MyApplicationTheme(darkTheme = true) {
                    PhoneKeyboardView(connected, prefs, sound, InputMode.PHONE_KEYBOARD.id, {}, {},
                        { if (connected) 1L else null }, { _, _, _ -> true }, {})
                }
            }
            val showKeyboard = ui.onNodeWithText(app.getString(R.string.ui_show_keyboard))
            showKeyboard.assertIsDisplayed()
            check(showKeyboard.fetchSemanticsNode().boundsInRoot.right <= 320f)
            assertPhoneControls()
            capture("phone-keyboard-offline")
            ui.runOnIdle { connected = true }
            ui.onNodeWithContentDescription("Cmd+V").performScrollTo().assertIsDisplayed().activate()
            ui.onNodeWithText("Cmd+V").assertIsDisplayed()
            capture("phone-keyboard-command")
        } finally {
            sound.release()
        }
    }

    @Test @Config(qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
    fun mediumPhone() = phoneProfile("medium", 316)

    @Test @Config(qualifiers = "en-rUS-w320dp-h640dp-port-mdpi")
    fun largeTextModes() {
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        try {
            ui.setContent {
                CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(1f, 1.6f)) {
                    MyApplicationTheme {
                        PhoneKeyboardView(true, prefs, sound, InputMode.PHONE_KEYBOARD.id, {}, {},
                            { 1L }, { _, _, _ -> true }, {})
                    }
                }
            }
            ui.onNodeWithText(app.getString(R.string.ime_live)).assertIsDisplayed()
            val last = ui.onNodeWithTag("phone_keyboard_key_end").assertIsDisplayed().fetchSemanticsNode()
            check(last.boundsInRoot.width >= 39f)
            capture("large-text-live")
            ui.onNodeWithText(app.getString(R.string.ime_draft)).assertIsDisplayed().activate()
            ui.onNodeWithText(app.getString(R.string.ime_send)).assertIsDisplayed()
            capture("large-text-draft")
        } finally { sound.release() }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun modernPhone() = phoneProfile("large", 340)

    @Test @Config(qualifiers = "en-rUS-w673dp-h841dp-port-mdpi")
    fun unfolded() = phoneProfile("unfolded", 310)

    @Test @Config(qualifiers = "en-rUS-w1280dp-h800dp-land-mdpi")
    fun tablet() = phoneProfile("tablet", 300)

    @Test @Config(qualifiers = "en-rUS-w852dp-h393dp-land-mdpi")
    fun shortLandscape() = phoneProfile("short-landscape", 204)

    @Test @Config(qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
    fun tallKeyboard() = phoneProfile("tall-keyboard", 484)

    @Test @Config(qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
    fun dockedBeforeVisibilityCallback() = phoneProfile("ime-connecting", 316, false)

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun floatingKeyboard() = phoneProfile("floating", 0)

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun noSoftwareKeyboard() = phoneProfile("hardware", 0, false)

    private fun phoneProfile(profile: String, keyboardHeight: Int, visible: Boolean = true) {
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        try {
            ui.setContent {
                MyApplicationTheme(darkTheme = true) {
                    PhoneKeyboardView(true, prefs, sound, InputMode.PHONE_KEYBOARD.id, {}, {},
                        { 1L }, { _, _, _ -> true }, {}, keyboardVisible = visible,
                        keyboardInsets = WindowInsets(bottom = keyboardHeight.dp))
                }
            }
            assertPhoneControls()
            ui.onNodeWithTag("phone_keyboard_key_mod_ctrl").activate()
            if (visible || keyboardHeight > 0) ui.onNodeWithText("Show keyboard").assertDoesNotExist()
            else ui.onNodeWithText("Show keyboard").assertIsDisplayed()
            if (profile == "short-landscape") {
                val strip = ui.onNodeWithTag("phone_modes").fetchSemanticsNode().boundsInRoot
                val toolbar = ui.onNodeWithTag("phone_toolbar_navigation").fetchSemanticsNode().boundsInRoot
                check(strip.top == toolbar.top && strip.bottom == toolbar.bottom)
            }
            capture("$profile-live")
            ui.onNodeWithText("Draft").activate()
            ui.onNodeWithTag("phone_draft").performTextInput("Meet me at six")
            val field = ui.onNodeWithTag("phone_draft").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val modes = ui.onNodeWithTag("phone_modes").fetchSemanticsNode().boundsInRoot
            val height = ui.onRoot().fetchSemanticsNode().boundsInRoot.height
            val toolbarBounds = ui.onNodeWithTag("phone_toolbar").fetchSemanticsNode().boundsInRoot
            check(if (profile == "short-landscape") field.top - toolbarBounds.bottom == 12f &&
                modes.top - toolbarBounds.top == 5f && toolbarBounds.bottom - modes.bottom == 5f && height - keyboardHeight - field.bottom == 12f
                else modes.top - field.bottom == 12f && height - keyboardHeight - modes.bottom == 8f) {
                "Unexpected draft margins for $profile: $field / $modes / $height"
            }
            check(field.height >= 56f)
            capture("$profile-draft")
            ui.onNodeWithText("Live").performClick()
            ui.onNodeWithText("Draft").performClick()
            ui.onNodeWithTag("phone_draft").assertTextContains("Meet me at six")
        } finally { sound.release() }
    }

    @Test fun toolbarLongPressOnlyConfiguresCycleButtons() {
        var clicks = 0
        var configured = 0
        ui.setContent {
            MyApplicationTheme {
                Column {
                    ToolbarPill(onClick = { clicks++ }, hint = "Show settings") {
                        androidx.compose.material3.Text("Settings")
                    }
                    ToolbarPill(onClick = { clicks++ }, hint = "Next mode", onLongClick = { configured++ }) {
                        androidx.compose.material3.Text("Cycle")
                    }
                }
            }
        }
        ui.onNodeWithText("Settings").performTouchInput { longClick() }
        ui.onNodeWithText("Show settings").assertIsDisplayed()
        ui.mainClock.advanceTimeBy(2500)
        ui.onNodeWithText("Cycle").performTouchInput { longClick() }
        check(clicks == 0 && configured == 1)
    }

    @Test fun draftSendsOnlyOnConfirmation() {
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        val events = mutableListOf<Pair<Int, Boolean>>()
        var fail = true
        val draft = PhoneDraft()
        try {
            ui.setContent {
                MyApplicationTheme {
                    PhoneKeyboardView(true, prefs, sound, InputMode.PHONE_KEYBOARD.id, {}, {},
                        { 1L }, { _, code, down -> events.add(code to down); !fail }, {}, draft)
                }
            }
            assertPhoneControls()
            capture("ime-live")
            ui.onNodeWithTag("phone_keyboard_vibration_toggle", useUnmergedTree = true).onParent().activate()
            ui.onNodeWithTag("phone_keyboard_sound_toggle", useUnmergedTree = true).onParent().activate()
            capture("ime-feedback-inverted")
            ui.onNodeWithText("Draft").activate()
            val field = ui.onNodeWithTag("phone_draft")
            val send = ui.onNodeWithText("Send")
            send.assertIsNotEnabled()
            field.performTextInput("Hello\nthere")
            capture("ime-draft")
            field.performTextReplacement("abc😀")
            send.activate()
            ui.onNodeWithText(app.getString(R.string.ime_invalid)).assertIsDisplayed()
            field.performTextReplacement("ab")
            check(events.isEmpty())
            send.activate()
            ui.mainClock.advanceTimeBy(500)
            ui.runOnIdle {
                check(events.size == 1 && draft.text == "ab" && draft.interrupted)
                fail = false
                events.clear()
            }
            send.activate()
            ui.mainClock.advanceTimeBy(500)
            ui.runOnIdle {
                check(events == listOf(4 to true, 4 to false, 5 to true, 5 to false))
                check(draft.text.isEmpty() && !draft.interrupted)
            }
        } finally { sound.release() }
    }

    @Test fun helpFlow() {
        var state by mutableStateOf(HomeUiState(bluetoothState = BluetoothState.BluetoothOff))
        var action: dev.arnv.bluke.ui.Fix? = null
        ui.setContent {
            MyApplicationTheme {
                dev.arnv.bluke.HelpContent(state, true, {}) { action = it }
            }
        }
        ui.onNodeWithText(app.getString(R.string.assist_service)).assertExists()
        capture("help-checks")
        ui.onNodeWithText(app.getString(R.string.assist_checks)).activate()
        capture("help-off")
        ui.onNodeWithText(app.getString(R.string.ui_connect_a_new_host)).performScrollTo().activate()
        capture("help-topic")
        ui.onNodeWithText(app.getString(R.string.ui_connect_a_new_host)).activate()
        ui.onNodeWithText(app.getString(R.string.ui_bt_settings)).performScrollTo()
        ui.onNodeWithText(app.getString(R.string.ui_bt_settings)).activate()
        ui.runOnIdle {
            check(action == Fix.RADIO)
            state = HomeUiState(bluetoothState = BluetoothState.ReadyDisconnected, registered = true,
                hidLifecycleState = HidLifecycleState.Error(HidFailure.LINK_DROPPED))
        }
        capture("help-dropped")
        ui.onNodeWithText(app.getString(R.string.assist_next)).performScrollTo().activate()
        ui.onNodeWithText(app.getString(R.string.ui_scan_in_bluke_and_tap_the_host_name)).assertExists()
        capture("help-second-step")
        ui.runOnIdle { state = state.copy(hidLifecycleState = HidLifecycleState.Error(HidFailure.BINDING_TIMEOUT)) }
        ui.onNodeWithText(app.getString(R.string.ui_restart_hid_service)).activate()
        ui.runOnIdle { check(action == Fix.RESTART) }
    }

    @Test @Config(qualifiers = "en-rUS-w420dp-h720dp-port-mdpi")
    fun wideRail() {
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        val sent = mutableListOf<Int>()
        try {
            ui.setContent {
                MyApplicationTheme(darkTheme = true) {
                    PhoneKeyboardView(true, prefs, sound, InputMode.PHONE_KEYBOARD.id, {}, {},
                        { 1L }, { _, code, down -> if (down) sent.add(code); true }, {})
                }
            }
            ui.onNodeWithTag("phone_keyboard_key_mod_ctrl").activate()
            assertPhoneControls()
            ui.onNodeWithText(app.getString(R.string.ime_once)).assertExists()
            capture("ime-ctrl-once")
            ui.onNodeWithTag("phone_keyboard_key_mod_ctrl").activate()
            capture("ime-ctrl-lock")
            ui.onNodeWithTag("phone_keyboard_key_mod_ctrl").activate()
            for (key in listOf("super", "backspace", "home", "up", "end", "enter", "left", "down", "right"))
                ui.onNodeWithTag("phone_keyboard_key_$key").assertIsDisplayed().activate()
            ui.mainClock.advanceTimeBy(500)
            ui.runOnIdle { check(sent == listOf(227, 42, 74, 82, 77, 40, 80, 81, 79)) }
            capture("ime-arrow-echo")
        } finally { sound.release() }
    }

    @Test fun chooseLayoutFromPopup() {
        var selected by mutableStateOf(KeyboardCharacterLayout.entries.first())
        ui.setContent {
            MyApplicationTheme { KeyboardLayoutSwitcherOverlay(true, selected, onSelect = { selected = it }) }
        }
        capture("layout-switch")
        val last = KeyboardCharacterLayout.entries.last()
        ui.runOnIdle { selected = last }
        ui.waitForIdle()
        ui.onNodeWithText(last.displayName).assertIsDisplayed()
        for (layout in KeyboardCharacterLayout.entries) {
            ui.onNodeWithText(layout.displayName).performScrollTo().activate()
            ui.runOnIdle { check(selected == layout) }
        }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun mouseButtonsFollowTheirBounds() {
        val manager = BluetoothKeyboardManager(app)
        var mode by mutableStateOf(TrackpadButtonMode.THREE_BUTTONS)
        val reports = mutableListOf<Int>()
        try {
            ui.setContent {
                MyApplicationTheme {
                    Surface(Modifier.fillMaxSize().padding(12.dp), shape = androidx.compose.material3.MaterialTheme.shapes.extraLarge,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh) {
                        TouchGestureLayer(manager, 1f, 1f, mode, {}, false, padCorner = 28.dp, neutral = true) { mask, _, _, _ ->
                            reports.add(mask.toInt())
                        }
                    }
                }
            }
            capture("mouse-three")
            for ((mask, label) in listOf(1 to R.string.ui_left_mouse_button,
                4 to R.string.ui_middle_mouse_button, 2 to R.string.ui_right_mouse_button)) {
                ui.onNodeWithTag("mouse_$mask").assertContentDescriptionEquals(app.getString(label))
            }
            for (mask in listOf(1, 4, 2)) {
                ui.runOnIdle { reports.clear() }
                ui.onNodeWithTag("mouse_$mask").assertHeightIsEqualTo(52.dp).performTouchInput { click() }
                ui.runOnIdle { check(reports == listOf(mask, 0)) { reports } }
            }
            ui.runOnIdle { reports.clear() }
            ui.onRoot().performTouchInput {
                down(0, percentOffset(.16f, .96f))
                down(1, center)
                moveTo(1, percentOffset(.65f, .5f))
                up(1)
                up(0)
            }
            ui.runOnIdle { check(reports.size >= 3 && reports.dropLast(1).all { it == 1 } && reports.last() == 0) { reports } }
            ui.onNodeWithTag("mouse_1").performTouchInput { down(center) }
            ui.runOnIdle { check(reports.last() == 1); mode = TrackpadButtonMode.TWO_BUTTONS }
            ui.onNodeWithTag("mouse_4").assertDoesNotExist()
            ui.runOnIdle { check(reports.last() == 0) }
            ui.onRoot().performTouchInput { up() }
            capture("mouse-two")
            ui.runOnIdle { mode = TrackpadButtonMode.CLICKPAD }
            ui.onNodeWithTag("mouse_1").assertDoesNotExist()
            ui.runOnIdle { reports.clear() }
            ui.onRoot().performTouchInput { swipe(percentOffset(.2f, .95f), percentOffset(.9f, .95f)) }
            ui.runOnIdle { check(reports.isNotEmpty() && reports.all { it == 0 }) { reports } }
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w800dp-h360dp-land-mdpi")
    fun scrollRailOwnsItsGestureAndLeavesThePadAlone() {
        val manager = BluetoothKeyboardManager(app)
        val reports = mutableListOf<List<Int>>()
        try {
            ui.setContent {
                MyApplicationTheme {
                    Surface(Modifier.fillMaxSize()) {
                        TouchGestureLayer(manager, 1f, 1f, TrackpadButtonMode.TWO_BUTTONS, {}, false) { b, x, y, wheel ->
                            reports.add(listOf(b.toInt(), x.toInt(), y.toInt(), wheel.toInt()))
                        }
                    }
                }
            }
            ui.onRoot().performTouchInput {
                down(androidx.compose.ui.geometry.Offset(18f, 180f))
                moveTo(androidx.compose.ui.geometry.Offset(250f, 108f))
            }
            ui.mainClock.advanceTimeBy(600)
            capture("scroll-rail-held")
            ui.onRoot().performTouchInput { up() }
            ui.mainClock.advanceTimeBy(500)
            ui.runOnIdle {
                check(reports == listOf(listOf(0, 0, 0, -8))) { reports }
                reports.clear()
            }
            ui.onRoot().performTouchInput {
                down(0, androidx.compose.ui.geometry.Offset(18f, 90f))
                down(1, center)
                moveTo(0, androidx.compose.ui.geometry.Offset(21f, 126f))
                up(0)
                moveTo(1, centerRight)
                up(1)
            }
            ui.runOnIdle {
                check(reports == listOf(listOf(0, 0, 0, 4))) { reports }
                reports.clear()
            }
            ui.onRoot().performTouchInput {
                down(center)
                moveTo(androidx.compose.ui.geometry.Offset(18f, 87f))
                up()
            }
            ui.runOnIdle {
                check(reports.any { it[1] != 0 } && reports.all { it[3] == 0 && it[0] == 0 })
                reports.clear()
            }
            ui.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(18f, 100f)); cancel() }
            ui.mainClock.advanceTimeBy(500)
            ui.runOnIdle { check(reports.all { it[0] == 0 && it[3] == 0 }) }
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w800dp-h360dp-land-mdpi")
    fun isoGeometryPreview() {
        prefs.edit().putBoolean("keyboard_iso", true).apply()
        try {
            ui.setContent {
                MyApplicationTheme {
                    KeyboardView(KeyboardGeometry.COMPACT_75, KeyboardThemeCatalog.defaultTheme,
                        KeyboardCharacterLayout.GERMAN_QWERTZ, activePressedKeys = emptyList(),
                        isConnected = true, isCapsLockActive = false, isNumLockActive = true,
                        isScrollLockActive = false, onKeyPressChange = { _, _ -> })
                }
            }
            capture("iso-german")
        } finally { prefs.edit().remove("keyboard_iso").apply() }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun configureControllerChord() {
        val store = app.getSharedPreferences("mappingPreview", Context.MODE_PRIVATE)
        store.edit().clear().apply()
        ui.setContent { MyApplicationTheme { dev.arnv.bluke.ControllerBindingsPage(store) {} } }
        ui.onNodeWithText("A / ✕").activate()
        ui.onNodeWithText("LB / L1").activate()
        capture("controller-chord")
        ui.onNodeWithText(app.getString(R.string.ui_save)).activate()
        ui.onNodeWithText("A + LB").assertExists()
        ui.runOnIdle { check(GamepadBindings.load(store).report(1) == 17) }
    }

    @Test fun phonePadSwitchDistinguishesTapAndHold() {
        var pinned by mutableStateOf(false)
        var peek by mutableStateOf(false)
        ui.setContent { MyApplicationTheme { PhonePadSwitch(pinned || peek, { pinned = !pinned }, { peek = it }) } }
        val button = ui.onNodeWithTag("phone_pad_switch")
        button.performTouchInput { down(center) }
        ui.mainClock.advanceTimeBy(720)
        ui.runOnIdle { check(peek && !pinned) }
        button.performTouchInput { advanceEventTime(720); up() }
        ui.runOnIdle { check(!peek && !pinned) }
        button.performTouchInput { click() }
        ui.runOnIdle { check(pinned) }
        button.performClick()
        ui.runOnIdle { check(!pinned) }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun livePad() {
        val manager = BluetoothKeyboardManager(app)
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        prefs.edit().putBoolean("ime_touchpad", false).commit()
        try {
            ui.setContent {
                MyApplicationTheme {
                    PhoneKeyboardView(true, prefs, sound, 5, {}, {}, { 1L }, { _, _, _ -> true }, {},
                        keyboardVisible = true, keyboardInsets = WindowInsets(bottom = 320.dp), touchpad = {
                            CombinedPad(manager, prefs, embedded = true) {}
                        })
                }
            }
            ui.onNodeWithTag("live_pad_toggle").activate()
            ui.onNodeWithTag("live_touchpad").assertIsDisplayed().performTouchInput { swipeLeft() }
            capture("phone-touchpad")
            ui.onNodeWithTag("pad_settings").activate()
            ui.onNodeWithTag("pad_speed").assertIsDisplayed().activate()
            ui.onNodeWithTag("pad_scroll").assertIsDisplayed().activate()
            ui.onNodeWithTag("pad_click_layout").activate()
            ui.onNodeWithTag("pad_click_layout").activate()
            check(prefs.getFloat("touchpad_sensitivity", -1f) == 2f)
            check(prefs.getFloat("touchpad_scroll_sensitivity", -1f) == 1.5f)
            ui.onNodeWithTag("pad_settings").activate()
            ui.onNodeWithTag("pad_speed").assertDoesNotExist()
            ui.onNodeWithTag("mouse_4").assertIsDisplayed()
            capture("phone-mouse-buttons")
            ui.onNodeWithText("Draft").activate()
            ui.onNodeWithTag("live_touchpad").assertDoesNotExist()
            ui.onNodeWithText("Live").activate()
            ui.onNodeWithTag("live_touchpad").assertIsDisplayed()
            ui.onNodeWithTag("live_pad_toggle").activate()
            ui.onNodeWithTag("live_touchpad").assertDoesNotExist()
        } finally { manager.close(); sound.release() }
    }

    @Test @Config(qualifiers = "en-rUS-w1200dp-h800dp-land-mdpi")
    fun tabletDeckAndHinges() {
        val manager = BluetoothKeyboardManager(app)
        var hinge by mutableStateOf<Hinge?>(null)
        var show by mutableStateOf(true)
        try {
            ui.setContent {
                MyApplicationTheme {
                    Surface {
                        ControlPanes(hinge, show, keyboard = {
                            KeyboardView(KeyboardGeometry.entries.first(), KeyboardThemeCatalog.defaultTheme,
                                activePressedKeys = emptyList(), isConnected = true, isCapsLockActive = false,
                                isNumLockActive = true, isScrollLockActive = false, onKeyPressChange = { _, _ -> })
                        }, pad = { CombinedPad(manager, prefs) {} })
                    }
                }
            }
            for ((name, fold) in listOf("flat" to null, "book" to Hinge(true, 585, 615), "tabletop" to Hinge(false, 380, 420))) {
                ui.runOnIdle { hinge = fold }
                capture("deck-$name")
                if (fold == null) {
                    ui.onNodeWithTag("pad_settings").activate()
                    for (control in listOf("pad_speed", "pad_scroll", "pad_click_layout", "pad_vibration"))
                        ui.onNodeWithTag(control).assertIsDisplayed().activate()
                    ui.runOnIdle { check(prefs.clickLayout() == TrackpadButtonMode.TWO_BUTTONS) }
                    capture("deck-panel")
                    ui.onNodeWithTag("pad_settings").activate()
                    capture("deck-configured")
                }
                val keys = ui.onNodeWithTag("desk_keys").fetchSemanticsNode().boundsInRoot
                val pad = ui.onNodeWithTag("desk_pad").fetchSemanticsNode().boundsInRoot
                check(!keys.overlaps(pad))
                if (fold != null) check(if (fold.vertical) keys.right <= fold.start && pad.left >= fold.end
                    else keys.bottom <= fold.start && pad.top >= fold.end)
            }
            ui.runOnIdle { show = false; hinge = null }
            ui.onNodeWithTag("desk_pad").assertDoesNotExist()
        } finally { manager.close() }
    }

    @Test fun lightPhone() = statuses("light", false, 1f, LayoutDirection.Ltr)

    @Test @Config(qualifiers = "en-rUS-w320dp-h800dp-port-mdpi")
    fun narrowDark() = statuses("dark-large", true, 1.6f, LayoutDirection.Ltr)

    @Test @Config(qualifiers = "zh-rCN-w600dp-h900dp-port-mdpi")
    fun chineseTablet() = statuses("zh-tablet", false, 1.3f, LayoutDirection.Ltr)

    @Test @Config(qualifiers = "zh-rTW-w360dp-h800dp-port-mdpi")
    fun traditionalChinese() = statuses("zh-tw", true, 1f, LayoutDirection.Ltr)

    @Test @Config(qualifiers = "en-rUS-w720dp-h360dp-land-mdpi")
    fun landscapePhone() = statuses("landscape", false, 1f, LayoutDirection.Ltr)

    @Test fun rtlDark() = statuses("rtl", true, 1f, LayoutDirection.Rtl)

    private fun statuses(profile: String, dark: Boolean, scale: Float, direction: LayoutDirection) {
        prefs.edit().putBoolean("dynamic_color", false).putBoolean("high_contrast_mode", dark).commit()
        var phase by mutableStateOf(SessionPhase.READY)
        var failure by mutableStateOf(HidFailure.CONNECTION_REJECTED)
        var scanning by mutableStateOf(false)
        var blocker by mutableStateOf<BluetoothState>(BluetoothState.PermissionRequired)
        var stalled by mutableStateOf(true)
        var settings = 0
        var help by mutableStateOf(false)
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale),
                LocalLayoutDirection provides direction) {
                MyApplicationTheme(darkTheme = dark) {
                    val service = when (phase) {
                        SessionPhase.CONNECTED -> BluetoothState.Connected("Laptop")
                        SessionPhase.BLOCKED -> blocker
                        else -> BluetoothState.ReadyDisconnected
                    }
                    val lifecycle = when (phase) {
                        SessionPhase.CONNECTED -> HidLifecycleState.Connected("A")
                        SessionPhase.RECOVER -> HidLifecycleState.Error(HidFailure.REGISTRATION_TIMEOUT)
                        SessionPhase.FAILED -> HidLifecycleState.Error(failure)
                        SessionPhase.STARTING -> HidLifecycleState.Registering(1)
                        SessionPhase.BUSY -> HidLifecycleState.Connecting("A")
                        else -> HidLifecycleState.Registered
                    }
                    val snapshot = sessionSnapshot(service, lifecycle, true,
                        if (phase == SessionPhase.CONNECTED) "A" else null, null, false, phase == SessionPhase.CHECKING_LINK)
                    Surface {
                        if (help) {
                            dev.arnv.bluke.HelpContent(HomeUiState(bluetoothState = service, registered = false,
                                hidLifecycleState = lifecycle), true, {}) {}
                        } else if (service.blocksInputLaunch()) {
                            ProfileNotSupportedScreen(service, {}, { settings++ }, {})
                        } else Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            StatusHeaderCard(service, lifecycle, scanning, { scanning = !scanning }, {}, snapshot)
                            connectionGuide(snapshot, stalled)?.let {
                                ConnectionGuideCard(it, { settings++ }, {}, { phase = SessionPhase.READY })
                            }
                        }
                    }
                }
            }
        }
        for ((name, state) in listOf(
            "off" to BluetoothState.BluetoothOff,
            "unsupported" to BluetoothState.Unsupported,
            "profile" to BluetoothState.ProfileNotSupported,
            "initializing" to BluetoothState.InitializingCapabilities,
            "capabilities" to BluetoothState.CheckingCapabilities,
        )) {
            ui.runOnIdle { phase = SessionPhase.BLOCKED; blocker = state }
            capture("$profile-$name")
        }
        ui.runOnIdle { blocker = BluetoothState.PermissionRequired }
        for (next in SessionPhase.entries) {
            if (next in listOf(SessionPhase.BUSY, SessionPhase.CHECKING_LINK, SessionPhase.STARTING)) {
                ui.runOnIdle { phase = next; stalled = false }
                capture("$profile-${next.name.lowercase()}-early")
                ui.runOnIdle { stalled = true }
            }
            ui.runOnIdle { phase = next }
            if (next == SessionPhase.READY) ui.onNodeWithText(app.getString(R.string.ui_ready)).assertIsDisplayed()
            if (next == SessionPhase.CONNECTED) ui.onNodeWithText("Laptop").assertIsDisplayed()
            capture("$profile-${next.name.lowercase()}")
        }
        ui.runOnIdle { failure = HidFailure.LINK_DROPPED }
        capture("$profile-dropped")
        ui.onNodeWithText(app.getString(R.string.ui_bt_settings)).performScrollTo().assertIsDisplayed().activate()
        ui.runOnIdle { check(settings == 1) }
        ui.onNodeWithContentDescription(app.getString(R.string.ui_dismiss)).performScrollTo().activate()
        ui.onNodeWithText(app.getString(R.string.ui_scan)).activate()
        capture("$profile-scanning")
        ui.runOnIdle { phase = SessionPhase.CONNECTED }
        ui.onNodeWithText(app.getString(R.string.ui_connected)).assertIsDisplayed()
        capture("$profile-connected-scanning")
        ui.onNodeWithText(app.getString(R.string.ui_stop)).activate()
        ui.onNodeWithText(app.getString(R.string.ui_scan)).assertIsEnabled()
        ui.runOnIdle { phase = SessionPhase.RECOVER; help = true }
        capture("$profile-help-recovery")
    }

    @Test @Config(qualifiers = "en-rUS-w800dp-h360dp-land-mdpi")
    fun inputLayouts() {
        prefs.edit().putBoolean("dynamic_color", false).commit()
        var geometry by mutableStateOf<KeyboardGeometry?>(KeyboardGeometry.entries.first())
        val manager = BluetoothKeyboardManager(app)
        try {
            ui.setContent {
                MyApplicationTheme {
                    Surface(Modifier.fillMaxSize()) {
                        val layout = geometry
                        if (layout != null) KeyboardView(layout, KeyboardThemeCatalog.defaultTheme,
                            activePressedKeys = emptyList(), isConnected = true, isCapsLockActive = false,
                            isNumLockActive = true, isScrollLockActive = false, onKeyPressChange = { _, _ -> })
                        else GamepadView(manager, {}, InputMode.GAMEPAD.id, {}, prefs, SolidColor(Color.Black))
                    }
                }
            }
            for (layout in KeyboardGeometry.entries) {
                ui.runOnIdle { geometry = layout }
                capture("keys-${layout.name.lowercase()}")
            }
            ui.runOnIdle { geometry = null }
            capture("gamepad")
            ui.onNodeWithTag("vibration_gamepad_toggle").activate()
            capture("gamepad-vibration-off")
        } finally {
            manager.close()
        }
    }
}
