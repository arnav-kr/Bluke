package dev.arnv.bluke.ui
import android.annotation.SuppressLint
import android.app.Activity
import android.util.Log
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.bluetooth.BluetoothAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.pm.ActivityInfo
import android.os.Build
import dev.arnv.bluke.bluetooth.SessionPhase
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
import androidx.compose.ui.text.font.FontFamily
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
import dev.arnv.bluke.bluetooth.CURRENT_HID_DESCRIPTOR_REVISION
import dev.arnv.bluke.bluetooth.HID_DESCRIPTOR_REVISION_PREFERENCE
import dev.arnv.bluke.bluetooth.requiresHidDescriptorRefresh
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
    soundSynth: KeyboardSoundSynthesizer
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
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
    var isKeyboardActive by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = isKeyboardActive) {
        isKeyboardActive = false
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
    var localShortcut by remember { mutableStateOf(sharedPrefs.getInt("space_mode", 0) == 0) }
    var lockSyncMode by remember { mutableStateOf(sharedPrefs.getString("lock_sync_mode", "host") ?: "host") }
    var launchMode by rememberSaveable {
        val enabledModes = sharedPrefs.enabledInputModes().map(InputMode::id)
        val savedMode = sharedPrefs.getInt("launch_mode", InputMode.KEYBOARD.id)
        mutableIntStateOf(savedMode.takeIf(enabledModes::contains) ?: enabledModes.first())
    }

    // Sound synth switch state
    var currentSwitch by remember { mutableStateOf(soundSynth.getCurrentSwitch()) }
    var currentSoundProfileName by remember { mutableStateOf(soundSynth.getCurrentSoundProfileName()) }

    // Mute state
    var isMuted by rememberSaveable { mutableStateOf(!sharedPrefs.getBoolean("key_sound_enabled", true)) }

    var devModeRefreshTrigger by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, sharedPrefs, soundSynth) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                sideVolume = SideVolume.read(sharedPrefs)
                hideUnknownDevices = sharedPrefs.getBoolean("hide_unknown", false)
                hideUnsupportedDevices = sharedPrefs.getBoolean("hide_unsupported", true)
                showMacAddress = sharedPrefs.getBoolean("show_mac", false)
                val soundEnabled = sharedPrefs.getBoolean("key_sound_enabled", true)
                isMuted = !soundEnabled
                soundSynth.setMute(!soundEnabled)
                currentSwitch = soundSynth.getCurrentSwitch()
                isHapticsEnabled = sharedPrefs.getBoolean("haptics_enabled", true)
                keySensitivity = sharedPrefs.getFloat("key_sensitivity", 6f)
                modifierMode = ModifierMode.read(sharedPrefs)
                localShortcut = sharedPrefs.getInt("space_mode", 0) == 0
                lockSyncMode = sharedPrefs.getString("lock_sync_mode", "host") ?: "host"
                characterLayout = KeyboardCharacterLayout.fromPreference(
                    sharedPrefs.getString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, null)
                )
                selectedGeometry = KeyboardGeometry.fromPreference(
                    sharedPrefs.getString(KEYBOARD_GEOMETRY_PREFERENCE, null)
                )
                updateProfile {
                    selectedKeyboardTheme = withContext(Dispatchers.IO) { keyboardThemeRepository.selectedTheme() }
                    currentSoundProfileName = withContext(Dispatchers.IO) { soundSynth.getSelectedSoundProfileName() }
                }
                val enabledModes = sharedPrefs.enabledInputModes().map(InputMode::id)
                val savedLaunchMode = sharedPrefs.getInt("launch_mode", 0)
                launchMode = if (enabledModes.contains(savedLaunchMode)) savedLaunchMode else enabledModes.first()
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
    val session = homeUiState.session(btState)
    val pendingConnection = session.busy
    val canLaunch = session.canOpenControls

    val bondedDevices = homeUiState.bondedDevices
    val scannedDevices = homeUiState.scannedDevices
    val isScanning = homeUiState.isScanning
    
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
    var descriptorRefreshRequired by rememberSaveable { mutableStateOf(false) }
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

    fun switchInputMode(newMode: Int) {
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
            delay(3_000L)
            showLayoutSwitcher = false
        }
    }

    LaunchedEffect(sharedPrefs) {
        val currentVersionCode = dev.arnv.bluke.BuildConfig.VERSION_CODE
        val savedVersionCode = sharedPrefs.getInt("last_run_version_code", 0)
        val hasSeenOnboarding = sharedPrefs.getBoolean("has_seen_onboarding", false)
        descriptorRefreshRequired = requiresHidDescriptorRefresh(
            savedRevision = sharedPrefs.getInt(HID_DESCRIPTOR_REVISION_PREFERENCE, 1),
            isExistingInstallation = savedVersionCode > 0 || hasSeenOnboarding,
        )
        
        // If they have seen onboarding, they are an existing user.
        // If savedVersionCode < currentVersionCode, it's an update.
        if ((savedVersionCode > 0 && savedVersionCode < currentVersionCode) || 
            (savedVersionCode == 0 && hasSeenOnboarding) || descriptorRefreshRequired) {
            showUpdateDialog = true
        }
        
        if (savedVersionCode != currentVersionCode) {
            sharedPrefs.edit { putInt("last_run_version_code", currentVersionCode) }
        }
    }
    
    if (sharedPrefs.getBoolean("is_developer_mode", false) && sharedPrefs.getBoolean("mock_update_popup", false)) {
        showUpdateDialog = true
    }

    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    if (showUpdateDialog) {
        val versionName = dev.arnv.bluke.BuildConfig.VERSION_NAME
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { 
                showUpdateDialog = false
                sharedPrefs.edit { putBoolean("mock_update_popup", false) }
            },
            title = {
                Text(
                    if (descriptorRefreshRequired) uiResources.getString(R.string.ui_bluetooth_pairing_refresh_required)
                    else uiResources.getString(R.string.ui_updated_to_v_s, versionName)
                )
            },
            text = {
                Text(
                    if (descriptorRefreshRequired) {
                        stringResource(R.string.ui_bluke_now_uses_one_shared_hid_descriptor_for_native_android_and_web_but_)
                    } else {
                        stringResource(R.string.ui_we_ve_added_new_features_and_made_significant_underlying_changes_to_the_)
                    }
                )
            },
            confirmButton = {
                Button(onClick = { 
                    showUpdateDialog = false 
                    sharedPrefs.edit {
                        putBoolean("mock_update_popup", false)
                        if (descriptorRefreshRequired) {
                            putInt(HID_DESCRIPTOR_REVISION_PREFERENCE, CURRENT_HID_DESCRIPTOR_REVISION)
                        }
                    }
                    descriptorRefreshRequired = false
                }) {
                    Text(stringResource(if (descriptorRefreshRequired) R.string.ui_paired_again else R.string.ui_got_it))
                }
            },
            dismissButton = {
                if (descriptorRefreshRequired) {
                    androidx.compose.material3.TextButton(onClick = {
                        showUpdateDialog = false
                        sharedPrefs.edit { putBoolean("mock_update_popup", false) }
                    }) { Text(stringResource(R.string.ui_not_now)) }
                } else androidx.compose.material3.TextButton(onClick = {
                    uriHandler.openUri("https://github.com/arnav-kr/Bluke/releases")
                }) {
                    Text(stringResource(R.string.ui_changelog))
                }
            }
        )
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
    var dismissed by rememberSaveable(guide, session.target) { mutableStateOf(false) }

    if (showGamepadGuide) {
        AlertDialog(
            onDismissRequest = {
                showGamepadGuide = false
                pendingGamepadMode = null
                sharedPrefs.edit { putBoolean("mock_gamepad_guide", false) }
            },
            icon = { Icon(Icons.Default.SportsEsports, contentDescription = null) },
            title = { Text(stringResource(R.string.ui_before_using_the_gamepad)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.ui_choose_native_for_windows_linux_games_android_for_games_on_android_or_we))
                    Text(stringResource(R.string.ui_on_windows_some_newer_games_accept_only_xbox_xinput_controllers_bluke_is))
                    Text(stringResource(R.string.ui_if_the_host_cached_an_older_bluke_controller_layout_forget_bluke_on_both))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        sharedPrefs.edit { putBoolean("has_seen_gamepad_guide", true) }
                        sharedPrefs.edit { putBoolean("mock_gamepad_guide", false) }
                        showGamepadGuide = false
                        pendingGamepadMode?.let {
                            launchMode = it
                            sharedPrefs.edit { putInt("launch_mode", it) }
                        }
                        pendingGamepadMode = null
                        isKeyboardActive = canLaunch
                    },
                ) { Text(stringResource(R.string.ui_open_gamepad)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showGamepadGuide = false
                    pendingGamepadMode = null
                    sharedPrefs.edit { putBoolean("mock_gamepad_guide", false) }
                }) { Text(stringResource(R.string.ui_not_now)) }
            },
        )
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

    // Phone Keyboard mode needs the soft keyboard, which cannot share the screen with the
    // forced-landscape immersive plate - so it follows the user orientation with system bars, like the home screen.
    val immersiveKeyboard = isKeyboardActive && launchMode != InputMode.PHONE_KEYBOARD.id

    val windowSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize
    val hinge = if (isKeyboardActive) activeHinge() else null
    val tablet = minOf(windowSize.width, windowSize.height) >= 600.dp
    val dualControls = tablet || hinge != null
    var includePad by remember { mutableStateOf(sharedPrefs.getBoolean("keyboard_touchpad", true)) }

    // Toggle orientation and full-screen layout helper automatically
    LaunchedEffect(immersiveKeyboard, dualControls) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val window = activity.window ?: return@LaunchedEffect
        if (immersiveKeyboard) {
            try {
                activity.requestedOrientation = if (activity.isInMultiWindowMode || dualControls) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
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
                    characterLayout = nextLayout
                    sharedPrefs.edit {
                        putString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, nextLayout.preferenceValue)
                    }
                    pendingCharacterLayout = null
                }
            }
        }

        if (keyCode == KeyboardLayouts.KEY_SPACE) {
            val isShiftPressed = cycleLayout(localShortcut, activePressedKeys)
            if (isPress && isShiftPressed && !layoutCycleSpaceActive) {
                if (isHapticsEnabled) {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_PRESS)
                }
                layoutCycleSpaceActive = true
                activePressedKeys.add(keyCode)
                pendingCharacterLayout = (pendingCharacterLayout ?: characterLayout).next()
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
                                    onClose = { isKeyboardActive = false },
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
                                    btManager = btManager,
                                    onClose = { isKeyboardActive = false },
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
                                    onClose = { isKeyboardActive = false },
                                    launchMode = launchMode,
                                    onModeChange = { newMode ->
                                        switchInputMode(newMode)
                                    },
                                    sharedPrefs = sharedPrefs,
                                    isConnected = isConnected,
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
                                        onClose = { isKeyboardActive = false },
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
                    val temporaryPad = !dualControls && (pinnedPad || peekingPad)
                    BackHandler(enabled = temporaryPad) { pinnedPad = false; peekingPad = false }
                    ControlPanes(hinge, dualControls && includePad, keyboard = {
                    // Seamless full-screen canvas acting as the aluminum keyboard plate and chassis
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(caseBrush)
                            .padding(bottom = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // 1. Sleek Frosted Glass Top Settings Bar (KBSim Web Style Toggles Toolbar)
                        CompactInputToolbar {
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
                                            .clickable { isKeyboardActive = false }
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
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = uiResources.getString(R.string.ui_close),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                if (dualControls) ToolbarPill(hint = stringResource(if (includePad) R.string.desk_hide else R.string.desk_show), onClick = {
                                    includePad = !includePad
                                    sharedPrefs.edit { putBoolean("keyboard_touchpad", includePad) }
                                }) {
                                    Icon(androidx.compose.ui.res.painterResource(if (includePad) R.drawable.ic_touchpad else R.drawable.ic_touchpad_off), stringResource(if (includePad) R.string.desk_hide else R.string.desk_show),
                                        Modifier.size(ToolbarIconSize), tint = Color.White)
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.ui_touchpad), color = Color.White, style = MaterialTheme.typography.labelSmall)
                                }
                                else PhonePadSwitch(temporaryPad, toggle = {
                                    if (!pinnedPad) release()
                                    pinnedPad = !pinnedPad
                                }, peek = { held ->
                                    if (held) release()
                                    peekingPad = held
                                })
                                // Rotating Mode Switcher
                                ControlHint(uiResources.getString(R.string.ui_next_input_mode), hoverOnly = true) {
                                    Row(
                                        modifier = Modifier
                                            .toolbarSurface()
                                            .combinedClickable(
                                                onClickLabel = uiResources.getString(R.string.ui_next_input_mode),
                                                onLongClickLabel = uiResources.getString(R.string.ui_configure_input_mode_cycle),
                                                onClick = {
                                                    val enabledModes = sharedPrefs.enabledInputModes().map(InputMode::id)
                                                    val currentIndexInEnabled = enabledModes.indexOf(launchMode)
                                                    val nextIndex = (currentIndexInEnabled + 1) % enabledModes.size
                                                    val nextMode = enabledModes[nextIndex]
                                                    switchInputMode(nextMode)
                                                    if (isHapticsEnabled) {
                                                        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                                    }
                                                },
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
                                            contentDescription = uiResources.getString(R.string.ui_switch_mode),
                                            tint = Color.White,
                                            modifier = Modifier.size(ToolbarIconSize)
                                        )
                                        Text(
                                            text = uiResources.getString(R.string.ui_keyboard_mode),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // Status LED and connection details
                                val statusLedColor = if (isConnected) Color(0xFF39FF14) else Color(0xFFFF9800)
                                // Use collected state (not .value) so UI reacts to changes from background
                                val activeDevice = homeUiState.connectedDevice ?: lastConnectedDevice ?: btManager.getReconnectTarget()
                                val deviceName = activeDevice?.name ?: uiResources.getString(R.string.ui_no_host)

                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(statusLedColor)
                                )

                                Text(
                                    text = deviceName,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.SansSerif
                                )

                                // Reconnect Button
                                ReconnectHostButton(btManager)
                            }

                            // Right Section: lock LEDs indicators, configuration pills, and mute button
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // 1. Keyboard Status Lock LEDs Panel
                                Row(
                                    modifier = Modifier
                                        .toolbarSurface()
                                        .padding(horizontal = ToolbarPillInset),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // CAPS
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                if (isConnected) {
                                                    btManager.sendKey(0x39, true)
                                                    btManager.sendKey(0x39, false)
                                                    if (lockSyncMode == "device") {
                                                        isCapsLockActive = !isCapsLockActive
                                                    }
                                                } else {
                                                    isCapsLockActive = !isCapsLockActive
                                                }
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(if (isCapsLockActive) Color(0xFF39FF14) else Color.White.copy(alpha = 0.15f))
                                        )
                                        Text(
                                            text = uiResources.getString(R.string.ui_caps),
                                            color = if (isCapsLockActive) Color.White else Color.White.copy(alpha = 0.72f),
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.SansSerif,
                                            style = androidx.compose.ui.text.TextStyle(
                                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                            )
                                        )
                                    }

                                    // NUM
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                if (isConnected) {
                                                    btManager.sendKey(0x53, true)
                                                    btManager.sendKey(0x53, false)
                                                    if (lockSyncMode == "device") {
                                                        isNumLockActive = !isNumLockActive
                                                    }
                                                } else {
                                                    isNumLockActive = !isNumLockActive
                                                }
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(if (isNumLockActive) Color(0xFF39FF14) else Color.White.copy(alpha = 0.15f))
                                        )
                                        Text(
                                            text = uiResources.getString(R.string.ui_num),
                                            color = if (isNumLockActive) Color.White else Color.White.copy(alpha = 0.72f),
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.SansSerif,
                                            style = androidx.compose.ui.text.TextStyle(
                                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                            )
                                        )
                                    }

                                    // SCR
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                if (isConnected) {
                                                    btManager.sendKey(0x47, true)
                                                    btManager.sendKey(0x47, false)
                                                    if (lockSyncMode == "device") {
                                                        isScrollLockActive = !isScrollLockActive
                                                    }
                                                } else {
                                                    isScrollLockActive = !isScrollLockActive
                                                }
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(if (isScrollLockActive) Color(0xFF39FF14) else Color.White.copy(alpha = 0.15f))
                                        )
                                        Text(
                                            text = uiResources.getString(R.string.ui_scr),
                                            color = if (isScrollLockActive) Color.White else Color.White.copy(alpha = 0.72f),
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.SansSerif,
                                            style = androidx.compose.ui.text.TextStyle(
                                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                            )
                                        )
                                    }
                                }

                                // 2. Layout Selector Pill
                                ControlHint(uiResources.getString(R.string.ui_next_keyboard_layout), hoverOnly = true) {
                                    Row(
                                        modifier = Modifier
                                            .toolbarSurface()
                                            .combinedClickable(
                                                onClickLabel = uiResources.getString(R.string.ui_next_keyboard_layout),
                                                onLongClickLabel = uiResources.getString(R.string.ui_configure_keyboard_layout_cycle),
                                                onClick = {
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
                                                onLongClick = {
                                                    context.startActivity(Intent(context, KeyboardLayoutsActivity::class.java))
                                                },
                                            )
                                            .padding(horizontal = ToolbarPillInset),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Keyboard,
                                            contentDescription = uiResources.getString(R.string.ui_layout),
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(ToolbarIconSize)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = androidx.compose.ui.res.stringResource(selectedGeometry.labelRes),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 90.dp),
                                        )
                                    }
                                }

                                // 3. Switch Selector Pill
                                ControlHint(uiResources.getString(R.string.ui_next_key_sound), hoverOnly = true) {
                                    Row(
                                        modifier = Modifier
                                            .toolbarSurface()
                                            .combinedClickable(
                                                onClickLabel = uiResources.getString(R.string.ui_next_key_sound),
                                                onLongClickLabel = uiResources.getString(R.string.ui_manage_key_sounds),
                                                onClick = {
                                                    updateProfile {
                                                        currentSoundProfileName = withContext(Dispatchers.IO) {
                                                            val packs = dev.arnv.bluke.sound.CustomSoundPackRepository(context).listPacks()
                                                            soundSynth.cycleSoundProfile(soundCycleSelection(sharedPrefs, packs.map { it.id }))
                                                            soundSynth.getSelectedSoundProfileName()
                                                        }
                                                        currentSwitch = soundSynth.getCurrentSwitch()
                                                        soundSynth.playPress()
                                                    }
                                                },
                                                onLongClick = {
                                                    context.startActivity(Intent(context, SoundPacksActivity::class.java))
                                                },
                                            )
                                            .padding(horizontal = ToolbarPillInset),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MusicNote,
                                            contentDescription = uiResources.getString(R.string.ui_switch),
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(ToolbarIconSize)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = currentSoundProfileName,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // 4. Keyboard Theme Selector Pill
                                ControlHint(uiResources.getString(R.string.ui_next_keyboard_theme), hoverOnly = true) {
                                    Row(
                                        modifier = Modifier
                                            .toolbarSurface()
                                            .combinedClickable(
                                                onClickLabel = uiResources.getString(R.string.ui_next_keyboard_theme),
                                                onLongClickLabel = uiResources.getString(R.string.ui_customize_keyboard_themes),
                                                onClick = {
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
                                                        withContext(Dispatchers.IO) { keyboardThemeRepository.selectTheme(selectedKeyboardTheme.id) }
                                                        soundSynth.playPress()
                                                    }
                                                },
                                                onLongClick = {
                                                    context.startActivity(
                                                        Intent(context, KeyboardThemesActivity::class.java),
                                                    )
                                                },
                                            )
                                            .padding(horizontal = ToolbarPillInset),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(selectedKeyboardTheme.accentStyle.backgroundArgb))
                                                .border(0.5.dp, Color.White, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = selectedKeyboardTheme.name,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 80.dp),
                                        )
                                    }
                                }

                                // 5. Mute Speaker Button
                                ControlHint(uiResources.getString(if (isMuted) R.string.ui_key_sounds_off else R.string.ui_key_sounds_on)) {
                                    Box(
                                        modifier = Modifier
                                            .width(36.dp).toolbarSurface()
                                            .clickable {
                                                val muted = !isMuted
                                                isMuted = muted
                                                soundSynth.setMute(muted)
                                                sharedPrefs.edit { putBoolean("key_sound_enabled", !muted) }
                                            }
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
                            }
                        }

                        // 2. Main Mechanical Keyboard Chassis (centered with custom margins)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (temporaryPad) {
                                CombinedPad(btManager, sharedPrefs) {
                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                            } else KeyboardView(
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
                                onKeyPressChange = { code, press -> handleLocalKeyPress(code, press) }
                            )
                            KeyboardLayoutSwitcherOverlay(
                                visible = showLayoutSwitcher,
                                onSelect = { layout ->
                                    if (pendingCharacterLayout != null) pendingCharacterLayout = layout
                                    else {
                                        characterLayout = layout
                                        sharedPrefs.edit { putString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, layout.preferenceValue) }
                                    }
                                    showLayoutSwitcher = false
                                },
                                selectedLayout = pendingCharacterLayout ?: characterLayout,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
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

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 100.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Unified Top Scan & Status Card
                            item {
                                StatusHeaderCard(
                                    bluetoothState = btState,
                                    hidLifecycleState = homeUiState.hidLifecycleState,
                                    isScanning = isScanning,
                                    onToggleScan = {
                                        if (isScanning) btManager.stopScanning() else btManager.startScanning()
                                    },
                                    onRestartHid = btManager::restartHidService,
                                    session = session
                                )
                            }

                            if (guide != null && !dismissed) {
                                item(key = "connection-guide") {
                                    ConnectionGuideCard(guide,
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
                                isScanning = isScanning,
                                showMacAddress = showMacAddress,
                                hideUnknownDevices = hideUnknownDevices,
                                hideUnsupportedDevices = hideUnsupportedDevices,
                                isPairedExpanded = isPairedExpanded,
                                isDiscoveredExpanded = isDiscoveredExpanded,
                                onPairedExpandedChange = { isPairedExpanded = it },
                                onDiscoveredExpandedChange = { isDiscoveredExpanded = it },
                                onConnect = { device -> btManager.connectDevice(device) },
                                onDisconnect = btManager::disconnectDevice
                            )
                        }
                    }

                    // Sticky Launch Button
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
                                    val currentIndex = enabledModes.indexOf(launchMode).coerceAtLeast(0)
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
                                    .height(64.dp)
                                    .testTag("start_keyboard_btn"),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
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
