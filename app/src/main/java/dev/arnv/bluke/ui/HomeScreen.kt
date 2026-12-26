package dev.arnv.bluke.ui
import android.annotation.SuppressLint
import android.app.Activity
import android.util.Log
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.bluetooth.BluetoothAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.pm.ActivityInfo
import android.os.Build
import dev.arnv.bluke.bluetooth.SessionPhase
import dev.arnv.bluke.bluetooth.SessionSnapshot
import android.view.View
import androidx.compose.animation.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import dev.arnv.bluke.experimentsEnabled
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.selection.toggleable
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.R
import dev.arnv.bluke.KeyboardThemesActivity
import dev.arnv.bluke.KeyboardLayoutsActivity
import dev.arnv.bluke.HelpActivity
import dev.arnv.bluke.QuickCycleActivity
import dev.arnv.bluke.SoundPacksActivity
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.net.toUri
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.bluetooth.BluetoothState
import dev.arnv.bluke.bluetooth.ConsumerControl
import dev.arnv.bluke.sound.KeyboardSoundSynthesizer
import dev.arnv.bluke.sound.SwitchType
import dev.arnv.bluke.sound.soundCycleSelection
import dev.arnv.bluke.data.CYCLE_KEYBOARD_GEOMETRIES_PREFERENCE
import dev.arnv.bluke.data.CYCLE_KEYBOARD_THEMES_PREFERENCE
import dev.arnv.bluke.data.KEYBOARD_GEOMETRY_PREFERENCE
import dev.arnv.bluke.data.KeyboardThemeRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock

@SuppressLint("MissingPermission")
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    btManager: BluetoothKeyboardManager,
    soundSynth: KeyboardSoundSynthesizer,
    openKeyboard: Boolean = false,
    consumeKeyboardRequest: () -> Unit = {},
    pickingHost: Boolean = false,
    previousHost: String? = null,
    returnToDashboard: () -> Unit = {},
    switchConnection: ((Boolean) -> Unit)? = null,
    recoverConnection: ((String) -> Unit)? = null,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val layoutNotice = rememberReadNotice(R.string.ui_layout)
    val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(btManager))
    val homeUiState by homeViewModel.uiState.collectAsStateWithLifecycle()
    
    // UI state
    val sharedPrefs = remember(context) {
        context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
    }
    val keyboardThemeRepository = remember(context) { KeyboardThemeRepository(context) }
    var selectedGeometry by rememberSaveable {
        mutableStateOf(
            KeyboardGeometry.fromPreference(sharedPrefs.getString(KEYBOARD_GEOMETRY_PREFERENCE, null))
        )
    }
    val profileScope = rememberCoroutineScope()
    val profileLock = remember { kotlinx.coroutines.sync.Mutex() }
    fun updateProfile(action: suspend () -> Unit) {
        profileScope.launch { profileLock.withLock { action() } }
    }
    var selectedKeyboardTheme by remember { mutableStateOf(KeyboardThemeCatalog.defaultTheme) }
    var characterLayout by rememberSaveable {
        mutableStateOf(
            KeyboardCharacterLayout.fromPreference(
                sharedPrefs.getString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, null)
            )
        )
    }
    val phoneDraft = remember { PhoneDraft() }
    var fromTile by rememberSaveable { mutableStateOf(false) }
    var isKeyboardActive by rememberSaveable { mutableStateOf(false) }
    val ble = btManager.relay
    var changeTransport by remember { mutableStateOf(false) }
    var experiments by remember { mutableStateOf(sharedPrefs.experimentsEnabled()) }
    if (experiments && changeTransport && switchConnection != null) {
        AlertDialog(onDismissRequest = { changeTransport = false },
            title = { if (ble == null) dev.arnv.bluke.RelayTitle() else Text(stringResource(R.string.pass_ble)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(if (ble == null) R.string.pass_ble_confirm else R.string.ble_exit))
                    Text(if (ble == null) "Bluetooth LE" else "Bluetooth Classic",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton({
                changeTransport = false
                switchConnection(ble == null)
            }) { Text(stringResource(R.string.ui_continue)) } },
            dismissButton = { TextButton({ changeTransport = false }) { Text(stringResource(R.string.ui_cancel)) } })
    }
    fun closeControls() { isKeyboardActive = false }
    BackHandler(enabled = isKeyboardActive) {
        closeControls()
    }
    var hideUnknownDevices by remember { mutableStateOf(sharedPrefs.getBoolean("hide_unknown", false)) }
    var hideUnsupportedDevices by remember { mutableStateOf(sharedPrefs.getBoolean("hide_unsupported", true)) }
    var showMacAddress by remember { mutableStateOf(sharedPrefs.getBoolean("show_mac", false)) }
    var easterEggClicks by remember { mutableIntStateOf(0) }
    
    val view = LocalView.current
    var sideVolume by remember { mutableStateOf(SideVolume.read(sharedPrefs)) }
    var isHapticsEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("haptics_enabled", true)) }
    var keySensitivity by remember { mutableFloatStateOf(sharedPrefs.getFloat("key_sensitivity", 6f)) }
    var modifierMode by remember { mutableStateOf(ModifierMode.read(sharedPrefs)) }
    var localShortcut by remember { mutableStateOf(sharedPrefs.getInt("space_mode", 1) == 0) }
    var lockSyncMode by remember { mutableStateOf(sharedPrefs.getString("lock_sync_mode", "host") ?: "host") }
    var launchMode by rememberSaveable {
        val enabledModes = sharedPrefs.enabledInputModes().map(InputMode::id)
        val savedMode = sharedPrefs.getInt("launch_mode", InputMode.KEYBOARD.id)
        mutableIntStateOf(savedMode.takeIf(enabledModes::contains) ?: enabledModes.first())
    }

    // Sound synth switch state
    var touchpadKey by remember { mutableStateOf(sharedPrefs.getBoolean(TOUCHPAD_KEY, false)) }
    var soundPage by remember { mutableStateOf<CyclePage?>(null) }
    var themePage by remember { mutableStateOf<CyclePage?>(null) }
    var currentSoundProfileName by remember { mutableStateOf(soundSynth.getCurrentSoundProfileName()) }

    // Mute state
    var isMuted by rememberSaveable { mutableStateOf(!sharedPrefs.getBoolean("key_sound_enabled", true)) }

    var devModeRefreshTrigger by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, sharedPrefs, soundSynth) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                experiments = sharedPrefs.experimentsEnabled()
                if (!experiments) changeTransport = false
                sideVolume = SideVolume.read(sharedPrefs)
                hideUnknownDevices = sharedPrefs.getBoolean("hide_unknown", false)
                hideUnsupportedDevices = sharedPrefs.getBoolean("hide_unsupported", true)
                showMacAddress = sharedPrefs.getBoolean("show_mac", false)
                val soundEnabled = sharedPrefs.getBoolean("key_sound_enabled", true)
                isMuted = !soundEnabled
                soundSynth.setMute(!soundEnabled)
                touchpadKey = sharedPrefs.getBoolean(TOUCHPAD_KEY, false)
                isHapticsEnabled = sharedPrefs.getBoolean("haptics_enabled", true)
                keySensitivity = sharedPrefs.getFloat("key_sensitivity", 6f)
                modifierMode = ModifierMode.read(sharedPrefs)
                localShortcut = sharedPrefs.getInt("space_mode", 1) == 0
                lockSyncMode = sharedPrefs.getString("lock_sync_mode", "host") ?: "host"
                characterLayout = KeyboardCharacterLayout.fromPreference(
                    sharedPrefs.getString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, null)
                )
                selectedGeometry = KeyboardGeometry.fromPreference(
                    sharedPrefs.getString(KEYBOARD_GEOMETRY_PREFERENCE, null)
                )
                updateProfile {
                    soundPage = null
                    themePage = null
                    selectedKeyboardTheme = withContext(Dispatchers.IO) { keyboardThemeRepository.selectedTheme() }
                    currentSoundProfileName = withContext(Dispatchers.IO) { soundSynth.getSelectedSoundProfileName() }
                }
                val enabledModes = sharedPrefs.enabledInputModes().map(InputMode::id)
                val savedLaunchMode = sharedPrefs.getInt("launch_mode", 0)
                launchMode = if (fromTile && isKeyboardActive) InputMode.KEYBOARD.id
                    else savedLaunchMode.takeIf(enabledModes::contains) ?: enabledModes.first()
                devModeRefreshTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    
    // Bluetooth status flows
    val realBtState = homeUiState.bluetoothState
    
    val btState = remember(realBtState, devModeRefreshTrigger) {
        if (sharedPrefs.getBoolean("is_developer_mode", false)) {
            if (sharedPrefs.getBoolean("mock_bt_disabled", false)) return@remember dev.arnv.bluke.bluetooth.BluetoothState.BluetoothOff
            if (sharedPrefs.getBoolean("mock_device_unsupported", false)) return@remember dev.arnv.bluke.bluetooth.BluetoothState.Unsupported
            if (sharedPrefs.getBoolean("mock_hid_unsupported", false)) return@remember dev.arnv.bluke.bluetooth.BluetoothState.ProfileNotSupported
        }
        realBtState
    }
    val session = homeUiState.session(btState).let { state ->
        if (ble != null && state.phase == dev.arnv.bluke.bluetooth.SessionPhase.STARTING &&
            btState == dev.arnv.bluke.bluetooth.BluetoothState.ReadyDisconnected) {
            // Discovery can run before the receiver enables input. The report gate stays closed.
            val error = homeUiState.hidLifecycleState as? dev.arnv.bluke.bluetooth.HidLifecycleState.Error
            if (error == null) state.copy(phase = dev.arnv.bluke.bluetooth.SessionPhase.READY)
            else state.copy(phase = dev.arnv.bluke.bluetooth.SessionPhase.FAILED, failure = error.failure,
                failedHost = error.failedHost, recovery = error.recovery)
        } else state
    }
    val pendingConnection = session.busy
    val outgoingSequence by btManager.outgoingSequence.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(ble?.attempt, ble?.status) { btManager.refreshRelayDevices() }
    val cancelAttempt = remember(btManager, homeUiState.connectionTargetAddress, pendingConnection, outgoingSequence, session, ble?.attempt) {
        homeUiState.connectionTargetAddress?.let(btManager::cancelAction)
    }
    val canLaunch = session.canOpenControls && !pickingHost
    LaunchedEffect(ble?.status) {
        if (ble != null && ble.status != dev.arnv.bluke.bluetooth.RelayStatus.Ready) closeControls()
    }
    if (pickingHost) {
        LaunchedEffect(session, previousHost) {
            if (session.shouldReturnToDashboard(previousHost)) returnToDashboard()
        }
    }

    val bondedDevices = homeUiState.bondedDevices
    val scannedDevices = homeUiState.scannedDevices
    val isScanning = homeUiState.scan == dev.arnv.bluke.bluetooth.ScanProgress.SEARCHING
    val visibility = rememberPhoneVisibility(homeUiState, btManager::stopScanning)
    val foreground = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val failure = homeUiState.hidLifecycleState as? dev.arnv.bluke.bluetooth.HidLifecycleState.Error
    val blocked = !foreground || isKeyboardActive || changeTransport || pickingHost || isScanning ||
        visibility.visible || visibility.requesting || pendingConnection || session.inputEnabled
    val latestRecovery by rememberUpdatedState(recoverConnection)
    LaunchedEffect(session.inputEnabled, session.host) {
        if (session.inputEnabled) {
            kotlinx.coroutines.delay(10_000)
            (context.applicationContext as? dev.arnv.bluke.BlukeApplication)?.connected(btManager)
        }
    }
    LaunchedEffect(blocked, failure, ble?.attempt, ble?.status, ble?.requestedHost, ble?.looping) {
        if (blocked || latestRecovery == null) return@LaunchedEffect
        val receiver = if (ble == null) {
            if (failure?.failure != dev.arnv.bluke.bluetooth.HidFailure.CONNECTION_REJECTED &&
                failure?.failure != dev.arnv.bluke.bluetooth.HidFailure.LINK_DROPPED) return@LaunchedEffect
            val address = failure.failedHost ?: return@LaunchedEffect
            if (!btManager.pairingHistory.usedRelay(address)) return@LaunchedEffect
            kotlinx.coroutines.delay(750)
            address
        } else {
            if (ble.status == dev.arnv.bluke.bluetooth.RelayStatus.Failed && !ble.paused &&
                (ble.issue == dev.arnv.bluke.bluetooth.RelayIssue.UNSUPPORTED ||
                    ble.issue == dev.arnv.bluke.bluetooth.RelayIssue.SETUP)) {
                val address = btManager.pairingHistory.lastInputHost() ?: return@LaunchedEffect
                kotlinx.coroutines.delay(1000)
                if (!ble.paused && ble.status == dev.arnv.bluke.bluetooth.RelayStatus.Failed)
                    latestRecovery?.invoke(address)
                return@LaunchedEffect
            }
            if (ble.status != dev.arnv.bluke.bluetooth.RelayStatus.Advertising || ble.looping) return@LaunchedEffect
            val address = ble.requestedHost ?: return@LaunchedEffect
            kotlinx.coroutines.delay(18000)
            if (ble.status != dev.arnv.bluke.bluetooth.RelayStatus.Advertising || address != ble.requestedHost)
                return@LaunchedEffect
            address
        }
        latestRecovery?.invoke(receiver)
    }
    
    // Active pressed keys set for visually pressing keycaps
    val activePressedKeys = remember { mutableStateListOf<Int>() }
    var isFnActive by remember { mutableStateOf(false) }
    var activeConsumerKey by remember { mutableStateOf<Int?>(null) }
    val fnConsumedKeys = remember { mutableSetOf<Int>() }
    var layoutCycleSpaceActive by remember { mutableStateOf(false) }
    var pendingCharacterLayout by remember { mutableStateOf<KeyboardCharacterLayout?>(null) }
    var layoutSwitcherRevision by remember { mutableIntStateOf(0) }
    var showLayoutSwitcher by remember { mutableStateOf(false) }

    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var showGamepadGuide by rememberSaveable { mutableStateOf(false) }
    var pendingGamepadMode by rememberSaveable { mutableStateOf<Int?>(null) }

    val volumeHost = remember(context) { context.findRemoteVolumeKeyHost() }
    DisposableEffect(volumeHost, sideVolume, isKeyboardActive, launchMode, session.host, session.inputEnabled, lifecycleOwner) {
        val held = linkedSetOf<Int>()
        fun clear() {
            volumeHost?.setRemoteVolumeKeyHandler(null)
            if (held.isNotEmpty()) btManager.sendConsumerControl(null)
            held.clear()
        }
        fun bind() {
            if (sideVolume.routes(launchMode, isKeyboardActive, session.inputEnabled)) {
                volumeHost?.setRemoteVolumeKeyHandler { code, down ->
                    if (down) {
                        held.add(code)
                        btManager.sendConsumerControl(consumerControlForHardwareVolumeKey(code))
                        val vibrate = if (launchMode == InputMode.MEDIA_PRESENTATION.id)
                            sharedPrefs.getBoolean("multimedia_vibration_enabled", isHapticsEnabled) else isHapticsEnabled
                        if (vibrate) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    } else {
                        val active = held.lastOrNull()
                        if (held.remove(code) && code == active) {
                            btManager.sendConsumerControl(held.lastOrNull()?.let(::consumerControlForHardwareVolumeKey))
                        }
                    }
                }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> bind()
                Lifecycle.Event.ON_PAUSE -> clear()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); clear() }
    }

    fun release() {
        pendingCharacterLayout = null
        showLayoutSwitcher = false
        activePressedKeys.clear()
        fnConsumedKeys.clear()
        isFnActive = false
        activeConsumerKey = null
        layoutCycleSpaceActive = false
        btManager.releaseAllInputs()
    }

    DisposableEffect(launchMode, isKeyboardActive, session.host, session.inputEnabled, modifierMode, localShortcut, lifecycleOwner, view) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) release() }
        val focus = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (!focused) release()
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(focus)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
            lifecycleOwner.lifecycle.removeObserver(observer)
            release()
        }
    }

    LaunchedEffect(openKeyboard, canLaunch) {
        if (openKeyboard && canLaunch) {
            release()
            showGamepadGuide = false
            pendingGamepadMode = null
            launchMode = InputMode.KEYBOARD.id
            isKeyboardActive = true
            fromTile = true
            consumeKeyboardRequest()
        }
    }

    LaunchedEffect(isKeyboardActive) {
        if (!isKeyboardActive && fromTile) {
            fromTile = false
            val modes = sharedPrefs.enabledInputModes().map(InputMode::id)
            launchMode = sharedPrefs.getInt("launch_mode", 0).takeIf(modes::contains) ?: modes.first()
        }
    }

    fun switchInputMode(newMode: Int) {
        fromTile = false
        if (shouldShowGamepadGuide(newMode, sharedPrefs.getBoolean("has_seen_gamepad_guide", false))) {
            pendingGamepadMode = newMode
            showGamepadGuide = true
        } else {
            launchMode = newMode
            sharedPrefs.edit { putInt("launch_mode", newMode) }
        }
    }
    var previewHelp by remember { mutableStateOf(false) }

    LaunchedEffect(devModeRefreshTrigger) {
        if (sharedPrefs.getBoolean("is_developer_mode", false)) {
            if (sharedPrefs.getBoolean("mock_gamepad_guide", false)) showGamepadGuide = true
            if (sharedPrefs.getBoolean("mock_troubleshooting_nudge", false)) {
                previewHelp = true
            }
        }
    }

    LaunchedEffect(layoutSwitcherRevision) {
        if (layoutSwitcherRevision > 0) {
            delay(950L)
            showLayoutSwitcher = false
        }
    }

    LaunchedEffect(sharedPrefs, pickingHost, devModeRefreshTrigger) {
        if (pickingHost) return@LaunchedEffect
        val code = dev.arnv.bluke.BuildConfig.VERSION_CODE
        val saved = sharedPrefs.getInt("last_run_version_code", 0)
        val preview = sharedPrefs.getBoolean("is_developer_mode", false) &&
            sharedPrefs.getBoolean("mock_update_popup", false)
        if (preview || shouldShowReleaseNotes(saved, code, sharedPrefs.getBoolean("has_seen_onboarding", false))) {
            showUpdateDialog = true
        }
    }
    if (showUpdateDialog && !pickingHost) {
        ReleaseNotesSheet {
            showUpdateDialog = false
            sharedPrefs.edit {
                putBoolean("mock_update_popup", false)
                putInt("last_run_version_code", dev.arnv.bluke.BuildConfig.VERSION_CODE)
            }
        }
    }

    val isConnected = session.inputEnabled
    var stalled by remember(session) { mutableStateOf(false) }
    LaunchedEffect(session) {
        if (session.busy || session.phase == SessionPhase.STARTING) {
            delay(CONNECTION_HELP_STALL_MILLIS)
            stalled = true
        }
    }
    val guide = if (previewHelp) ConnectionGuide.REJECTED else connectionGuide(session, stalled)
    var dismissed by rememberSaveable(guide, session.target, session.failedHost) { mutableStateOf(false) }

    if (showGamepadGuide) {
        fun closeGuide() {
            showGamepadGuide = false
            pendingGamepadMode = null
            sharedPrefs.edit { putBoolean("mock_gamepad_guide", false) }
        }
        androidx.compose.ui.window.Dialog(onDismissRequest = ::closeGuide,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            GamepadGuide(::closeGuide) {
                sharedPrefs.edit { putBoolean("has_seen_gamepad_guide", true) }
                pendingGamepadMode?.let {
                    launchMode = it
                    sharedPrefs.edit { putInt("launch_mode", it) }
                }
                closeGuide()
                isKeyboardActive = canLaunch
            }
        }
    }

    // Lock Indicator State variables - single source of truth, reactive to local presses and system LED reports
    var isCapsLockActive by rememberSaveable { mutableStateOf(false) }
    var isNumLockActive by rememberSaveable { mutableStateOf(true) }
    var isScrollLockActive by rememberSaveable { mutableStateOf(false) }

    val systemCapsLock = homeUiState.capsLock
    val systemNumLock = homeUiState.numLock
    val systemScrollLock = homeUiState.scrollLock

    LaunchedEffect(isConnected, systemCapsLock, systemNumLock, systemScrollLock, lockSyncMode) {
        if (isConnected && lockSyncMode == "host") {
            isCapsLockActive = systemCapsLock
            isNumLockActive = systemNumLock
            isScrollLockActive = systemScrollLock
        }
    }

    // Track last connected device for reconnection
    var lastConnectedDevice by remember { mutableStateOf<BluetoothDevice?>(null) }

    LaunchedEffect(isConnected, homeUiState.connectedDevice) {
        if (isConnected) {
            homeUiState.connectedDevice?.let {
                lastConnectedDevice = it
            }
        }
    }

    LaunchedEffect(isKeyboardActive, launchMode, session.host, session.inputEnabled, lifecycleOwner) {
        if (isKeyboardActive && session.inputEnabled) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                session.host?.let { btManager.warmInputLink(it) }
            }
        }
    }
    // The phone keyboard needs the IME and follows system orientation.
    val immersiveKeyboard = isKeyboardActive && launchMode != InputMode.PHONE_KEYBOARD.id

    val windowSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize
    val hinge = if (isKeyboardActive) activeHinge() else null
    val tablet = minOf(windowSize.width, windowSize.height) >= 600.dp
    val dualControls = tablet || hinge != null
    var includePad by remember { mutableStateOf(sharedPrefs.getBoolean("keyboard_touchpad", true)) }

    // Toggle orientation and full-screen layout helper automatically
    var mediaLocked by remember(isKeyboardActive, launchMode) { mutableStateOf(false) }
    // A compact split window can still be narrower than 600 dp. Restore the
    // sensor policy on exit even when the layout breakpoint never changed.
    val adaptiveOrientation = dualControls || (context as? Activity)?.isInMultiWindowMode == true
    LaunchedEffect(immersiveKeyboard, adaptiveOrientation, launchMode, mediaLocked) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val window = activity.window ?: return@LaunchedEffect
        if (immersiveKeyboard) {
            try {
                val request = controlOrientation(launchMode, adaptiveOrientation, mediaLocked)
                if (activity.requestedOrientation != request) activity.requestedOrientation = request
            } catch (e: Exception) {
                Log.e("HomeScreen", "Error setting orientation to landscape: ${e.message}")
            }
            // Hide System UI for immersive mechanical keypad experience
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    window.insetsController?.hide(
                        android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars()
                    )
                    window.insetsController?.systemBarsBehavior =
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                } else {
                    @Suppress("DEPRECATION")
                    window.decorView.systemUiVisibility = (
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    )
                }
            } catch (e: Exception) {
                Log.e("HomeScreen", "Error hiding system bars: ${e.message}")
            }
        } else {
            try {
                @Suppress("SourceLockedOrientationActivity")
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
            } catch (e: Exception) {
                Log.e("HomeScreen", "Error restoring user orientation: ${e.message}")
            }
            // Show system UI normally in config mode
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    window.insetsController?.show(
                        android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars()
                    )
                } else {
                    @Suppress("DEPRECATION")
                    window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
                }
            } catch (e: Exception) {
                Log.e("HomeScreen", "Error showing system bars: ${e.message}")
            }
        }
    }

    // Process local screen-press inputs
    fun handleLocalKeyPress(keyCode: Int, down: Boolean) {
        // Sound follows the finger, even when a modifier stays latched on the host.
        soundSynth.playEdge(keyCode, down)
        val isPress = modifierMode.transition(keyCode, down, activePressedKeys) ?: return
        fun consumeModifiers() {
            if (keyCode in 0xe0..0xe7) return
            modifierMode.consumed(activePressedKeys).forEach {
                activePressedKeys.remove(it)
                btManager.sendKey(it, false)
            }
        }
        fun applyPendingCharacterLayoutIfReleased() {
            val shiftStillPressed = activePressedKeys.any {
                it == KeyboardLayouts.MOD_LSHIFT || it == KeyboardLayouts.MOD_RSHIFT
            }
            if (!layoutCycleSpaceActive && !shiftStillPressed) {
                pendingCharacterLayout?.let { nextLayout ->
                    val previous = characterLayout
                    characterLayout = nextLayout
                    sharedPrefs.edit {
                        if (previous != nextLayout) putString(PREVIOUS_LAYOUT, previous.preferenceValue)
                        putString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, nextLayout.preferenceValue)
                    }
                    pendingCharacterLayout = null
                }
            }
        }

        if (keyCode == KeyboardLayouts.KEY_SPACE) {
            val hasPair = recentLayout(characterLayout, sharedPrefs.getString(PREVIOUS_LAYOUT, null)) != characterLayout
            val isShiftPressed = cycleLayout(localShortcut && hasPair, activePressedKeys)
            if (isPress && isShiftPressed && !layoutCycleSpaceActive) {
                if (isHapticsEnabled) {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_PRESS)
                }
                layoutCycleSpaceActive = true
                activePressedKeys.add(keyCode)
                pendingCharacterLayout = recentLayout(
                    pendingCharacterLayout ?: characterLayout,
                    if (pendingCharacterLayout != null) characterLayout.preferenceValue
                    else sharedPrefs.getString(PREVIOUS_LAYOUT, null),
                )
                showLayoutSwitcher = true
                layoutSwitcherRevision++
                return
            }
            if (!isPress && layoutCycleSpaceActive) {
                layoutCycleSpaceActive = false
                activePressedKeys.remove(keyCode)
                consumeModifiers()
                applyPendingCharacterLayoutIfReleased()
                return
            }
        }

        if (keyCode == KeyboardLayouts.KEY_FN) {
            if (isPress && !isFnActive) {
                if (isHapticsEnabled) {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_PRESS)
                }
                isFnActive = true
                activePressedKeys.add(keyCode)
            } else if (!isPress && isFnActive) {
                isFnActive = false
                activePressedKeys.remove(keyCode)
                if (activeConsumerKey != null) {
                    btManager.sendConsumerControl(null)
                    activeConsumerKey = null
                }
            }
            return
        }

        val fnControl = if (isPress && isFnActive) consumerControlForFnKey(keyCode) else null
        if (fnControl != null) {
            if (isHapticsEnabled) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_PRESS)
            }
            if (fnConsumedKeys.add(keyCode)) {
                activePressedKeys.add(keyCode)
                activeConsumerKey = keyCode
                btManager.sendConsumerControl(fnControl)
            }
            return
        }

        if (!isPress && fnConsumedKeys.remove(keyCode)) {
            activePressedKeys.remove(keyCode)
            consumeModifiers()
            if (activeConsumerKey == keyCode) {
                btManager.sendConsumerControl(null)
                activeConsumerKey = null
            }
            return
        }

        if (isPress) {
            if (isHapticsEnabled) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_PRESS)
            }
            if (!activePressedKeys.contains(keyCode)) {
                activePressedKeys.add(keyCode)
                btManager.sendKey(keyCode, true)

                // Only toggle status indicators locally if we are disconnected OR in device-controlled mode.
                // In Host-Controlled mode, we wait for the Host OS to send an LED Output Report (to ensure true sync).
                if (!isConnected || lockSyncMode == "device") {
                    when (keyCode) {
                        0x39 -> isCapsLockActive = !isCapsLockActive // KEY_CAPSLOCK
                        0x47 -> isScrollLockActive = !isScrollLockActive // KEY_SCROLL_LOCK
                        0x53 -> isNumLockActive = !isNumLockActive // KEY_NUM_LOCK
                    }
                }
            }
        } else {
            activePressedKeys.remove(keyCode)
            btManager.sendKey(keyCode, false)
            consumeModifiers()
            applyPendingCharacterLayoutIfReleased()
        }
    }



    AnimatedContent(
        targetState = isKeyboardActive,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        transitionSpec = {
            fadeIn(androidx.compose.animation.core.tween(90)) togetherWith fadeOut(androidx.compose.animation.core.tween(65))
        },
        label = "screen_navigation"
    ) { keyboardActive ->
        if (keyboardActive) {
            val caseColorVal = Color(selectedKeyboardTheme.caseArgb)
            val caseMetallic = selectedKeyboardTheme.caseMetallic
            val caseBrush = if (caseMetallic) {
                Brush.linearGradient(
                    colors = listOf(
                        caseColorVal,
                        caseColorVal.copy(alpha = 0.85f),
                        caseColorVal.copy(alpha = 0.7f),
                        caseColorVal,
                        caseColorVal.copy(alpha = 0.9f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(500f, 500f)
                )
            } else {
                SolidColor(caseColorVal)
            }

            when (launchMode) {
                1, 2, 4, InputMode.PHONE_KEYBOARD.id -> {
                    val darkScheme = darkColorScheme(
                        primary = MaterialTheme.colorScheme.primary,
                        background = Color(0xFF141218),
                        surface = Color(0xFF141218),
                        surfaceVariant = Color(0xFF2B2930),
                        onBackground = Color(0xFFE6E0E9),
                        onSurface = Color(0xFFE6E0E9),
                        onSurfaceVariant = Color(0xFFCBC4D0)
                    )
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
                    ) {
                    MaterialTheme(colorScheme = if (launchMode == InputMode.PHONE_KEYBOARD.id) MaterialTheme.colorScheme else darkScheme) {
                        when (launchMode) {
                            1 -> {
                                TouchpadView(
                                    btManager = btManager,
                                    onClose = { closeControls() },
                                    launchMode = launchMode,
                                    onModeChange = { newMode -> 
                                        switchInputMode(newMode)
                                    },
                                    sharedPrefs = sharedPrefs,
                                    caseBrush = caseBrush,
                                )
                            }
                            2 -> {
                                GamepadView(
                                    reportSaveFailure = layoutNotice,
                                    btManager = btManager,
                                    onClose = { closeControls() },
                                    launchMode = launchMode,
                                    onModeChange = { newMode -> 
                                        switchInputMode(newMode)
                                    },
                                    sharedPrefs = sharedPrefs,
                                    caseBrush = caseBrush
                                )
                            }
                            4 -> {
                                MediaPresentationView(
                                    btManager = btManager,
                                    onClose = { closeControls() },
                                    launchMode = launchMode,
                                    onModeChange = { newMode ->
                                        switchInputMode(newMode)
                                    },
                                    sharedPrefs = sharedPrefs,
                                    isConnected = isConnected,
                                    onRotationLock = { mediaLocked = it },
                                )
                            }
                            InputMode.PHONE_KEYBOARD.id -> {
                                fun configuration() = Triple(sharedPrefs.getString(HOST_LAYOUT_PREFERENCE, null),
                                    sharedPrefs.getString(UNICODE_ENTRY_MODE_PREFERENCE, null),
                                    sharedPrefs.getString(ImeKeyBar.PREF_KEY, null))
                                var config by remember { mutableStateOf(configuration()) }
                                androidx.lifecycle.compose.LifecycleResumeEffect(sharedPrefs) {
                                    config = configuration()
                                    onPauseOrDispose {}
                                }
                                key(session.host, config) {
                                    // Retire the raw editor, composition and latched keys on host changes.
                                    PhoneKeyboardView(
                                        draft = phoneDraft,
                                        isConnected = isConnected,
                                        sharedPrefs = sharedPrefs,
                                        soundSynth = soundSynth,
                                        launchMode = launchMode,
                                        onModeChange = { newMode -> switchInputMode(newMode) },
                                        onClose = { closeControls() },
                                        inputEpoch = { btManager.inputEpochFor(session.host) },
                                        sendKey = btManager::sendQueuedKey,
                                        releaseAll = btManager::releaseAllInputs,
                                        touchpad = {
                                            CombinedPad(btManager, sharedPrefs, embedded = true) {
                                                if (isHapticsEnabled) view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                }
                else -> {
                    var pinnedPad by remember(dualControls, session.host, isKeyboardActive, session.inputEnabled) { mutableStateOf(false) }
                    var peekingPad by remember(dualControls, session.host, isKeyboardActive, session.inputEnabled) { mutableStateOf(false) }
                    var summoned by remember(dualControls, session.host, isKeyboardActive, session.inputEnabled) { mutableStateOf(false) }
                    val temporaryPad = !dualControls && (pinnedPad || peekingPad || summoned)
                    BackHandler(enabled = temporaryPad) { pinnedPad = false; peekingPad = false; summoned = false }
                    ControlPanes(hinge, dualControls && includePad, case = caseBrush, tablet = dualControls,
                        upper = {
                            TabletopControls(homeUiState.connectedDevice?.name ?: uiResources.getString(R.string.ui_no_host),
                                isConnected, Color(selectedKeyboardTheme.accentStyle.backgroundArgb), btManager::sendConsumerControl)
                        }, toolbar = {
                        val activeDevice = homeUiState.connectedDevice ?: lastConnectedDevice ?: btManager.getReconnectTarget()
                        DeckToolbar(
                            btManager, activeDevice?.name ?: uiResources.getString(R.string.ui_no_host),
                            dualControls, includePad, temporaryPad, isConnected,
                            isCapsLockActive, isNumLockActive, isScrollLockActive, selectedGeometry,
                            currentSoundProfileName, selectedKeyboardTheme, isMuted,
                            soundPage = soundPage, themePage = themePage,
                            exit = { closeControls() },
                            togglePad = {
                                includePad = !includePad
                                sharedPrefs.edit { putBoolean("keyboard_touchpad", includePad) }
                            },
                            pinPad = {
                                if (!temporaryPad) release()
                                pinnedPad = !temporaryPad
                                summoned = false
                            },
                            summonPad = {
                                if (!temporaryPad) {
                                    release()
                                    summoned = true
                                }
                            },
                            peekPad = { held ->
                                if (held) release()
                                peekingPad = held
                            },
                            selectMode = ::switchInputMode,
                            selectGeometry = { value ->
                                selectedGeometry = value
                                sharedPrefs.edit { putString(KEYBOARD_GEOMETRY_PREFERENCE, value.name) }
                                soundSynth.playPress()
                            },
                            selectTheme = { theme ->
                                updateProfile {
                                    withContext(Dispatchers.IO) { keyboardThemeRepository.selectTheme(theme.id) }
                                    themePage = null
                                    selectedKeyboardTheme = theme
                                    soundSynth.playPress()
                                }
                            },
                            selectSound = { id ->
                                updateProfile {
                                    currentSoundProfileName = withContext(Dispatchers.IO) {
                                        soundSynth.selectSoundProfile(id)
                                        soundSynth.getSelectedSoundProfileName()
                                    }
                                    soundPage = null
                                    soundSynth.playPress()
                                }
                            },
                            soundId = soundSynth.getSelectedSoundProfileId(),
                            cycleMode = {
                                val enabledModes = sharedPrefs.enabledInputModes().map(InputMode::id)
                                val currentIndexInEnabled = enabledModes.indexOf(launchMode)
                                val nextIndex = (currentIndexInEnabled + 1) % enabledModes.size
                                val nextMode = enabledModes[nextIndex]
                                switchInputMode(nextMode)
                                if (isHapticsEnabled) {
                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                }
                            },
                            cycleGeometry = {
                                val savedSet = sharedPrefs.getStringSet(CYCLE_KEYBOARD_GEOMETRIES_PREFERENCE, null)
                                val enabledLayouts = if (savedSet == null) {
                                    KeyboardGeometry.entries
                                } else {
                                    KeyboardGeometry.entries.filter { savedSet.contains(it.name) }
                                }.ifEmpty { KeyboardGeometry.entries }
                                val currentIndexInEnabled = enabledLayouts.indexOf(selectedGeometry)
                                val nextIndex = if (currentIndexInEnabled < 0) 0 else (currentIndexInEnabled + 1) % enabledLayouts.size
                                selectedGeometry = enabledLayouts[nextIndex]
                                sharedPrefs.edit { putString(KEYBOARD_GEOMETRY_PREFERENCE, selectedGeometry.name) }
                                soundSynth.playPress()
                            },
                            cycleSound = {
                                updateProfile {
                                    val (name, page) = withContext(Dispatchers.IO) {
                                        val packs = dev.arnv.bluke.sound.CustomSoundPackRepository(context).listPacks()
                                        val ids = soundSynth.cycleSoundProfile(soundCycleSelection(sharedPrefs, packs.map { it.id }))
                                        val index = ids.indexOf(soundSynth.getSelectedSoundProfileId())
                                        soundSynth.getSelectedSoundProfileName() to
                                            if (index < 0) null else CyclePage(index + 1, ids.size)
                                    }
                                    currentSoundProfileName = name
                                    soundPage = page
                                    themePage = null
                                    soundSynth.playPress()
                                }
                            },
                            cycleTheme = {
                                updateProfile {
                                    val availableThemes = withContext(Dispatchers.IO) { keyboardThemeRepository.allThemes() }
                                    val savedThemeIds = sharedPrefs.getStringSet(
                                        CYCLE_KEYBOARD_THEMES_PREFERENCE,
                                        null,
                                    )
                                    val enabledThemes = if (savedThemeIds == null) {
                                        availableThemes
                                    } else {
                                        availableThemes.filter { theme -> theme.id in savedThemeIds }
                                    }.ifEmpty { availableThemes }
                                    val currentIndex = enabledThemes.indexOfFirst {
                                        it.id == selectedKeyboardTheme.id
                                    }
                                    val nextIndex = if (currentIndex < 0) {
                                        0
                                    } else {
                                        (currentIndex + 1) % enabledThemes.size
                                    }
                                    selectedKeyboardTheme = enabledThemes[nextIndex]
                                    themePage = CyclePage(nextIndex + 1, enabledThemes.size)
                                    soundPage = null
                                    withContext(Dispatchers.IO) { keyboardThemeRepository.selectTheme(selectedKeyboardTheme.id) }
                                    soundSynth.playPress()
                                }
                            },
                            caps = {
                                if (isConnected) {
                                    btManager.sendKey(0x39, true)
                                    btManager.sendKey(0x39, false)
                                    if (lockSyncMode == "device") {
                                        isCapsLockActive = !isCapsLockActive
                                    }
                                } else {
                                    isCapsLockActive = !isCapsLockActive
                                }
                            },
                            num = {
                                if (isConnected) {
                                    btManager.sendKey(0x53, true)
                                    btManager.sendKey(0x53, false)
                                    if (lockSyncMode == "device") {
                                        isNumLockActive = !isNumLockActive
                                    }
                                } else {
                                    isNumLockActive = !isNumLockActive
                                }
                            },
                            scroll = {
                                if (isConnected) {
                                    btManager.sendKey(0x47, true)
                                    btManager.sendKey(0x47, false)
                                    if (lockSyncMode == "device") {
                                        isScrollLockActive = !isScrollLockActive
                                    }
                                } else {
                                    isScrollLockActive = !isScrollLockActive
                                }
                            },
                            mute = {
                                val muted = !isMuted
                                isMuted = muted
                                soundSynth.setMute(muted)
                                sharedPrefs.edit { putBoolean("key_sound_enabled", !muted) }
                            },
                        )
                    }, keyboard = {
                        KeyboardSurface(temporaryPad, dualControls) {
                            if (!temporaryPad) KeyboardView(
                                geometry = selectedGeometry,
                                theme = selectedKeyboardTheme,
                                characterLayout = characterLayout,
                                activePressedKeys = activePressedKeys,
                                isConnected = isConnected,
                                isCapsLockActive = isCapsLockActive,
                                isNumLockActive = isNumLockActive,
                                isScrollLockActive = isScrollLockActive,
                                isFnActive = isFnActive,
                                keySensitivity = keySensitivity,
                                summon = if (touchpadKey && !dualControls) ({ release(); summoned = true }) else null,
                                onKeyPressChange = { code, press -> handleLocalKeyPress(code, press) }
                            )
                            if (temporaryPad) {
                                CombinedPad(btManager, sharedPrefs,
                                    dismissOnIdle = if (summoned) ({ summoned = false }) else null) {
                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                            }
                            KeyboardLayoutSwitcherOverlay(
                                visible = showLayoutSwitcher,
                                selectedLayout = pendingCharacterLayout ?: characterLayout,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }, pad = {
                        CombinedPad(btManager, sharedPrefs) {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                        }
                    })
                }
            }
        } else {
            // Configuration & Setup Portrait Screen
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            if (pickingHost) IconButton(returnToDashboard) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                            }
                        },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(id = R.string.app_name),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.clickable {
                                        easterEggClicks++
                                        if (easterEggClicks < 5) {
                                            android.widget.Toast.makeText(context, uiResources.getQuantityString(R.plurals.ui_d_more_clicks_to_activate, 5 - easterEggClicks, 5 - easterEggClicks), android.widget.Toast.LENGTH_SHORT).show()
                                        } else {
                                            easterEggClicks = 0
                                            val intent = Intent(Intent.ACTION_VIEW, "https://www.youtube.com/watch?v=dQw4w9WgXcQ".toUri())
                                            context.startActivity(intent)
                                        }
                                    }
                                )
                            }
                        },
                        actions = {
                            if (!pickingHost) PassthroughAction { origin ->
                                val intent = Intent(context, dev.arnv.bluke.PassthroughActivity::class.java)
                                if (origin != null) {
                                    intent.putExtra("hub_x", origin.x).putExtra("hub_y", origin.y)
                                    context.startActivity(intent, android.app.ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle())
                                } else context.startActivity(intent)
                            }
                            IconButton(onClick = {
                                context.startActivity(Intent(context, dev.arnv.bluke.SettingsActivity::class.java))
                            }) {
                                Icon(Icons.Default.Settings, contentDescription = uiResources.getString(R.string.ui_settings))
                            }
                        }
                    )
                }
            ) { innerPadding ->
                // Immersive Hub UI
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    if (btState.blocksInputLaunch()) {
                        ProfileNotSupportedScreen(
                            bluetoothState = btState,
                            onEnableBluetooth = {
                                btLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            },
                            onOpenSettings = {
                                context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.fromParts("package", context.packageName, null)))
                            },
                            onRetry = btManager::retryBluetoothCapabilities
                        )
                    } else {
                        var isPairedExpanded by rememberSaveable { mutableStateOf(true) }
                        var isDiscoveredExpanded by rememberSaveable { mutableStateOf(true) }
                        val connectedDeviceState = homeUiState.connectedDevice.takeIf { session.inputEnabled }

                        var reveal by rememberSaveable(hideUnknownDevices, hideUnsupportedDevices) { mutableStateOf(false) }
                        val active = connectedDeviceState?.address ?: homeUiState.connectionTargetAddress
                        val devices = remember(bondedDevices, scannedDevices, active, reveal, hideUnknownDevices,
                            hideUnsupportedDevices, visibility.hint) {
                            visibleHosts(bondedDevices, scannedDevices, active, reveal,
                                { it.address }) { device ->
                                val name = runCatching { device.name }.getOrNull()
                                (!hideUnknownDevices || !name.isNullOrBlank()) &&
                                    (!hideUnsupportedDevices || classifyDevice(name, device).isSupported)
                            }
                        }
                        val guidance = pairingHint(session.phase, homeUiState.scan, devices, visibility.hint)
                            .takeUnless { session.recovery != null && !dismissed && !isScanning && !visibility.visible }
                        LaunchedEffect(visibility.hint) {
                            if (visibility.hint == PairingHint.BONDED) {
                                isPairedExpanded = true
                                reveal = true
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = if (canLaunch) 144.dp else 24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            val toggleScan: () -> Unit = {
                                if (isScanning) btManager.stopScanning() else {
                                    isDiscoveredExpanded = true
                                    reveal = false
                                    if (!visibility.visible) visibility.reset()
                                    btManager.startScanning()
                                }
                            }
                            val showHidden: () -> Unit = {
                                reveal = !reveal
                                if (reveal) {
                                    isPairedExpanded = true
                                    isDiscoveredExpanded = true
                                }
                            }
                            item {
                                if (session.canOpenControls) {
                                    DiscoveryPanel(guidance, devices.hidden, visibility, toggleScan, showHidden,
                                        wireless = ble != null,
                                        resumeAdvertising = if (ble?.paused == true) ({ ble.start() }) else null,
                                        useBle = if (experiments && !pickingHost && switchConnection != null) ({ changeTransport = true }) else null,
                                        help = {
                                        context.startActivity(Intent(context, HelpActivity::class.java)
                                            .putExtra("guide", guidance?.name ?: guide?.name))
                                    }, session = session, service = btState, scanning = isScanning, revealed = devices.revealed)
                                } else {
                                    StatusHeaderCard(btState, homeUiState.hidLifecycleState, isScanning,
                                        toggleScan, btManager::restartHidService, session, explainPairing = true,
                                        showingWaitingGuide = (guide == ConnectionGuide.WAITING || guide == ConnectionGuide.RECONNECTING) && !dismissed)
                                }
                                if (ble == null && connectedDeviceState != null &&
                                    (guide == null || dismissed)
                                ) {
                                    PairingTip(connectedDeviceState.address, InputMode.fromId(launchMode), btManager.pairingHistory, sharedPrefs)
                                }
                                if (ble != null && !pendingConnection && !isScanning &&
                                    (ble.status != dev.arnv.bluke.bluetooth.RelayStatus.Advertising || ble.requestedHost != null || ble.looping)) {
                                    dev.arnv.bluke.RelayRecoveryHelp(ble)
                                }
                            }
                            if (guide != null && !dismissed && guidance == null) {
                                item(key = "connection-guide") {
                                    ConnectionGuideCard(guide,
                                        onRestore = if (experiments && !pickingHost && switchConnection != null) ({ changeTransport = true }) else null,
                                        onSettings = {
                                            context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
                                        },
                                        onOpenHelp = { context.startActivity(Intent(context, HelpActivity::class.java).putExtra("guide", guide.name)) },
                                        onDismiss = {
                                            dismissed = true
                                            previewHelp = false
                                            sharedPrefs.edit { putBoolean("mock_troubleshooting_nudge", false) }
                                        },
                                    )
                                }
                            }

                            DeviceListSection(
                                bluetoothState = btState,
                                pending = pendingConnection,
                                lifecycle = homeUiState.hidLifecycleState,
                                connectedDevice = connectedDeviceState,
                                connectionTargetAddress = homeUiState.connectionTargetAddress,
                                bondedDevices = bondedDevices,
                                scannedDevices = scannedDevices,
                                devices = devices,
                                showMacAddress = showMacAddress,
                                isPairedExpanded = isPairedExpanded,
                                isDiscoveredExpanded = isDiscoveredExpanded,
                                onPairedExpandedChange = { isPairedExpanded = it },
                                onDiscoveredExpandedChange = { isDiscoveredExpanded = it },
                                onConnect = { device ->
                                    visibility.reset()
                                    btManager.connectDevice(device)
                                },
                                onCancel = cancelAttempt,
                                onDisconnect = btManager::disconnectDevice
                            )
                        }
                    }

                    // Keep offline previews secondary to pairing.
                    if (canLaunch) Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)
                                )
                            )
                            .navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 24.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Circular Mode Toggle Indicator Button
                            IconButton(
                                onClick = {
                                    val enabledModes = sharedPrefs.enabledInputModes().map(InputMode::id)
                                    val currentIndex = enabledModes.indexOf(launchMode)
                                    val nextMode = enabledModes[(currentIndex + 1) % enabledModes.size]
                                    launchMode = nextMode
                                    sharedPrefs.edit { putInt("launch_mode", nextMode) }
                                    if (isHapticsEnabled) {
                                        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                    }
                                },
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .testTag("mode_toggle_btn")
                            ) {
                                val modeIcon = when (launchMode) {
                                    1 -> Icons.Default.Mouse
                                    2 -> Icons.Default.SportsEsports
                                    4 -> Icons.Filled.SmartDisplay
                                    InputMode.PHONE_KEYBOARD.id -> Icons.Default.PhoneAndroid
                                    else -> Icons.Default.Keyboard
                                }
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = uiResources.getString(R.string.ui_cycle_input_mode),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            // Dynamic Launch Option button
                            Button(
                                onClick = {
                                    if (shouldShowGamepadGuide(launchMode, sharedPrefs.getBoolean("has_seen_gamepad_guide", false))) {
                                        showGamepadGuide = true
                                    } else {
                                        isKeyboardActive = canLaunch
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 64.dp)
                                    .testTag("start_keyboard_btn"),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (session.inputEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = if (session.inputEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                val launchText = when (launchMode) {
                                    1 -> uiResources.getString(R.string.ui_launch_touchpad)
                                    2 -> uiResources.getString(R.string.ui_launch_gamepad)
                                    4 -> uiResources.getString(R.string.ui_launch_multimedia)
                                    InputMode.PHONE_KEYBOARD.id -> uiResources.getString(R.string.ui_phone_keyboard)
                                    else -> uiResources.getString(R.string.ui_launch_keyboard)
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = uiResources.getString(R.string.ui_launch_icon),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = launchText,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

            }
        }
    }
}

}


@Composable
private fun LockSegment(label: String, active: Boolean, action: () -> Unit) {
    val fill by animateColorAsState(
        if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        label = "Lock selection",
    )
    Box(
        Modifier.width(38.dp).height(24.dp).clip(RoundedCornerShape(6.dp))
            .background(fill).toggleable(active, role = androidx.compose.ui.semantics.Role.Switch) { action() },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else Color.White.copy(alpha = .8f),
            fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (active) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
            .size(3.dp).background(MaterialTheme.colorScheme.onPrimaryContainer, CircleShape))
    }
}

// Each tap starts a fresh hint, even when the cycle contains a single item.
internal class CyclePage(val number: Int, val total: Int)

private fun cycleLabel(name: String, page: CyclePage?): String =
    if (page == null || page.total <= 1) name else "$name  ·  ${page.number}/${page.total}"

@Composable
private fun DeckLabel(label: String, limit: androidx.compose.ui.unit.Dp) {
    Text(label, Modifier.widthIn(max = limit), color = Color.White, fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun ThemeSample(theme: KeyboardThemeDefinition, compact: Boolean = false) {
    val swatches = if (compact) listOf(theme.alphaStyle, theme.modifierStyle, theme.accentStyle)
        .map { Color(it.backgroundArgb) } else KeyboardThemeCatalog.previewColors(theme)
    Row(Modifier.clip(RoundedCornerShape(if (compact) 4.dp else 7.dp)),
        horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        for (swatch in swatches) {
            val color = if (compact) animateColorAsState(swatch, label = "Key color").value else swatch
            Box(Modifier.size(if (compact) 5.dp else 8.dp, if (compact) 12.dp else 22.dp)
                .background(color, RoundedCornerShape(1.dp)))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DeckToolbar(
    btManager: BluetoothKeyboardManager, deviceName: String, dualControls: Boolean, includePad: Boolean,
    temporaryPad: Boolean, isConnected: Boolean, isCapsLockActive: Boolean, isNumLockActive: Boolean,
    isScrollLockActive: Boolean, selectedGeometry: KeyboardGeometry, currentSoundProfileName: String,
    selectedKeyboardTheme: KeyboardThemeDefinition, isMuted: Boolean,
    exit: () -> Unit, togglePad: () -> Unit, pinPad: () -> Unit, peekPad: (Boolean) -> Unit,
    cycleMode: () -> Unit, cycleGeometry: () -> Unit, cycleSound: () -> Unit, cycleTheme: () -> Unit,
    caps: () -> Unit, num: () -> Unit, scroll: () -> Unit, mute: () -> Unit,
    summonPad: () -> Unit = pinPad,
    selectMode: (Int) -> Unit = { cycleMode() },
    selectGeometry: (KeyboardGeometry) -> Unit = {},
    selectTheme: (KeyboardThemeDefinition) -> Unit = {},
    selectSound: (String) -> Unit = {},
    soundId: String? = null,
    soundPage: CyclePage? = null,
    themePage: CyclePage? = null,
) {
    val context = LocalContext.current
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val book = LocalBook.current
    val layoutName = stringResource(selectedGeometry.labelRes)
    val prefs = remember(context) { context.getSharedPreferences("app_prefs", 0) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Budget for the disconnected state, including the separate reconnect action.
        val wide = book == null && maxWidth >= 1160.dp
        val showScroll = wide || (book != null && book.right >= 534.dp)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        val density = androidx.compose.ui.platform.LocalDensity.current
        fun nameWidth(name: String) = with(density) {
            measurer.measure(name, style, maxLines = 1).size.width.toDp() + 1.dp
        }
        // Reserve the controls first. A hinge splits the available label space into two budgets.
        val modeName = stringResource(R.string.ui_keyboard)
        val modeWidth = nameWidth(modeName) + 4.dp
        val layoutWidth = nameWidth(layoutName) + 4.dp
        val controls = ToolbarEdge * 2 + (ToolbarPillInset * 2 + ToolbarIconSize) * 9 +
            ToolbarGap * 8 + 82.dp + 1.dp + 12.dp
        val available = maxWidth - controls - (if (wide) 300.dp else 0.dp)
        val roomForMode = (book?.let { it.left - 202.dp } ?: available) >= modeWidth
        val rightSpace = book?.let { it.right - (if (showScroll) 302.dp else 262.dp) }
            ?: (available - if (roomForMode) modeWidth else 0.dp)
        val roomForLayout = rightSpace >= layoutWidth
        val labelSpace = (rightSpace - if (roomForLayout) layoutWidth else 0.dp).coerceAtLeast(0.dp)
        val soundWidth = nameWidth(currentSoundProfileName)
        val themeWidth = nameWidth(selectedKeyboardTheme.name)
        val showBoth = labelSpace >= 152.dp || soundWidth + themeWidth <= labelSpace
        val soundLimit = if (showBoth) (labelSpace - themeWidth).coerceIn(
            minOf(soundWidth, labelSpace * .58f), labelSpace) else labelSpace.coerceAtLeast(0.dp)
        val themeLimit = if (showBoth) labelSpace - minOf(soundLimit, soundWidth) else labelSpace
        val showSound = showBoth || soundWidth <= soundLimit
        val showTheme = showBoth || (!showSound && themeWidth <= themeLimit)
        val left: @Composable () -> Unit = {
            // Left Section: Exit, Connection status and Reconnect Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ToolbarGap)
            ) {
                // Exit Button (Pill style to match other buttons)
                ControlHint(uiResources.getString(R.string.ui_close)) {
                    Row(
                        modifier = Modifier
                            .toolbarSurface()
                            .clickable(onClick = exit)
                            .padding(horizontal = ToolbarPillInset)
                            .testTag("exit_keyboard_btn"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = uiResources.getString(R.string.ui_exit),
                            tint = Color.White,
                            modifier = Modifier.size(ToolbarIconSize)
                        )
                        if (wide) {
                            Spacer(Modifier.width(4.dp))
                            DeckLabel(stringResource(R.string.ui_close), 48.dp)
                        }
                    }
                }

                if (dualControls) ToolbarPill(hint = stringResource(if (includePad) R.string.desk_hide else R.string.desk_show), onClick = togglePad) {
                    Icon(androidx.compose.ui.res.painterResource(if (includePad) R.drawable.ic_touchpad else R.drawable.ic_touchpad_off), stringResource(if (includePad) R.string.desk_hide else R.string.desk_show),
                        Modifier.size(ToolbarIconSize), tint = Color.White)
                    if (wide) {
                        Spacer(Modifier.width(4.dp))
                        DeckLabel(stringResource(R.string.ui_touchpad), 64.dp)
                    }
                }
                else PhonePadSwitch(temporaryPad, toggle = pinPad, peek = peekPad, summon = summonPad)
                // Rotating Mode Switcher
                ModeChoice(InputMode.KEYBOARD.id, selectMode, cycleMode) { tap ->
                    ControlHint(uiResources.getString(R.string.ui_next_input_mode), hoverOnly = true) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .combinedClickable(
                                    onClickLabel = uiResources.getString(R.string.ui_next_input_mode),
                                    onLongClickLabel = uiResources.getString(R.string.ui_configure_input_mode_cycle),
                                    onClick = tap,
                                    onLongClick = {
                                        context.startActivity(Intent(context, QuickCycleActivity::class.java))
                                    },
                                )
                                .padding(horizontal = ToolbarPillInset)
                                .testTag("keyboard_mode_cycle_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Keyboard,
                                contentDescription = uiResources.getString(if (roomForMode) R.string.ui_switch_mode else R.string.ui_keyboard_mode),
                                tint = Color.White,
                                modifier = Modifier.size(ToolbarIconSize)
                            )
                            if (roomForMode) DeckLabel(modeName, modeWidth - 4.dp)
                        }
                    }
                }

                HostControl(btManager, isConnected, deviceName, exit, compact = !wide || !isConnected)
            }

        }
        val right: @Composable () -> Unit = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    Modifier.toolbarSurface().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LockSegment(stringResource(R.string.ui_caps), isCapsLockActive, caps)
                    LockSegment(stringResource(R.string.ui_num), isNumLockActive, num)
                    if (showScroll) LockSegment(stringResource(R.string.ui_scr), isScrollLockActive, scroll)
                }

                // 2. Layout Selector Pill
                ToolbarChoice(cycleGeometry, { close ->
                    val enabled = prefs.getStringSet(CYCLE_KEYBOARD_GEOMETRIES_PREFERENCE, null)
                    for (item in KeyboardGeometry.entries.filter { enabled == null || it.name in enabled }.ifEmpty { KeyboardGeometry.entries }) {
                        ToolbarOption(stringResource(item.labelRes), item == selectedGeometry) { close(); selectGeometry(item) }
                    }
                }) { tap ->
                    ControlHint(layoutName, hoverOnly = true) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface().testTag("deck_layout")
                                .combinedClickable(
                                    onClickLabel = uiResources.getString(R.string.ui_next_keyboard_layout),
                                    onLongClickLabel = uiResources.getString(R.string.ui_configure_keyboard_layout_cycle),
                                    onClick = tap,
                                    onLongClick = {
                                        context.startActivity(Intent(context, KeyboardLayoutsActivity::class.java))
                                    },
                                )
                                .padding(horizontal = ToolbarPillInset),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.SpaceDashboard,
                                contentDescription = if (roomForLayout) uiResources.getString(R.string.ui_layout) else layoutName,
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(ToolbarIconSize)
                            )
                            if (roomForLayout) {
                                Spacer(Modifier.width(4.dp))
                                DeckLabel(layoutName, layoutWidth - 4.dp)
                            }
                        }
                    }
                }

                // 3. Switch Selector Pill
                val soundLabel = cycleLabel(currentSoundProfileName, soundPage)
                ToolbarChoice(cycleSound, { close ->
                    val options by produceState<List<Pair<String, String>>?>(null) {
                        value = withContext(Dispatchers.IO) {
                            val packs = dev.arnv.bluke.sound.CustomSoundPackRepository(context).listPacks()
                            val enabled = soundCycleSelection(prefs, packs.map { it.id })
                            (SwitchType.entries.map { dev.arnv.bluke.sound.builtInSoundProfileId(it) to it.displayName } +
                                packs.map { dev.arnv.bluke.sound.customSoundProfileId(it.id) to it.name }).filter { it.first in enabled }
                        }
                    }
                    if (options == null) LinearProgressIndicator()
                    options?.forEach { (id, name) -> ToolbarOption(name, soundId == id) { close(); selectSound(id) } }
                }) { tap ->
                    ControlHint(soundLabel, hoverOnly = true, reveal = soundPage.takeIf { !showSound || soundWidth > soundLimit }) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .combinedClickable(
                                    onClickLabel = uiResources.getString(R.string.ui_next_key_sound),
                                    onLongClickLabel = uiResources.getString(R.string.ui_manage_key_sounds),
                                    onClick = tap,
                                    onLongClick = {
                                        context.startActivity(Intent(context, SoundPacksActivity::class.java))
                                    },
                                )
                                .padding(horizontal = ToolbarPillInset),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = soundLabel,
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(ToolbarIconSize)
                            )
                            if (showSound) {
                                Spacer(Modifier.width(4.dp))
                                DeckLabel(currentSoundProfileName, soundLimit)
                            }
                        }
                    }
                }

                val themeLabel = cycleLabel(selectedKeyboardTheme.name, themePage)
                ToolbarChoice(cycleTheme, { close ->
                    val options by produceState<List<KeyboardThemeDefinition>?>(null) {
                        value = withContext(Dispatchers.IO) {
                            val all = KeyboardThemeRepository(context).allThemes()
                            val enabled = prefs.getStringSet(CYCLE_KEYBOARD_THEMES_PREFERENCE, null)
                            all.filter { enabled == null || it.id in enabled }.ifEmpty { all }
                        }
                    }
                    if (options == null) LinearProgressIndicator()
                    options?.forEach { theme ->
                        ToolbarOption(theme.name, theme.id == selectedKeyboardTheme.id, mark = { ThemeSample(theme) }) { close(); selectTheme(theme) }
                    }
                }) { tap ->
                    ControlHint(themeLabel, hoverOnly = true, reveal = themePage.takeIf { !showTheme || themeWidth > themeLimit }) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .semantics { contentDescription = themeLabel }
                                .combinedClickable(
                                    onClickLabel = uiResources.getString(R.string.ui_next_keyboard_theme),
                                    onLongClickLabel = uiResources.getString(R.string.ui_customize_keyboard_themes),
                                    onClick = tap,
                                    onLongClick = {
                                        context.startActivity(
                                            Intent(context, KeyboardThemesActivity::class.java),
                                        )
                                    },
                                )
                                .padding(horizontal = ToolbarPillInset),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ThemeSample(selectedKeyboardTheme, compact = true)
                            if (showTheme) {
                                Spacer(Modifier.width(4.dp))
                                DeckLabel(selectedKeyboardTheme.name, themeLimit)
                            }
                        }
                    }
                }

                // 5. Mute Speaker Button
                ControlHint(uiResources.getString(if (isMuted) R.string.ui_key_sounds_off else R.string.ui_key_sounds_on)) {
                    Box(
                        modifier = Modifier
                            .width(36.dp).toolbarSurface()
                            .clickable(onClick = mute)
                            .testTag("mute_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = uiResources.getString(if (isMuted) R.string.ui_key_sounds_off else R.string.ui_key_sounds_on),
                            tint = Color.White,
                            modifier = Modifier.size(ToolbarIconSize)
                        )
                    }
                }
                ModeSettings(dev.arnv.bluke.KeyboardSettingsActivity::class.java)
            }
        }

        if (book == null) CompactInputToolbar {
            left()
            right()
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            CompactInputToolbar(Modifier.width(book.left)) { left() }
            CompactInputToolbar(Modifier.width(book.right)) { right() }
        }
    }
}


@Composable
private fun PairingTip(
    address: String,
    mode: InputMode,
    history: dev.arnv.bluke.bluetooth.PairingHistory,
    prefs: android.content.SharedPreferences,
) {
    val context = LocalContext.current
    fun needsReview() = mode.capabilities.firstOrNull {
        // For unknown installations, avoid prompting about an optional control in another view.
        (history.observedRevision(address) > 0 || it == mode.capabilities.first()) &&
            history.shouldSuggest(address, it)
    }
    var visible by remember(address, mode) { mutableStateOf(needsReview()) }
    DisposableEffect(address, prefs, history, mode) {
        val key = history.promptKey(address)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == null || changed == dev.arnv.bluke.bluetooth.APPLE_PROFILE ||
                changed == key || changed.startsWith(key + "_")
            ) visible = needsReview()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        visible = needsReview()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val capability = visible ?: return
    val controller = capability == dev.arnv.bluke.bluetooth.HidCapability.CONTROLLER
    val pointer = capability == dev.arnv.bluke.bluetooth.HidCapability.POINTER
    key(capability) {
        Card(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (controller) R.string.pairing_tip_title else R.string.pairing_other_title), style = MaterialTheme.typography.titleMedium)
                val detail = when {
                    history.profileChanged(address) -> R.string.assist_reports
                    history.apple -> R.string.assist_mobile_keys
                    controller -> R.string.pairing_tip_detail
                    pointer -> R.string.pairing_pointer_detail
                    else -> R.string.pairing_other_detail
                }
                Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
                    }) { Text(stringResource(R.string.ui_open_settings)) }
                    TextButton(onClick = { history.dismiss(address, capability) }) { Text(stringResource(R.string.ui_got_it)) }
                }
            }
        }
    }
}

internal fun controlOrientation(mode: Int, adaptiveWindow: Boolean, locked: Boolean): Int = when {
    adaptiveWindow -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    mode == InputMode.MEDIA_PRESENTATION.id ->
        if (locked) ActivityInfo.SCREEN_ORIENTATION_LOCKED else ActivityInfo.SCREEN_ORIENTATION_FULL_USER
    mode == InputMode.PHONE_KEYBOARD.id -> ActivityInfo.SCREEN_ORIENTATION_USER
    else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
}

internal fun SessionSnapshot.shouldReturnToDashboard(previous: String?) =
    inputEnabled && host != null && host != previous
