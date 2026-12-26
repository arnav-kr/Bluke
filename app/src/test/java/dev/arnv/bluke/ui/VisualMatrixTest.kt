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
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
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

    @Test fun releaseRules() {
        check(!shouldShowReleaseNotes(0, 11, false))
        check(shouldShowReleaseNotes(0, 11, true))
        check(shouldShowReleaseNotes(10, 11, true))
        check(!shouldShowReleaseNotes(11, 11, true))
        check(!shouldShowReleaseNotes(12, 11, true))
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h892dp-port-mdpi")
    fun offlineReleaseNotes() {
        var dismissed = false
        ui.setContent { MyApplicationTheme { Surface { ReleaseNotesContent(support = false) { dismissed = true } } } }
        capture("whats-new")
        ui.onNodeWithText(app.getString(R.string.ui_buy_me_a_coffee)).assertDoesNotExist()
        ui.onNodeWithText(app.getString(R.string.release_previous)).performScrollTo().activate()
        val previous = app.resources.getStringArray(R.array.release_archive).first().removePrefix("## ")
        ui.onNodeWithText(previous).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.release_previous)).performScrollTo().activate()
        ui.onNodeWithText(app.getString(R.string.release_details_label)).performScrollTo().activate()
        val detail = app.resources.getStringArray(R.array.release_details).first().removePrefix("### ")
        ui.onNodeWithText(detail).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.ui_got_it)).activate()
        ui.runOnIdle { check(dismissed) }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h892dp-port-mdpi")
    fun offlineReleaseNotesDirect() {
        ui.setContent { MyApplicationTheme { Surface { ReleaseNotesContent(support = true) {} } } }
        capture("whats-new-direct")
        ui.onNodeWithText(app.getString(R.string.ui_buy_me_a_coffee)).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.ui_got_it)).assertIsDisplayed()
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

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun onboardingPermissionFlow() = setupJourney(false)

    @Test @Config(qualifiers = "en-rUS-w800dp-h360dp-land-mdpi")
    fun onboardingCompactLandscape() = setupJourney(true)

    private fun setupJourney(dark: Boolean) {
        var allowed = false
        var requests = 0
        var completed = 0
        var result by mutableIntStateOf(0)
        val suffix = if (dark) "land" else "phone"
        ui.setContent {
            MyApplicationTheme(darkTheme = dark) {
                dev.arnv.bluke.OnboardingScreen({ completed++ }, { requests++; result++ }, { allowed },
                    { allowed = true; result++ }, result)
            }
        }
        fun tap(id: Int) = ui.onNodeWithText(app.getString(id)).activate()
        capture("welcome-$suffix")
        val themes = ui.onNodeWithContentDescription(app.getString(R.string.ui_keyboard_themes))
        themes.activate()
        ui.onNodeWithText(app.getString(R.string.intro_colors)).assertExists()
        capture("welcome-themes-$suffix")
        themes.activate()
        tap(R.string.ui_let_s_start)
        capture("access-$suffix")
        tap(R.string.ui_grant_permissions)
        ui.runOnIdle { check(requests == 1 && completed == 0) }
        tap(R.string.ui_open_settings)
        capture("granted-$suffix")
        tap(R.string.ui_continue)
        capture("pair-$suffix")
        ui.runOnIdle { allowed = false; result++ }
        ui.onNodeWithText(app.getString(R.string.ui_grant_permissions)).assertExists()
        tap(R.string.ui_open_settings)
        tap(R.string.ui_continue)
        tap(R.string.ui_let_s_go)
        ui.runOnIdle { check(completed == 1) }
    }

    @Test @Config(qualifiers = "en-rUS-w800dp-h360dp-land-mdpi")
    fun gamepadGuideLandscape() = checkGamepadGuide("landscape")

    @Test @Config(qualifiers = "fr-rFR-w800dp-h360dp-land-mdpi")
    fun frenchGuide() = checkGamepadGuide("fr")

    @Test @Config(qualifiers = "ja-rJP-w800dp-h360dp-land-mdpi")
    fun japaneseGuide() = checkGamepadGuide("ja")

    @Test @Config(qualifiers = "hi-rIN-w800dp-h360dp-land-mdpi")
    fun hindiGuide() = checkGamepadGuide("hi")

    @Test @Config(qualifiers = "it-rIT-w800dp-h360dp-land-mdpi")
    fun italianGuide() = checkGamepadGuide("it")

    @Test @Config(qualifiers = "de-rDE-w800dp-h360dp-land-mdpi")
    fun germanGuide() = checkGamepadGuide("de")

    private fun checkGamepadGuide(suffix: String) {
        var opened = false
        ui.setContent { MyApplicationTheme { Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            GamepadGuide({}, { opened = true })
        } } }
        capture("gamepad-guide-$suffix")
        ui.onNodeWithText(app.getString(R.string.ui_not_now)).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.ui_open_gamepad)).assertIsDisplayed().activate()
        ui.runOnIdle { check(opened) }
    }

    @Test @Config(qualifiers = "en-rUS-w800dp-h360dp-land-mdpi")
    fun longAccessoryInLandscape() {
        var devices by mutableStateOf(emptyList<dev.arnv.bluke.Accessory>())
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(devices, true, false, false,
                {}, {}, {}, hostName = "My computer")
        } }
        capture("passthrough-waiting")
        ui.onNodeWithText(app.getString(R.string.ui_home)).assertIsDisplayed().assertIsEnabled()
        ui.onNodeWithText(app.getString(R.string.ui_start)).assertDoesNotExist()
        ui.runOnIdle { devices = listOf(dev.arnv.bluke.Accessory(2,
            "Wireless gaming mouse with a very long product name and USB receiver", mouse = true)) }
        ui.onNodeWithText("Wireless gaming mouse with a very long product name and USB receiver").performScrollTo()
        capture("passthrough-landscape")
        ui.onNodeWithText(app.getString(R.string.ui_start)).assertIsEnabled().assertIsDisplayed()
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun multipleControllersRequireAnExplicitChoice() {
        for (phase in SessionPhase.entries) {
            check(SessionSnapshot(phase, "new").shouldReturnToDashboard("old") == (phase == SessionPhase.CONNECTED))
            check(!SessionSnapshot(phase, "old").shouldReturnToDashboard("old"))
            check(!SessionSnapshot(phase).shouldReturnToDashboard(null))
        }
        var disabled by mutableStateOf(emptySet<Int>())
        var selected by mutableStateOf("")
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(listOf(
                dev.arnv.bluke.Accessory(3, "One", pad = true),
                dev.arnv.bluke.Accessory(4, "Two", pad = true)), true, false, false,
                {}, {}, {}, hostName = "Desktop",
                switchHost = { selected = "Laptop" }, disabled = disabled,
                select = { id, _ -> disabled = setOf(id) })
        } }
        ui.onNodeWithText(app.getString(R.string.ui_start)).assertIsNotEnabled()
        ui.onNodeWithText("Two").activate()
        ui.onNodeWithText(app.getString(R.string.ui_start)).assertIsEnabled()
        ui.onNodeWithText(app.getString(R.string.ui_switch)).activate()
        ui.runOnIdle { check(selected == "Laptop") }
    }

    @Test @Config(qualifiers = "en-rUS-w800dp-h360dp-land-mdpi")
    fun gamepadQuickControls() {
        val manager = BluetoothKeyboardManager(app)
        try {
            ui.setContent { MyApplicationTheme {
                GamepadView(manager, {}, InputMode.GAMEPAD.id, {}, prefs, SolidColor(Color.Black))
            } }
            for (mode in listOf(GamepadDpadOutputMode.ANDROID, GamepadDpadOutputMode.WEB_BUTTONS,
                GamepadDpadOutputMode.NATIVE_HAT)) {
                ui.onNodeWithTag("dpad_output_mode_toggle").activate()
                ui.runOnIdle { check(prefs.getString(GAMEPAD_DPAD_MODE_PREFERENCE, null) == mode.preferenceValue) }
                ui.onNodeWithText(app.getString(mode.labelResource)).assertIsDisplayed()
            }
        } finally { manager.close() }
    }

    @Test fun liveAccessoryControls() {
        var compact by mutableStateOf(false)
        var options by mutableStateOf(dev.arnv.bluke.AccessoryOptions.Default)
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(listOf(dev.arnv.bluke.Accessory(7, "Controller",
                pad = true, analogTriggers = true)), true, true, false, {}, { error("left") }, { error("stopped") }, hostName = "Desktop",
                options = mapOf(7 to options), change = { _, value -> options = value },
                compact = compact, setCompact = { compact = it })
        } }
        ui.onNodeWithContentDescription(app.getString(R.string.ui_settings) + " · Controller").performScrollTo().performClick()
        ui.mainClock.advanceTimeBy(800)
        ui.onNodeWithText(app.getString(GamepadDpadOutputMode.WEB_BUTTONS.labelResource)).performScrollTo().activate()
        ui.onNodeWithText(app.getString(R.string.pad_compact)).performScrollTo().activate()
        ui.runOnIdle { check(compact && options.mode == GamepadDpadOutputMode.WEB_BUTTONS) }
        ui.onNodeWithText(app.getString(R.string.pass_digital)).assertDoesNotExist()
        capture("live-controller-settings")
        ui.onNodeWithContentDescription(app.getString(R.string.ui_back)).performClick()
        ui.onNodeWithText(app.getString(R.string.pad_compact)).assertDoesNotExist()
        ui.onNodeWithText(app.getString(R.string.ui_stop)).assertIsDisplayed()
        ui.onNodeWithText(app.getString(GamepadDpadOutputMode.WEB_BUTTONS.labelResource)).assertIsDisplayed()
    }

    @Test fun perAccessoryOptionsAndRemoval() {
        var devices by mutableStateOf(listOf(
            dev.arnv.bluke.Accessory(7, "Mouse A", mouse = true),
            dev.arnv.bluke.Accessory(8, "Mouse B", mouse = true),
            dev.arnv.bluke.Accessory(9, "Controller", pad = true)))
        val overrides = androidx.compose.runtime.mutableStateMapOf<Int, dev.arnv.bluke.AccessoryOptions>()
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(devices, true, false, false, {}, {}, {},
                options = overrides, change = { id, value -> overrides[id] = value })
        } }
        fun open(name: String) {
            ui.onNodeWithContentDescription(app.getString(R.string.ui_settings) + " · " + name).performClick()
            ui.mainClock.advanceTimeBy(1000)
        }
        open("Mouse A")
        ui.onNodeWithText(app.getString(R.string.pass_speed)).activate()
        ui.onNodeWithText("1.5×").activate()
        ui.runOnIdle { check(overrides[7]?.speed == 1.5f && overrides.size == 1) }
        open("Mouse B")
        ui.onNodeWithText(app.getString(R.string.pass_original)).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.ui_start)).assertIsDisplayed()
        ui.runOnIdle { devices = devices.filterNot { it.id == 8 } }
        ui.mainClock.advanceTimeBy(1000)
        ui.onNodeWithText(app.getString(R.string.ui_start)).assertIsDisplayed()
        open("Controller")
        ui.onNodeWithText(app.getString(R.string.ui_gamepad_mode)).assertIsDisplayed()
        for (label in listOf(R.string.pass_receiver, R.string.pass_gyro, R.string.pass_digital,
            R.string.ui_haptics_label, R.string.pass_media, R.string.pass_speed)) {
            ui.onNodeWithText(app.getString(label)).assertDoesNotExist()
        }
    }

    @Test fun relayScrubAndEntrance() {
        var launches = 0
        var origin: androidx.compose.ui.geometry.Offset? = null
        var timeline by mutableStateOf<RelayEntrance?>(null)
        val frame = mutableFloatStateOf(0f)
        ui.setContent { MyApplicationTheme {
            if (timeline == null) Surface(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.End) {
                    PassthroughAction { start -> origin = start; launches++ }
                }
            } else RelayScene(timeline) {
                dev.arnv.bluke.PassthroughPanel(listOf(dev.arnv.bluke.Accessory(1, "Keyboard")),
                    true, false, false, {}, {}, {}, hostName = "Desktop", test = {})
            }
        } }
        val slider = ui.onNodeWithTag("pass_slider")
        slider.performTouchInput { swipe(centerLeft, center, 240) }
        ui.mainClock.advanceTimeBy(900)
        ui.runOnIdle { check(launches == 0) }
        slider.performTouchInput { swipe(centerLeft, centerRight, 280) }
        ui.mainClock.advanceTimeBy(800)
        ui.runOnIdle {
            check(launches == 1)
            timeline = RelayEntrance(checkNotNull(origin), frame)
        }
        for (n in listOf(22, 50, 72, 100)) {
            ui.runOnIdle { frame.floatValue = n / 100f }
            capture("relay-motion-$n")
        }
    }

    @Test fun passthroughLocalCheckAndLauncher() {
        var testing by mutableStateOf(false)
        var launched by mutableStateOf(false)
        var signal by mutableStateOf<Pair<String, dev.arnv.bluke.ObservedInput>?>(null)
        ui.setContent { MyApplicationTheme {
            if (!launched) Surface(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.End) {
                    PassthroughAction { launched = true }
                }
            } else dev.arnv.bluke.PassthroughPanel(listOf(
                dev.arnv.bluke.Accessory(1, "Keyboard", keyboard = true, mouse = true),
                dev.arnv.bluke.Accessory(2, "Mouse", mouse = true)),
                false, false, false, {}, {}, { error("Local test must never forward") },
                testing = testing, test = { testing = it }, sample = signal,
                checkedInputs = if (signal == null) emptySet() else setOf(2))
        } }
        capture("pass-launcher")
        ui.onNodeWithText(app.getString(R.string.pass_short)).performClick()
        ui.mainClock.advanceTimeBy(800)
        capture("pass-composite")
        ui.onNodeWithText(app.getString(R.string.pass_check)).performClick()
        ui.onNodeWithText(app.getString(R.string.ui_start)).assertDoesNotExist()
        ui.runOnIdle { signal = "Mouse" to dev.arnv.bluke.ObservedInput.Pointer }
        capture("pass-test-mouse")
        ui.runOnIdle { signal = "Keyboard" to dev.arnv.bluke.ObservedInput.Media }
        ui.mainClock.advanceTimeBy(800)
        ui.onNodeWithText(app.getString(R.string.pass_knob)).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.ui_done)).performClick()
        ui.onNodeWithText(app.getString(R.string.ui_connect)).assertIsEnabled()
    }

    @Test fun multiDevicePreflight() {
        var checking by mutableStateOf(false)
        var verified by mutableStateOf(emptySet<Int>())
        var started = false
        val devices = listOf(dev.arnv.bluke.Accessory(1, "Keyboard"), dev.arnv.bluke.Accessory(2, "Mouse", mouse = true),
            dev.arnv.bluke.Accessory(3, "Gamepad", pad = true, analogTriggers = true))
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(devices, true, false, false, {}, {}, { started = true },
                hostName = "Desktop", testing = checking, test = { checking = it }, checkedInputs = verified)
        } }
        val start = ui.onNodeWithText(app.getString(R.string.ui_start))
        start.assertDoesNotExist()
        ui.onNodeWithText(app.getString(R.string.pass_check)).activate()
        ui.runOnIdle { verified = setOf(1, 3) }
        ui.onAllNodesWithContentDescription(app.getString(R.string.pass_seen)).assertCountEquals(2)
        capture("relay-multi-check")
        ui.onNodeWithText(app.getString(R.string.ui_done)).performScrollTo().activate()
        start.assertDoesNotExist()
        ui.runOnIdle { verified = setOf(1, 2, 3) }
        start.activate()
        ui.runOnIdle { check(started) }
    }

    @Test fun workingDeviceExposesCancelOnlyForCancellableAttempts() {
        var cancelled = 0
        var allowed by mutableStateOf(false)
        ui.setContent { MyApplicationTheme {
            DeviceRow("Laptop", "00:11:22:33:44:55", isConnected = false,
                bondState = android.bluetooth.BluetoothDevice.BOND_BONDING, isWorking = true,
                onCancel = if (allowed) ({ cancelled++ }) else null,
                onActionClick = { error("Cancel must not reconnect") })
        } }
        val cancel = ui.onNodeWithText(app.getString(R.string.ui_cancel))
        cancel.assertDoesNotExist()
        ui.runOnIdle { allowed = true }
        cancel.assertIsDisplayed().performClick()
        ui.runOnIdle { check(cancelled == 1) }
    }

    @Test fun accessoryOptionDisappearsWhenAndroidProvidesAnInput() {
        var clicked = 0
        var devices by mutableStateOf(emptyList<dev.arnv.bluke.Accessory>())
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(devices, true, false, false, {}, {}, {},
                hostName = "Laptop", connectAccessory = { clicked++ }, test = {})
        } }
        val action = ui.onNodeWithText(app.getString(R.string.pass_use_accessory))
        action.assertIsDisplayed().performClick()
        ui.runOnIdle {
            check(clicked == 1)
            devices = listOf(dev.arnv.bluke.Accessory(1, "Mouse", mouse = true))
        }
        action.assertDoesNotExist()
        ui.onNodeWithText(app.getString(R.string.pass_check)).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.ui_start)).assertDoesNotExist()
    }

    @Test fun passthroughUsesOneDestinationFlowForBothConnections() {
        var wireless by mutableStateOf(false)
        var connected by mutableStateOf(false)
        var subscriptions by mutableStateOf(setOf(1))
        var picked = 0
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(listOf(
                dev.arnv.bluke.Accessory(1, "Keyboard"),
                dev.arnv.bluke.Accessory(2, "Mouse", mouse = true),
                dev.arnv.bluke.Accessory(3, "Controller", pad = true)),
                connected, false, false, {}, {}, {}, wireless = wireless, switchHost = { picked++ },
                hostName = if (connected) "Laptop" else null, supports = { subscriptions.containsAll(it) })
        } }
        val start = ui.onNodeWithText(app.getString(R.string.ui_start))
        for (ble in listOf(false, true)) {
            ui.runOnIdle { wireless = ble; connected = false; subscriptions = setOf(1) }
            start.assertDoesNotExist()
            ui.onNodeWithText(app.getString(R.string.pass_choose_receiver)).assertIsDisplayed()
            ui.onNodeWithText(app.getString(R.string.pass_accessory)).assertDoesNotExist()
            ui.onNodeWithText(app.getString(R.string.ui_connect)).activate()
            ui.runOnIdle { connected = true }
            start.assertIsNotEnabled()
            ui.runOnIdle { subscriptions = setOf(1, 2, 3) }
            start.assertIsEnabled()
            if (ble) capture("relay-ready")
        }
        ui.runOnIdle { check(picked == 2) }
    }

    @Test fun partialReportWarningWaitsForAStableSetAndResetsOnNewAttempt() {
        var attempt by mutableStateOf(1L)
        var missing by mutableStateOf(listOf(2, 3, 4))
        ui.setContent {
            if (dev.arnv.bluke.settledInputs(attempt, missing))
                androidx.compose.material3.Text("partial")
        }
        val warning = ui.onNodeWithText("partial")
        ui.mainClock.advanceTimeBy(4000)
        warning.assertDoesNotExist()
        ui.runOnIdle { missing = listOf(4) }
        ui.waitForIdle()
        ui.mainClock.advanceTimeBy(2000)
        warning.assertDoesNotExist()
        ui.mainClock.advanceTimeBy(3500)
        warning.assertExists()
        ui.runOnIdle { attempt++ }
        warning.assertDoesNotExist()
    }

    @Test fun wirelessRelayAvailability() {
        var looping by mutableStateOf(false)
        var settings = 0
        var issue by mutableStateOf(RelayIssue.SETUP)
        var state by mutableStateOf(RelayStatus.Advertising)
        ui.setContent { MyApplicationTheme {
            androidx.compose.foundation.layout.Column {
                dev.arnv.bluke.RelayWaitingCard(state, issue, "Test phone", looping, {}, { settings++ })
            }
        } }
        ui.onNodeWithText(app.getString(R.string.pass_pair_named, "Test phone")).assertExists()
        capture("relay-pair")
        ui.runOnIdle { state = RelayStatus.AwaitingInput }
        ui.onNodeWithText(app.getString(R.string.pass_ble_wait_input)).assertExists()
        ui.mainClock.advanceTimeBy(16_000)
        ui.onNodeWithText(app.getString(R.string.pass_retry)).assertExists()
        capture("relay-wait-input")
        ui.onNodeWithText(app.getString(R.string.pass_retry)).assertIsDisplayed().activate()
        ui.onNodeWithText(app.getString(R.string.pass_retry)).assertDoesNotExist()
        ui.mainClock.advanceTimeBy(16_000)
        ui.onNodeWithText(app.getString(R.string.ble_phone_retry)).assertExists()
        ui.onNodeWithText(app.getString(R.string.ui_bt_settings)).assertIsDisplayed().activate()
        ui.runOnIdle { check(settings == 1); state = RelayStatus.Advertising }
        ui.onNodeWithText(app.getString(R.string.pass_pair_named, "Test phone")).assertExists()
        ui.mainClock.advanceTimeBy(16_000)
        ui.onNodeWithText(app.getString(R.string.pass_ble_slow)).assertExists()
        ui.runOnIdle { looping = true }
        ui.onNodeWithText(app.getString(R.string.ble_repeated_drop)).assertExists()
        ui.runOnIdle { looping = false }
        ui.runOnIdle { state = RelayStatus.Failed }
        ui.onNodeWithText(app.getString(R.string.pass_retry)).assertExists()
        for ((reason, message) in listOf(
            RelayIssue.RADIO to R.string.ui_bt_settings,
            RelayIssue.ACCESS to R.string.ui_open_settings,
            RelayIssue.DROPPED to R.string.pass_reconnect,
            RelayIssue.STALLED to R.string.ui_check_detail,
            RelayIssue.UNSUPPORTED to R.string.assist_unavailable
        )) {
            ui.runOnIdle { issue = reason }
            ui.onNodeWithText(app.getString(message)).assertExists()
        }
        ui.onNodeWithContentDescription(app.getString(R.string.pass_ble) + ", " + app.getString(R.string.pass_beta)).assertDoesNotExist()
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun passthroughMotion() {
        var source by mutableStateOf<dev.arnv.bluke.Accessory?>(null)
        var active by mutableStateOf(false)
        var pulse by mutableIntStateOf(0)
        var linked by mutableStateOf(false)
        var pending by mutableStateOf(false)
        var animate by mutableStateOf(true)
        ui.mainClock.autoAdvance = false
        try {
            ui.setContent {
                MyApplicationTheme(darkTheme = true) {
                    Surface {
                        dev.arnv.bluke.InputRoute(source, linked, active, pulse, animate, pending = pending)
                    }
                }
            }
            fun frame(name: String, ms: Long) {
                // Let the Android host consume the state mutation before sampling the animation clock.
                ui.mainClock.advanceTimeByFrame()
                ui.waitForIdle()
                ui.mainClock.advanceTimeBy(ms)
                ui.waitForIdle()
                ui.onRoot().captureRoboImage(filePath = "src/test/screenshots/route-$name.png")
            }
            frame("idle", 500)
            frame("host-preview", 1200)
            frame("preview", 1300)
            ui.runOnIdle { source = dev.arnv.bluke.Accessory(1, "Controller", pad = true) }
            frame("attached", 1300)
            ui.runOnIdle { pending = true }
            frame("pending", 460)
            ui.runOnIdle { pending = false; linked = true }
            frame("ready", 600)
            ui.runOnIdle { active = true }
            frame("morph", 112)
            frame("running", 800)
            frame("turned", 700)
            ui.runOnIdle { pulse++ }
            frame("input", 128)
            frame("output", 272)
            ui.runOnIdle { pulse++ }
            frame("overlap", 80)
            ui.runOnIdle { active = false }
            frame("settling", 96)
            frame("rest", 900)
            ui.runOnIdle { active = true }
            ui.runOnIdle { animate = false }
            frame("reduced", 700)
            ui.runOnIdle { active = false; source = null }
            frame("stopped", 700)
            frame("still", 2800)
        } finally { ui.mainClock.autoAdvance = true }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun passthroughThemeJourney() {
        var theme by mutableIntStateOf(0)
        var active by mutableStateOf(false)
        prefs.edit().putBoolean("dynamic_color", false).apply()
        ui.setContent {
            key(theme) {
                MyApplicationTheme(darkTheme = theme > 0) {
                    dev.arnv.bluke.PassthroughPanel(listOf(
                        dev.arnv.bluke.Accessory(1, "Keyboard", keyboard = true),
                        dev.arnv.bluke.Accessory(2, "Mouse", mouse = true)),
                        true, active, false, {}, {}, { active = !active }, hostName = "Office laptop")
                }
            }
        }
        for (mode in 0..2) {
            ui.runOnIdle {
                prefs.edit().putBoolean("high_contrast_mode", mode == 2).apply()
                theme = mode
            }
            capture("relay-theme-$mode-ready")
            ui.onNodeWithText(app.getString(R.string.ui_start)).activate()
            capture("relay-theme-$mode-active")
            ui.onNodeWithText(app.getString(R.string.ui_stop)).activate()
            ui.onNodeWithText(app.getString(R.string.ui_start)).assertIsEnabled()
        }
    }

    @Test @Config(qualifiers = "en-rUS-w640dp-h320dp-land-mdpi")
    fun longNoticeRemainsReadable() {
        val message = app.getString(R.string.apple_repair)
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f)) {
                MyApplicationTheme(darkTheme = true) {
                    val show = rememberReadNotice(R.string.apple_profile)
                    LaunchedEffect(Unit) { show(message) }
                }
            }
        }
        ui.mainClock.advanceTimeBy(6000)
        ui.onNodeWithText(message).assertIsDisplayed()
        ui.onNode(isDialog()).captureRoboImage(filePath = "src/test/screenshots/notice-large-text.png")
        ui.onNodeWithText(app.getString(R.string.ui_close)).assertIsDisplayed().activate()
        ui.onNodeWithText(message).assertDoesNotExist()
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun passthroughPowerAndHost() {
        var opened = 0
        var pick = 0
        var restricted by mutableStateOf(true)
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(emptyList(), false, false, false, {}, {}, {},
                powerRestricted = restricted, powerSettings = { opened++ }, switchHost = { pick++ })
        } }
        capture("passthrough-power")
        ui.onNodeWithText(app.getString(R.string.ui_connect)).activate()
        ui.onNodeWithText(app.getString(R.string.ui_open_settings)).activate()
        ui.runOnIdle { check(opened == 1 && pick == 1); restricted = false }
        ui.onNodeWithText(app.getString(R.string.pass_battery_title)).assertDoesNotExist()
        ui.runOnIdle { restricted = true }
        ui.onNodeWithText(app.getString(R.string.ui_not_now)).activate()
        ui.onNodeWithText(app.getString(R.string.pass_battery_title)).assertDoesNotExist()
    }

    @Test fun continuousInputStillPulses() {
        val gate = dev.arnv.bluke.RelayPulseGate()
        check((0L..1000L).filter { gate.accept(it) } == listOf(0L, 280L, 560L, 840L))
        gate.reset()
        check(gate.accept(1001L))
        check(!gate.accept(1002L))
        check(gate.accept(1003L, first = true))
        val info = app.packageManager.getActivityInfo(android.content.ComponentName(app, dev.arnv.bluke.PassthroughActivity::class.java), 0)
        val changes = android.content.pm.ActivityInfo.CONFIG_ORIENTATION or android.content.pm.ActivityInfo.CONFIG_SCREEN_SIZE
        check(info.configChanges and changes == changes)
    }

    @Test fun passthroughStates() {
        var active by mutableStateOf(false)
        var dim by mutableStateOf(false)
        ui.setContent { MyApplicationTheme {
            dev.arnv.bluke.PassthroughPanel(listOf(
                dev.arnv.bluke.Accessory(1, "USB keyboard"),
                dev.arnv.bluke.Accessory(2, "Wireless mouse", mouse = true),
                dev.arnv.bluke.Accessory(3, "Game controller", pad = true, motion = true, feedback = true, analogTriggers = true)), true,
                active, dim, { dim = false }, {}, { active = !active }, hostName = "Desktop")
        } }
        capture("passthrough-ready")
        fun setting(id: Int) = ui.onNodeWithText(app.getString(id))
        fun open(name: String) {
            ui.onNodeWithContentDescription(app.getString(R.string.ui_settings) + " · " + name).performClick()
            ui.mainClock.advanceTimeBy(1000)
            ui.waitForIdle()
        }
        fun back() {
            ui.onNodeWithContentDescription(app.getString(R.string.ui_back)).performClick()
            ui.mainClock.advanceTimeBy(1000)
            ui.waitForIdle()
        }
        setting(R.string.pass_speed).assertDoesNotExist()
        setting(R.string.pass_media).assertDoesNotExist()
        setting(R.string.pass_digital).assertDoesNotExist()
        open("Wireless mouse")
        setting(R.string.pass_speed).assertIsDisplayed()
        setting(R.string.ui_start).assertIsDisplayed()
        setting(R.string.pass_media).assertDoesNotExist()
        setting(R.string.pass_digital).assertDoesNotExist()
        capture("passthrough-mouse")
        back()
        open("USB keyboard")
        setting(R.string.pass_media).assertIsDisplayed()
        setting(R.string.ui_start).assertIsDisplayed()
        setting(R.string.pass_speed).assertDoesNotExist()
        back()
        open("Game controller")
        setting(R.string.pass_digital).assertIsDisplayed()
        setting(R.string.pass_gyro).assertIsDisplayed()
        setting(R.string.pass_media).assertDoesNotExist()
        setting(R.string.pass_speed).assertDoesNotExist()
        capture("passthrough-options")
        back()
        ui.onNodeWithText(app.getString(R.string.ui_start)).activate()
        capture("passthrough-active")
        ui.runOnIdle { dim = true }
        capture("passthrough-dim")
        setting(R.string.pass_active).assertDoesNotExist()
        setting(R.string.pass_wake).assertIsDisplayed()
        ui.onRoot().performTouchInput { click() }
        ui.onNodeWithText(app.getString(R.string.ui_stop)).activate()
        ui.runOnIdle { check(!active && !dim) }
    }

    @Test fun touchpadDropdownClosesAfterSelectionAndReselection() {
        var speed by androidx.compose.runtime.mutableIntStateOf(0)
        ui.setContent { MyApplicationTheme {
            SettingsCardGroup(items = listOf(dev.arnv.bluke.compactChoice(
                "Pointer speed", listOf("1×", "2×"), speed, { speed = it })))
        } }
        repeat(2) {
            ui.onNodeWithText("Pointer speed").activate()
            ui.mainClock.advanceTimeBy(500)
            val active = if (speed == 0) "1×" else "2×"
            ui.onNode(hasText(active) and hasAnyAncestor(isPopup())).assertIsSelected()
            ui.onNode(hasText("2×") and hasAnyAncestor(isPopup())).activate()
            ui.waitForIdle()
            ui.onNode(isPopup()).assertDoesNotExist()
            ui.runOnIdle { check(speed == 1) }
        }
    }

    @Test @Config(qualifiers = "en-rUS-w800dp-h360dp-land-mdpi")
    fun numpadKeepsConfiguredEdges() {
        val manager = BluetoothKeyboardManager(app)
        var sides by mutableStateOf(EdgeAppearance())
        var wheel = 0
        var pan = 0
        try {
            ui.setContent { MyApplicationTheme {
                TouchGestureLayer(manager, 1f, 1f, TrackpadButtonMode.TWO_BUTTONS, {}, true,
                    edges = ScrollEdges.BOTH, appearance = sides, sendPan = { pan += it.toInt() }) { b, x, y, v ->
                    check(b.toInt() == 0 && x.toInt() == 0 && y.toInt() == 0)
                    wheel += v.toInt()
                }
            } }
            for (right in listOf(false, true)) for (top in listOf(false, true)) {
                ui.runOnIdle { sides = EdgeAppearance(right, top); pan = 0; wheel = 0 }
                ui.onRoot().performTouchInput {
                    val v = androidx.compose.ui.geometry.Offset(if (right) width - 18f else 18f, center.y)
                    down(v); moveTo(v.copy(y = v.y - 54f)); up()
                    val h = androidx.compose.ui.geometry.Offset(center.x, if (top) 18f else height - 82f)
                    down(h); moveTo(h.copy(x = h.x + 45f)); up()
                }
                ui.runOnIdle { check(wheel == -6 && pan == 5) }
            }
        } finally { manager.close() }
    }

    @Test fun volumeKeyPage() {
        var scope by mutableStateOf(SideVolume.OFF)
        ui.setContent { MyApplicationTheme { dev.arnv.bluke.SideVolumePage(scope, { scope = it }, {}) } }
        for (option in SideVolume.entries) {
            val row = ui.onNodeWithText(app.getString(option.title))
            row.activate()
            row.assertIsSelected()
        }
        capture("volume-keys")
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
        val rows = listOf(R.string.ui_language, R.string.ui_look_feel, R.string.ui_behavior, R.string.ui_keyboard).map {
            ui.onNodeWithText(app.getString(it)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        check(rows.all { it.left == 16f && it.right == rows.first().right && it.height >= 72f })
        check(rows[1].top - rows[0].bottom == 4f)
        check(rows[3].top - rows[2].bottom == 4f)
        capture("settings-$profile")
        ui.onNodeWithText(app.getString(R.string.ui_keyboard)).activate()
        ui.runOnIdle { check(destination == R.string.ui_keyboard) }
    }

    @Test fun settingsMixedLight() = mixedSettings("light", false, false)
    @Test fun settingsMixedDark() = mixedSettings("dark", true, false)
    @Test fun settingsMixedBlack() = mixedSettings("black", true, true)

    private fun mixedSettings(profile: String, night: Boolean, black: Boolean) {
        prefs.edit().putBoolean("dynamic_color", false).putBoolean("high_contrast_mode", black)
            .putInt("theme_mode", if (night) 2 else 1).commit()
        val labels = listOf("Touchpad shortcuts", "Modifier keys", "Show touches", "Vibration")
        ui.setContent { MyApplicationTheme {
            Surface { SettingsCardGroup(items = listOf(
                SettingsItemData(labels[0], navigation = true, onClick = {}),
                dev.arnv.bluke.compactChoice(labels[1], listOf("Hold", "Auto-hold"), 0, {}),
                SettingsItemData(labels[2], checked = true, onCheckedChange = {}),
                SettingsItemData(labels[3], checked = false, onCheckedChange = {}),
            )) }
        } }
        capture("settings-mixed-$profile")
        val pixels = ui.onRoot().captureToImage().toPixelMap()
        val fills = labels.map {
            val row = ui.onNodeWithText(it).fetchSemanticsNode().boundsInRoot
            pixels[row.left.toInt() + 8, row.center.y.toInt()]
        }
        check(fills.distinct().size == 1 && fills.first().alpha == 1f) { "$profile row colors: $fills" }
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
        ui.onNodeWithText(app.getString(R.string.reverse_help)).assertDoesNotExist()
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

    @Test fun shortcutOnlyShowsActiveLayout() {
        var selected by mutableStateOf(KeyboardCharacterLayout.entries.first())
        ui.setContent { MyApplicationTheme { KeyboardLayoutSwitcherOverlay(true, selected) } }
        capture("layout-switch")
        for (layout in KeyboardCharacterLayout.entries.drop(1)) {
            ui.runOnIdle { selected = recentLayout(KeyboardCharacterLayout.US_QWERTY, layout.preferenceValue) }
            ui.onNodeWithText(layout.displayName).assertIsDisplayed()
            ui.onNodeWithText(KeyboardCharacterLayout.US_QWERTY.displayName).assertDoesNotExist()
            check(recentLayout(layout, "us_qwerty") == KeyboardCharacterLayout.US_QWERTY)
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
    fun scrollEdgeModesPreserveTheOtherAxis() {
        val manager = BluetoothKeyboardManager(app)
        var mode by mutableStateOf(ScrollEdges.BOTH)
        var look by mutableStateOf(EdgeAppearance())
        val pan = mutableListOf<Int>()
        val wheel = mutableListOf<Int>()
        var cursor = false
        try {
            ui.setContent {
                MyApplicationTheme {
                    Surface(Modifier.fillMaxSize()) {
                        TouchGestureLayer(manager, 1f, 1f, TrackpadButtonMode.TWO_BUTTONS, {}, false,
                            edges = mode, appearance = look, sendPan = { pan.add(it.toInt()) }) { b, x, y, v ->
                            check(b.toInt() == 0)
                            if (v.toInt() != 0) wheel.add(v.toInt())
                            if (x.toInt() != 0 || y.toInt() != 0) cursor = true
                        }
                    }
                }
            }
            for (style in EdgeStyle.entries) for (right in listOf(false, true)) for (top in listOf(false, true))
                for (choice in ScrollEdges.entries) {
                ui.runOnIdle { look = EdgeAppearance(right, top, style) }
                ui.runOnIdle { mode = choice }
                if (choice == ScrollEdges.BOTH && !top && !right) capture(if (style == EdgeStyle.FADE)
                    "scroll-both" else "scroll-${style.name.lowercase()}")
                for (horizontal in listOf(false, true)) {
                    ui.runOnIdle { cursor = false; pan.clear(); wheel.clear() }
                    ui.onRoot().performTouchInput {
                        val start = if (horizontal) androidx.compose.ui.geometry.Offset(center.x, if (top) 18f else height - 82f)
                            else androidx.compose.ui.geometry.Offset(if (right) width - 18f else 18f, (height - 64f) / 2)
                        down(start)
                        moveTo(start + androidx.compose.ui.geometry.Offset(if (right && !horizontal) -36f else 36f, if (top && horizontal) 54f else -54f))
                        up()
                    }
                    ui.runOnIdle {
                        check(pan == if (horizontal && choice.horizontal) listOf(4) else emptyList<Int>()) { "$choice $pan" }
                        check(wheel == if (!horizontal && choice.vertical) listOf(-6) else emptyList<Int>()) { "$choice $wheel" }
                        check(cursor == if (horizontal) !choice.horizontal else !choice.vertical)
                    }
                }
            }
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
            for (y in listOf(70f, 236f)) {
                ui.onRoot().performTouchInput {
                    down(androidx.compose.ui.geometry.Offset(18f, y))
                    moveTo(androidx.compose.ui.geometry.Offset(18f, y + 36f))
                    up()
                }
                ui.runOnIdle {
                    check(reports == listOf(listOf(0, 0, 0, 4))) { reports }
                    reports.clear()
                }
            }
            // The upper-left corner now belongs to the keypad toggle.
            ui.onRoot().performTouchInput {
                down(androidx.compose.ui.geometry.Offset(18f, 28f))
                moveTo(androidx.compose.ui.geometry.Offset(120f, 150f))
                up()
            }
            ui.runOnIdle { check(reports.isEmpty()) }
            for (y in listOf(276f, 284f)) {
                ui.onRoot().performTouchInput {
                    down(androidx.compose.ui.geometry.Offset(18f, y))
                    moveTo(androidx.compose.ui.geometry.Offset(120f, 150f))
                    up()
                }
                ui.runOnIdle {
                    check(reports.any { it[1] != 0 } && reports.all { it[3] == 0 && it[0] == 0 })
                    reports.clear()
                }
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

    @Test fun deckGeometryAndStorage() {
        val store = app.getSharedPreferences("deckCases", Context.MODE_PRIVATE)
        store.edit().clear().apply()
        for (base in CONSOLES) {
            val deck = ControllerDeck.new(base.id, base.name + " 2")
            check(deck.valid())
            check(deck.replace(null, DeckPart(0, 4, 4)) == null)
            check(deck.replace(4, DeckPart(4, 0, 0)) == null)
            check(deck.replace(null, DeckPart(12, 6, 4)) == null)
            for (turn in 0..3) {
                val diamond = deck.replace(FACE, DeckPart(FACE, 9, 1, 3, turn))!!
                val split = diamond.splitFace()
                check(split.valid() && split.parts.map { it.code }.containsAll((0..3).toList()))
                check(split.parts.single { it.code == base.faceTop.mappingId }.let { it.x to it.y } ==
                    listOf(10 to 1, 11 to 2, 10 to 3, 9 to 2)[turn])
            }
            for (code in deckParts) for (x in -1..COLS) for (y in -1..ROWS) {
                val part = DeckPart(code, x, y)
                val result = deck.replace(code, part) ?: continue
                check(x >= 0 && y >= 0 && x + part.span <= COLS && y + part.span <= ROWS && result.valid())
            }
            check(store.saveDeck(deck))
            store.edit().putBoolean(dev.arnv.bluke.EXPERIMENTS, false).apply()
            check(store.layoutsForPad().size == CONSOLES.size)
            check(store.activePad(store.layoutsForPad()).custom == null)
            store.edit().putBoolean(dev.arnv.bluke.EXPERIMENTS, true).apply()
            check(store.activePad(store.layoutsForPad()).custom == deck)
            check(!store.saveDeck(deck.copy(parts = emptyList())))
        }
        check(store.decks().size == CONSOLES.size)
        for (mode in dev.arnv.bluke.bluetooth.GamepadDpadOutputMode.entries) {
            for (held in 0..4095) {
                val mapped = GamepadBindings { if (it == 0) 17 else 0 }.report(held)
                val expected = if (held and 1 != 0) held or 16 else held
                check(mapped == expected)
                val report = dev.arnv.bluke.bluetooth.buildGamepadReport(mapped, 1, 0f, 0f, 0f, 0f, mode)
                if (mode == dev.arnv.bluke.bluetooth.GamepadDpadOutputMode.WEB_BUTTONS)
                    check((report[1].toInt() and 0xf0) == 0x10)
                else check(report[3].toInt() == 0)
            }
        }
        val active = store.decks().last()
        check(store.saveDeck(active, remove = true))
        check(store.activePad(store.layoutsForPad()).custom == null)
        store.edit().putString(DECKS, "[{}]").putString(ACTIVE_DECK, "stale").apply()
        check(store.layoutsForPad().size == CONSOLES.size && store.activePad(store.layoutsForPad()).custom == null)
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun deckEditAndSave() {
        val store = app.getSharedPreferences("editorCases", Context.MODE_PRIVATE)
        store.edit().clear().apply()
        val deck = ControllerDeck.new(CONSOLES.first().id, "Racing")
        var finished = false
        ui.setContent { MyApplicationTheme { DeckEditor(store, deck) { finished = true } } }
        capture("controller-deck-editor")
        ui.onNodeWithTag("add_16").activate()
        ui.onNodeWithTag("cell_6_2").activate()
        ui.onNodeWithTag("part_16").assertExists()
        ui.onNodeWithTag("part_23").activate()
        ui.onNodeWithText(app.getString(R.string.deck_split)).activate()
        ui.onNodeWithTag("part_0").activate()
        ui.onNodeWithTag("cell_5_3").activate()
        ui.onNodeWithContentDescription(app.getString(R.string.ui_resize)).activate()
        capture("controller-deck-split")
        check(store.decks().isEmpty())
        ui.onNodeWithTag("deck_save").activate()
        ui.runOnIdle {
            check(finished)
            check(store.decks().single().parts.single { it.code == 0 } == DeckPart(0, 5, 3, 2))
        }
    }

    @Test @Config(qualifiers = "en-rUS-w820dp-h412dp-land-mdpi")
    fun deckLiveCycle() {
        val manager = BluetoothKeyboardManager(app)
        val store = app.getSharedPreferences("liveDeck", Context.MODE_PRIVATE)
        store.edit().clear().putBoolean(dev.arnv.bluke.EXPERIMENTS, true).apply()
        val deck = ControllerDeck.new(CONSOLES.first().id, "Racing")
        check(store.saveDeck(deck))
        try {
            ui.setContent { MyApplicationTheme {
                GamepadView(manager, {}, InputMode.GAMEPAD.id, {}, store, SolidColor(Color.Black))
            } }
            capture("controller-deck-live")
            ui.onNodeWithTag("custom_pad_0").performTouchInput { down(center) }
            ui.onNodeWithTag("console_selector_pill").activate()
            ui.waitForIdle()
            ui.onNodeWithTag("custom_pad_0").assertDoesNotExist()
            ui.onRoot().performTouchInput { up() }
            repeat(CONSOLES.size) { ui.onNodeWithTag("console_selector_pill").activate() }
            ui.onNodeWithTag("custom_pad_0").assertIsDisplayed().assertIsNotSelected()
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun controllerLayoutsShareLogicalMappings() {
        val store = app.getSharedPreferences("layoutPreview", Context.MODE_PRIVATE)
        store.edit().clear().putString(CONSOLE_PREF, "playstation_5")
            .putInt(GamepadBindings.PREFIX + 0, 17).apply()
        var editing = false
        ui.setContent { MyApplicationTheme(forceDark = true) {
            Surface { dev.arnv.bluke.ControllerCustomization(store) { editing = true } }
        } }
        for (layout in CONSOLES) {
            ui.onNodeWithText(app.getString(R.string.ui_layout)).activate()
            ui.mainClock.advanceTimeBy(500)
            ui.onNode(hasText(layout.name) and hasAnyAncestor(isPopup())).activate()
            ui.waitForIdle()
            ui.onNode(isPopup()).assertDoesNotExist()
            ui.onNodeWithText(layout.name).assertIsDisplayed()
            ui.runOnIdle {
                check(store.console() == layout)
                check(GamepadBindings.load(store).report(1) == 17)
            }
            capture("controller-settings-${layout.id}")
        }
        ui.onNodeWithText(app.getString(R.string.controller_bindings)).activate()
        ui.runOnIdle { check(editing) }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun configureControllerChord() {
        val store = app.getSharedPreferences("mappingPreview", Context.MODE_PRIVATE)
        store.edit().clear().apply()
        ui.setContent { MyApplicationTheme { dev.arnv.bluke.ControllerBindingsPage(store) {} } }
        ui.onNodeWithText("Bottom button").activate()
        ui.onNodeWithText("Left bumper").activate()
        ui.onNodeWithContentDescription("A + LB").assertExists()
        capture("controller-chord")
        ui.onNodeWithText(app.getString(R.string.ui_save)).activate()
        ui.onNodeWithText("A + LB").assertExists()
        ui.runOnIdle { check(GamepadBindings.load(store).report(1) == 17) }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun controlCatalogSettings() {
        val store = app.getSharedPreferences("catalog", Context.MODE_PRIVATE)
        store.edit().putString(CONSOLE_PREF, "playstation_5").apply()
        val pad = store.console()
        val controls = pad.controls()
        ui.setContent {
            MyApplicationTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SettingsCardGroup(title = pad.name, items = controls.take(4).map { key ->
                            SettingsItemData(key.name(app.resources), icon = { PadBadge(key) })
                        })
                        PadChord(controls, 4095)
                        SettingsCardGroup(title = app.getString(R.string.ui_touchpad),
                            items = TrackpadButtonMode.entries.map { mode ->
                                SettingsItemData(app.getString(mode.displayName), icon = { ButtonModeMark(mode) })
                            })
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MouseButton.entries.forEach {
                                androidx.compose.material3.Icon(it.icon, app.getString(it.description))
                            }
                        }
                        KeyboardChord("mod_shift", "space")
                        GamepadHint(R.string.help_stick_click)
                    }
                }
            }
        }
        ui.onNodeWithText("Cross").assertIsDisplayed()
        ui.onNodeWithContentDescription("Left mouse button").assertIsDisplayed()
        ui.onNodeWithContentDescription("Right mouse button").assertIsDisplayed()
        capture("control-catalog")
    }

    @Test fun catalogUsesReportIdsAcrossConsoles() {
        val store = app.getSharedPreferences("catalog", Context.MODE_PRIVATE)
        store.edit().putString(CONSOLE_PREF, "missing").apply()
        check(store.console() == CONSOLES.first())
        for (console in CONSOLES) {
            store.edit().putString(CONSOLE_PREF, console.id).apply()
            val buttons = store.console().controls()
            val positions = app.resources.getStringArray(R.array.pad_positions)
            check(console.description(console.faceBottom, positions, app.resources) == "Bottom button")
            check(console.description(console.faceRight, positions, app.resources) == "Right button")
            check(buttons.map { it.mappingId } == (0 until GamepadBindings.COUNT).toList())
            check(buttons.map { it.name(app.resources) }.distinct().size == buttons.size)
            check(buttons[0].name(app.resources) == if (console.hasTouchpad) "Cross" else "A")
        }
        check(MouseButton.entries.map { it.mask } == listOf(1, 4, 2))
    }

    @Test fun idleSurfaceWaitsForLiftAndClosedSettings() {
        var dismissed = 0
        var settings by mutableStateOf(false)
        ui.setContent {
            Box(Modifier.fillMaxSize().padIdleTimeout(settings) { dismissed++ })
        }
        ui.mainClock.autoAdvance = false
        try {
            ui.onRoot().performTouchInput { down(center) }
            ui.mainClock.advanceTimeBy(7000)
            check(dismissed == 0)
            ui.onRoot().performTouchInput { up() }
            ui.runOnUiThread {
                settings = true
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            }
            ui.mainClock.advanceTimeByFrame()
            ui.mainClock.advanceTimeBy(7000)
            check(dismissed == 0)
            ui.runOnUiThread {
                settings = false
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            }
            ui.mainClock.advanceTimeByFrame()
            ui.mainClock.advanceTimeBy(3800)
            check(dismissed == 0)
            ui.mainClock.advanceTimeBy(500)
            check(dismissed == 1) { "Expected one idle dismissal, got $dismissed" }
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }

    @Test fun swipeFromPadButtonDoesNotPinOrType() {
        var opened = 0
        var toggled = 0
        ui.setContent { MyApplicationTheme { PhonePadSwitch(false, { toggled++ }, {}, { opened++ }) } }
        ui.onNodeWithTag("phone_pad_switch").performTouchInput {
            down(center)
            moveTo(center + androidx.compose.ui.geometry.Offset(0f, 52f * ui.density.density))
            up()
        }
        ui.runOnIdle { check(opened == 1 && toggled == 0) }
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
            capture("phone-pad-settings")
            ui.onNodeWithTag("pad_speed_next").assertIsDisplayed().activate()
            ui.onNodeWithTag("pad_speed_previous").assertIsDisplayed().activate()
            ui.onNodeWithTag("pad_speed").assertIsDisplayed().activate()
            ui.onNodeWithTag("pad_scroll").assertIsDisplayed().activate()
            ui.onNodeWithTag("pad_click_layout").activate()
            ui.onNodeWithTag("pad_click_layout").activate()
            check(prefs.getFloat("touchpad_sensitivity", -1f) == 1.25f)
            check(prefs.getFloat("touchpad_scroll_sensitivity", -1f) == 1.25f)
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

    @Test @Config(qualifiers = "en-rUS-w698dp-h393dp-land-mdpi")
    fun toolbarInset() = checkToolbar("inset")

    @Test @Config(qualifiers = "en-rUS-w731dp-h411dp-land-mdpi")
    fun toolbarEmulator() = checkToolbar("emulator")

    @Test @Config(qualifiers = "en-rUS-w731dp-h411dp-land-mdpi")
    fun toolbarPadGestures() {
        val manager = BluetoothKeyboardManager(app)
        val keys = mutableListOf<Pair<Int, Boolean>>()
        val pointer = mutableListOf<List<Int>>()
        val zoom = mutableListOf<Int>()
        val pulses = mutableListOf<Long>()
        val reports = mutableListOf<String>()
        val mods = PadModifiers(HeldKeyInput { code, down -> reports += "$code-$down" }, ModifierMode.ONCE)
        var mode by mutableStateOf(TrackpadButtonMode.THREE_BUTTONS)
        try {
            ui.setContent {
                MyApplicationTheme {
                    Surface(color = Color(0xFF101114)) {
                        TouchGestureLayer(manager, 1f, 1f, mode, { pulses.add(it) }, false, neutral = true,
                            edges = ScrollEdges.BOTH, appearance = EdgeAppearance(true, false), modifiers = mods,
                            sendPadKey = { key, down -> keys += key to down },
                            zoom = { zoom += it.toInt() }) { b, x, y, w ->
                            reports += "mouse-$b"
                            pointer += listOf(b.toInt(), x.toInt(), y.toInt(), w.toInt())
                        }
                    }
                }
            }
            ui.onNodeWithTag("led_numpad_toggle").activate()
            capture("toolbar-numpad")
            val seven = ui.onNodeWithTag("pad_key_7")
            ui.runOnIdle { pointer.clear(); pulses.clear() }
            seven.performTouchInput { click() }
            ui.runOnIdle {
                check(pulses == listOf(12L)) { pulses }
                pulses.clear()
                check(keys == listOf(0x5f to true, 0x5f to false)) { keys }
                check(pointer.isEmpty()) { pointer }
                keys.clear()
            }
            seven.performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(50f, 10f)); up() }
            ui.runOnIdle {
                check(pulses.isEmpty()) { pulses }
                check(keys.isEmpty() && pointer.any { it[1] > 0 }) { "$keys $pointer" }
                pointer.clear()
            }
            ui.onRoot().performTouchInput {
                val offset = androidx.compose.ui.geometry.Offset(60f, 0f)
                down(0, center - offset)
                down(1, center + offset)
                updatePointerTo(0, center - offset * 2f)
                updatePointerTo(1, center + offset * 2f)
                move()
                up(1); up(0)
            }
            ui.runOnIdle {
                check(keys.isEmpty() && zoom.isNotEmpty() && pointer.none { it.any { n -> n != 0 } }) { "$keys $zoom $pointer" }
            }
            ui.runOnIdle {
                reports.clear()
                mods.change(224, true)
                mods.change(224, false)
            }
            seven.performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(50f, 0f)); up() }
            ui.runOnIdle { check(mods.selected(224)); reports.clear() }
            ui.onNodeWithTag("mouse_1").performTouchInput { click() }
            ui.runOnIdle {
                check(reports == listOf("224-true", "mouse-1", "mouse-0", "224-false")) { reports }
                check(!mods.selected(224))
            }
            seven.performTouchInput { down(center) }
            ui.mainClock.advanceTimeBy(800)
            ui.onRoot().captureRoboImage(filePath = "src/test/screenshots/toolbar-numpad-held.png")
            seven.performTouchInput { up() }
            ui.mainClock.advanceTimeBy(200)
            for (layout in TrackpadButtonMode.entries) {
                ui.runOnIdle { mode = layout }
                ui.waitForIdle()
                val last = ui.onNodeWithTag("pad_key_0").fetchSemanticsNode().boundsInRoot
                if (layout != TrackpadButtonMode.CLICKPAD) {
                    val buttons = ui.onNodeWithTag("mouse_1").fetchSemanticsNode().boundsInRoot
                    check(last.bottom < buttons.top - 30)
                }
            }
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w731dp-h411dp-land-mdpi")
    fun toolbarMenuSelectsWithoutCycling() {
        val manager = BluetoothKeyboardManager(app)
        var cycles = 0
        var selected: KeyboardGeometry? = null
        prefs.edit().putBoolean(TOOLBAR_MENU, true).commit()
        try {
            ui.setContent { MyApplicationTheme { Surface(color = Color.Black) {
                DeckToolbar(manager, "", false, false, false, false, false, true, false,
                    KeyboardGeometry.CLASSIC_75, "Cherry MX Browns", KeyboardThemeCatalog.defaultTheme, false,
                    {}, {}, {}, {}, {}, { cycles++ }, {}, {}, {}, {}, {}, {}, selectGeometry = { selected = it })
            } } }
            val target = KeyboardGeometry.entries.first { it != KeyboardGeometry.CLASSIC_75 }
            ui.onNodeWithTag("deck_layout").activate()
            ui.mainClock.advanceTimeBy(600)
            ui.onNodeWithTag("toolbar_choices").assertIsDisplayed()
            ui.onNodeWithText(app.getString(target.labelRes)).performScrollTo().activate()
            ui.runOnIdle { check(selected == target && cycles == 0) }
            prefs.edit().putBoolean(TOOLBAR_MENU, false).commit()
            ui.onNodeWithTag("deck_layout").activate()
            ui.runOnIdle { check(cycles == 1) }
        } finally { prefs.edit().remove(TOOLBAR_MENU).commit(); manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w731dp-h411dp-land-mdpi")
    fun toolbarTemporaryKey() {
        for (geometry in KeyboardGeometry.entries) {
            val original = KeyboardLayouts.getLayout(geometry, KeyboardCharacterLayout.US_QWERTY).flatten()
            val keys = withTouchpadKey(original)
            check(keys.size == original.size + 1) { geometry }
            check(keys.single { it.legend == "Touchpad" }.x > keys.single { it.keyCode == KeyboardLayouts.KEY_SPACE }.x)
        }
        var summoned = 0
        val keys = mutableListOf<Pair<Int, Boolean>>()
        ui.setContent { MyApplicationTheme {
            KeyboardView(KeyboardGeometry.CLASSIC_75, KeyboardThemeCatalog.defaultTheme,
                activePressedKeys = emptyList(), isCapsLockActive = false, isNumLockActive = true,
                isScrollLockActive = false, summon = { summoned++ }) { key, down -> keys += key to down }
        } }
        capture("toolbar-touchpad-key")
        val button = ui.onNodeWithTag("key_Touchpad")
        button.performTouchInput { click() }
        ui.runOnIdle { check(summoned == 1 && keys.isEmpty()) }
        button.performTouchInput { down(center); cancel() }
        ui.runOnIdle { check(summoned == 1 && keys.isEmpty()) }
        ui.onRoot().performTouchInput { down(center) }
        ui.runOnIdle { check(keys.any { it.second }) }
        ui.onRoot().performTouchInput { up() }
        ui.runOnIdle { check(keys.count { it.second } * 2 == keys.size) }
    }

    @Test @Config(qualifiers = "en-rUS-w568dp-h320dp-land-mdpi")
    fun toolbarSwapKeepsBoundsAndOnlyOneActiveSurface() {
        var showing by mutableStateOf(false)
        ui.setContent {
            val pad = showing
            KeyboardSurface(pad, false) {
                Box(Modifier.fillMaxSize().testTag(if (pad) "pad" else "keys"))
            }
        }
        val bounds = ui.onRoot().fetchSemanticsNode().boundsInRoot
        for (next in listOf(true, false, true, false)) {
            ui.runOnIdle { showing = next }
            ui.waitForIdle()
            ui.onNodeWithTag(if (next) "pad" else "keys").assertExists()
            ui.onNodeWithTag(if (next) "keys" else "pad").assertDoesNotExist()
            check(ui.onRoot().fetchSemanticsNode().boundsInRoot == bounds)
        }
    }

    @Test fun play110TouchpadPreferences() {
        for (position in listOf("off", "left", "right")) {
            prefs.edit().clear().putString("touchpad_modifier_position", position)
                .putFloat("touchpad_sensitivity", 1.5f).putFloat("touchpad_scroll_sensitivity", .5f)
                .putBoolean("touchpad_vibration_enabled", false).commit()
            check(PadSlots.visible(prefs) == (position != "off"))
            val columns = PadSlots.load(prefs)
            check((columns.first() != PadSlots.blank) == (position == "left"))
            check((columns.last() != PadSlots.blank) == (position == "right"))
        }
        ui.setContent { check(rememberEdgeAppearance().style == EdgeStyle.FADE) }
        ui.waitForIdle()
    }

    @Test fun shortcutCornersFollowOccupiedSlots() {
        for (mask in 0 until (1 shl PadSlots.count)) {
            val slots = List(PadSlots.count) { i -> if (mask and (1 shl i) == 0) ImeKeyBar.GAP else "f${i+1}" }
            for (height in listOf(28, 39, 48, 52)) {
                val rail = padRail(slots, mask != 0, 48.dp, height.dp)
                check((rail.bottom > 0.dp) == (slots.last() != ImeKeyBar.GAP))
                check((rail.top > 0.dp) == (slots.first() != ImeKeyBar.GAP ||
                    (height + GroupGap.value + PadInset.value < 52 && slots[1] != ImeKeyBar.GAP)))
                check(padRail(slots, false, 48.dp, height.dp) == PadRail())
            }
        }
    }

    @Test @Config(qualifiers = "en-rUS-w568dp-h320dp-land-mdpi")
    fun toolbarSparseSides() {
        val manager = BluetoothKeyboardManager(app)
        try {
            val columns = listOf(listOf("mod_ctrl") + PadSlots.blank.drop(1),
                PadSlots.blank.take(4) + listOf("f2", "mod_shift"))
            prefs.edit().putString(PadSlots.preference, ImeKeyBar.serialize(columns))
                .putBoolean(PadSlots.visibility, true).putInt("touchpad_click_layout", 2).commit()
            ui.setContent { MyApplicationTheme { CombinedPad(manager, prefs, dismissOnIdle = {}) {} } }
            fun bounds(tag: String) = ui.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val right = bounds("pad_side_1_5")
            check(bounds("pad_settings").center.x > right.left)
            check(bounds("mouse_1").left == bounds("pad_side_0_0").left)
            check(bounds("mouse_2").right < right.left)
            capture("toolbar-sparse-sides")
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w568dp-h320dp-land-mdpi")
    fun toolbarCombinedSides() {
        val manager = BluetoothKeyboardManager(app)
        try {
            prefs.edit().putString(PadSlots.preference, ImeKeyBar.serialize(listOf(listOf("f3", "mod_shift", "mod_cmd", "mod_ctrl", "mod_alt", "mod_super"), PadSlots.defaults.first())))
                .putBoolean(PadSlots.visibility, true).putInt("touchpad_click_layout", 2).commit()
            ui.setContent { MyApplicationTheme { CombinedPad(manager, prefs, dismissOnIdle = {}) {} } }
            val settings = ui.onNodeWithTag("pad_settings")
            val right = ui.onNodeWithTag("pad_side_1_0").fetchSemanticsNode().boundsInRoot
            check(settings.fetchSemanticsNode().boundsInRoot.right <= right.left)
            ui.onNodeWithTag("pad_side_0_0").assertIsDisplayed()
            ui.onNodeWithTag("pad_side_0_5").assertIsDisplayed()
            capture("toolbar-combined-sides")
            settings.activate()
            ui.onNodeWithTag("embedded_side_keys").activate()
            ui.onNodeWithTag("pad_side_0_0").assertDoesNotExist()
            ui.runOnIdle { check(!PadSlots.visible(prefs) && PadSlots.load(prefs).last() == PadSlots.defaults.first() && PadSlots.load(prefs).first().first() == "f3") }
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w731dp-h411dp-land-mdpi")
    fun toolbarTemporaryNumberPad() {
        val manager = BluetoothKeyboardManager(app)
        try {
            ui.setContent { MyApplicationTheme {
                CombinedPad(manager, prefs, dismissOnIdle = {}) {}
            } }
            ui.onNodeWithTag("led_numpad_toggle").performClick()
            val back = ui.onNodeWithTag("pad_return").fetchSemanticsNode().boundsInRoot
            val top = ui.onNodeWithTag("pad_key_8").fetchSemanticsNode().boundsInRoot
            check(back.bottom < top.top)
            capture("toolbar-temporary-numpad")
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "de-rDE-w568dp-h320dp-land-mdpi")
    fun toolbarSmall() = checkToolbar("small")

    @Test @Config(qualifiers = "en-rUS-w915dp-h412dp-land-mdpi")
    fun toolbarLarge() = checkToolbar("large")

    @Test @Config(qualifiers = "en-rUS-w731dp-h411dp-land-mdpi")
    fun toolbarPadInsetsAndPages() {
        val manager = BluetoothKeyboardManager(app)
        var page by mutableStateOf<CyclePage?>(null)
        var sound by mutableStateOf("Cherry MX Browns")
        try {
            ui.setContent {
                MyApplicationTheme {
                    ControlPanes(null, false, tablet = false, toolbar = {
                        DeckToolbar(manager, "", false, false, true, false, false, true, false,
                            KeyboardGeometry.CLASSIC_75, sound,
                            KeyboardThemeCatalog.defaultTheme, false, {}, {}, {}, {}, {}, {},
                            { page = CyclePage(if (page == null) 2 else 3, 5) }, {}, {}, {}, {}, {}, soundPage = page)
                    }, keyboard = { CombinedPad(manager, prefs) {} }, pad = {})
                }
            }
            capture("toolbar-trackpad")
            val pad = ui.onNodeWithTag("keyboard_trackpad").fetchSemanticsNode().boundsInRoot
            val root = ui.onRoot().fetchSemanticsNode().boundsInRoot
            check(pad.left == 8f && pad.top == 46f && root.right - pad.right == 8f && root.bottom - pad.bottom == 8f)
            ui.onNodeWithContentDescription("Cherry MX Browns").activate()
            ui.mainClock.advanceTimeBy(300)
            ui.onNodeWithText("Cherry MX Browns  ·  2/5").assertDoesNotExist()
            ui.onNodeWithText("Cherry MX Browns").assertIsDisplayed()
            ui.runOnIdle {
                page = null
                sound = "An imported pack with a very long custom name that needs more space"
            }
            ui.onNodeWithContentDescription(sound).activate()
            ui.mainClock.advanceTimeBy(300)
            ui.onNodeWithText("$sound  ·  2/5").assertIsDisplayed()
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun richMenus() {
        ui.setContent { MyApplicationTheme(forceDark = true) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    MenuPanel(Modifier.width(218.dp)) {
                        KeyboardThemeCatalog.builtIns.take(5).forEachIndexed { index, theme ->
                            ToolbarOption(theme.name, index == 2, mark = { ThemeSample(theme) }) {}
                        }
                    }
                    MenuPanel(Modifier.width(218.dp)) {
                        InputMode.entries.forEach { mode ->
                            ToolbarOption(mode.displayName, mode == InputMode.TOUCHPAD, mark = { ModeMark(mode) }) {}
                        }
                    }
                    MenuPanel(Modifier.width(218.dp)) {
                        TrackpadButtonMode.entries.forEach { mode ->
                            ToolbarOption(mode.compactLabel(app.resources), mode == TrackpadButtonMode.THREE_BUTTONS,
                                mark = { ButtonModeMark(mode) }) {}
                        }
                    }
                }
            }
        } }
        capture("toolbar-rich-menus")
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun toolbarChoices() {
        ui.setContent { MyApplicationTheme(forceDark = true) {
            MenuPanel(Modifier.width(220.dp)) {
                KeyboardGeometry.entries.take(5).forEach {
                    ToolbarOption(app.getString(it.labelRes), it == KeyboardGeometry.CLASSIC_75) {}
                }
            }
        } }
        capture("toolbar-choices")
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun toolbarMenuInsets() {
        var selected by mutableStateOf(0)
        ui.setContent { MyApplicationTheme {
            MenuPanel(Modifier.testTag("panel")) {
                listOf("Clickpad", "2-Button L/R", "3-Button L/M/R").forEachIndexed { index, title ->
                    MenuChoice(title, index == selected, Modifier.testTag("option_$index")) { selected = index }
                }
            }
        } }
        for (index in 0..2) {
            ui.onNodeWithTag("option_$index").activate()
            capture("toolbar-selection-$index")
            fun rect(tag: String) = ui.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val panel = rect("panel")
            val item = rect("option_$index")
            val insets = buildList {
                add(item.left - panel.left)
                add(panel.right - item.right)
                if (index == 0) add(item.top - panel.top)
                if (index == 2) add(panel.bottom - item.bottom)
            }
            check(insets.all { it == 6f }) { insets }
        }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun toolbarSides() {
        val initial = listOf(PadSlots.blank, PadSlots.blank)
        var result = initial
        var layout by mutableStateOf(TrackpadButtonMode.TWO_BUTTONS)
        ui.setContent { MyApplicationTheme { ShortcutScreen(initial, {}, padLayout = layout) { result = it } } }
        capture("toolbar-side-editor")
        ui.onNodeWithTag("gap_1_5").activate()
        capture("toolbar-side-picker")
        ui.onNodeWithTag("pick_mod_ctrl").performScrollTo().activate()
        ui.onNodeWithTag("gap_0_0").activate()
        ui.onNodeWithTag("pick_f1").performScrollTo().activate()
        capture("toolbar-side-filled")
        val row = ui.onNodeWithTag("pad_preview_buttons").fetchSemanticsNode().boundsInRoot
        for (column in 0..1) for (index in 0 until PadSlots.count) {
            val prefix = if ((column == 0 && index == 0) || (column == 1 && index == 5)) "side" else "gap"
            val slot = ui.onNodeWithTag("${prefix}_${column}_$index").fetchSemanticsNode().boundsInRoot
            check(slot.width == slot.height && slot.height == row.height) { "$slot vs $row" }
        }
        for (tag in listOf("side_1_5", "gap_0_5")) {
            val side = ui.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            check(row.top == side.top && row.bottom == side.bottom) { "$row vs $side" }
        }
        val expected = mapOf(
            TrackpadButtonMode.TWO_BUTTONS to listOf(1, 2),
            TrackpadButtonMode.CLICKPAD to emptyList(),
            TrackpadButtonMode.THREE_BUTTONS to listOf(1, 4, 2),
        )
        for ((mode, masks) in expected) {
            ui.runOnIdle { layout = mode }
            if (mode != TrackpadButtonMode.TWO_BUTTONS) capture("toolbar-side-${mode.name.lowercase()}")
            if (masks.isEmpty()) ui.onNodeWithTag("pad_preview_buttons").assertDoesNotExist()
            for (absent in listOf(1, 4, 2) - masks) ui.onNodeWithTag("preview_mouse_$absent").assertDoesNotExist()
            val buttons = masks.map { ui.onNodeWithTag("preview_mouse_$it").fetchSemanticsNode().boundsInRoot }
            check(buttons.all { it.top == row.top && it.bottom == row.bottom })
            check(buttons.zipWithNext().all { (left, right) -> left.right < right.left })
        }
        ui.onNodeWithTag("save_key_rows_btn").activate()
        ui.runOnIdle {
            check(result.first().first() == "f1" && result.last().last() == "mod_ctrl") { result }
            val cleared = removeShortcut(result, KeySlot(0, 0), true)
            check(PadSlots.decode(ImeKeyBar.serialize(cleared)) == cleared && cleared[0] == PadSlots.blank)
            val moved = moveShortcut(cleared, KeySlot(1, 5), KeySlot(0, 3), true)
            check(moved[0][3] == "mod_ctrl" && moved[1] == PadSlots.blank)
        }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun toolbarEdgeLength() {
        var look by mutableStateOf(EdgeAppearance())
        ui.setContent { MyApplicationTheme {
            Surface { Column(Modifier.verticalScroll(rememberScrollState())) {
                dev.arnv.bluke.EdgeSettings(ScrollEdges.BOTH, look, {}) { look = it }
            } }
        } }
        ui.onNodeWithTag("vertical_length").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(40f) }
        ui.runOnIdle { check(look.verticalPercent == 40 && look.horizontalPercent == 90) }
        val pad = ui.onNodeWithTag("edge_preview")
        val bounds = pad.fetchSemanticsNode().boundsInRoot
        check(kotlin.math.abs(bounds.width / bounds.height - 16f / 9f) < .01f)
        check(bounds.bottom < ui.onNodeWithText(app.getString(R.string.edge_axes)).fetchSemanticsNode().boundsInRoot.top)
        capture("toolbar-scroll-preview")
        pad.performTouchInput { down(androidx.compose.ui.geometry.Offset(18f, center.y)); moveBy(androidx.compose.ui.geometry.Offset(0f, 16f)) }
        capture("toolbar-scroll-testing")
        pad.performTouchInput { up() }
        ui.runOnIdle { check(look == EdgeAppearance(verticalPercent = 40)) }
    }

    private fun checkToolbar(size: String) {
        val manager = BluetoothKeyboardManager(app)
        var mask by mutableStateOf(0)
        try {
            ui.setContent {
                MyApplicationTheme {
                    Surface(color = Color.Black) {
                        DeckToolbar(manager, "Workstation".repeat(10), false, false, false,
                            mask == 3, mask and 1 != 0, mask and 2 != 0, mask and 4 != 0,
                            KeyboardGeometry.CLASSIC_75, "Cherry MX Browns".repeat(10),
                            KeyboardThemeCatalog.defaultTheme, false, {}, {}, {}, {}, {}, {}, {}, {},
                            { mask = mask xor 1 }, { mask = mask xor 2 }, { mask = mask xor 4 }, {})
                    }
                }
            }
            capture("toolbar-$size")
            fun assertFits() {
                val mute = ui.onNodeWithTag("mute_toggle").fetchSemanticsNode().boundsInRoot
                val end = ui.onNodeWithContentDescription(app.getString(R.string.ui_settings)).fetchSemanticsNode().boundsInRoot
                check(mute.right < end.left)
                check(end.width >= 36 && end.right <= ui.onRoot().fetchSemanticsNode().boundsInRoot.right - 8)
            }
            assertFits()
            ui.onNodeWithText(app.getString(R.string.ui_scr)).assertDoesNotExist()
            if (size == "inset" || size == "emulator") {
                ui.onNodeWithText(app.getString(R.string.ui_keyboard)).assertIsDisplayed()
                ui.onNodeWithText(app.getString(KeyboardGeometry.CLASSIC_75.labelRes)).assertIsDisplayed()
            }
            for (id in listOf(R.string.ui_caps, R.string.ui_num)) {
                ui.onNodeWithText(app.getString(id)).activate()
            }
            ui.runOnIdle { check(mask == 3) }
            capture("toolbar-$size-on")
            assertFits()
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w1200dp-h800dp-land-mdpi")
    fun tabletDeckAndHinges() = checkDeck("deck")

    @Test @Config(qualifiers = "en-rUS-w800dp-h1280dp-port-mdpi")
    fun tabletPortraitDeck() = checkDeck("portrait-deck", true)

    private fun checkDeck(prefix: String, portrait: Boolean = false) {
        val manager = BluetoothKeyboardManager(app)
        var hinge by mutableStateOf<Hinge?>(null)
        var show by mutableStateOf(true)
        val presses = mutableListOf<Pair<Int, Boolean>>()
        try {
            ui.setContent {
                MyApplicationTheme {
                    Surface {
                        ControlPanes(hinge, show, tablet = true,
                            toolbar = {
                                DeckToolbar(manager, "Desktop", true, show, false, true, false, true, false,
                                    KeyboardGeometry.CLASSIC_75, "Brown", KeyboardThemeCatalog.defaultTheme, false,
                                    {}, { show = !show }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
                            },
                            upper = {
                                TabletopControls("Desktop", true, Color(KeyboardThemeCatalog.defaultTheme.accentStyle.backgroundArgb),
                                    manager::sendConsumerControl)
                            }, keyboard = {
                            KeyboardView(KeyboardGeometry.entries.first(), KeyboardThemeCatalog.defaultTheme,
                                activePressedKeys = emptyList(), isConnected = true, isCapsLockActive = false,
                                isNumLockActive = true, isScrollLockActive = false, onKeyPressChange = { key, down -> presses += key to down })
                        }, pad = { CombinedPad(manager, prefs) {} })
                    }
                }
            }
            val positions = if (portrait) listOf("flat" to null, "tabletop" to Hinge(false, 636, 644))
                else listOf("flat" to null, "book" to Hinge(true, 585, 615), "tabletop" to Hinge(false, 380, 420))
            for ((name, fold) in positions) {
                ui.runOnIdle { hinge = fold }
                capture("$prefix-$name")
                for ((legend, code) in mapOf("Fn" to KeyboardLayouts.KEY_FN, "a" to 4, "Enter" to KeyboardLayouts.KEY_ENTER,
                    "Win" to KeyboardLayouts.MOD_LWIN, "→" to KeyboardLayouts.KEY_RIGHT)) {
                    ui.runOnIdle { presses.clear() }
                    ui.onNodeWithContentDescription(legend).performTouchInput { down(center) }
                    ui.runOnIdle { check(presses == listOf(code to true)) { "Missing key-down for $legend" } }
                    ui.onNodeWithContentDescription(legend).performTouchInput { up() }
                    ui.runOnIdle { check(presses == listOf(code to true, code to false)) { "$name $legend: $presses" } }
                }
                if (fold == null && !portrait) {
                    ui.onNodeWithTag("pad_settings").activate()
                    for (control in listOf("pad_speed", "pad_scroll", "pad_click_layout", "pad_vibration"))
                        ui.onNodeWithTag(control).performScrollTo().assertIsDisplayed().activate()
                    ui.runOnIdle { check(prefs.clickLayout() == TrackpadButtonMode.TWO_BUTTONS) }
                    capture("deck-panel")
                    ui.onNodeWithTag("pad_settings").activate()
                    capture("deck-configured")
                }
                val keys = ui.onNodeWithTag("desk_keys").fetchSemanticsNode().boundsInRoot
                val pad = ui.onNodeWithTag("desk_pad").fetchSemanticsNode().boundsInRoot
                check(!keys.overlaps(pad))
                if (fold != null) check(if (fold.vertical) {
                    val caps = ui.onAllNodes(hasClickAction()).fetchSemanticsNodes()
                    check(caps.filter { it.boundsInRoot.overlaps(keys) }.none {
                        it.boundsInRoot.left < fold.end && it.boundsInRoot.right > fold.start
                    })
                    pad.left >= fold.end && keys.bottom <= pad.top
                }
                    else keys.top >= fold.end && pad.top >= keys.bottom && pad.width <= keys.width * .5f)
                if (fold?.vertical != true) check(pad.top >= keys.bottom && pad.width > pad.height)
            }
            ui.runOnIdle { show = false }
            ui.onNodeWithTag("desk_pad").assertDoesNotExist()
            val bounds = ui.onNodeWithTag("desk_keys").fetchSemanticsNode().boundsInRoot
            check(bounds.top >= checkNotNull(hinge).end)
            ui.runOnIdle { hinge = null }
            ui.onNodeWithTag("desk_pad").assertDoesNotExist()
        } finally { manager.close() }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun discoveryJourney() = pairingScreens("phone", false, 1f)

    @Test @Config(qualifiers = "de-rDE-w320dp-h800dp-port-mdpi")
    fun discoveryLargeType() = pairingScreens("compact", true, 1.45f)

    @Test @Config(qualifiers = "en-rUS-w800dp-h600dp-land-mdpi")
    fun discoveryTablet() = pairingScreens("tablet", true, 1f)

    @Test @Config(qualifiers = "en-rUS-w731dp-h411dp-land-mdpi")
    fun discoverySimultaneous() {
        var scanning by mutableStateOf(true)
        ui.setContent { MyApplicationTheme { Surface {
            Box(Modifier.padding(12.dp)) {
                DiscoveryPanel(if (scanning) PairingHint.SEARCH else PairingHint.VISIBLE, 0,
                    PhoneVisibility(PairingHint.VISIBLE, "sdk_gphone64_x86_64", 67, false, {}, {}),
                    { scanning = false }, {}, {}, scanning = scanning)
            }
        } } }
        capture("discovery-both")
        ui.onNodeWithText("1:07").assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.ui_stop)).activate()
        capture("discovery-visible-only")
        ui.onNodeWithText("1:07").assertIsDisplayed()
    }

    private fun pairingScreens(profile: String, dark: Boolean, scale: Float) {
        prefs.edit().putBoolean("dynamic_color", false).putBoolean("high_contrast_mode", dark).apply()
        var hint by mutableStateOf<PairingHint?>(PairingHint.FIRST)
        var revealed by mutableStateOf(false)
        var hidden by mutableIntStateOf(0)
        var help = 0
        var seconds by mutableIntStateOf(95)
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                MyApplicationTheme(darkTheme = dark) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            DiscoveryPanel(hint, hidden,
                                PhoneVisibility(hint, "My phone", seconds, false, { hint = PairingHint.VISIBLE }, {}),
                                { hint = PairingHint.SEARCH }, {
                                    revealed = !revealed
                                    hidden = if (revealed) 0 else 2
                                    hint = if (revealed) PairingHint.FOUND else PairingHint.FILTERED
                                }, { help++ }, revealed = if (revealed) 2 else 0)
                            if (hint == PairingHint.FOUND || hint == null) DeviceRow(
                                name = "Office laptop", address = "", showAddress = false,
                                isConnected = false, bondState = if (hint == null) android.bluetooth.BluetoothDevice.BOND_BONDED
                                else android.bluetooth.BluetoothDevice.BOND_NONE, onActionClick = {})
                        }
                    }
                }
            }
        }
        fun snap() = capture("discovery-$profile-" + (hint?.name?.lowercase() ?: "return"))
        snap()
        ui.onNodeWithText(app.getString(R.string.ui_scan)).activate()
        snap()
        ui.runOnIdle { hint = PairingHint.FILTERED; hidden = 2 }
        snap()
        ui.onNodeWithText(app.getString(R.string.reveal_hosts, 2)).activate()
        ui.onNodeWithText(app.getString(R.string.pair_action)).assertExists()
        snap()
        ui.onNodeWithContentDescription(app.getString(R.string.ui_more_options_for_s, app.getString(R.string.ui_bluetooth))).activate()
        ui.onNodeWithText(app.getString(R.string.hide_hosts, 2)).activate()
        ui.onNodeWithText(app.getString(R.string.reveal_hosts, 2)).assertExists()
        ui.runOnIdle { hint = PairingHint.EMPTY; hidden = 0 }
        snap()
        val more = app.getString(R.string.ui_more_options_for_s, app.getString(R.string.ui_bluetooth))
        ui.onNodeWithContentDescription(more).activate()
        ui.onNodeWithText(app.getString(R.string.ui_help)).activate()
        ui.runOnIdle { check(help == 1) }
        ui.onNodeWithText(app.getString(R.string.make_visible)).activate()
        snap()
        ui.onNodeWithText(app.getString(R.string.make_visible)).assertDoesNotExist()
        ui.onNodeWithContentDescription(app.getString(R.string.end_visibility)).activate()
        ui.onNodeWithText(app.getString(R.string.end_visibility_detail)).assertExists()
        ui.onNodeWithText(app.getString(R.string.ui_cancel)).activate()
        ui.onNodeWithContentDescription(app.getString(R.string.end_visibility)).assertExists()
        ui.runOnIdle { seconds = 0 }
        capture("discovery-$profile-extended")
        ui.onNodeWithText("0:00").assertDoesNotExist()
        ui.onNodeWithText(app.getString(R.string.visible_now)).assertIsDisplayed()
        ui.onNodeWithContentDescription(more).activate()
        ui.onNodeWithText(app.getString(R.string.ui_scan)).activate()
        ui.runOnIdle { check(hint == PairingHint.SEARCH) }
        for (state in listOf(PairingHint.EXPIRED, PairingHint.DENIED, PairingHint.ERROR, PairingHint.BONDED, null)) {
            ui.runOnIdle { hint = state }
            snap()
            ui.onNodeWithText(app.getString(R.string.ui_scan)).assertExists()
        }
        ui.onNodeWithText(app.getString(R.string.ui_connect)).assertExists()
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h915dp-port-mdpi")
    fun hubPhone() = fullHub("phone", false, 1f)

    @Test @Config(qualifiers = "de-rDE-w320dp-h800dp-port-mdpi")
    fun hubCompact() = fullHub("compact", true, 1.45f)

    @Test @Config(qualifiers = "en-rUS-w800dp-h480dp-land-mdpi")
    fun hubLandscape() = fullHub("landscape", true, 1f)

    private fun fullHub(profile: String, dark: Boolean, scale: Float) {
        prefs.edit().putBoolean("dynamic_color", false).apply()
        val manager = BluetoothKeyboardManager(app)
        val sound = dev.arnv.bluke.sound.KeyboardSoundSynthesizer(app)
        fun <T> emit(field: String, value: T) {
            org.robolectric.util.ReflectionHelpers.getField<kotlinx.coroutines.flow.MutableStateFlow<T>>(manager, field).value = value
        }
        try {
            emit("_serviceState", BluetoothState.ReadyDisconnected)
            emit("appRegistrationState", true)
            ui.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    MyApplicationTheme(darkTheme = dark) { HomeScreen(manager, sound) }
                }
            }
            capture("hub-$profile-first")
            val more = app.getString(R.string.ui_more_options_for_s, app.getString(R.string.ui_bluetooth))
            ui.onNodeWithText(app.getString(R.string.make_visible)).assertDoesNotExist()
            ui.onNodeWithText(app.getString(R.string.ui_scan)).assertIsDisplayed()
            ui.onNodeWithContentDescription(more).activate()
            ui.onNodeWithText(app.getString(R.string.make_visible)).assertIsDisplayed()
            ui.onNodeWithText(app.getString(R.string.ui_help)).assertIsDisplayed()
            emit("_scan", ScanProgress.SEARCHING)
            capture("hub-$profile-search")
            ui.onNodeWithText(app.getString(R.string.ui_stop)).assertIsDisplayed()
            emit("_scan", ScanProgress.COMPLETE)
            capture("hub-$profile-empty")
            val adapter = app.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter
            val laptop = adapter.getRemoteDevice("00:11:22:33:44:55")
            org.robolectric.Shadows.shadowOf(laptop).setName("Office laptop")
            emit("_scannedDevices", listOf(laptop))
            capture("hub-$profile-found")
            ui.onNodeWithText(app.getString(R.string.ui_scan)).assertIsDisplayed()
            emit("_scan", ScanProgress.IDLE)
            org.robolectric.Shadows.shadowOf(laptop).setBondState(android.bluetooth.BluetoothDevice.BOND_BONDED)
            emit("_bondedDevices", listOf(laptop))
            capture("hub-$profile-saved")
            ui.onNodeWithText(app.getString(R.string.ui_connect)).assertIsDisplayed()
            ui.onNodeWithText(app.getString(R.string.ui_ready)).assertIsDisplayed()
            ui.onNodeWithContentDescription(more).activate()
            ui.onNodeWithText(app.getString(R.string.make_visible)).assertIsDisplayed()
            emit("_connectionTargetAddress", laptop.address)
            capture("hub-$profile-connecting")
            ui.onNodeWithText(app.getString(R.string.assist_reconnecting)).assertExists()
            ui.onNodeWithText(app.getString(R.string.ui_waiting_pair_detail)).assertDoesNotExist()
            ui.onNodeWithText(app.getString(R.string.ui_connecting)).assertIsDisplayed()
            ui.onNodeWithContentDescription(more).assertDoesNotExist()
            emit("_connectionTargetAddress", null)
            emit("_connectedDevice", laptop)
            emit("_serviceState", BluetoothState.Connected("Office laptop"))
            emit("_lifecycleState", HidLifecycleState.Connected(laptop.address))
            capture("hub-$profile-active")
            ui.onNodeWithText(app.getString(R.string.ui_active_connection)).assertIsDisplayed()
            ui.onNodeWithContentDescription(more).activate()
            ui.onNodeWithText(app.getString(R.string.make_visible)).assertDoesNotExist()
            emit("_connectedDevice", null)
            emit("_serviceState", BluetoothState.ReadyDisconnected)
            emit("_lifecycleState", HidLifecycleState.Error(HidFailure.LINK_DROPPED))
            capture("hub-$profile-dropped")
            ui.onNodeWithText(app.getString(R.string.ui_active_connection)).assertDoesNotExist()
            emit("_serviceState", BluetoothState.BluetoothOff)
            capture("hub-$profile-off")
            ui.onNodeWithContentDescription(more).assertDoesNotExist()
            emit("_lifecycleState", HidLifecycleState.Registered)
            emit("_serviceState", BluetoothState.ReadyDisconnected)
            ui.waitForIdle()
            ui.onNodeWithText(app.getString(R.string.ui_connect)).assertIsDisplayed()
        } finally {
            manager.close()
            sound.release()
        }
    }

    @Test fun disconnectedToolbarOpensDevicesInsteadOfSendingInput() {
        val manager = BluetoothKeyboardManager(app)
        var connected by mutableStateOf(false)
        var opened = 0
        try {
            ui.setContent { MyApplicationTheme { Row { HostControl(manager, connected, "Laptop", { opened++ }) } } }
            ui.onNodeWithTag("open_devices").performClick()
            ui.runOnIdle { check(opened == 1); connected = true }
            ui.onNodeWithTag("open_devices").assertDoesNotExist()
            ui.onNodeWithText("Laptop").assertIsDisplayed()
        } finally { manager.close() }
    }

    @Test fun savedReceiverHelpFollowsTheTarget() {
        val adapter = app.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter
        val laptop = adapter.getRemoteDevice("00:11:22:33:44:77")
        var state by mutableStateOf(HomeUiState(bluetoothState = BluetoothState.ReadyDisconnected,
            registered = true, bondedDevices = listOf(laptop), connectionTargetAddress = laptop.address))
        ui.setContent {
            MyApplicationTheme(darkTheme = true) {
                dev.arnv.bluke.HelpContent(state, true, {}, checkLink = { LinkCheck.WAIT }) {}
            }
        }
        ui.onNodeWithText(app.getString(R.string.ui_reconnect)).assertExists()
        ui.onNodeWithTag("help_check").performScrollTo().activate()
        ui.onNodeWithTag("help_result").assertTextEquals(app.getString(R.string.assist_reconnecting))
        ui.onNodeWithText(app.getString(R.string.ui_waiting_pair_detail)).assertDoesNotExist()
        ui.runOnIdle { state = state.copy(connectionTargetAddress = "new", pairingTarget = "new") }
        ui.onNodeWithText(app.getString(R.string.ui_reconnect)).assertDoesNotExist()
        ui.onNodeWithTag("help_result").assertDoesNotExist()
        ui.onNodeWithText(app.getString(R.string.ui_waiting_pair_detail)).assertExists()
    }

    @Test fun savedReceiverReconnectFailure() {
        val snapshot = SessionSnapshot(SessionPhase.FAILED, failedHost = "A",
            failure = HidFailure.CONNECTION_REJECTED, recovery = LinkRecovery.REPEATED)
        ui.setContent {
            MyApplicationTheme(darkTheme = true) {
                Surface {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        StatusHeaderCard(BluetoothState.ReadyDisconnected,
                            HidLifecycleState.Error(HidFailure.CONNECTION_REJECTED, "A", LinkRecovery.REPEATED),
                            false, {}, {}, snapshot, options = {})
                        ConnectionGuideCard(connectionGuide(snapshot, false)!!, {}, {}, {})
                    }
                }
            }
        }
        val scan = ui.onNodeWithText(app.getString(R.string.ui_scan)).assertIsEnabled().fetchSemanticsNode()
        val ready = ui.onNodeWithText(app.getString(R.string.ui_ready)).fetchSemanticsNode()
        check(scan.boundsInRoot.left > ready.boundsInRoot.right)
        ui.onNodeWithText(app.getString(R.string.repeat_reconnect)).assertExists()
        capture("saved-receiver-retry")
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
        var startupFailure by mutableStateOf(HidFailure.REGISTRATION_TIMEOUT)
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
                        SessionPhase.RECOVER -> HidLifecycleState.Error(startupFailure)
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
            if (next == SessionPhase.FAILED) {
                ui.onNodeWithText(app.getString(R.string.ui_offline)).assertDoesNotExist()
                ui.onNodeWithText(app.getString(R.string.ui_ready_to_scan)).assertExists()
                ui.onNodeWithText(app.getString(R.string.ui_scan)).assertExists()
            }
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
        ui.runOnIdle { phase = SessionPhase.RECOVER; startupFailure = HidFailure.REGISTRATION_REJECTED }
        ui.onNodeWithText(app.getString(R.string.remote_busy)).assertExists()
        capture("$profile-other-remote")
        ui.runOnIdle { startupFailure = HidFailure.REGISTRATION_TIMEOUT; help = true }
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
            ui.onNodeWithContentDescription(app.getString(R.string.ui_settings)).activate()
            ui.runOnIdle {
                val intent = org.robolectric.Shadows.shadowOf(app as android.app.Application).nextStartedActivity
                check(intent?.component?.className == dev.arnv.bluke.ControllerSettingsActivity::class.java.name)
            }
        } finally {
            manager.close()
        }
    }
}
