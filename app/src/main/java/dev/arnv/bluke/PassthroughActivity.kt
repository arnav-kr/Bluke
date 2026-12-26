package dev.arnv.bluke

import android.hardware.input.InputManager
import androidx.core.net.toUri
import android.os.Build
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import android.view.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.*
import dev.arnv.bluke.bluetooth.*
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.graphics.shapes.Morph
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.ui.*
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay

/** Window events stay foreground-only. Wireless relay leaves Android in the input host role. */
class PassthroughActivity : BlukeActivity(), InputManager.InputDeviceListener {
    private val wireless by lazy { manager.relay != null }
    private val preferences by lazy { getSharedPreferences("app_prefs", MODE_PRIVATE) }
    private var relayEnabled by mutableStateOf(false)
    private val relay get() = manager.relay
    private fun currentEpoch() = manager.inputEpoch()
    override fun onStart() {
        super.onStart()
        relay?.resume()
    }
    override fun onStop() {
        resumeTicket = null
        stopForwarding()
        super.onStop()
    }

    private val manager by lazy { (application as BlukeApplication).bluetoothKeyboardManager }
    private val inputs by lazy { getSystemService(InputManager::class.java) }
    private var available by mutableStateOf(listOf<InputDevice>())
    private var epoch by mutableStateOf<Long?>(null)
    private var groups by mutableStateOf(emptyMap<Int, InputGroup>())
    private var sources = emptySet<Int>()
    private var router = ForwardedInput()
    private val pointerTiming = PointerTiming("Android input")
    private val pointerPacer = PointerPacer()
    private val stickPacer by lazy { StickPacer(lifecycleScope) { android.os.SystemClock.uptimeMillis() } }
    private val pointerHandler = android.os.Handler.createAsync(android.os.Looper.getMainLooper())
    private val trailingMotion = Runnable { forward { flushMotion() } }

    private fun emitMotion(mask: Int, dx: Float, dy: Float) {
        router.mouse(mask, dx, dy, 0f, 0f, ::sendPointer)
    }

    private fun flushMotion() {
        pointerHandler.removeCallbacks(trailingMotion)
        pointerPacer.flush(android.os.SystemClock.uptimeMillis(), ::emitMotion)
    }
    private var dim by mutableStateOf(false)
    private var capture: View? = null
    private var originalBrightness = -1f

    private var disabled by mutableStateOf(emptySet<Int>())
    private val options = mutableStateMapOf<Int, AccessoryOptions>()
    private var sessionOptions = emptyMap<Int, AccessoryOptions>()
    private var controller by mutableStateOf(AccessoryOptions.Default)
    private var adjusting by mutableStateOf(false)
    private var mouseCaptured by mutableStateOf(false)
    private val positions = mutableMapOf<Int, MousePosition>()
    private var lastSource by mutableStateOf<Int?>(null)
    private var controllerSensors: SensorManager? = null
    private var motors = emptyList<android.os.Vibrator>()
    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor !== motionSensor) return
            epoch?.let { manager.forwardGyro(it, event.values) }
        }
        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }
    private var motionSensor: Sensor? = null

    private var burst by mutableIntStateOf(0)
    private val pulseGate = RelayPulseGate()
    private var lastIconAt = 0L
    private var testing by mutableStateOf(false)
    private val observed = mutableStateMapOf<Int, Set<ObservedInput>>()
    private fun checkedOwners() = groups.checkedOwners(observed)
    private var parts = emptyMap<Int, InputPart>()
    private var candidates = emptyList<InputDevice>()
    private var sample by mutableStateOf<Pair<String, ObservedInput>?>(null)
    private fun testInput(id: Int, kind: ObservedInput): Boolean {
        if (!testing) return false
        val part = parts[id] ?: return false
        val kinds = observed[id].orEmpty()
        if (kind !in kinds) {
            observed[id] = kinds + kind
            updateGroups()
        }
        val title = groups[id]?.title ?: part.name
        if (sample?.first != title || sample?.second != kind) sample = title to kind
        seen(id)
        return true
    }

    private fun test(enabled: Boolean) {
        if (epoch != null) return
        if (enabled) resumeTicket = null
        testing = enabled
        sample = null
        lastSource = null
    }

    private val mediaOwners = linkedMapOf<Pair<Int, Int>, ConsumerControl>()
    private fun seen(id: Int) {
        if (dim) return
        val now = android.os.SystemClock.uptimeMillis()
        val first = lastSource == null
        if (first || (id != lastSource && now - lastIconAt >= 500)) {
            lastIconAt = now
            lastSource = id
        }
        if (pulseGate.accept(now, first)) burst++
    }

    private fun refresh() {
        val previous = candidates
        candidates = inputs.inputDeviceIds.toList().mapNotNull { inputs.getInputDevice(it) }.filter {
            !it.isVirtual && !syntheticInput(it.name) &&
                (Build.VERSION.SDK_INT < 29 || it.isExternal || it.isMouse() || it.isPad())
        }
        observed.keys.retainAll(candidates.filter { current ->
            previous.any { it.id == current.id && it.descriptor == current.descriptor && captureStableSources(it.sources) == captureStableSources(current.sources) }
        }.map { it.id }.toSet())
        parts = candidates.associate { it.id to it.classify() }
        if (lastSource?.let { it !in parts } == true) { sample = null; lastSource = null }
        updateGroups()
    }

    private fun updateGroups() {
        val discovered = groupInputs(parts.values.map { it.observed(observed[it.id].orEmpty()) })
        val next = candidates.filter {
            it.id in discovered && (wireless || !manager.pairingHistory.apple || discovered[it.id]?.pad != true)
        }
        if (sources.any { groups[it] != discovered[it] }) stopForwarding()
        groups = discovered
        val retained = next.filter { device ->
            available.any { it.id == device.id && it.descriptor == device.descriptor && captureStableSources(it.sources) == captureStableSources(device.sources) }
        }.mapTo(mutableSetOf()) { it.id }
        if (!retained.containsAll(sources)) stopForwarding()
        options.keys.retainAll(retained)
        disabled = disabled.intersect(retained)
        available = next
    }

    override fun onInputDeviceAdded(deviceId: Int) = refresh()
    override fun onInputDeviceChanged(deviceId: Int) {
        refresh()
        if (deviceId in sources && available.none { it.id == deviceId }) stopForwarding()
    }
    override fun onInputDeviceRemoved(deviceId: Int) {
        if (deviceId in sources) stopForwarding()
        resumeTicket = null
        observed.remove(deviceId)
        options.remove(deviceId)
        disabled = disabled - deviceId
        refresh()
    }

    private var movingToRelay = false

    private fun openAccessoryConnection(
        target: BluetoothKeyboardManager.ForwardingTarget, automatic: Boolean, arrival: AccessoryArrival?
    ): Boolean {
        if (movingToRelay || isFinishing || epoch != null || testing || adjusting || resumeTicket != null ||
            available.isNotEmpty() || !hasWindowFocus() ||
            !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return false
        val app = application as BlukeApplication
        if (!app.prepareAccessory(manager, target, automatic, arrival)) return false
        movingToRelay = true
        stopService(android.content.Intent(this, BluetoothSessionService::class.java))
        // Both activities must bind to the new manager. Back still returns to the same Home.
        startActivities(arrayOf(
            android.content.Intent(this, MainActivity::class.java).addFlags(
                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK),
            android.content.Intent(this, PassthroughActivity::class.java)
        ))
        return true
    }

    private fun startForwarding(expectedEpoch: Long) {
        resumeTicket = null
        if (testing || !hasWindowFocus() || available.isEmpty() || epoch != null) return
        val target = manager.forwardingTarget()?.takeIf { it.epoch == expectedEpoch } ?: return
        val current = target.epoch
        router = ForwardedInput()
        val selected = available.filter { groups[it.id]?.owner !in disabled }
        val enabled = selected.mapNotNull { groups[it.id] }.distinctBy { it.owner }
        if (enabled.isEmpty() || enabled.count { it.pad } > 1) return
        if (!checkedOwners().containsAll(enabled.map { it.owner })) {
            test(true)
            return
        }
        if (!target.reports.containsAll(buildSet {
                if (enabled.any { it.keyboard }) add(1)
                if (enabled.any { it.mouse }) add(2)
                if (enabled.any { it.pad }) add(3)
            })) return
        sources = selected.map { it.id }.toSet()
        lastSource = null
        val pad = enabled.firstOrNull { it.pad }?.let { group -> selected.first { it.id == group.owner } }
        sessionOptions = selected.associate { it.id to (options[groups[it.id]?.owner] ?: AccessoryOptions.Default) }
        controller = pad?.let { sessionOptions[it.id] } ?: AccessoryOptions.Default
        configureFeedback(pad)
        originalBrightness = window.attributes.screenBrightness
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        epoch = current
    }

    private fun configureFeedback(pad: InputDevice?) {
        motionSensor = null
        runCatching { controllerSensors?.unregisterListener(listener) }
        controllerSensors = null
        motors.forEach { runCatching { it.cancel() } }
        motors = emptyList()
        if (Build.VERSION.SDK_INT >= 31 && pad != null) {
            if (controller.rumble) motors = pad.motors()
            if (controller.gyro) {
                controllerSensors = runCatching { pad.sensorManager }.getOrNull()
                motionSensor = pad.gyro()
                motionSensor?.let { runCatching { controllerSensors?.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) } }
            }
        }
    }

    private fun updateOptions(id: Int, value: AccessoryOptions) {
        val device = available.firstOrNull { it.id == id } ?: return
        if (id in disabled) return
        val current = epoch
        if (current == null) {
            options[id] = value
            return
        }
        if (currentEpoch() != current) return stopForwarding()
        if (id !in sources) return
        val members = sources.filter { groups[it]?.owner == id }
        val previous = sessionOptions[id] ?: return
        options[id] = value
        sessionOptions = sessionOptions + members.associateWith { value }
        if (previous.mediaKeys && !value.mediaKeys && mediaOwners.keys.removeAll { it.first in members }) {
            forward {
                val held = mediaOwners.values.lastOrNull()
                manager.sendConsumerControl(held)
            }
        }
        if (epoch != current || groups[id]?.pad != true) return
        controller = value
        if (previous.rumble != value.rumble || previous.gyro != value.gyro) configureFeedback(device)
        if (previous.mode != value.mode || previous.digital != value.digital) refreshPad()
    }

    private fun refreshPad() {
        router.updateDigitalTriggers(controller.digital || (!wireless && manager.compactGamepadEnabled))
        sendPad()
    }

    private fun stopForwarding(resume: Map<Int, String>? = null) {
        val current = epoch ?: return
        epoch = null
        pointerHandler.removeCallbacks(trailingMotion)
        pointerPacer.reset()
        stickPacer.cancel()
        sessionOptions = emptyMap()
        controller = AccessoryOptions.Default
        sources = emptySet()
        adjusting = false
        configureFeedback(null)
        positions.clear()
        mediaOwners.clear()
        mouseCaptured = false
        lastSource = null
        router = ForwardedInput()
        if (Build.VERSION.SDK_INT >= 30) capture?.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_NONE)
        capture?.releasePointerCapture()
        capture = null
        dim = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = originalBrightness }
        val next = manager.releaseForwardedInput(current)
        if (resume != null && next != null)
            resumeTicket = RelayResume(next, resume, android.os.SystemClock.elapsedRealtime())
    }

    // Android replaces the entire source mask on every request. Gaining mouse
    // capture must keep the joystick independent of display frames.
    private fun updateMotionDelivery() {
        if (Build.VERSION.SDK_INT < 30 || epoch == null) return
        var mask = InputDevice.SOURCE_CLASS_NONE
        if (mouseCaptured) mask = mask or InputDevice.SOURCE_CLASS_TRACKBALL
        if (!wireless && sources.any { groups[it]?.pad == true }) mask = mask or InputDevice.SOURCE_CLASS_JOYSTICK
        capture?.requestUnbufferedDispatch(mask)
    }

    override fun onPointerCaptureChanged(hasCapture: Boolean) {
        super.onPointerCaptureChanged(hasCapture)
        val wasCaptured = mouseCaptured
        mouseCaptured = hasCapture && epoch != null
        updateMotionDelivery()
        positions.clear()
        if (wasCaptured && !hasCapture && capture != null && epoch != null) {
            // Escape can release pointer capture without a window focus change.
            // Give the focus callback one frame before treating this as an explicit exit.
            if (!hasWindowFocus()) suspendForOverlay()
            else {
                val view = capture
                // Focus loss can follow the pointer-capture callback in the same frame.
                pointerHandler.postDelayed({
                    if (capture === view && !mouseCaptured && epoch != null) {
                        if (!hasWindowFocus()) suspendForOverlay() else stopForwarding()
                    }
                }, 50)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // Absolute coordinates belong to the old viewport. Keep the input epoch and held buttons.
        positions.clear()
    }

    private var resumeTicket: RelayResume? = null

    private fun selectedDevices() = available.filter { groups[it.id]?.owner !in disabled }
        .associate { it.id to it.descriptor }

    private fun suspendForOverlay() {
        if (epoch == null) return
        // The release advances the epoch. Only the new epoch may resume after an overlay.
        stopForwarding(selectedDevices().takeIf { it.keys == sources })
    }

    private fun resumeAfterOverlay() {
        val ticket = resumeTicket ?: return
        if (!hasWindowFocus() || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return
        resumeTicket = null
        if (!isFinishing && ticket.matches(currentEpoch(), selectedDevices(),
                android.os.SystemClock.elapsedRealtime())) startForwarding(ticket.epoch)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) suspendForOverlay() else resumeAfterOverlay()
    }

    private var restricted by mutableStateOf(false)

    private fun openPowerSettings() {
        val details = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:$packageName".toUri())
        runCatching { startActivity(details) }.onFailure {
            runCatching { startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) }
        }
    }

    override fun onResume() {
        super.onResume()
        relayEnabled = preferences.experimentsEnabled()
        restricted = getSystemService(android.app.ActivityManager::class.java)?.isBackgroundRestricted == true
        inputs.registerInputDeviceListener(this, null)
        refresh()
        window.decorView.post { resumeAfterOverlay() }
    }

    override fun onPause() {
        suspendForOverlay()
        inputs.unregisterInputDeviceListener(this)
        super.onPause()
    }

    @android.annotation.SuppressLint("MissingPermission")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        relayEnabled = preferences.experimentsEnabled()
        if (wireless && !relayEnabled) {
            finish()
            return
        }
        enableEdgeToEdge()
        val origin = if (savedInstanceState == null && intent.hasExtra("hub_x") &&
            android.animation.ValueAnimator.areAnimatorsEnabled()) androidx.compose.ui.geometry.Offset(
                intent.getFloatExtra("hub_x", 0f), intent.getFloatExtra("hub_y", 0f)) else null
        setContent {
            MyApplicationTheme {
                val active = epoch
                LaunchedEffect(active, wireless) {
                    if (active != null && !wireless) manager.connectedDevice.value?.address?.let {
                        manager.warmInputLink(it, active)
                    }
                }
                val pending = manager.hasPendingConnection.collectAsState().value
                LaunchedEffect(active, controller.rumble) {
                    if (active != null && controller.rumble) manager.motorPulses.collect { (session, pulse) ->
                        if (session == active && epoch == session && currentEpoch() == session) {
                            motors.forEachIndexed { index, motor ->
                                val level = if (motors.size == 1) maxOf(pulse.weak, pulse.strong)
                                    else if (index == 0) pulse.strong else pulse.weak
                                runCatching {
                                    if (level == 0 || pulse.durationMs == 0L) motor.cancel()
                                    else motor.vibrate(android.os.VibrationEffect.createOneShot(pulse.durationMs, level))
                                }
                            }
                        }
                    }
                }
                val target = manager.forwardingTargets.collectAsState(initial = null).value
                val host = target?.host
                val arrival by manager.recentAccessory.collectAsState()
                val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
                var confirm by remember(target) { mutableStateOf(false) }
                // Once the user takes control, dismissing the prompt must also veto the pending switch.
                var prompted by remember(target, arrival) { mutableStateOf(false) }
                var unavailable by remember(target) { mutableStateOf(false) }
                var requested by remember(target) { mutableStateOf(false) }
                val occupied = active != null || pending || testing || adjusting || available.isNotEmpty()
                val action = accessoryAction(wireless, occupied, host?.address, arrival,
                    android.os.SystemClock.elapsedRealtime(), host?.let { manager.pairingHistory.usedRelay(it.address) } == true,
                    (application as BlukeApplication).automaticAccessories,
                    relayEnabled = relayEnabled)
                LaunchedEffect(target, arrival, action, focused, confirm, requested, unavailable, prompted, relayEnabled) {
                    if (confirm) prompted = true
                    if (occupied || !relayEnabled) {
                        confirm = false
                        requested = false
                    } else if (focused && requested && target != null) {
                        requested = false
                        unavailable = !openAccessoryConnection(target, false, null)
                    } else if (focused && !confirm && !prompted && !unavailable && action == AccessoryAction.HANDOFF && target != null) {
                        // Give Android time to publish an input it can already use without switching.
                        delay(750)
                        openAccessoryConnection(target, true, arrival)
                    }
                }
                if (relayEnabled && confirm && target != null && !occupied) AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { RelayTitle() },
                    text = { Text(stringResource(R.string.pass_ble_confirm)) },
                    confirmButton = { TextButton({
                        confirm = false
                        requested = true
                    }) { Text(stringResource(R.string.ui_continue)) } },
                    dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.ui_cancel)) } })
                if (unavailable) AlertDialog(onDismissRequest = { unavailable = false },
                    text = { Text(stringResource(R.string.assist_unavailable)) },
                    confirmButton = { TextButton({ unavailable = false }) { Text(stringResource(android.R.string.ok)) } })
                val compactMouse = !wireless && manager.compactMouseState.collectAsState().value
                val compact = !wireless && manager.compactPadState.collectAsState().value
                BackHandler(active != null) { stopForwarding() }
                LaunchedEffect(active, target) {
                    if (active != null && active == epoch && currentEpoch() != active) stopForwarding()
                }
                LaunchedEffect(active, dim, adjusting) {
                    if (active != null) {
                        window.attributes = window.attributes.apply { screenBrightness = if (dim) .01f else originalBrightness }
                        if (!dim && !adjusting) { delay(25000); dim = true }
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    val wantsPointer = active != null && sources.any { groups[it]?.mouse == true }
                    if (active != null && (wantsPointer || (!wireless && sources.any { groups[it]?.pad == true }))) {
                        AndroidView(modifier = Modifier.size(1.dp), factory = { context ->
                            View(context).apply {
                                isFocusableInTouchMode = true
                                capture = this
                                setOnCapturedPointerListener { _, event -> mouse(event, true) }
                                post {
                                    if (active == epoch && isAttachedToWindow) {
                                        if (requestFocus()) {
                                            updateMotionDelivery()
                                            if (wantsPointer) runCatching { requestPointerCapture() }
                                        }
                                    }
                                }
                            }
                        })
                    }
                    val devices = remember(available, groups) {
                        available.mapNotNull { device ->
                            val group = groups[device.id]?.takeIf { it.owner == device.id } ?: return@mapNotNull null
                            val info = device.info(group)
                            if (wireless) info.copy(motion = false, feedback = false) else info
                        }
                    }
                    val name = remember(host) { host?.let { runCatching { it.name }.getOrNull().orEmpty().ifBlank { it.address } } }
                    val timeline = remember { androidx.compose.animation.core.Animatable(if (origin == null) 1f else 0f) }
                    val scene = remember { origin?.let { RelayEntrance(it, timeline.asState()) } }
                    LaunchedEffect(scene) {
                        if (scene != null) timeline.animateTo(1f, androidx.compose.animation.core.tween(
                            540, easing = androidx.compose.animation.core.LinearEasing))
                    }
                    RelayScene(scene) {
                    PassthroughPanel(if (active == null) devices else devices.filter { it.id in sources },
                        target != null && !pending, active != null, dim,
                        { pulseGate.reset(); dim = false }, {
                            when {
                                active != null -> stopForwarding()
                                else -> finish()
                            }
                        }, { if (active != null) stopForwarding() else target?.let { startForwarding(it.epoch) } },
                        hostIcon = remember(host, name) {
                            val type = dev.arnv.bluke.ui.classifyDevice(name, host)
                            if (type.isSupported && type != dev.arnv.bluke.ui.DeviceType.DEFAULT) type.icon
                            else Icons.Default.Devices
                        },
                        hostName = name, pending = pending,
                        connectAccessory = if (action != AccessoryAction.KEEP) ({ prompted = true; confirm = true }) else null,
                        powerRestricted = restricted, powerSettings = ::openPowerSettings,
                        switchHost = {
                            if (epoch == null) {
                                val pick = android.content.Intent(this@PassthroughActivity, PassthroughHostActivity::class.java)
                                    .putExtra(PassthroughHostActivity.PREVIOUS, manager.connectedDevice.value?.address)
                                startActivity(pick, android.app.ActivityOptions.makeCustomAnimation(this@PassthroughActivity,
                                    android.R.anim.fade_in, android.R.anim.fade_out).toBundle())
                            }
                        },
                        disabled = disabled, select = { id, on ->
                            if (!on) options.remove(id)
                            disabled = if (on) disabled - id else disabled + id
                        },
                        options = options, change = ::updateOptions, adjusting = { adjusting = it },
                        compactMouse = compactMouse, setCompactMouse = if (host == null || wireless || manager.pairingHistory.apple) null else { enabled ->
                            if (epoch == active && (active == null || currentEpoch() == active) &&
                                manager.setCompactMouse(host.address, enabled)) {
                                if (active != null && router.heldButtons != 0) forward {
                                    sendPointer(router.heldButtons.toByte(), 0, 0, 0, 0)
                                }
                            }
                        },
                        compact = compact, setCompact = if (host == null || wireless) null else { enabled ->
                            if (epoch == active && currentEpoch() == active && manager.setCompactGamepad(host.address, enabled)) {
                                if (active != null) refreshPad()
                            }
                        },
                        mouseCaptured = mouseCaptured, lastSource = lastSource?.let { groups[it]?.owner }, pulse = burst,
                        wireless = wireless, relayMapChanged = relay?.mapChanged == true,
                        testing = testing, test = ::test, sample = sample, checkedInputs = checkedOwners(),
                        supports = { ids -> target?.reports?.containsAll(ids) == true })
                    }

                }
            }
        }
    }

    private fun forward(action: () -> Unit) {
        val current = epoch ?: return
        if (!manager.forwardInput(current) { action() }) stopForwarding()
    }
    private fun sendKey(usage: Int, pressed: Boolean) {
        manager.sendKey(usage, pressed)
    }
    private fun sendPointer(buttons: Byte, x: Byte, y: Byte, wheel: Byte, pan: Byte) {
        manager.sendPointer(buttons, x, y, wheel, pan)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (testing && event.keyCode != KeyEvent.KEYCODE_BACK && event.deviceId in parts) {
            val kind = when {
                event.keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z ||
                    event.keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> ObservedInput.Keyboard
                event.isFromSource(InputDevice.SOURCE_MOUSE) -> ObservedInput.Pointer
                controllerBit(event.keyCode) != null && (event.isFromSource(InputDevice.SOURCE_GAMEPAD) ||
                    groups[event.deviceId]?.pad == true) -> ObservedInput.Controller
                event.keyCode in setOf(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP,
                    KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS) -> ObservedInput.Media
                physicalUsage(event.keyCode) != null -> ObservedInput.Keyboard
                else -> null
            }
            if (kind != null && event.action == KeyEvent.ACTION_DOWN) testInput(event.deviceId, kind)
            return true
        }
        if (epoch == null || event.deviceId !in sources || (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP))
            return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) seen(event.deviceId)
        if (pointerPacer.deadline != null) forward { flushMotion() }
        val code = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val game = groups[event.deviceId]?.let { it.pad && it.owner == event.deviceId } == true
        if (event.isFromSource(InputDevice.SOURCE_MOUSE) && (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_FORWARD)) {
            // Mouse side buttons arrive in the motion button mask as well as navigation keys.
            return true
        }
        val bit = if (game) controllerBit(code) else null
        if (bit != null) {
            if ((!down || event.repeatCount == 0) && router.button(event.deviceId, bit, down))
                sendPad()
            return true
        }
        val media = when (code) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> ConsumerControl.PLAY_PAUSE
            KeyEvent.KEYCODE_MEDIA_NEXT -> ConsumerControl.NEXT_TRACK
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> ConsumerControl.PREVIOUS_TRACK
            KeyEvent.KEYCODE_VOLUME_MUTE -> ConsumerControl.MUTE
            KeyEvent.KEYCODE_VOLUME_UP -> ConsumerControl.VOLUME_UP
            KeyEvent.KEYCODE_VOLUME_DOWN -> ConsumerControl.VOLUME_DOWN
            KeyEvent.KEYCODE_BRIGHTNESS_UP -> ConsumerControl.BRIGHTNESS_UP
            KeyEvent.KEYCODE_BRIGHTNESS_DOWN -> ConsumerControl.BRIGHTNESS_DOWN
            else -> null
        }
        if (media != null) {
            if (sessionOptions[event.deviceId]?.mediaKeys == false) return super.dispatchKeyEvent(event)
            if (!down || event.repeatCount == 0) forward {
                val key = event.deviceId to code
                if (down) mediaOwners[key] = media else mediaOwners.remove(key)
                val control = mediaOwners.values.lastOrNull()
                manager.sendConsumerControl(control)
            }
            return true
        }
        if (!event.isFromSource(InputDevice.SOURCE_KEYBOARD)) return super.dispatchKeyEvent(event)
        val usage = if (event.scanCode == 86) 100 else physicalUsage(code) ?: return super.dispatchKeyEvent(event)
        if (!down || event.repeatCount == 0) forward { router.key(event.deviceId, usage, down, ::sendKey) }
        return true
    }

    private fun sendPad(immediate: Boolean = true) {
        if (wireless || Build.VERSION.SDK_INT < 30) emitPad()
        else stickPacer.submit(immediate, ::emitPad)
    }

    private fun emitPad() = forward {
        router.pad { buttons, hat, x, y, rx, ry ->
            manager.sendGamepadReport(buttons, hat, x, y, rx, ry, router.triggerL, router.triggerR, controller.mode)
        }
    }

    private fun mouse(event: MotionEvent, captured: Boolean = false): Boolean {
        if (testing) {
            when (event.actionMasked) {
                MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_SCROLL,
                MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_DOWN -> testInput(event.deviceId, ObservedInput.Pointer)
            }
            return false // Allow a mouse click on Done.
        }
        if (epoch == null || event.deviceId !in sources) return false
        seen(event.deviceId)
        val relative = captured || event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
        val move = event.actionMasked == MotionEvent.ACTION_MOVE || event.actionMasked == MotionEvent.ACTION_HOVER_MOVE
        val scroll = event.actionMasked == MotionEvent.ACTION_SCROLL
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
            pointerHandler.removeCallbacks(trailingMotion)
            positions.remove(event.deviceId)
            val before = router.heldButtons
            val mask = router.mouseButtons(event.deviceId, 0)
            pointerPacer.reset(mask)
            if (before != mask) forward { sendPointer(mask.toByte(), 0, 0, 0, 0) }
            return true
        }
        val mouseSpeed = sessionOptions[event.deviceId]?.speed ?: 1f
        val tracker = positions.getOrPut(event.deviceId) { MousePosition() }
        forward {
            val mask = router.mouseButtons(event.deviceId, event.buttonState)
            if (move) {
                if (BuildConfig.DEBUG) pointerTiming.record(event.eventTime, event.historySize)
                var dx = 0f
                var dy = 0f
                for (index in 0..event.historySize) {
                    fun axis(code: Int) = if (index < event.historySize) event.getHistoricalAxisValue(code, index)
                        else event.getAxisValue(code)
                    tracker.update(axis(MotionEvent.AXIS_X), axis(MotionEvent.AXIS_Y), relative,
                        axis(MotionEvent.AXIS_RELATIVE_X), axis(MotionEvent.AXIS_RELATIVE_Y))
                    if (tracker.dx.isFinite()) dx += tracker.dx
                    if (tracker.dy.isFinite()) dy += tracker.dy
                }
                val scheduled = pointerPacer.deadline
                pointerPacer.move(android.os.SystemClock.uptimeMillis(), mask, dx * mouseSpeed, dy * mouseSpeed, ::emitMotion)
                val deadline = pointerPacer.deadline
                if (scheduled != deadline) {
                    if (scheduled != null) pointerHandler.removeCallbacks(trailingMotion)
                    if (deadline != null) pointerHandler.postAtTime(trailingMotion, deadline)
                }
            } else if (event.actionMasked != MotionEvent.ACTION_HOVER_ENTER && event.actionMasked != MotionEvent.ACTION_HOVER_EXIT) {
                flushMotion()
                pointerPacer.reset(mask)
                router.mouse(mask, 0f, 0f,
                    if (scroll) event.getAxisValue(MotionEvent.AXIS_VSCROLL) else 0f,
                    if (scroll) event.getAxisValue(MotionEvent.AXIS_HSCROLL) else 0f, ::sendPointer)
            }
        }
        return true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE) && mouse(event)) return true
        return super.dispatchTouchEvent(event)
    }

    private val checkAxes = intArrayOf(MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_RX,
        MotionEvent.AXIS_RY, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_HAT_X,
        MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
        MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE) || event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            return mouse(event) || super.dispatchGenericMotionEvent(event)
        }
        if (testing && event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            // Ignore neutral reports and idle stick drift during the local check.
            if (checkAxes.any { kotlin.math.abs(event.getAxisValue(it)) > .2f })
                testInput(event.deviceId, ObservedInput.Controller)
            return true
        }
        if (epoch == null || event.deviceId !in sources) return super.dispatchGenericMotionEvent(event)
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) ||
            groups[event.deviceId]?.let { it.pad && it.owner == event.deviceId } != true)
            return super.dispatchGenericMotionEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
            stopForwarding()
            return true
        }
        seen(event.deviceId)
        val device = available.firstOrNull { it.id == event.deviceId } ?: return true
        fun has(code: Int) = device.getMotionRange(code, InputDevice.SOURCE_JOYSTICK) != null
        val rx = if (has(MotionEvent.AXIS_Z)) MotionEvent.AXIS_Z else MotionEvent.AXIS_RX
        val ry = if (has(MotionEvent.AXIS_RZ)) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY
        fun trigger(primary: Int, alternate: Int) = when {
            has(primary) -> primary
            has(alternate) -> alternate
            else -> null
        }
        val left = trigger(MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE)
        val right = trigger(MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS)
        for (index in 0..event.historySize) {
            fun axis(code: Int) = if (index < event.historySize) event.getHistoricalAxisValue(code, index)
                else event.getAxisValue(code)
            val edges = router.edgeState()
            if (router.axes(event.deviceId, axis(MotionEvent.AXIS_X), axis(MotionEvent.AXIS_Y), axis(rx), axis(ry),
                    axis(MotionEvent.AXIS_HAT_X), axis(MotionEvent.AXIS_HAT_Y),
                    left?.let { axis(it) }, right?.let { axis(it) },
                    controller.digital || (!wireless && manager.compactGamepadEnabled))) {
                val edge = edges != router.edgeState()
                if (edge || index == event.historySize) sendPad(immediate = edge)
            }
        }
        return true
    }
}
private fun InputDevice.isMouse() = supportsSource(InputDevice.SOURCE_MOUSE) ||
    supportsSource(InputDevice.SOURCE_MOUSE_RELATIVE)
private fun InputDevice.isPad() = supportsSource(InputDevice.SOURCE_GAMEPAD) ||
    supportsSource(InputDevice.SOURCE_JOYSTICK)
private fun InputDevice.classify(): InputPart {
    val keys = runCatching { hasKeys(KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_Z,
        KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT) }.getOrNull()
    fun axis(code: Int) = getMotionRange(code, InputDevice.SOURCE_JOYSTICK) != null
    val sticks = axis(MotionEvent.AXIS_X) && axis(MotionEvent.AXIS_Y)
    val evidence = InputEvidence(isMouse(), keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC,
        keys?.take(4)?.count { it } ?: -1, isPad(), sticks, keys?.drop(4)?.count { it } ?: 0)
    return InputPart(id, name, vendorId, productId, evidence.keyboard, evidence.pointer, evidence.pad)
}
private fun InputDevice.gyro() = if (Build.VERSION.SDK_INT >= 31)
    runCatching { sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) }.getOrNull() else null
private fun InputDevice.motors(): List<android.os.Vibrator> = if (Build.VERSION.SDK_INT >= 31)
    runCatching {
        val manager = vibratorManager
        manager.vibratorIds.take(2).map { manager.getVibrator(it) }.filter { it.hasVibrator() }
    }.getOrDefault(emptyList()) else emptyList()

internal data class RelayResume(val epoch: Long, val devices: Map<Int, String>, val lostAt: Long) {
    fun matches(current: Long?, selected: Map<Int, String>, now: Long) =
        current == epoch && devices.isNotEmpty() && devices == selected && now - lostAt in 0L..3000L
}

internal data class AccessoryOptions(
    val speed: Float = 1f,
    val mediaKeys: Boolean = true,
    val mode: GamepadDpadOutputMode = GamepadDpadOutputMode.NATIVE_HAT,
    val digital: Boolean = true,
    val gyro: Boolean = false,
    val rumble: Boolean = false,
) {
    companion object { val Default = AccessoryOptions() }
}

internal data class Accessory(
    val id: Int, val title: String, val mouse: Boolean = false, val pad: Boolean = false,
    val motion: Boolean = false, val feedback: Boolean = false,
    val keyboard: Boolean = !mouse && !pad,
    val analogTriggers: Boolean = false,
) {
    val singleControl: Boolean get() = listOf(mouse, keyboard, pad, pad && analogTriggers,
        pad && motion, pad && feedback).count { it } == 1
    val icon: ImageVector get() = when {
        pad -> Icons.Default.SportsEsports
        mouse && (!keyboard || title.endsWith("mouse", ignoreCase = true)) -> Icons.Default.Mouse
        keyboard -> Icons.Default.Keyboard
        else -> Icons.Default.Keyboard
    }
}

private fun InputDevice.info(group: InputGroup) = Accessory(id, group.title, group.mouse, group.pad,
    group.pad && gyro() != null, group.pad && motors().isNotEmpty(),
    group.keyboard, analogTriggers = group.pad && motionRanges.any {
        it.source == InputDevice.SOURCE_JOYSTICK && when (it.axis) {
            MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS -> true
            else -> false
        }
    })

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RelayMark(active: Boolean, animate: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Square, MaterialShapes.Cookie9Sided) }
    val target = if (active) 1f else 0f
    val amount = animateFloatAsState(target, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "Relay shape")
    // Only the background turns. Keep the logo legible and avoid redrawing the path on every tick.
    val turning by remember(active, animate) {
        derivedStateOf { animate && (active || amount.value > .001f) }
    }
    val spin = if (turning) {
        rememberInfiniteTransition(label = "Forwarding").animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "Relay rotation")
    } else null
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer {
            val angle = spin?.value ?: 0f
            // Settle on the nearest of the nine rounded lobes as the square returns.
            rotationZ = if (active) angle else ((angle + 20f) % 40f - 20f) * amount.value.coerceIn(0f, 1f)
        }
            .drawWithCache {
                val path = morph.toPath(if (animate) amount.value.coerceIn(0f, 1f) else target)
                onDrawBehind {
                    scale(size.width, size.height, pivot = Offset.Zero) { drawPath(path, colors.primary) }
                }
            })
        androidx.compose.foundation.Image(painterResource(R.drawable.ic_launcher_foreground), null,
            Modifier.matchParentSize(), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(colors.onPrimary))
    }
}

// A new wave can start as the previous one reaches the second link.
// Never schedule UI work or delay report delivery on the input path.
internal class RelayPulseGate {
    private var next = 0L
    fun reset() { next = 0L }
    fun accept(now: Long, first: Boolean = false): Boolean {
        if (!first && now < next) return false
        next = now + 280L
        return true
    }
}

// Each link represents a different connection. Only an input event sends a wave.
@Composable
private fun RouteLinks(
    attached: Boolean, linked: Boolean, active: Boolean, pending: Boolean, animate: Boolean,
    compact: Boolean, intro: RelayEntrance?, waves: List<State<Float>>,
) {
    val colors = MaterialTheme.colorScheme
    val searching = if (pending && animate) {
        rememberInfiniteTransition(label = "Connecting").animateFloat(0f, 1f,
            infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "Host search")
    } else null
    val path = remember { Path() }
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val rtl = layoutDirection == LayoutDirection.Rtl
        val halfMark = (if (compact) 26.dp else 40.dp).toPx()
        val edge = (if (compact) 40.dp else 58.dp).toPx()
        val gap = (if (compact) 4.dp else 6.dp).toPx()
        val span = center.x - edge - halfMark - 2 * gap
        if (span <= 0f) return@Canvas
        val reveal = intro?.phase(.35f, .75f) ?: 1f
        val width = 2.dp.toPx()
        val y = center.y
        fun drawLink(input: Boolean, present: Boolean) {
            val direction = if (rtl) -1f else 1f
            val near = center.x + (halfMark + gap) * (if (input) -direction else direction)
            val start = if (input) near - direction * span * reveal else near
            val end = if (input) near else near + direction * span * reveal
            val accent = if (input) colors.tertiary else colors.primary
            if (!present) {
                val count = (span / 8.dp.toPx()).toInt().coerceIn(2, 12)
                for (i in 0..count) {
                    val t = i.toFloat() / count
                    val intensity = if (!input && searching != null)
                        (1f - kotlin.math.abs(t - searching.value) * 3f).coerceAtLeast(0f) else 0f
                    drawCircle(if (intensity > 0f) accent else colors.outline,
                        (1.4f + intensity).dp.toPx(), Offset(start + (end - start) * t, y),
                        alpha = .55f + .45f * intensity)
                }
                return
            }
            var local = 0f
            for (wave in waves) {
                val time = wave.value
                val phase = if (input) time / .46f else (time - .54f) / .46f
                if (phase > 0f && phase < 1f) local = phase
            }
            val moving = active && animate && local > 0f
            if (!moving) {
                drawLine(if (active) accent else colors.outline, Offset(start, y), Offset(end, y),
                    width, StrokeCap.Round, alpha = if (active) .65f else .48f)
                return
            }
            path.rewind()
            val head = 1.7f * local - .35f
            for (i in 0..48) {
                val t = i / 48f
                val delta = t - head
                val envelope = (1f - kotlin.math.abs(delta) / .35f).coerceAtLeast(0f)
                val wave = kotlin.math.sin(delta * 14f) * envelope * 4f * t * (1f - t)
                val x = start + (end - start) * t
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y + wave * 10.dp.toPx())
            }
            drawPath(path, accent, style = Stroke(width * 1.35f, cap = StrokeCap.Round))
        }
        drawLink(true, attached)
        drawLink(false, linked && !pending)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RouteIcon(icon: ImageVector, size: androidx.compose.ui.unit.Dp, compact: Boolean, animate: Boolean) {
    val modifier = Modifier.size(size).padding(if (compact) 9.dp else 15.dp)
    if (animate) {
        AnimatedContent(icon, transitionSpec = {
            (fadeIn(tween(160, 60)) + scaleIn(initialScale = .72f) +
                slideInVertically { it / 3 }) togetherWith
                (fadeOut(tween(120)) + scaleOut(targetScale = .84f) +
                    slideOutVertically { -it / 3 })
        }, label = "Route endpoint") { Icon(it, null, modifier) }
    } else Icon(icon, null, modifier)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InputRoute(
    source: Accessory?, linked: Boolean, active: Boolean, pulse: Int,
    animate: Boolean = android.animation.ValueAnimator.areAnimatorsEnabled(),
    preview: Boolean = true,
    pending: Boolean = false,
    hostIcon: ImageVector = Icons.Default.Devices,
) {
    val colors = MaterialTheme.colorScheme
    val intro = LocalRelayEntrance.current
    val shapeMotion = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val colorMotion = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val emphasis = androidx.compose.animation.core.animateFloatAsState(
        if (active) 1f else .88f, shapeMotion, label = "Relay emphasis")
    val waves = remember { List(2) { androidx.compose.animation.core.Animatable(1f) } }
    val frames = remember { waves.map { it.asState() } }
    val progress = frames[pulse and 1]
    var example by remember(source == null) { mutableIntStateOf(0) }
    val showExamples = preview && source == null && animate && !active
    LaunchedEffect(showExamples) {
        if (showExamples) while (true) {
            delay(2400L)
            example = (example + 1) % 3
        }
    }
    val inputIcon = source?.icon ?: when {
        !showExamples -> Icons.Default.DeviceHub
        example == 0 -> Icons.Default.Keyboard
        example == 1 -> Icons.Default.Mouse
        else -> Icons.Default.SportsEsports
    }
    // Offset the two previews so only one endpoint changes at a time.
    val previewHost = animate && !linked && !pending && !active
    var hostExample by remember(previewHost) { mutableIntStateOf(0) }
    LaunchedEffect(previewHost) {
        if (!previewHost) return@LaunchedEffect
        delay(1200L)
        while (true) {
            hostExample = (hostExample + 1) % 3
            delay(2400L)
        }
    }
    val outputIcon = when {
        linked -> hostIcon
        !previewHost -> Icons.AutoMirrored.Filled.BluetoothSearching
        hostExample == 0 -> Icons.Default.Laptop
        hostExample == 1 -> Icons.Default.Tv
        else -> Icons.Default.PhoneAndroid
    }
    val running = active && animate && linked && source != null
    val initialPulse = remember(running) { pulse }
    for (lane in 0..1) {
        // Only restart the lane receiving this pulse. The other one finishes its trip.
        val sequence = if ((pulse and 1) == lane) pulse else pulse - 1
        LaunchedEffect(running, sequence) {
            val wave = waves[lane]
            if (running && sequence == pulse && pulse != initialPulse) {
                wave.snapTo(0f)
                wave.animateTo(1f, tween(560, easing = LinearEasing))
            } else wave.snapTo(1f)
        }
    }
    val windowHeight = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    val compact = windowHeight < with(androidx.compose.ui.platform.LocalDensity.current) { 440.dp.roundToPx() }
    val edgeSize = if (compact) 40.dp else 58.dp
    Box(Modifier.widthIn(max = if (compact) 224.dp else 320.dp).fillMaxWidth()
        .height(if (compact) 54.dp else 88.dp), contentAlignment = Alignment.Center) {
        RouteLinks(source != null, linked, active, pending, animate, compact, intro, frames)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Surface(Modifier.graphicsLayer {
                val f = intro?.phase(.40f, .73f) ?: 1f
                alpha = f
                translationX = (1f - f) * 38.dp.toPx()
                val t = if (active && animate) (progress.value / .56f).coerceIn(0f, 1f) else 1f
                val press = 4f * t * (1f - t)
                scaleX = (.76f + .24f * f) * (1f + .09f * press)
                scaleY = (.76f + .24f * f) * (1f - .08f * press)
            }, shape = MaterialTheme.shapes.large, color = animateColorAsState(
                if (source != null) colors.tertiaryContainer else colors.surfaceContainerHighest,
                colorMotion, label = "Accessory availability").value) {
                RouteIcon(inputIcon, edgeSize, compact, animate)
            }
            RelayMark(active, animate, Modifier
                .size(if (compact) 52.dp else 80.dp)
                .onGloballyPositioned { intro?.target = it.boundsInWindow().center }
                .graphicsLayer {
                    val f = intro?.phase(.31f, .56f) ?: 1f
                    alpha = f
                    scaleX = (if (animate) emphasis.value else if (active) 1f else .88f) * (.68f + .32f * f)
                    scaleY = scaleX
                })
            Surface(Modifier.graphicsLayer {
                val f = intro?.phase(.46f, .79f) ?: 1f
                alpha = f
                translationX = (f - 1f) * 38.dp.toPx()
                scaleX = .76f + .24f * f
                scaleY = scaleX
            }, shape = MaterialTheme.shapes.large, color = when {
                !linked -> colors.surfaceContainerHighest
                active -> colors.primary
                else -> colors.primaryContainer
            }) {
                RouteIcon(outputIcon, edgeSize, compact, animate)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PassthroughPanel(
    devices: List<Accessory>, connected: Boolean, active: Boolean, dim: Boolean,
    wake: () -> Unit, back: () -> Unit, toggle: () -> Unit,
    hostIcon: ImageVector = Icons.Default.Devices,
    hostName: String? = null, pending: Boolean = false, connectAccessory: (() -> Unit)? = null,
    powerRestricted: Boolean = false, powerSettings: () -> Unit = {},
    switchHost: () -> Unit = {}, disabled: Set<Int> = emptySet(), select: (Int, Boolean) -> Unit = { _, _ -> },
    options: Map<Int, AccessoryOptions> = emptyMap(),
    compactMouse: Boolean = false, setCompactMouse: ((Boolean) -> Unit)? = null,
    compact: Boolean = false, setCompact: ((Boolean) -> Unit)? = null, adjusting: (Boolean) -> Unit = {},
    change: (Int, AccessoryOptions) -> Unit = { _, _ -> },
    mouseCaptured: Boolean = false, lastSource: Int? = null, pulse: Int = 0, wireless: Boolean = false,
    relayMapChanged: Boolean = false,
    supports: (Set<Int>) -> Boolean = { true },
    checkedInputs: Set<Int> = emptySet(), testing: Boolean = false, test: ((Boolean) -> Unit)? = null, sample: Pair<String, ObservedInput>? = null,
) {
    val colors = MaterialTheme.colorScheme
    if (dim) {
        Surface(Modifier.fillMaxSize().clickable(onClickLabel = stringResource(R.string.pass_wake), onClick = wake),
            color = Color.Black) {
            Box(contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.pass_wake), color = Color.LightGray, style = MaterialTheme.typography.labelLarge)
            }
        }
        return
    }
    if (testing && test != null) {
        BackHandler { test(false) }
        InputCheck(sample, pulse, devices.filterNot { it.id in disabled }, checkedInputs) { test(false) }
        return
    }
    val enabled = devices.filter { it.id !in disabled }
    var editing by remember(active) { mutableStateOf<Int?>(null) }
    val selected = enabled.firstOrNull { it.id == editing }
    LaunchedEffect(selected?.id) { if (selected == null) editing = null }
    val compatible = !connected || supports(buildSet {
        if (enabled.any { it.keyboard }) add(1)
        if (enabled.any { it.mouse }) add(2)
        if (enabled.any { it.pad }) add(3)
    })
    val conflict = enabled.count { it.pad } > 1
    val intro = LocalRelayEntrance.current
    val dashboardScroll = rememberScrollState()
    val expanded = selected?.takeIf { active || it.singleControl }
    DisposableEffect(active, editing) {
        adjusting(active && editing != null)
        onDispose { adjusting(false) }
    }
    BackHandler(wireless && !active && selected == null) { back() }
    BackHandler(expanded != null) { editing = null }
    SettingsPages(selected?.takeUnless { active || it.singleControl }?.id, null) { page ->
        if (page != null) {
            val device = enabled.firstOrNull { it.id == page } ?: return@SettingsPages
            AccessoryPage(device, options[page] ?: AccessoryOptions.Default,
                { editing = null }, { change(page, it) }, compactMouse, setCompactMouse)
            return@SettingsPages
        }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().reveal(intro, .18f).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ if (expanded != null) editing = null else back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back)) }
                    Text(stringResource(if (active) R.string.pass_active else R.string.pass_title),
                        style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(dashboardScroll)
                    .padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    InputRoute(enabled.find { it.id == lastSource } ?: enabled.firstOrNull(),
                        connected, active, pulse, preview = devices.isEmpty(), pending = pending, hostIcon = hostIcon)
                    Column(Modifier.fillMaxWidth().reveal(intro, .43f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SettingsCardGroup(items = listOf(SettingsItemData(
                        when {
                            pending -> stringResource(R.string.ui_connecting)
                            hostName != null -> hostName
                            connected -> stringResource(R.string.ui_connected)
                            else -> stringResource(R.string.pass_choose_receiver)
                        },
                        if (connected && !pending && hostName != null) stringResource(R.string.ui_connected) else null,
                        icon = { Icon(Icons.Default.Devices, null) },
                        action = {
                            if (pending) CircularProgressIndicator(Modifier.size(22.dp))
                            else if (!active && connected)
                                TextButton(switchHost) { Text(stringResource(R.string.ui_switch)) }
                            else if (connected) Icon(Icons.Default.BluetoothConnected, null, tint = colors.primary)
                        })))
                    var later by androidx.compose.runtime.saveable.rememberSaveable(powerRestricted) { mutableStateOf(false) }
                    if (powerRestricted && !active && !later) {
                        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.pass_battery_title), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.pass_battery_detail), style = MaterialTheme.typography.bodyMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = powerSettings) { Text(stringResource(R.string.ui_open_settings)) }
                                    TextButton(onClick = { later = true }) { Text(stringResource(R.string.ui_not_now)) }
                                }
                            }
                        }
                    }
                    if (devices.isNotEmpty()) SettingsCardGroup(stringResource(R.string.pass_inputs),
                        (if (active) enabled else devices).flatMap { item ->
                            val label = item.title.ifBlank { stringResource(R.string.ui_unnamed_device) }
                            val included = item.id !in disabled
                            val open = expanded?.id == item.id
                            val subtitle = when {
                                active && item.mouse -> stringResource(if (mouseCaptured) R.string.pass_captured else R.string.pass_fallback)
                                else -> null
                            }
                            val row = SettingsItemData(label, if (open && item.pad) null else subtitle,
                                icon = { Icon(item.icon, null) },
                                checked = if (active) null else included,
                                onClick = if (active) ({ editing = if (open) null else item.id }) else null,
                                onCheckedChange = if (active) null else { on -> select(item.id, on) },
                                action = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                            if ((active && lastSource == item.id) || (!active && included && item.id in checkedInputs)) {
                                                Icon(Icons.Default.Check, stringResource(R.string.pass_seen), tint = colors.primary)
                                            }
                                            if (included) {
                                                val settings = stringResource(R.string.ui_settings) + " · " + label
                                                IconButton(onClick = {
                                                    editing = if (open) null else item.id
                                                }) {
                                                    Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.Tune,
                                                        settings, tint = if (open) colors.primary else colors.onSurfaceVariant)
                                                }
                                            }
                                            if (!active) SettingsSwitch(included)
                                    }
                                })
                            if (open) key(item.id) {
                                val controls = accessoryControls(item, options[item.id] ?: AccessoryOptions.Default,
                                    live = active, compact = compact, setCompact = setCompact,
                                    compactMouse = compactMouse, setCompactMouse = setCompactMouse) {
                                    change(item.id, it)
                                }
                                listOf(row) + controls.map { control ->
                                    control.copy(icon = { Spacer(Modifier.size(24.dp)) })
                                }
                            } else listOf(row)
                        })
                    enabled.singleOrNull { it.pad }?.let { pad ->
                        val current = options[pad.id] ?: AccessoryOptions.Default
                        RelayCompatibility(current.mode) { change(pad.id, current.copy(mode = it)) }
                    }
                    val hint = when {
                        active && expanded != null -> null
                        active -> R.string.pass_dim
                        pending -> R.string.ui_connecting
                        devices.isNotEmpty() && enabled.isEmpty() -> R.string.pass_select_one
                        conflict -> R.string.pass_detail
                        !compatible && relayMapChanged -> R.string.assist_reports
                        !compatible -> R.string.pass_missing
                        !connected -> null
                        wireless && devices.isEmpty() -> R.string.pass_accessory
                        devices.isEmpty() -> R.string.pass_empty
                        else -> null
                    }
                    if (hint != null) Text(stringResource(hint), Modifier.padding(horizontal = 22.dp),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                }
                Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().reveal(intro, .62f).padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val needsCheck = connected && !active && !pending && test != null && !conflict && compatible &&
                    enabled.any { it.id !in checkedInputs }
                if (!active && connected && devices.isEmpty()) {
                    FilledTonalButton(connectAccessory ?: back, Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Text(stringResource(if (connectAccessory != null) R.string.pass_use_accessory else R.string.ui_home))
                    }
                } else if (needsCheck) {
                    Button({ editing = null; test?.invoke(true) }, Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.pass_check))
                    }
                } else {
                if (!active && test != null && enabled.isNotEmpty()) FilledTonalButton({ editing = null; test(true) },
                    Modifier.weight(1f).heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.pass_check))
                }
                if (!connected && !active && !pending) {
                    Button(switchHost, Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.ui_connect))
                    }
                } else Button(toggle, Modifier.weight(1f).heightIn(min = 56.dp),
                    colors = if (active) ButtonDefaults.buttonColors(
                        containerColor = colors.errorContainer, contentColor = colors.onErrorContainer
                    ) else ButtonDefaults.buttonColors(),
                    enabled = active || connected && !pending && enabled.isNotEmpty() && !conflict && compatible) {
                    Crossfade(active, label = "Session action") {
                        Text(stringResource(if (it) R.string.ui_stop else R.string.ui_start))
                    }
                }
                }
                }
            }
        }
    }
}

@Composable
internal fun RelayTitle() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.pass_ble), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge)
        Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(stringResource(R.string.pass_beta), Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RelayCompatibility(mode: GamepadDpadOutputMode, change: (GamepadDpadOutputMode) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.pass_compatibility), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            GamepadDpadOutputMode.entries.forEachIndexed { index, option ->
                ToggleButton(checked = mode == option, onCheckedChange = { if (it) change(option) },
                    modifier = Modifier.weight(1f), shapes = connectedChoiceShapes(index, GamepadDpadOutputMode.entries.lastIndex),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text(stringResource(option.labelResource)) }
            }
        }
        Text(stringResource(R.string.pass_compatibility_hint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AccessoryPage(
    device: Accessory, options: AccessoryOptions, back: () -> Unit, change: (AccessoryOptions) -> Unit,
    compactMouse: Boolean, setCompactMouse: ((Boolean) -> Unit)?,
) {
    val name = device.title.ifBlank { stringResource(R.string.ui_unnamed_device) }
    SettingsPage(name, back) {
        SettingsCardGroup(items = accessoryControls(device, options, compactMouse = compactMouse, setCompactMouse = setCompactMouse, change = change))
        if (device.pad) {
            if (device.motion || device.feedback) SettingsCardGroup(stringResource(R.string.pass_receiver),
                listOfNotNull(
                    if (device.motion) SettingsItemData(stringResource(R.string.pass_gyro),
                        checked = options.gyro, onCheckedChange = { change(options.copy(gyro = it)) }) else null,
                    if (device.feedback) SettingsItemData(stringResource(R.string.ui_haptics_label),
                        checked = options.rumble, onCheckedChange = { change(options.copy(rumble = it)) }) else null,
                ))
        }
    }
}

@Composable
private fun accessoryControls(
    device: Accessory, options: AccessoryOptions, live: Boolean = false,
    compactMouse: Boolean = false, setCompactMouse: ((Boolean) -> Unit)? = null,
    compact: Boolean = false, setCompact: ((Boolean) -> Unit)? = null, change: (AccessoryOptions) -> Unit,
): List<SettingsItemData> {
    val rows = mutableListOf<SettingsItemData>()
    if (device.mouse) {
        val speeds = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f)
        if (live) {
            val index = speeds.indexOf(options.speed).coerceAtLeast(0)
            rows += SettingsItemData(stringResource(R.string.pass_speed), subtitle = "${speeds[index]}×",
                action = {
                    Row {
                        for (step in listOf(-1, 1)) {
                            val next = speeds.getOrNull(index + step)
                            IconButton(enabled = next != null, onClick = { next?.let { change(options.copy(speed = it)) } }) {
                                Icon(if (step < 0) Icons.Default.Remove else Icons.Default.Add, next?.let { "$it×" })
                            }
                        }
                    }
                })
        } else rows += compactChoice(stringResource(R.string.pass_speed),
            speeds.map { if (it == 1f) stringResource(R.string.pass_original) else "${it}×" },
            speeds.indexOf(options.speed), { change(options.copy(speed = speeds[it])) })
        if (setCompactMouse != null) rows += compactMouseItem(compactMouse, setCompactMouse)
    }
    if (device.keyboard) {
        rows += SettingsItemData(stringResource(R.string.pass_media), checked = options.mediaKeys,
            onCheckedChange = { change(options.copy(mediaKeys = it)) })
    }
    if (device.pad) {
        // Focusable popups would end the foreground capture session.
        if (live) {
            if (setCompact != null) rows += SettingsItemData(stringResource(R.string.pad_compact),
                subtitle = stringResource(R.string.pad_compact_detail), checked = compact, onCheckedChange = setCompact)
            if (device.motion) rows += SettingsItemData(stringResource(R.string.pass_gyro),
                checked = options.gyro, onCheckedChange = { change(options.copy(gyro = it)) })
            if (device.feedback) rows += SettingsItemData(stringResource(R.string.ui_haptics_label),
                checked = options.rumble, onCheckedChange = { change(options.copy(rumble = it)) })
        } else rows += compactChoice(stringResource(R.string.ui_gamepad_mode),
            GamepadDpadOutputMode.entries.map { stringResource(it.labelResource) },
            options.mode.ordinal, { change(options.copy(mode = GamepadDpadOutputMode.entries[it])) })
        if (device.analogTriggers && !(live && compact)) rows += SettingsItemData(stringResource(R.string.pass_digital),
            checked = options.digital, onCheckedChange = { change(options.copy(digital = it)) })
    }
    return rows
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun InputCheck(sample: Pair<String, ObservedInput>?, pulse: Int, devices: List<Accessory>, checkedInputs: Set<Int>, done: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(pulse) {
        if (sample != null) {
            scale.snapTo(.90f)
            scale.animateTo(1f, motion.fastSpatialSpec())
        }
    }
    SettingsPage(stringResource(R.string.pass_check), done) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
                shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
                Crossfade(sample?.second, animationSpec = motion.defaultEffectsSpec(), label = "Input type") {
                    Icon(when (it) {
                        ObservedInput.Pointer -> Icons.Default.Mouse
                        ObservedInput.Controller -> Icons.Default.SportsEsports
                        ObservedInput.Media -> Icons.AutoMirrored.Filled.VolumeUp
                        ObservedInput.Keyboard -> Icons.Default.Keyboard
                        null -> Icons.Default.DeviceHub
                    }, null, Modifier.size(84.dp).padding(20.dp))
                }
            }
            AnimatedContent(sample, label = "Detected input") { signal ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(signal?.first?.ifBlank { stringResource(R.string.ui_unnamed_device) }
                        ?: stringResource(R.string.pass_inputs), style = MaterialTheme.typography.titleMedium)
                    if (signal != null) {
                        val kind = stringResource(when (signal.second) {
                        ObservedInput.Pointer -> R.string.pass_mouse
                        ObservedInput.Keyboard -> R.string.ui_keyboard
                        ObservedInput.Media -> R.string.pass_knob
                        ObservedInput.Controller -> R.string.ui_gamepad
                        })
                        if (!kind.equals(signal.first, ignoreCase = true))
                            Text(kind, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Text(stringResource(R.string.pass_check_hint), style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (devices.isNotEmpty()) SettingsCardGroup(items = devices.map { device ->
                val verified = device.id in checkedInputs
                SettingsItemData(device.title.ifBlank { stringResource(R.string.ui_unnamed_device) },
                    icon = { Icon(device.icon, null) },
                    action = {
                        if (verified) Icon(Icons.Default.CheckCircle, stringResource(R.string.pass_seen),
                            tint = MaterialTheme.colorScheme.primary)
                        else Icon(Icons.Default.RadioButtonUnchecked, stringResource(R.string.pass_pending_check),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    })
            })
            Button(done) { Text(stringResource(R.string.ui_done)) }
        }
    }
}
