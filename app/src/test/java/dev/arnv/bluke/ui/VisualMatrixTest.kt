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

    private fun capture(name: String) {
        ui.waitForIdle()
        ui.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png")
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
        ui.onNodeWithTag("apple_key_row_btn").performScrollTo().performClick()
        ui.onNodeWithTag("apple_key_row_btn").assertDoesNotExist()
        ui.onAllNodes(isDialog()).onFirst().captureRoboImage(filePath = "src/test/screenshots/apple-keys.png")
        check(saved == null)
        ui.onNodeWithTag("save_key_rows_btn").performClick()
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
            val showKeyboard = ui.onNodeWithContentDescription(app.getString(R.string.ui_show_keyboard))
            showKeyboard.assertIsDisplayed()
            check(showKeyboard.fetchSemanticsNode().boundsInRoot.right <= 312f)
            capture("phone-keyboard-offline")
            ui.runOnIdle { connected = true }
            ui.onNodeWithText("Cmd+V").assertIsDisplayed().performClick()
            ui.onAllNodesWithText("Cmd+V").assertCountEquals(2)
            capture("phone-keyboard-command")
        } finally {
            sound.release()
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
                        if (service.blocksInputLaunch()) {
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
        ui.onNodeWithText(app.getString(R.string.ui_bt_settings)).performScrollTo().assertIsDisplayed().performClick()
        ui.runOnIdle { check(settings == 1) }
        ui.onNodeWithContentDescription(app.getString(R.string.ui_dismiss)).performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.ui_scan)).performClick()
        capture("$profile-scanning")
        ui.runOnIdle { phase = SessionPhase.CONNECTED }
        capture("$profile-connected-scanning")
        ui.onNodeWithText(app.getString(R.string.ui_stop)).performClick()
        ui.onNodeWithText(app.getString(R.string.ui_scan)).assertIsEnabled()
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
