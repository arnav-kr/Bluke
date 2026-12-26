package dev.arnv.bluke.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.*
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h800dp-port-mdpi", sdk = [36])
class StoreCaptureTest {
    @get:Rule val ui = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    // Fictional receiver. Never use real paired devices or user input in store captures.
    private fun SemanticsNodeInteraction.activate() =
        performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    private fun capture(name: String) {
        // Capture settled controls rather than a frame of the pressed ripple.
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        ui.onRoot().captureRoboImage(filePath = "build/store/$name.png")
    }

    @Test @Config(qualifiers = "en-rUS-w768dp-h432dp-land-400dpi")
    fun phone() = captures(false)

    @Test @Config(qualifiers = "en-rUS-w1280dp-h720dp-land-hdpi")
    fun tablet() = captures(true)

    @Test @Config(qualifiers = "en-rUS-w360dp-h640dp-port-xxhdpi")
    fun draft() = phoneInput("ime")

    @Test @Config(qualifiers = "en-rUS-w400dp-h640dp-port-xxhdpi")
    fun cover() = phoneInput("cover")

    private fun phoneInput(name: String) {
        val manager = BluetoothKeyboardManager(app)
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        prefs.edit().putBoolean("ime_touchpad", false).commit()
        try {
            ui.setContent {
                MyApplicationTheme(darkTheme = false) {
                    PhoneKeyboardView(true, prefs, sound, InputMode.PHONE_KEYBOARD.id, {}, {}, { 1L }, { _, _, _ -> true }, {},
                        keyboardVisible = false, keyboardInsets = WindowInsets(bottom = 0.dp), touchpad = {
                            CombinedPad(manager, prefs, embedded = true) {}
                        })
                }
            }
            ui.onNodeWithTag("live_pad_toggle").activate()
            capture("$name-live")
            ui.onNodeWithText("Draft").activate()
            ui.onNodeWithTag("phone_draft").performTextInput("Can we meet at 4 instead? I’ll bring the slides.")
            capture("$name-draft")
        } finally { manager.close(); sound.release() }
    }

    @Test @Config(qualifiers = "en-rUS-w840dp-h840dp-port-xhdpi")
    fun square() = captures(true, "square")

    @Test @Config(qualifiers = "en-rUS-w960dp-h720dp-land-xhdpi")
    fun inner() = captures(true, "inner")

    @Test @Config(qualifiers = "en-rUS-w360dp-h640dp-port-xxhdpi")
    fun shortcuts() {
        ui.setContent { MyApplicationTheme { ShortcutScreen(ImeKeyBar.DEFAULT_ROWS, {}) {} } }
        ui.onNodeWithTag("phone_keyboard_key_esc").activate()
        capture("shortcuts")
    }

    @Test @Config(qualifiers = "en-rUS-w768dp-h432dp-land-400dpi")
    fun alternate() = captures(false, "alternate")

    private fun captures(tablet: Boolean, group: String = if (tablet) "tablet" else "phone") {
        val manager = BluetoothKeyboardManager(app)
        var page by mutableIntStateOf(0)

        val theme = if (group == "alternate") KeyboardThemeCatalog.builtIns.first() else KeyboardThemeCatalog.defaultTheme
        val brush = SolidColor(Color(theme.caseArgb))
        try {
            ui.setContent {
                MyApplicationTheme(forceDark = true) {
                    Surface(Modifier.fillMaxSize(), color = Color(0xff1f1f1f)) {
                        when (page) {
                            0 -> ControlPanes(null, tablet, case = brush, tablet = tablet,
                                toolbar = {
                                    DeckToolbar(manager, "Desktop", tablet, tablet, false, true, false, true, false,
                                        KeyboardGeometry.COMPACT_75, "Cherry MX Browns", theme, false,
                                        {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
                                }, upper = {}, keyboard = {
                                    KeyboardView(KeyboardGeometry.COMPACT_75, theme,
                                        activePressedKeys = emptyList(), isConnected = true, isCapsLockActive = false,
                                        isNumLockActive = true, isScrollLockActive = false, onKeyPressChange = { _, _ -> })
                                }, pad = { CombinedPad(manager, prefs) {} })
                            1 -> GamepadView(manager, {}, InputMode.GAMEPAD.id, {}, prefs, brush)
                            2 -> MediaPresentationView(manager, {}, InputMode.MEDIA_PRESENTATION.id, {}, prefs,
                                isConnected = false, postureOverride = MultimediaPosture.LANDSCAPE)
                            else -> TouchpadView(manager, {}, InputMode.TOUCHPAD.id, {}, prefs, brush)
                        }
                    }
                }
            }
            for (i in 0..3) {
                ui.runOnIdle { page = i }
                capture("$group-$i")
            }
            ui.onNodeWithTag("led_numpad_toggle").activate()
            capture("$group-4")
        } finally { manager.close() }
    }
}
