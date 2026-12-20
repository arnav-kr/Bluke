package dev.arnv.bluke

import android.content.Context
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.arnv.bluke.sound.KeyboardSoundSynthesizer
import dev.arnv.bluke.ui.*
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneTypingJourneyTest {
    @get:Rule val ui = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext

    // Optional local emulator inspection. CI asserts behavior without relying on a particular IME.
    private fun inspect(stage: String) {
        if (InstrumentationRegistry.getArguments().getString("inspectIme") != "true") return
        ui.waitForIdle()
        android.os.SystemClock.sleep(900)
        ui.waitForIdle()
        if (stage == "live" || stage == "return") {
            ui.waitUntil(6_000) {
                ui.onAllNodesWithText(app.getString(R.string.ui_show_keyboard)).fetchSemanticsNodes().isEmpty()
            }
        }
        val screen = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            app.openFileOutput("qa-$stage.png", Context.MODE_PRIVATE).use {
                check(screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { screen.recycle() }
    }

    @Test fun holdShortcutUntilReleaseOrCancellation() {
        check(Build.HARDWARE in setOf("ranchu", "goldfish") || Build.FINGERPRINT.contains("generic"))
        val prefs = app.getSharedPreferences("hold_journey", Context.MODE_PRIVATE)
        val events = mutableListOf<Pair<Int, Boolean>>()
        val sound = KeyboardSoundSynthesizer(app)
        var online by mutableStateOf(true)
        try {
            ui.setContent {
                MyApplicationTheme(darkTheme = true) {
                    PhoneKeyboardView(online, prefs, sound, InputMode.PHONE_KEYBOARD.id, {}, {},
                        { if (online) 7L else null }, { epoch, code, down ->
                            check(epoch == 7L)
                            events.add(code to down)
                            true
                        }, {})
                }
            }
            fun key(id: String) = ui.onNodeWithTag("phone_keyboard_key_$id")
            fun hold(id: String) {
                key(id).performScrollTo().performTouchInput { down(center) }
                ui.mainClock.advanceTimeBy(1200)
                ui.waitForIdle()
            }
            key("mod_ctrl").performClick()
            hold("super")
            ui.runOnIdle { check(events == listOf(224 to true, 227 to true)) { events.toString() } }
            key("super").performTouchInput { up() }
            ui.runOnIdle {
                check(events == listOf(224 to true, 227 to true, 227 to false, 224 to false)) { events.toString() }
                events.clear()
            }
            hold("backspace")
            ui.runOnIdle { check(events == listOf(42 to true)) }
            key("backspace").performTouchInput { cancel() }
            ui.runOnIdle {
                check(events == listOf(42 to true, 42 to false))
                events.clear()
            }
            hold("left")
            ui.runOnIdle { online = false }
            ui.waitForIdle()
            key("left").performTouchInput { up() }
            ui.runOnIdle {
                check(events == listOf(80 to true, 80 to false))
                events.clear()
                online = true
            }
            hold("backspace")
            ui.onNodeWithText(app.getString(R.string.ime_draft)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ui.onRoot().performTouchInput { up() }
            ui.runOnIdle { check(events == listOf(42 to true, 42 to false)) }
        } finally { sound.release() }
    }

    @Test fun editSwitchDisconnectAndRetry() {
        check(Build.HARDWARE in setOf("ranchu", "goldfish") || Build.FINGERPRINT.contains("generic"))
        val prefs = app.getSharedPreferences("typing_journey", Context.MODE_PRIVATE)
        val events = mutableListOf<Pair<Int, Boolean>>()
        val draft = PhoneDraft()
        var host by mutableStateOf<Long?>(1L)
        val manager = dev.arnv.bluke.bluetooth.BluetoothKeyboardManager(app)
        val sound = KeyboardSoundSynthesizer(app)
        try {
            ui.setContent {
                MyApplicationTheme(darkTheme = true) {
                    key(host) {
                        PhoneKeyboardView(host != null, prefs, sound, InputMode.PHONE_KEYBOARD.id, {}, {},
                            { host }, { epoch, code, down ->
                                check(epoch == host)
                                events.add(code to down)
                                true
                            }, {}, draft, touchpad = {
                                CombinedPad(manager, prefs, embedded = true) {}
                            })
                    }
                }
            }
            fun tap(id: Int) = ui.onNodeWithText(app.getString(id)).performClick()
            // Compose interactions cache node IDs. Switching to Live disposes the editor.
            fun draftField() = ui.onNodeWithTag("phone_draft")
            if (InstrumentationRegistry.getArguments().getString("palettes") != null) {
                if (!prefs.getBoolean("ime_touchpad", false)) ui.onNodeWithTag("live_pad_toggle").performClick()
                ui.onNodeWithTag("pad_settings").assertIsDisplayed()
                if (InstrumentationRegistry.getArguments().getString("palettes") == "true") {
                    visitPalettes(app.getSharedPreferences("app_prefs", Context.MODE_PRIVATE), phone = true) {
                        inspect(it)
                    }
                } else inspect("live")
                ui.onNodeWithTag("pad_settings").performClick()
                ui.onNodeWithTag("pad_speed").assertIsDisplayed().performClick()
                repeat(6) {
                    for (tag in listOf("pad_scroll", "pad_click_layout", "pad_vibration", "pad_speed")) {
                        ui.onNodeWithTag(tag).performScrollTo().performTouchInput { click() }
                    }
                }
                inspect("pad-controls")
                ui.onNodeWithText(app.getString(R.string.ui_show_keyboard)).assertDoesNotExist()
                ui.onNodeWithTag("live_touchpad").performTouchInput { click(percentOffset(.95f, .8f)) }
                ui.onNodeWithTag("pad_speed").assertDoesNotExist()
                ui.onNodeWithText(app.getString(R.string.ui_show_keyboard)).assertDoesNotExist()
                return
            }
            inspect("live")
            tap(R.string.ime_draft)
            draftField().assertIsDisplayed().assertIsFocused().performTextInput("Hello")
            draftField().performTextInputSelection(androidx.compose.ui.text.TextRange(2))
            inspect("draft")
            tap(R.string.ime_live)
            draftField().assertDoesNotExist()
            inspect("return")
            tap(R.string.ime_draft)
            val field = draftField()
            val send = ui.onNodeWithText(app.getString(R.string.ime_send))
            field.assertIsDisplayed().assertIsFocused().assertTextContains("Hello")
            ui.runOnIdle {
                check(draft.value.selection.start == 2)
                host = null
            }
            send.assertIsNotEnabled()
            field.assertTextContains("Hello")
            inspect("offline")
            ui.runOnIdle {
                check(draft.value.selection.start == 2)
                check(events.isEmpty())
                host = 2L
            }
            field.performTextReplacement("ab")
            val inspectIme = InstrumentationRegistry.getArguments().getString("inspectIme") == "true"
            if (inspectIme) {
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                inspect("before-send")
            }
            val beforeSend = field.fetchSemanticsNode().boundsInRoot
            send.assertIsEnabled().performClick()
            ui.waitUntil(10_000) { draft.text.isEmpty() }
            val done = app.getString(R.string.ime_done)
            ui.onNodeWithText(done).assertExists()
            if (inspectIme) inspect("completed")
            check(field.fetchSemanticsNode().boundsInRoot == beforeSend) { "Send moved the draft" }
            ui.mainClock.advanceTimeBy(3000)
            ui.onNodeWithText(done).assertDoesNotExist()
            ui.runOnIdle {
                check(events == listOf(4 to true, 4 to false, 5 to true, 5 to false))
            }
            tap(R.string.ime_live)
            val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            ui.runOnIdle {
                events.clear()
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("test", "abc"))
            }
            ui.onNodeWithContentDescription(app.getString(R.string.ui_type_the_clipboard_on_the_host)).performClick()
            ui.waitUntil(10000) { events.size == 6 }
            ui.mainClock.advanceTimeBy(600)
            ui.onNodeWithTag("phone_keyboard_status_notice").assertDoesNotExist()
        } finally { manager.close(); sound.release() }
    }
}
