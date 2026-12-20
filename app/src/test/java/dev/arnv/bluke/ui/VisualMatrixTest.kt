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

    @Test fun allAccentsAllowWhiteButtonText() {
        for (accent in AccentColors) check(1.05f / (accessibleAccent(accent).luminance() + 0.05f) >= 4.5f)
    }

    @Test fun appleShortcutRowIsStagedAndSavedOnce() {
        var saved: List<List<String>>? = null
        ui.setContent {
            MyApplicationTheme {
                ImeKeyBarEditorDialog(ImeKeyBar.DEFAULT_ROWS, {}, { saved = it })
            }
        }
        ui.onNodeWithTag("apple_key_row_btn").performScrollTo().activate()
        ui.onNodeWithTag("apple_key_row_btn").assertDoesNotExist()
        ui.onAllNodes(isDialog()).onFirst().captureRoboImage(filePath = "src/test/screenshots/apple-keys.png")
        check(saved == null)
        ui.onNodeWithTag("save_key_rows_btn").activate()
        ui.runOnIdle { check(saved == ImeKeyBar.DEFAULT_ROWS + listOf(ImeKeyBar.APPLE_ROW)) }
    }

    @Test @Config(qualifiers = "en-rUS-w320dp-h640dp-port-mdpi")
    fun phoneKeyboardWithAppleShortcuts() {
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        ImeKeyBar.save(prefs, ImeKeyBar.DEFAULT_ROWS + listOf(ImeKeyBar.APPLE_ROW))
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
            ui.onNodeWithText("Cmd+V").assertIsDisplayed().activate()
            ui.onAllNodesWithText("Cmd+V").assertCountEquals(2)
            capture("phone-keyboard-command")
        } finally {
            sound.release()
        }
    }

    @Test @Config(qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
    fun mediumPhone() = phoneProfile("medium", 316)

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
            if (visible) ui.onNodeWithText("Show keyboard").assertDoesNotExist()
            else ui.onNodeWithText("Show keyboard").assertIsDisplayed()
            capture("$profile-live")
            ui.onNodeWithText("Draft").activate()
            ui.onNodeWithTag("phone_draft").performTextInput("Meet me at six")
            val field = ui.onNodeWithTag("phone_draft").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val modes = ui.onNodeWithTag("phone_modes").fetchSemanticsNode().boundsInRoot
            val height = ui.onRoot().fetchSemanticsNode().boundsInRoot.height
            check(field.top - modes.bottom == 8f && height - keyboardHeight - field.bottom == 12f) {
                "Unexpected draft margins for $profile: $field / $modes / $height"
            }
            check(field.height >= 56f)
            capture("$profile-draft")
            ui.onNodeWithText("Live").performClick()
            ui.onNodeWithText("Draft").performClick()
            ui.onNodeWithTag("phone_draft").assertTextContains("Meet me at six")
        } finally { sound.release() }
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
        capture("help-off")
        ui.onNodeWithText(app.getString(R.string.ui_bt_settings)).activate()
        ui.runOnIdle {
            check(action == Fix.RADIO)
            state = HomeUiState(bluetoothState = BluetoothState.ReadyDisconnected, registered = true,
                hidLifecycleState = HidLifecycleState.Error(HidFailure.LINK_DROPPED))
        }
        capture("help-dropped")
        ui.onNodeWithText(app.getString(R.string.assist_next)).performScrollTo().activate()
        ui.onNodeWithText(app.getString(R.string.ui_scan_in_bluke_and_tap_the_host_name)).assertExists()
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
            capture("ime-ctrl-once")
            ui.onNodeWithTag("phone_keyboard_key_mod_ctrl").activate()
            capture("ime-ctrl-lock")
            ui.onNodeWithTag("phone_keyboard_key_mod_ctrl").activate()
            for (key in listOf("backspace", "home", "up", "end", "enter", "left", "down", "right"))
                ui.onNodeWithTag("phone_keyboard_key_$key").assertIsDisplayed().activate()
            ui.mainClock.advanceTimeBy(500)
            ui.runOnIdle { check(sent == listOf(42, 74, 82, 77, 40, 80, 81, 79)) }
            capture("ime-arrow-echo")
        } finally { sound.release() }
    }

    @Test fun chooseLayoutFromPopup() {
        var selected by mutableStateOf(KeyboardCharacterLayout.entries.first())
        ui.setContent {
            MyApplicationTheme { KeyboardLayoutSwitcherOverlay(true, selected, onSelect = { selected = it }) }
        }
        capture("layout-switch")
        for (layout in KeyboardCharacterLayout.entries) {
            ui.onNodeWithText(layout.displayName).performScrollTo().activate()
            ui.runOnIdle { check(selected == layout) }
        }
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
        } finally {
            manager.close()
        }
    }
}
