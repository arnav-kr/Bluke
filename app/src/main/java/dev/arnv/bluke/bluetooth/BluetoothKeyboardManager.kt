package dev.arnv.bluke.bluetooth

import android.annotation.SuppressLint
import dev.arnv.bluke.hasBluetoothPermissions
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.arnv.bluke.R
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import dev.arnv.bluke.utils.DeveloperLogManager
import dev.arnv.bluke.utils.LogType
import androidx.core.content.edit
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

sealed class BluetoothState {
    object InitializingCapabilities : BluetoothState()
    object CheckingCapabilities : BluetoothState()
    object Unsupported : BluetoothState()
    object PermissionRequired : BluetoothState()
    object BluetoothOff : BluetoothState()
    object ProfileNotSupported : BluetoothState()
    object ReadyDisconnected : BluetoothState()
    data class PairingMode(val name: String) : BluetoothState()
    data class Connected(val deviceName: String) : BluetoothState()
}

internal enum class LinkCheck { ACCESS, OFF, UNSUPPORTED, SERVICE, PAIR, WAIT, DISCONNECTED, READY, UNKNOWN }

class BluetoothKeyboardManager(
    private val context: Context,
    private val reconciliationDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) {
    private companion object {
        const val PROXY_CALLBACK_TIMEOUT_MILLIS = 8_000L
        const val STALE_REGISTRATION_SETTLE_MILLIS = 300L
        const val PREF_DISCONNECT_AUDIO_PROFILES = "disconnect_audio_profiles"
    }

    private val reportExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_FOREGROUND)
            runnable.run()
        }, "bt-report-sender")
    }

    private val mouseBudget = MouseReportBudget()
    private val reportDiagnostics = HidReportDiagnostics()

    private fun logHidEvent(event: String) {
        if (!DeveloperLogManager.isEnabled) return
        val message = "t=${android.os.SystemClock.elapsedRealtime()} thread=${Thread.currentThread().name} " +
            "$event epoch=${connectionEpoch.get()} foreground=$appInForeground " +
            "registered=${appRegistrationState.value} mode=$registeredGamepadMode " +
            "switching=$switchingGamepadDescriptor pending=${_hasPendingConnection.value} " +
            "target=${_connectionTargetAddress.value} host=${_connectedDevice.value?.address} closed=$closed"
        Log.d("BlukeLifecycle", DeveloperLogManager.redact(message))
        DeveloperLogManager.log("BlukeLifecycle", message)
    }

    @SuppressLint("MissingPermission")
    private fun submitReport(dev: BluetoothDevice, reportId: Int, report: ByteArray, retrySafe: Boolean = false) {
        val hid = hidDeviceProfile
        val epoch = connectionEpoch.get()
        val reports = hostReports
        val reportMode = gamepadDpadOutputMode
        val queuedAt = android.os.SystemClock.elapsedRealtime()
        if (hid != null && !closed) {
            if (reportId != 2) mouseBudget.barrier()
            else if (!mouseBudget.reserve(epoch, report)) return
            try {
                reportExecutor.submit {
                    if (reportId == 2) mouseBudget.begin(report)
                    try {
                        if (closed || epoch != connectionEpoch.get() || hid !== hidDeviceProfile ||
                            _connectedDevice.value?.address != dev.address) return@submit
                        try {
                            val queueMs = android.os.SystemClock.elapsedRealtime() - queuedAt
                            val payload = reports.encode(reportId, report) ?: return@submit
                            var accepted = hid.sendReport(dev, reportId, payload)
                            // Retrying a relative delta can duplicate motion. Only retry idempotent state releases.
                            if (!accepted && (retrySafe || report.all { it == 0.toByte() }) && !closed &&
                                epoch == connectionEpoch.get() && hid === hidDeviceProfile && _connectedDevice.value == dev)
                                accepted = hid.sendReport(dev, reportId, payload)
                            if (accepted) reports.accepted(reportId, payload)
                            if (!accepted) checkFailedReport(hid, dev, epoch)
                            if (DeveloperLogManager.isEnabled) {
                                reportDiagnostics.record(reportId, accepted, android.os.SystemClock.elapsedRealtime())?.let { summary ->
                                    val message = "sendReport ID=0x${reportId.toString(16)} $summary " +
                                        "queueMs=$queueMs mode=$reportMode epoch=$epoch bytes=${report.size}"
                                    Log.d("BlukeHID", message)
                                    DeveloperLogManager.log("BlukeHID", message, LogType.BLUETOOTH_PACKET)
                                }
                            }
                        } catch (e: Exception) {
                            checkFailedReport(hid, dev, epoch)
                            Log.e("BluetoothKeyboard", "Error transmitting HID report ID $reportId (${e.javaClass.simpleName})")
                            DeveloperLogManager.log("BlukeHID", "sendReport ID=$reportId exception=${e.javaClass.simpleName}", LogType.ERROR)
                        }
                    } finally {
                        if (reportId == 2) mouseBudget.complete()
                    }
                }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                if (reportId == 2) mouseBudget.complete()
                // close() may shut down the executor between the guard and submission.
            }
        }
    }

    private val _serviceState = MutableStateFlow<BluetoothState>(BluetoothState.InitializingCapabilities)
    val serviceState: StateFlow<BluetoothState> = _serviceState

    private val _statusMessage = MutableStateFlow(context.getString(R.string.ui_initializing_bluetooth_controller))
    val statusMessage: StateFlow<String> = _statusMessage



    // Device lists for scan / connect UI
    private val _bondedDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val bondedDevices: StateFlow<List<BluetoothDevice>> = _bondedDevices

    private val _scannedDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val scannedDevices: StateFlow<List<BluetoothDevice>> = _scannedDevices

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning

    private val _capsLockState = MutableStateFlow(false)
    val capsLockState: StateFlow<Boolean> = _capsLockState

    private val _numLockState = MutableStateFlow(true)
    val numLockState: StateFlow<Boolean> = _numLockState

    private val _scrollLockState = MutableStateFlow(false)
    val scrollLockState: StateFlow<Boolean> = _scrollLockState

    private val bluetoothAdapter: BluetoothAdapter? = try {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothManager.adapter
    } catch (_: Exception) {
        null
    }

    @Volatile private var hidDeviceProfile: BluetoothHidDevice? = null
    @Volatile private var closed = false
    private val connectionEpoch = AtomicLong()
    private val connectionSelectionLock = Any()
    private var reconciliation: Job? = null
    private val checkingLink = MutableStateFlow(false)
    internal val isCheckingLink: StateFlow<Boolean> get() = checkingLink
    internal val isRegistered: StateFlow<Boolean> get() = appRegistrationState
    private var supersededHost: String? = null
    private var proxyLossCount = 0
    private var teardownTimeoutMillis = PROXY_CALLBACK_TIMEOUT_MILLIS
    // removed bare isAppRegistered primitive in favor of thread-safe appRegistrationState
    private var lastConnectedDevice: BluetoothDevice? = null
    private val _connectedDevice = MutableStateFlow<BluetoothDevice?>(null)
    val connectedDevice: StateFlow<BluetoothDevice?> = _connectedDevice

    private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            runnable.run()
        }, "bt-manager-scheduler")
    }

    private val managerJob = SupervisorJob()
    private val callbackDispatcher = executor.asCoroutineDispatcher()
    @Volatile private var activeRegistrationAttempt: HidRegistrationAttempt? = null
    private val managerScope = CoroutineScope(managerJob + Dispatchers.IO)
    private val appRegistrationState = MutableStateFlow(false)
    private val isAppRegistered: Boolean get() = appRegistrationState.value
    private val _lifecycleState = MutableStateFlow<HidLifecycleState>(HidLifecycleState.Idle)
    val lifecycleState: StateFlow<HidLifecycleState> = _lifecycleState
    private val bindingMutex = Mutex()
    private val registrationMutex = Mutex()
    private val serviceStateLock = Any()
    @Volatile private var radioBlocked = false
    private val capabilityCheckLock = Any()
    private val capabilityCheckGeneration = AtomicLong()
    @Volatile private var capabilityCheckJob: Job? = null
    @Volatile private var pendingProxyBinding: CompletableDeferred<BluetoothHidDevice?>? = null
    @Volatile private var incompatibleVerdictLatched = false
    @Volatile private var incompatibleVerdictMessage: String? = null
    @Volatile private var registrationCommandAccepted = false
    private val retryPolicy = RetryPolicy()
    private var isReceiverRegistered = false
    private var isBondReceiverRegistered = false

    private val bondStateReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(c: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                logHidEvent("broadcast adapter state=${intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)} previous=${intent.getIntExtra(BluetoothAdapter.EXTRA_PREVIOUS_STATE, -1)}")
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> radioUnavailable()
                    BluetoothAdapter.STATE_ON -> checkBluetoothCapabilities()
                }
            } else if (action == BluetoothDevice.ACTION_BOND_STATE_CHANGED && !radioBlocked) {
                val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                val prevBondState = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.BOND_NONE)
                logHidEvent("broadcast bond device=${device?.address} state=$bondState previous=$prevBondState")
                
                if (device != null) {
                    val dName = device.name ?: device.address
                    when (bondState) {
                        BluetoothDevice.BOND_BONDING -> {
                            if (_connectionTargetAddress.value == device.address) {
                                _statusMessage.value = "Pairing with '$dName'... Please accept the pairing prompt."
                            }
                        }
                        BluetoothDevice.BOND_BONDED -> {
                            updateBondedDevices()
                            if (_connectionTargetAddress.value == device.address) {
                                connectDevice(device)
                            }
                        }
                        BluetoothDevice.BOND_NONE -> {
                            updateBondedDevices()
                            synchronized(connectionSelectionLock) {
                            if (_connectionTargetAddress.value != device.address) return
                            connectRequestProcessor.clear()
                            _hasPendingConnection.value = false
                            _connectionTargetAddress.value = null
                            _lifecycleState.value = HidLifecycleState.Error(HidFailure.CONNECTION_REJECTED)
                            if (prevBondState == BluetoothDevice.BOND_BONDING) {
                                _statusMessage.value = "Pairing with '$dName' refused or failed."
                            } else {
                                _statusMessage.value = "Unpaired from '$dName'."
                            }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun registerBondReceiver() {
        if (!isBondReceiverRegistered) {
            try {
                val filter = IntentFilter().apply {
                    addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                    addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(bondStateReceiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    context.registerReceiver(bondStateReceiver, filter)
                }
                isBondReceiverRegistered = true
            } catch (e: Exception) {
                Log.e("BluetoothKeyboard", "Error registering bond receiver (${e.javaClass.simpleName})")
            }
        }
    }

    // 8-byte Keyboard HID report parameters
    @Volatile private var hostReports = HidHostReports()
    private val reportId = 1
    private var activeModifiers = 0
    private val activeKeys = ByteArray(6)

    // Discovery receiver to catch found devices and scanning events
    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(c: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (radioBlocked) return
            when (action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    if (device != null) {
                        val currentList = _scannedDevices.value
                        if (!currentList.any { it.address == device.address }) {
                            _scannedDevices.value = currentList + device
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _isScanning.value = true
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }
            }
        }
    }

    // Composite Keyboard, Mouse/Trackpad, Gamepad & Consumer Control HID Descriptor definition

    private fun sdpSettings(mode: GamepadDpadOutputMode): BluetoothHidDeviceAppSdpSettings? {
        return try {
            BluetoothHidDeviceAppSdpSettings(
                "Bluke",                         // Name
                "Wireless Controller Combo",    // Description
                "Bluke",                         // Provider
                BluetoothHidDevice.SUBCLASS1_COMBO, // Subclass
                hidDescriptorForMode(mode)       // One descriptor for every report mapping
            )
        } catch (e: Throwable) {
            Log.e("BlukeBT", "Failed to create BluetoothHidDeviceAppSdpSettings (${e.javaClass.simpleName})")
            null
        }
    }

    private val sharedPrefs = context.getSharedPreferences("bluetooth_keyboard_prefs", Context.MODE_PRIVATE)
    private val appPreferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
    @Volatile
    private var gamepadDpadOutputMode = GamepadDpadOutputMode.fromPreference(
        appPreferences.getString(GAMEPAD_DPAD_MODE_PREFERENCE, null),
    )
    @Volatile
    private var registeredGamepadMode: GamepadDpadOutputMode? = null
    @Volatile
    private var gamepadDescriptorSwitchJob: Job? = null
    @Volatile
    private var switchingGamepadDescriptor = false
    private val _gamepadModeSwitchState = MutableStateFlow(GamepadModeSwitchState.IDLE)
    internal val gamepadModeSwitchState: StateFlow<GamepadModeSwitchState> = _gamepadModeSwitchState
    private val _gamepadModeSwitchError = MutableStateFlow<String?>(null)
    private var gamepadModeSwitchHost: BluetoothDevice? = null
    internal val gamepadModeSwitchError: StateFlow<String?> = _gamepadModeSwitchError
    internal fun dismissGamepadModeSwitchError() { _gamepadModeSwitchError.value = null }
    internal fun retryGamepadModeSwitch() {
        if (canChangeGamepadMode(_gamepadModeSwitchState.value)) switchGamepadDescriptor()
    }

    internal fun changeGamepadMode(mode: GamepadDpadOutputMode): Boolean = synchronized(connectionSelectionLock) {
        if (closed || !canChangeGamepadMode(_gamepadModeSwitchState.value)) return false
        appPreferences.edit { putString(GAMEPAD_DPAD_MODE_PREFERENCE, mode.preferenceValue) }
        true
    }
    private val behaviorPreferenceListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { preferences, key ->
            if (key == GAMEPAD_DPAD_MODE_PREFERENCE) {
                val newMode = GamepadDpadOutputMode.fromPreference(
                    preferences.getString(GAMEPAD_DPAD_MODE_PREFERENCE, null),
                )
                if (newMode != gamepadDpadOutputMode) {
                    if (!canChangeGamepadMode(_gamepadModeSwitchState.value)) {
                        // Settings/preference writes must not bypass the same single-flight UI guard.
                        preferences.edit { putString(GAMEPAD_DPAD_MODE_PREFERENCE, gamepadDpadOutputMode.preferenceValue) }
                        return@OnSharedPreferenceChangeListener
                    }
                    val descriptorChanged = requiresGamepadDescriptorRestart(gamepadDpadOutputMode, newMode)
                    _connectedDevice.value?.let { device ->
                        submitReport(
                            device,
                            3,
                            buildGamepadReport(0, 0, 0f, 0f, 0f, 0f, gamepadDpadOutputMode),
                        )
                    }
                    gamepadDpadOutputMode = newMode
                    if (descriptorChanged) {
                        switchGamepadDescriptor()
                        return@OnSharedPreferenceChangeListener
                    }
                    _connectedDevice.value?.let { device ->
                        submitReport(
                            device,
                            3,
                            buildGamepadReport(0, 0, 0f, 0f, 0f, 0f, newMode),
                        )
                    }
                }
            }
        }

    private var lastConnectedDeviceAddress: String?
        get() = sharedPrefs.getString("last_connected_device_address", null)
        set(value) {
            if (value == null) {
                sharedPrefs.edit { remove("last_connected_device_address") }
            } else {
                sharedPrefs.edit {
                    putString("last_connected_device_address", value)
                    putString("last_successful_host_address", value)
                }
            }
        }

    private data class ConnectRequest(
        val sequence: Long,
        val device: BluetoothDevice,
        val delayMillis: Long,
        val automatic: Boolean = false,
    )

    private val connectSequence = AtomicLong()
    private val connectRequestProcessor = LatestRequestProcessor(managerScope, ::connectWhenReady)
    private val _connectionTargetAddress = MutableStateFlow<String?>(null)
    val connectionTargetAddress: StateFlow<String?> = _connectionTargetAddress
    private val _hasPendingConnection = MutableStateFlow(false)
    val hasPendingConnection: StateFlow<Boolean> = _hasPendingConnection
    private val _appVisible = MutableStateFlow(false)
    val appVisible: StateFlow<Boolean> = _appVisible
    @Volatile private var suppressIncomingConnection = false
    @Volatile private var sessionOperationJob: Job? = null
    @Volatile private var automaticReconnectAttempted = false
    private val connectionCoordinator = HidConnectionCoordinator(object : BluetoothConnectionFacade {
        @SuppressLint("MissingPermission")
        override fun state(address: String): HostLinkState = when (
            hidDeviceProfile?.getConnectionState(bluetoothAdapter?.getRemoteDevice(address))
        ) {
            BluetoothProfile.STATE_CONNECTED -> HostLinkState.CONNECTED
            BluetoothProfile.STATE_CONNECTING -> HostLinkState.CONNECTING
            BluetoothProfile.STATE_DISCONNECTING -> HostLinkState.DISCONNECTING
            else -> HostLinkState.DISCONNECTED
        }
        @SuppressLint("MissingPermission")
        override fun busyAddresses(): List<String> = hidDeviceProfile?.getDevicesMatchingConnectionStates(
            intArrayOf(BluetoothProfile.STATE_CONNECTED, BluetoothProfile.STATE_CONNECTING, BluetoothProfile.STATE_DISCONNECTING),
        )?.map { it.address }.orEmpty()
        @SuppressLint("MissingPermission")
        override fun connect(address: String): Boolean {
            logHidEvent("command connect device=$address")
            return (!closed && !suppressIncomingConnection && sessionOperationJob?.isActive != true &&
                (_connectionTargetAddress.value == address || switchingGamepadDescriptor) &&
                appRegistrationState.value && hidDeviceProfile?.connect(bluetoothAdapter?.getRemoteDevice(address)) == true)
                .also { logHidEvent("result connect device=$address accepted=$it") }
        }
        @SuppressLint("MissingPermission")
        override fun disconnect(address: String): Boolean {
            logHidEvent("command disconnect device=$address reason=connection-coordinator")
            return (!closed && hidDeviceProfile?.disconnect(bluetoothAdapter?.getRemoteDevice(address)) == true)
                .also { logHidEvent("result disconnect device=$address accepted=$it") }
        }
    })
    @Volatile
    private var lastRegistrationFailure: HidFailure? = null
    @Volatile private var audioSweep = Any()
    @Volatile private var appInForeground = false
    @Volatile private var previouslyRegistered =
        appPreferences.getString("hid_supported_firmware", null) == Build.FINGERPRINT

    private fun recordSupportedFirmware() {
        previouslyRegistered = true
        appPreferences.edit { putString("hid_supported_firmware", Build.FINGERPRINT) }
    }

    fun setAppInForeground(foreground: Boolean) {
        logHidEvent("visibility requested=$foreground")
        if (closed || appInForeground == foreground) return
        appInForeground = foreground
        _appVisible.value = foreground
        if (foreground) {
            automaticReconnectAttempted = false
            checkBluetoothCapabilities()
        } else if (_connectedDevice.value == null && !_hasPendingConnection.value) {
            synchronized(capabilityCheckLock) {
                capabilityCheckGeneration.incrementAndGet()
                capabilityCheckJob?.cancel()
                capabilityCheckJob = null
            }
        }
    }

    fun isAppVisible(): Boolean = appInForeground

    @SuppressLint("MissingPermission")
    fun getReconnectTarget(): BluetoothDevice? {
        // Explicit disconnect disables automatic reconnect, but should still leave
        // the last successful, still-bonded host available for a manual reconnect.
        val address = sharedPrefs.getString("last_successful_host_address", null)
            ?: lastConnectedDeviceAddress ?: return null
        return _bondedDevices.value.firstOrNull { it.address == address }
    }

    @Volatile private var profileListener: BluetoothProfile.ServiceListener = newProfileListener()

    init {
        try {
            logHidEvent("manager init manufacturer=${Build.MANUFACTURER} model=${Build.MODEL} sdk=${Build.VERSION.SDK_INT} autoConnect=${appPreferences.getBoolean("auto_connect", true)}")
            appPreferences.registerOnSharedPreferenceChangeListener(behaviorPreferenceListener)
            checkBluetoothCapabilities()
            registerBondReceiver()
        } catch (e: Throwable) {
            Log.e("BluetoothKeyboard", "Error during init (${e.javaClass.simpleName})")
            publishServiceState(BluetoothState.ProfileNotSupported)
            _statusMessage.value = context.getString(R.string.ui_bluetooth_hid_profile_is_not_supported_on_this_device_firmware)
        }
    }

    // A profile disconnect, registration loss and the adapter broadcast can arrive in any order.
    // Retire the whole generation before the old proxy can publish a recovery prompt.
    private fun radioUnavailable() = synchronized(connectionSelectionLock) {
        if (closed) return@synchronized
        synchronized(serviceStateLock) {
            radioBlocked = true
            _serviceState.value = BluetoothState.BluetoothOff
        }
        profileListener = newProfileListener()
        reconciliation?.cancel()
        reconciliation = null
        checkingLink.value = false
        proxyLossCount = 0
        _isScanning.value = false
        _scannedDevices.value = emptyList()
        audioSweep = Any()
        sessionOperationJob?.cancel()
        gamepadDescriptorSwitchJob?.cancel()
        synchronized(capabilityCheckLock) {
            capabilityCheckGeneration.incrementAndGet()
            capabilityCheckJob?.cancel()
            capabilityCheckJob = null
        }
        pendingProxyBinding?.complete(null)
        pendingProxyBinding = null
        connectRequestProcessor.clear()
        _hasPendingConnection.value = false
        _connectionTargetAddress.value = null
        _connectedDevice.value = null
        connectionEpoch.incrementAndGet()
        registrationCommandAccepted = false
        clearIncompatibleVerdict()
        _lifecycleState.value = HidLifecycleState.Idle
        resetKeyboardState()
        _statusMessage.value = context.getString(R.string.ui_bluetooth_is_currently_turned_off_please_enable_bluetooth)
        hidDeviceProfile = null
        activeRegistrationAttempt = null
        registeredGamepadMode = null
        appRegistrationState.value = false
    }

    private fun radioMissing(): Boolean {
        if (radioBlocked) return true
        if (bluetoothAdapter?.isEnabled == true) return false
        checkBluetoothCapabilities()
        return true
    }

    fun checkBluetoothCapabilities() {
        if (closed) return
        if (bluetoothAdapter == null) {
            registrationCommandAccepted = false
            publishServiceState(BluetoothState.Unsupported)
            _statusMessage.value = context.getString(R.string.ui_bluetooth_is_not_supported_on_this_device_s_hardware)
            return
        }

        if (!context.hasBluetoothPermissions()) {
            publishServiceState(BluetoothState.PermissionRequired)
            _statusMessage.value = context.getString(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) R.string.ui_bluetooth_connect_advertise_scan_permissions_are_required
                else R.string.ui_location_permission_is_required_on_android_10_and_earlier_to_use_bluetoo
            )
            return
        }
        if (!bluetoothAdapter.isEnabled) {
            radioUnavailable()
            return
        }
        synchronized(serviceStateLock) {
            if (radioBlocked) {
                radioBlocked = false
                _serviceState.value = BluetoothState.CheckingCapabilities
            }
        }

        if (incompatibleVerdictLatched) {
            publishServiceState(BluetoothState.ProfileNotSupported)
            _statusMessage.value = incompatibleVerdictMessage
                ?: context.getString(R.string.ui_this_device_appears_incompatible_with_the_bluetooth_hid_device_role)
            return
        }

        if (switchingGamepadDescriptor || sessionOperationJob?.isActive == true) return

        if (isCapabilityCheckRunning()) {
            return
        }

        if (!appInForeground) return

        updateBondedDevices()
        // Initialize HID Device Profile safely
        val hid = hidDeviceProfile
        if (hid == null) {
            initProfileListener()
        } else if (!isAppRegistered) {
            registerApp()
        } else {
            if (_hasPendingConnection.value) return
            publishRegisteredUiState(
                scheduleReconnect = true,
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun updateBondedDevices() {
        if (bluetoothAdapter != null && bluetoothAdapter.isEnabled) {
            try {
                _bondedDevices.value = bluetoothAdapter.bondedDevices.toList()
            } catch (e: Exception) {
                Log.e("BluetoothKeyboard", "Error listing bonded devices (${e.javaClass.simpleName})")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        if (radioBlocked || incompatibleVerdictLatched || bluetoothAdapter == null || !bluetoothAdapter.isEnabled) return

        _scannedDevices.value = emptyList()

        if (!isReceiverRegistered) {
            try {
                val filter = IntentFilter().apply {
                    addAction(BluetoothDevice.ACTION_FOUND)
                    addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                    addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    context.registerReceiver(discoveryReceiver, filter)
                }
                isReceiverRegistered = true
            } catch (e: Exception) {
                Log.e("BluetoothKeyboard", "Error registering discovery receiver (${e.javaClass.simpleName})")
                _statusMessage.value = "Failed to register scanner: ${e.localizedMessage}"
            }
        }

        try {
            if (bluetoothAdapter.isDiscovering) {
                bluetoothAdapter.cancelDiscovery()
            }
            val started = bluetoothAdapter.startDiscovery()
            if (started) {
                _isScanning.value = true
                _statusMessage.value = context.getString(R.string.ui_scanning_for_other_bluetooth_hosts)
            } else {
                _statusMessage.value = context.getString(R.string.ui_failed_to_start_bluetooth_discovery_scanning)
            }
        } catch (e: Exception) {
            Log.e("BluetoothKeyboard", "Error during discovery initialization (${e.javaClass.simpleName})")
            _statusMessage.value = "Scanning error: ${e.localizedMessage}"
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        if (bluetoothAdapter == null) return
        try {
            if (bluetoothAdapter.isDiscovering) {
                bluetoothAdapter.cancelDiscovery()
            }
        } catch (e: Exception) {
            Log.e("BluetoothKeyboard", "Error stopping discovery (${e.javaClass.simpleName})")
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    fun pairDevice(device: BluetoothDevice): Unit = synchronized(connectionSelectionLock) {
        logHidEvent("request pair device=${device.address} bondState=${device.bondState}")
        if (closed || radioBlocked || incompatibleVerdictLatched) return
        if (switchingGamepadDescriptor || sessionOperationJob?.isActive == true) return
        if (_hasPendingConnection.value && _connectionTargetAddress.value == device.address &&
            device.bondState == BluetoothDevice.BOND_BONDING) return
        connectRequestProcessor.clear()
        if (_connectedDevice.value?.let { it != device } == true) releaseAllInputs()
        suppressIncomingConnection = false
        _connectionTargetAddress.value = device.address
        _hasPendingConnection.value = true
        stopScanning()
        val dName = device.name ?: device.address
        _statusMessage.value = "Requesting Bluetooth Pairing with '$dName'..."
        try {
            val success = device.createBond()
            logHidEvent("result createBond device=${device.address} accepted=$success")
            if (success) {
                _statusMessage.value = "Pairing requested. Approve prompt on '$dName'."
            } else {
                _hasPendingConnection.value = false
                _statusMessage.value = "Failed to start pairing request for '$dName'."
            }
        } catch (e: Exception) {
            _hasPendingConnection.value = false
            Log.e("BluetoothKeyboard", "Error calling createBond (${e.javaClass.simpleName})")
            _statusMessage.value = "Pairing failed: ${e.localizedMessage}"
        }
    }

    @SuppressLint("MissingPermission")
    fun connectDevice(device: BluetoothDevice, delayMs: Long = 0, automatic: Boolean = false): Unit = synchronized(connectionSelectionLock) {
        logHidEvent("request connect device=${device.address} delayMs=$delayMs automatic=$automatic")
        if (closed || radioBlocked || incompatibleVerdictLatched) return
        if (switchingGamepadDescriptor) return // The switch owns the retained host and reconnect.
        if (sessionOperationJob?.isActive == true) {
            _statusMessage.value = context.getString(R.string.ui_bluetooth_recovery_is_in_progress_connect_when_it_finishes)
            return
        }
        val pending = connectRequestProcessor.pending.value
        if (pending?.device?.address == device.address && _hasPendingConnection.value &&
            !(pending.automatic && !automatic)) return
        lastConnectedDevice = device
        stopScanning()
        val dName = device.name ?: device.address

        if (device.bondState != BluetoothDevice.BOND_BONDED) {
            _statusMessage.value = "Credentials required. Swapping to pairing mode with '$dName'..."
            pairDevice(device)
            return
        }

        if (!automatic) {
            supersededHost = (pending?.device ?: _connectedDevice.value)?.address?.takeIf { it != device.address }
            if (_connectedDevice.value?.let { it != device } == true) releaseAllInputs()
        }
        suppressIncomingConnection = false
        _connectionTargetAddress.value = device.address
        _hasPendingConnection.value = true

        _statusMessage.value = if (hidDeviceProfile == null) {
            context.getString(R.string.ui_waiting_for_bluetooth_hid_service_will_connect_shortly)
        } else {
            "Connecting to '$dName'..."
        }
        connectRequestProcessor.submit(ConnectRequest(
            sequence = connectSequence.incrementAndGet(),
            device = device,
            delayMillis = delayMs,
            automatic = automatic,
        ))
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectWhenReady(request: ConnectRequest) {
        val device = request.device
        val dName = device.name ?: device.address
        try {
            if (request.delayMillis > 0) delay(request.delayMillis)
            if (closed || incompatibleVerdictLatched) return
            // Share startup registration rather than starting a second retry cycle
            // immediately after the first one has timed out.
            val startup = capabilityCheckJob
            if (startup?.isActive == true) {
                startup.join()
                if (!appRegistrationState.value) return
            }
            val hid = ensureHidReady() ?: return
            if (closed || incompatibleVerdictLatched || hid !== hidDeviceProfile) return
            if (_connectedDevice.value?.let { it != device } == true) awaitReports()
            val result = connectionCoordinator.connect(device.address, allowHostSwitch = !request.automatic) { attempt ->
                _lifecycleState.value = HidLifecycleState.Connecting(device.address)
                _statusMessage.value = "Connecting to '$dName' (attempt $attempt)..."
                DeveloperLogManager.log("BluetoothKeyboard", "connect target=${device.address} request=${request.sequence} attempt=$attempt")
            }
            if (closed || _connectionTargetAddress.value != device.address || hid !== hidDeviceProfile) return
            if (result == ConnectionResult.CONNECTED) {
                publishConnectedHost(device, confirmedRequest = request.sequence)
            } else if (result == ConnectionResult.HOST_ALREADY_CONNECTED) {
                connectRequestProcessor.clear()
                _hasPendingConnection.value = false
                _connectionTargetAddress.value = null
                publishRegisteredUiState(scheduleReconnect = false)
            } else {
                _lifecycleState.value = HidLifecycleState.Error(
                    when {
                        !appRegistrationState.value -> HidFailure.REGISTRATION_TIMEOUT
                        result == ConnectionResult.LINK_DROPPED -> HidFailure.LINK_DROPPED
                        else -> HidFailure.CONNECTION_REJECTED
                    })
                if (!appRegistrationState.value) publishServiceState(BluetoothState.ReadyDisconnected)
                _statusMessage.value = when (result) {
                    ConnectionResult.LINK_DROPPED -> context.getString(R.string.ui_link_dropped)
                    ConnectionResult.COMMAND_REJECTED -> context.getString(R.string.ui_android_could_not_start_the_connection_retry_or_toggle_bluetooth)
                    ConnectionResult.DISCONNECT_TIMED_OUT -> context.getString(R.string.ui_previous_host_has_not_disconnected_retry_connecting)
                    else -> context.getString(R.string.ui_connection_did_not_complete_after_repeated_attempts_retry_connecting)
                }
                DeveloperLogManager.log("BluetoothKeyboard", "connect target=${device.address} result=$result")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("BluetoothKeyboard", "Error connecting to host (${e.javaClass.simpleName})")
            if (closed || connectRequestProcessor.pending.value?.sequence != request.sequence) return
            _lifecycleState.value = HidLifecycleState.Error(HidFailure.CONNECTION_REJECTED)
            _statusMessage.value = "Failed to initiate link: ${e.localizedMessage}"
        } finally {
            // A completed/cancelled old request must never clear a newer selection.
            synchronized(connectionSelectionLock) {
            if (connectRequestProcessor.pending.value?.sequence == request.sequence) {
                _hasPendingConnection.value = false
                _connectionTargetAddress.value = null
                connectRequestProcessor.clear()
            }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectDevice(): Unit = synchronized(connectionSelectionLock) {
        logHidEvent("request disconnect reason=explicit-disconnect")
        if (closed || incompatibleVerdictLatched) return
        if (sessionOperationJob?.isActive == true) return
        val interruptedSwitch = gamepadDescriptorSwitchJob?.takeIf { switchingGamepadDescriptor }
        if (interruptedSwitch != null) {
            gamepadModeSwitchHost = null
            interruptedSwitch.cancel()
        }
        suppressIncomingConnection = true
        connectRequestProcessor.clear()
        _hasPendingConnection.value = false
        _connectionTargetAddress.value = null
        releaseAllInputs()
        lastConnectedDeviceAddress = null
        automaticReconnectAttempted = true
        _statusMessage.value = context.getString(R.string.ui_disconnecting_physical_link)
        // Keep the foreground service alive until the bounded transaction finishes.
        _hasPendingConnection.value = true
        val job = managerScope.launch(start = CoroutineStart.LAZY) {
            var failureMessage: String? = null
            try {
                interruptedSwitch?.join()
                if (interruptedSwitch != null) _gamepadModeSwitchError.value = null
                awaitReports()
                val disconnected = connectionCoordinator.disconnectAll()
                if (!disconnected) failureMessage = context.getString(R.string.ui_device_did_not_disconnect_retry_disconnect_or_restart_hid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("BluetoothKeyboard", "Disconnect failed (${e.javaClass.simpleName})")
                failureMessage = context.getString(R.string.ui_disconnect_failed_retry_or_restart_hid)
            } finally {
                synchronized(connectionSelectionLock) {
                    suppressIncomingConnection = false
                    _hasPendingConnection.value = false
                    if (sessionOperationJob === coroutineContext[Job]) sessionOperationJob = null
                    if (!closed && bluetoothAdapter?.isEnabled == true) {
                        publishRegisteredUiState(scheduleReconnect = false)
                        failureMessage?.let { _statusMessage.value = it }
                    }
                }
            }
        }
        sessionOperationJob = job
        job.start()
    }

    private fun initProfileListener() {
        if (incompatibleVerdictLatched || !appInForeground) return
        _statusMessage.value = context.getString(R.string.ui_connecting_to_hid_service_profile_proxy)
        launchCapabilityCheck()
    }

    private fun confirmIncompatibleVerdict(
        message: String,
        failure: HidFailure = HidFailure.REGISTRATION_REJECTED,
    ) {
        // A role that registered successfully is supported. Background/stack recovery
        // failures must not turn a working phone into a permanently incompatible one.
        if (!shouldDiagnoseHidIncompatibility(
                failure = failure,
                previouslyRegistered = previouslyRegistered,
                appInForeground = appInForeground,
            )) {
            publishServiceState(BluetoothState.ReadyDisconnected)
            _statusMessage.value = context.getString(R.string.ui_bluetooth_hid_connection_interrupted_retry_connecting_or_toggle_bluetoot)
            return
        }
        synchronized(serviceStateLock) {
            if (radioBlocked) return
            registrationCommandAccepted = false
            appRegistrationState.value = false
            incompatibleVerdictMessage = message
            incompatibleVerdictLatched = true
            _serviceState.value = BluetoothState.ProfileNotSupported
            _statusMessage.value = message
        }
        connectRequestProcessor.clear()
        _hasPendingConnection.value = false
        _connectionTargetAddress.value = null
        connectionEpoch.incrementAndGet()
        _connectedDevice.value = null
        lastConnectedDevice = null
        stopScanning()
    }

    private fun clearIncompatibleVerdict() {
        synchronized(serviceStateLock) {
            incompatibleVerdictLatched = false
            incompatibleVerdictMessage = null
        }
    }

    private fun publishServiceState(state: BluetoothState): Boolean = synchronized(serviceStateLock) {
        if (radioBlocked && state != BluetoothState.PermissionRequired && state != BluetoothState.Unsupported)
            return@synchronized false
        val blocked = shouldBlockServiceStatePublication(
            incompatibleVerdictLatched = incompatibleVerdictLatched,
            publishingIncompatibleVerdict = state is BluetoothState.ProfileNotSupported,
            capabilityCheckRunning = capabilityCheckJob?.isActive == true,
            currentStateIsCapabilityCheck =
                _serviceState.value is BluetoothState.InitializingCapabilities ||
                    _serviceState.value is BluetoothState.CheckingCapabilities,
            publishingOperationalState =
                state is BluetoothState.ReadyDisconnected ||
                    state is BluetoothState.PairingMode ||
                    state is BluetoothState.Connected,
        )
        if (incompatibleVerdictLatched && blocked) {
            _serviceState.value = BluetoothState.ProfileNotSupported
            incompatibleVerdictMessage?.let { _statusMessage.value = it }
            false
        } else if (blocked) {
            false
        } else {
            _serviceState.value = state
            true
        }
    }

    fun retryBluetoothCapabilities() {
        if (closed || radioMissing()) return
        registrationCommandAccepted = false
        appRegistrationState.value = false
        clearIncompatibleVerdict()
        lastRegistrationFailure = null
        _lifecycleState.value = HidLifecycleState.Idle
        publishServiceState(BluetoothState.CheckingCapabilities)
        _statusMessage.value = context.getString(R.string.ui_rechecking_bluetooth_hid_device_compatibility)
        launchCapabilityCheck(replaceRunning = true)
    }

    private fun isCapabilityCheckRunning(): Boolean = synchronized(capabilityCheckLock) {
        capabilityCheckJob?.isActive == true
    }

    private fun launchCapabilityCheck(replaceRunning: Boolean = false) {
        logHidEvent("capability check requested replaceRunning=$replaceRunning previouslyRegistered=$previouslyRegistered")
        if (closed || radioBlocked || incompatibleVerdictLatched || !appInForeground || sessionOperationJob?.isActive == true) return
        val jobToStart = synchronized(capabilityCheckLock) {
            val running = capabilityCheckJob
            if (running?.isActive == true && !replaceRunning) return
            if (replaceRunning) running?.cancel()

            val generation = capabilityCheckGeneration.incrementAndGet()
            if (!previouslyRegistered && _serviceState.value !is BluetoothState.InitializingCapabilities) {
                publishServiceState(BluetoothState.CheckingCapabilities)
            }
            val newJob = managerScope.launch(start = CoroutineStart.LAZY) {
                try {
                    val hid = ensureHidReady()
                    val isCurrent = capabilityCheckGeneration.get() == generation
                    if (isCurrent) {
                        synchronized(capabilityCheckLock) {
                            if (capabilityCheckJob === coroutineContext[Job]) {
                                capabilityCheckJob = null
                            }
                        }
                        if (hid != null && appRegistrationState.value && !incompatibleVerdictLatched) {
                            publishRegisteredUiState(scheduleReconnect = true)
                        } else if (!incompatibleVerdictLatched) {
                            publishServiceState(BluetoothState.ReadyDisconnected)
                        }
                    }
                } finally {
                    synchronized(capabilityCheckLock) {
                        if (capabilityCheckJob === coroutineContext[Job]) {
                            capabilityCheckJob = null
                        }
                    }
                }
            }
            capabilityCheckJob = newJob
            newJob
        }
        jobToStart.start()
    }

    private suspend fun ensureHidReady(): BluetoothHidDevice? {
        if (incompatibleVerdictLatched) return null
        val hid = bindHidProxy() ?: return null
        if (ensureRegistered(hid) && appRegistrationState.value) return hid
        // Late callbacks may still restore readiness, but must not trap a Connect
        // request forever or make subsequent taps no-ops.
        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun bindHidProxy(): BluetoothHidDevice? {
        hidDeviceProfile?.let { return it }
        var lastFailure = HidFailure.BINDING_REJECTED

        for (attempt in 1..retryPolicy.maxAttempts) {
            _lifecycleState.value = HidLifecycleState.BindingProxy(attempt)
            val binding = bindingMutex.withLock {
                hidDeviceProfile?.let { return@withLock CompletableDeferred(it) }
                pendingProxyBinding ?: CompletableDeferred<BluetoothHidDevice?>().also { deferred ->
                    pendingProxyBinding = deferred
                    val accepted = try {
                        bluetoothAdapter?.getProfileProxy(
                            context,
                            profileListener,
                            BluetoothProfile.HID_DEVICE,
                        ) == true
                    } catch (e: Throwable) {
                        Log.w("BluetoothKeyboard", "getProfileProxy attempt $attempt failed (${e.javaClass.simpleName})")
                        false
                    }
                    if (!accepted) deferred.complete(null)
                }
            }

            val proxy = withTimeoutOrNull(PROXY_CALLBACK_TIMEOUT_MILLIS) { binding.await() }
            if (proxy != null) return proxy
            lastFailure = if (binding.isCompleted) {
                HidFailure.BINDING_REJECTED
            } else {
                HidFailure.BINDING_TIMEOUT
            }
            bindingMutex.withLock {
                if (pendingProxyBinding === binding) pendingProxyBinding = null
            }
            if (attempt < retryPolicy.maxAttempts) {
                delay(retryPolicy.delayMillis(attempt, Random.nextDouble(-1.0, 1.0)))
            }
        }

        _lifecycleState.value = HidLifecycleState.Error(lastFailure)
        val failureMessage = when (lastFailure) {
            HidFailure.BINDING_TIMEOUT -> context.getString(R.string.ui_bluetooth_hid_service_did_not_respond_try_toggling_bluetooth)
            else -> context.getString(R.string.ui_this_device_appears_incompatible_android_repeatedly_rejected_the_bluetoo)
        }
        if (lastFailure.indicatesLikelyDeviceIncompatibility()) {
            confirmIncompatibleVerdict(failureMessage, lastFailure)
        } else {
            _statusMessage.value = failureMessage
        }
        return null
    }


    private fun newProfileListener(): BluetoothProfile.ServiceListener = object : BluetoothProfile.ServiceListener {
        @SuppressLint("MissingPermission")
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            logHidEvent("callback proxy connected profile=$profile proxy=${System.identityHashCode(proxy)}")
            if (profile == BluetoothProfile.HID_DEVICE) {
                if (closed || this !== profileListener || radioMissing()) {
                    runCatching { bluetoothAdapter?.closeProfileProxy(profile, proxy) }
                    return
                }
                val hid = proxy as BluetoothHidDevice
                val existing = hidDeviceProfile
                if (existing != null && existing !== hid) {
                    runCatching { bluetoothAdapter?.closeProfileProxy(profile, hid) }
                    return
                }
                hidDeviceProfile = hid
                pendingProxyBinding?.complete(hid)
                pendingProxyBinding = null
                Log.d("BluetoothKeyboard", "HID Device profile proxy obtained — firmware supports HID peripheral role")
                if (incompatibleVerdictLatched) return

                // Attempt to restore connected state from active proxy connections before we unregister
                try {
                    val connectedDevs = hid.connectedDevices
                    val activeDev = connectedDevs?.singleOrNull()
            ?: connectedDevs?.firstOrNull { it == _connectedDevice.value }
        if (activeDev == null && !connectedDevs.isNullOrEmpty()) {
            // The stack gives no ordering guarantee. Never send to an arbitrary host.
            if (_hasPendingConnection.value) return
            connectionEpoch.incrementAndGet()
            _connectedDevice.value = null
            resetKeyboardState()
            _lifecycleState.value = HidLifecycleState.Registered
            _statusMessage.value = "Select a paired device to continue."
            publishServiceState(BluetoothState.ReadyDisconnected)
            return
        }
                    if (activeDev != null) {
                        publishConnectedHost(activeDev)
                        // We intentionally DO NOT call connectDevice() here.
                        // We must wait for registerApp() to complete. 
                        // onAppStatusChanged(true) will seamlessly pick up lastConnectedDeviceAddress and connect.
                    }
                } catch (e: Exception) {
                    Log.e("BluetoothKeyboard", "Error restoring connected devices (${e.javaClass.simpleName})")
                }
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            logHidEvent("callback proxy disconnected profile=$profile")
            if (closed || this !== profileListener || radioMissing()) return
            if (profile == BluetoothProfile.HID_DEVICE) {
                profileListener = newProfileListener()
                gamepadDescriptorSwitchJob?.cancel()
                activeRegistrationAttempt = null
                registeredGamepadMode = null
                registrationCommandAccepted = false
                hidDeviceProfile = null
                appRegistrationState.value = false
                connectionEpoch.incrementAndGet()
                _connectedDevice.value = null
                _lifecycleState.value = HidLifecycleState.Error(HidFailure.BINDING_TIMEOUT)
                publishServiceState(BluetoothState.ReadyDisconnected)
                _statusMessage.value = context.getString(R.string.ui_hid_service_proxy_disconnected_rebinding)
                if (++proxyLossCount <= retryPolicy.maxAttempts) initProfileListener()
                else _statusMessage.value = context.getString(R.string.ui_bluetooth_hid_service_did_not_respond_try_toggling_bluetooth)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun publishRegisteredUiState(
        scheduleReconnect: Boolean,
    ): Unit = synchronized(connectionSelectionLock) {
        if (closed || incompatibleVerdictLatched) return
        if (!appRegistrationState.value || hidDeviceProfile == null) {
            _connectedDevice.value = null
            if (_lifecycleState.value !is HidLifecycleState.Registering &&
                _lifecycleState.value !is HidLifecycleState.BindingProxy) {
                _lifecycleState.value = HidLifecycleState.Error(lastRegistrationFailure ?: HidFailure.REGISTRATION_TIMEOUT)
                publishServiceState(BluetoothState.ReadyDisconnected)
            }
            return
        }
        updateBondedDevices()
        val connectedDevs = try {
            hidDeviceProfile?.connectedDevices
        } catch (e: Exception) {
            Log.e("BluetoothKeyboard", "Error restoring connected devices (${e.javaClass.simpleName})")
            _lifecycleState.value = HidLifecycleState.Error(HidFailure.BINDING_TIMEOUT)
            _connectedDevice.value = null
            publishServiceState(BluetoothState.ReadyDisconnected)
            return
        }
        val activeDev = connectedDevs?.singleOrNull()
            ?: connectedDevs?.firstOrNull { it == _connectedDevice.value }
        if (activeDev == null && !connectedDevs.isNullOrEmpty()) {
            // The stack gives no ordering guarantee. Never send to an arbitrary host.
            if (_hasPendingConnection.value) return
            connectionEpoch.incrementAndGet()
            _connectedDevice.value = null
            resetKeyboardState()
            _lifecycleState.value = HidLifecycleState.Registered
            _statusMessage.value = "Select a paired device to continue."
            publishServiceState(BluetoothState.ReadyDisconnected)
            return
        }
        if (activeDev != null) {
            publishConnectedHost(activeDev)
            return
        }

        if (_hasPendingConnection.value) return

        _lifecycleState.value = HidLifecycleState.Registered
        _connectedDevice.value = null
        _statusMessage.value = "Custom HID Deck is ready and advertising."
        if (!publishServiceState(
            BluetoothState.PairingMode(
                bluetoothAdapter?.name ?: context.getString(R.string.app_name),
            ),
        )) return

        if (!scheduleReconnect || automaticReconnectAttempted || suppressIncomingConnection ||
            sessionOperationJob?.isActive == true || connectRequestProcessor.pending.value != null) return
        val isAutoConnectEnabled = appPreferences.getBoolean("auto_connect", true)
        if (!isAutoConnectEnabled) return
        lastConnectedDeviceAddress?.let { address ->
            try {
                val lastDevice = bluetoothAdapter?.getRemoteDevice(address)
                if (lastDevice != null && lastDevice.bondState == BluetoothDevice.BOND_BONDED) {
                    logHidEvent("schedule automatic reconnect device=$address")
                    // Queue the delay as part of the latest-wins request, so a manual
                    // host selection cancels it instead of being overwritten 600 ms later.
                    automaticReconnectAttempted = true
                    connectDevice(lastDevice, delayMs = 600, automatic = true)
                }
            } catch (e: Exception) {
                Log.e("BluetoothKeyboard", "Failed to schedule auto-reconnect to last connected device (${e.javaClass.simpleName})")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun publishConnectedHost(device: BluetoothDevice, confirmedRequest: Long? = null): Unit = synchronized(connectionSelectionLock) {
        val pending = connectRequestProcessor.pending.value
        // The coordinator owns a manual handshake. A callback can arrive before the
        // previous host has drained its releases, or after another selection won.
        if (confirmedRequest != null && pending?.sequence != confirmedRequest) return
        if (pending != null && !pending.automatic && confirmedRequest == null) return
        if (device.address == supersededHost && _connectionTargetAddress.value != device.address) return
        if (closed || incompatibleVerdictLatched || !appRegistrationState.value ||
            (switchingGamepadDescriptor && _gamepadModeSwitchState.value != GamepadModeSwitchState.RECONNECTING) ||
            !canAdoptIncomingHost(device.address, _connectionTargetAddress.value,
                _hasPendingConnection.value && pending?.automatic != true,
                suppressIncomingConnection)) return
        if (runCatching { hidDeviceProfile?.getConnectionState(device) }.getOrNull() != BluetoothProfile.STATE_CONNECTED) return
        if (pending?.automatic == true) {
            connectRequestProcessor.clear()
            _hasPendingConnection.value = false
        }
        val current = _connectedDevice.value
        if (current != null && current.address != device.address && pending == null &&
            hidDeviceProfile?.getConnectionState(current) == BluetoothProfile.STATE_CONNECTED) return
        reconciliation?.cancel()
        reconciliation = null
        checkingLink.value = false
        proxyLossCount = 0
        val isNewLink = current?.address != device.address
        if (isNewLink) {
            connectionEpoch.incrementAndGet()
            hostReports = HidHostReports()
        }
        automaticReconnectAttempted = true
        recordSupportedFirmware()
        _connectionTargetAddress.value = if (_hasPendingConnection.value) device.address else null
        _connectedDevice.value = device
        lastConnectedDevice = device
        lastConnectedDeviceAddress = device.address
        _lifecycleState.value = HidLifecycleState.Connected(device.address)
        if (!publishServiceState(BluetoothState.Connected(device.name ?: context.getString(R.string.ui_paired_host)))) return
        _statusMessage.value = "Link established with '${device.name ?: context.getString(R.string.ui_host)}'! Keyboard active."
        if (isNewLink) {
            resetKeyboardState()
            // LED state belongs to the host, even when two hosts use the same layout.
            _capsLockState.value = false
            _scrollLockState.value = false
            _numLockState.value = true
        }
        updateBondedDevices()
        if (isNewLink) {
            audioSweep = Any()
            if (appPreferences.getBoolean(PREF_DISCONNECT_AUDIO_PROFILES, false))
                disconnectAudioProfiles(device, audioSweep)
        }
    }

    private fun createHidCallback(attempt: HidRegistrationAttempt) = object : BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            super.onAppStatusChanged(pluggedDevice, registered)
            val expectedTeardown = attempt.state.value == HidRegistrationAttempt.State.UNREGISTERING
            if (activeRegistrationAttempt !== attempt || !attempt.statusChanged(registered)) {
                logHidEvent("ignored registration callback from retired/inactive attempt registered=$registered")
                return
            }
            logHidEvent("callback registration registered=$registered device=${pluggedDevice?.address} commandAccepted=$registrationCommandAccepted")
            if (closed) return
            if (radioMissing()) return
            
            DeveloperLogManager.log("BluetoothKeyboard", "onAppStatusChanged: registered=$registered, device=${pluggedDevice?.address}")

            if (incompatibleVerdictLatched) {
                publishServiceState(BluetoothState.ProfileNotSupported)
                _statusMessage.value = incompatibleVerdictMessage
                    ?: context.getString(R.string.ui_this_device_appears_incompatible_with_the_bluetooth_hid_device_role)
                return
            }
            registeredGamepadMode = if (registered) attempt.mode else null
            appRegistrationState.value = registered
            if (registered) recordSupportedFirmware()
            if (!registered) registrationCommandAccepted = false
            if (registered) {
                if (switchingGamepadDescriptor || sessionOperationJob?.isActive == true) return
                if (isCapabilityCheckRunning()) return
                publishRegisteredUiState(scheduleReconnect = true)
            } else {
                connectionEpoch.incrementAndGet()
                _connectedDevice.value = null
                audioSweep = Any()
                if (!expectedTeardown && !registrationMutex.isLocked) {
                    connectRequestProcessor.clear()
                    _hasPendingConnection.value = false
                    _connectionTargetAddress.value = null
                    _lifecycleState.value = HidLifecycleState.Error(HidFailure.REGISTRATION_TIMEOUT)
                    _statusMessage.value = "HID registration was lost. Tap Restart HID Service to recover."
                    publishServiceState(BluetoothState.ReadyDisconnected)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            super.onConnectionStateChanged(device, state)
            if (activeRegistrationAttempt !== attempt) return
            logHidEvent("callback connection device=${device.address} state=$state reason=not-provided-by-public-api")
            if (closed || radioMissing()) return
            val linkState = when (state) {
                BluetoothProfile.STATE_CONNECTED -> HostLinkState.CONNECTED
                BluetoothProfile.STATE_CONNECTING -> HostLinkState.CONNECTING
                BluetoothProfile.STATE_DISCONNECTING -> HostLinkState.DISCONNECTING
                else -> HostLinkState.DISCONNECTED
            }
            connectionCoordinator.onStateChanged(device.address, linkState)
            DeveloperLogManager.log("BluetoothKeyboard", "connection device=${device.address} state=$linkState target=${_connectionTargetAddress.value}")
            if (incompatibleVerdictLatched) return
            when (state) {
                BluetoothProfile.STATE_CONNECTING -> {
                    synchronized(connectionSelectionLock) {
                        // Observe Settings/host-initiated attempts without issuing any command
                        // or taking ownership away from an explicit in-app request.
                        if (!_hasPendingConnection.value && !suppressIncomingConnection &&
                            appRegistrationState.value && _connectedDevice.value == null &&
                            hidDeviceProfile?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTING) {
                            // A fresh Settings handshake permits a previously superseded host again.
                            if (device.address == supersededHost) supersededHost = null
                            val incoming = HidLifecycleState.Connecting(device.address)
                            _lifecycleState.value = incoming
                            managerScope.launch {
                                delay(10_000)
                                synchronized(connectionSelectionLock) {
                                    if (closed || activeRegistrationAttempt !== attempt ||
                                        _lifecycleState.value !== incoming || _hasPendingConnection.value) return@launch
                                    if (runCatching { hidDeviceProfile?.getConnectionState(device) }.getOrNull() == BluetoothProfile.STATE_CONNECTED) {
                                        publishConnectedHost(device)
                                    } else {
                                        _lifecycleState.value = HidLifecycleState.Error(HidFailure.CONNECTION_REJECTED)
                                        _statusMessage.value = "Connection timed out. Select the host to try again."
                                    }
                                }
                            }
                            _statusMessage.value = "Connecting to '${device.name ?: device.address}'..."
                        }
                    }
                }
                BluetoothProfile.STATE_CONNECTED -> {
                    publishConnectedHost(device)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    synchronized(connectionSelectionLock) {
                    if (_connectedDevice.value == null && !_hasPendingConnection.value &&
                        !suppressIncomingConnection && appRegistrationState.value &&
                        _lifecycleState.value == HidLifecycleState.Connecting(device.address) &&
                        hidDeviceProfile?.getConnectionState(device) == BluetoothProfile.STATE_DISCONNECTED) {
                        _lifecycleState.value = HidLifecycleState.Error(HidFailure.CONNECTION_REJECTED)
                        _statusMessage.value = "The incoming connection did not complete. See the connection help below."
                        return
                    }
                    if (!shouldClearConnectedHost(_connectedDevice.value?.address, device.address)) return
                    // A previous link to this address may deliver DISCONNECTED after reconnect.
                    if (runCatching { hidDeviceProfile?.getConnectionState(device) }.getOrNull() == BluetoothProfile.STATE_CONNECTED) {
                        if (reconciliation?.isActive == true) return
                        val link = audioSweep
                        releaseAllInputs()
                        checkingLink.value = true
                        val checkJob = managerScope.launch(reconciliationDispatcher, start = CoroutineStart.LAZY) {
                            val intervals = listOf(150L, 350L, 500L, 1000L)
                            for ((index, interval) in intervals.withIndex()) {
                                delay(interval)
                                synchronized(connectionSelectionLock) {
                                    if (closed || activeRegistrationAttempt !== attempt ||
                                        audioSweep !== link || _connectedDevice.value != device) return@launch
                                    val current = runCatching { hidDeviceProfile?.getConnectionState(device) }.getOrNull()
                                    // A transient or unreadable proxy at the final deadline is
                                    // insufficient evidence to resume sending to this host.
                                    if (current == BluetoothProfile.STATE_DISCONNECTED ||
                                        (index == intervals.lastIndex && current != BluetoothProfile.STATE_CONNECTED)) {
                                        onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
                                        return@launch
                                    }
                                }
                            }
                        }
                        reconciliation = checkJob
                        checkJob.invokeOnCompletion {
                            synchronized(connectionSelectionLock) {
                                if (reconciliation === checkJob) checkingLink.value = false
                            }
                        }
                        checkJob.start()
                        return
                    }
                    reconciliation?.cancel()
                    reconciliation = null
                    checkingLink.value = false
                    connectionEpoch.incrementAndGet()
                    _connectedDevice.value = null
                    audioSweep = Any()
                    resetKeyboardState()
                    if (_hasPendingConnection.value) return
                    _connectionTargetAddress.value = null
                    publishRegisteredUiState(scheduleReconnect = false)
                    }
                }
            }
        }

        private fun ownsLink(device: BluetoothDevice) =
            !closed && activeRegistrationAttempt === attempt && _connectedDevice.value == device &&
                appRegistrationState.value

        @SuppressLint("MissingPermission")
        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
            synchronized(connectionSelectionLock) {
                if (!ownsLink(device)) return
                val result = when {
                    type != BluetoothHidDevice.REPORT_TYPE_OUTPUT -> BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ
                    id.toInt() != 1 -> BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID
                    !parseLedReport(data) -> BluetoothHidDevice.ERROR_RSP_INVALID_PARAM
                    else -> BluetoothHidDevice.ERROR_RSP_SUCCESS
                }
                runCatching { hidDeviceProfile?.reportError(device, result) }
                    .onFailure { logHidEvent("SET_REPORT response failed: ${it.javaClass.simpleName}") }
            }
        }

        override fun onInterruptData(device: BluetoothDevice, reportId: Byte, data: ByteArray) {
            synchronized(connectionSelectionLock) {
                if (ownsLink(device) && reportId.toInt() == 1) parseLedReport(data)
            }
        }

        override fun onSetProtocol(device: BluetoothDevice, protocol: Byte) {
            synchronized(connectionSelectionLock) {
                if (!ownsLink(device)) return
                val boot = when (protocol) {
                    BluetoothHidDevice.PROTOCOL_BOOT_MODE -> true
                    BluetoothHidDevice.PROTOCOL_REPORT_MODE -> false
                    else -> return
                }
                if (boot == hostReports.boot) return
                hostReports = HidHostReports(boot, hostReports.leds)
                releaseAllInputs()
                logHidEvent("protocol boot=$boot")
            }
        }

        @SuppressLint("MissingPermission")
        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            synchronized(connectionSelectionLock) {
                if (!ownsLink(device)) return
                val hid = hidDeviceProfile ?: return
                val data = when (type) {
                    BluetoothHidDevice.REPORT_TYPE_INPUT -> hostReports.read(id.toInt())
                    BluetoothHidDevice.REPORT_TYPE_OUTPUT -> if (id.toInt() == 1) byteArrayOf(hostReports.leds) else null
                    else -> null
                }
                // Fixed descriptor lengths. Never allocate from the host-supplied buffer size.
                runCatching {
                    when {
                        type != BluetoothHidDevice.REPORT_TYPE_INPUT && type != BluetoothHidDevice.REPORT_TYPE_OUTPUT ->
                            hid.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
                        data == null -> hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
                        bufferSize < 0 -> hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_PARAM)
                        else -> hid.replyReport(device, type, id, data)
                    }
                }.onFailure { logHidEvent("GET_REPORT response failed: ${it.javaClass.simpleName}") }
            }
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice) {
            synchronized(connectionSelectionLock) {
                if (!ownsLink(device)) return
                connectionEpoch.incrementAndGet()
                reconciliation?.cancel()
                reconciliation = null
                checkingLink.value = false
                _connectedDevice.value = null
                audioSweep = Any()
                resetKeyboardState()
                if (lastConnectedDeviceAddress == device.address) lastConnectedDeviceAddress = null
                if (sharedPrefs.getString("last_successful_host_address", null) == device.address)
                    sharedPrefs.edit { remove("last_successful_host_address") }
                if (lastConnectedDevice == device) lastConnectedDevice = null
                if (!_hasPendingConnection.value) {
                    _connectionTargetAddress.value = null
                    _lifecycleState.value = HidLifecycleState.Registered
                    publishServiceState(BluetoothState.ReadyDisconnected)
                }
            }
        }

        private fun parseLedReport(data: ByteArray): Boolean {
            val ledByte = when {
                data.size == 1 -> data[0].toInt()
                data.size == 2 && data[0].toInt() == 1 -> data[1].toInt()
                else -> return false
            }
            hostReports.leds = (ledByte and 0x1f).toByte()
            _numLockState.value = (ledByte and 0x01) != 0
            _capsLockState.value = (ledByte and 0x02) != 0
            _scrollLockState.value = (ledByte and 0x04) != 0
            return true
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerApp() {
        if (incompatibleVerdictLatched) return
        _statusMessage.value = "Checking Bluetooth HID Device compatibility..."
        launchCapabilityCheck()
    }

    @SuppressLint("MissingPermission")
    private suspend fun ensureRegistered(hid: BluetoothHidDevice, forceReset: Boolean = false, forModeSwitch: Boolean = false): Boolean =
        registrationMutex.withLock {
            if (closed || incompatibleVerdictLatched || (!appInForeground && !_hasPendingConnection.value)) return@withLock false
            if (appRegistrationState.value && !forceReset && registeredGamepadMode?.let {
                    !requiresGamepadDescriptorRestart(it, gamepadDpadOutputMode)
                } == true) return@withLock true
            if (switchingGamepadDescriptor && !forModeSwitch) return@withLock false
            lastRegistrationFailure = null
            _lifecycleState.value = HidLifecycleState.Registering(1)
            val registrationMode = gamepadDpadOutputMode
            val settings = sdpSettings(registrationMode)
            if (settings == null) {
                confirmIncompatibleVerdict(
                    "Bluetooth HID Device role is not supported on this device.",
                )
                return@withLock false
            }

            val facade = object : BluetoothRegistrationFacade {
                override val registrationState: StateFlow<Boolean> = appRegistrationState

                override suspend fun unregisterApp(): Boolean {
                    val previous = activeRegistrationAttempt
                    val priorState = previous?.state?.value
                    val needsConfirmation = needsConfirmedUnregistration(priorState)
                    val accepted = withContext(callbackDispatcher) {
                      try {
                        previous?.beginUnregister()
                        appRegistrationState.value = false
                        logHidEvent("command unregister reason=registration-cleanup forceReset=$forceReset")
                        val accepted = hid.unregisterApp()
                        logHidEvent("result unregister accepted=$accepted")
                        accepted
                      } catch (e: Exception) {
                        Log.w("BluetoothKeyboard", "HID registration cleanup failed (${e.javaClass.simpleName})")
                        false
                      }
                    }
                    if (needsConfirmation && previous != null) {
                        if (!accepted && previous.state.value != HidRegistrationAttempt.State.UNREGISTERED) {
                            // Keep the callback live. A rejected teardown never owned the registration.
                            withContext(callbackDispatcher) {
                                if (activeRegistrationAttempt === previous) previous.rollbackUnregister(priorState)
                            }
                            return false
                        }
                        val confirmed = withTimeoutOrNull(teardownTimeoutMillis) {
                            previous.state.first { it == HidRegistrationAttempt.State.UNREGISTERED }
                        } != null
                        if (!confirmed) {
                            // An accepted teardown can lose its callback. Never start another
                            // registration on the uncertain proxy. Retry must acquire a new one.
                            synchronized(connectionSelectionLock) {
                                if (activeRegistrationAttempt === previous && hid === hidDeviceProfile) {
                                    profileListener = newProfileListener()
                                    activeRegistrationAttempt = null
                                    registrationCommandAccepted = false
                                    registeredGamepadMode = null
                                    hidDeviceProfile = null
                                    connectionEpoch.incrementAndGet()
                                    runCatching { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid) }
                                }
                            }
                            return false
                        }
                        if (activeRegistrationAttempt !== previous || hid !== hidDeviceProfile) return false
                    }
                    if (forModeSwitch && !connectionCoordinator.disconnectAll()) return false
                    // Retire the callback before a replacement registration can start.
                    withContext(callbackDispatcher) {
                        if (activeRegistrationAttempt === previous) activeRegistrationAttempt = null
                        registrationCommandAccepted = false
                        registeredGamepadMode = null
                        appRegistrationState.value = false
                    }
                    return true
                }

                override suspend fun registerApp(): Boolean = withContext(callbackDispatcher) {
                    if (closed || hid !== hidDeviceProfile || bluetoothAdapter?.isEnabled != true) return@withContext false
                    registrationCommandAccepted = false
                    val attempt = HidRegistrationAttempt(registrationMode)
                    activeRegistrationAttempt = attempt
                    if (DeveloperLogManager.isEnabled) {
                        val descriptor = hidDescriptorForMode(registrationMode)
                        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(descriptor)
                            .joinToString("") { "%02x".format(it) }
                        logHidEvent("command register requestedMode=$registrationMode descriptorLength=${descriptor.size} descriptorSha256=$hash")
                    }
                    val accepted = try {
                        hid.registerApp(settings, null, null, executor, createHidCallback(attempt))
                    } catch (e: Exception) {
                        Log.w("BluetoothKeyboard", "registerApp failed (${e.javaClass.simpleName})")
                        false
                    }
                    registrationCommandAccepted = accepted
                    attempt.commandCompleted(accepted)
                    logHidEvent("result register accepted=$accepted")
                    accepted
                }
            }
            val result = HidRegistrationCoordinator(
                facade = facade,
                retryPolicy = retryPolicy,
                initialCleanupDelayMillis = STALE_REGISTRATION_SETTLE_MILLIS,
            ).register(forceReset = forceReset) { attempt ->
                _lifecycleState.value = HidLifecycleState.Registering(attempt)
                _statusMessage.value =
                    "Registering Bluetooth HID application profile (attempt $attempt)..."
            }

            when (result) {
                RegistrationResult.TeardownFailed -> {
                    lastRegistrationFailure = HidFailure.REGISTRATION_TIMEOUT
                    _lifecycleState.value = HidLifecycleState.Error(HidFailure.REGISTRATION_TIMEOUT)
                    _statusMessage.value = "HID cleanup did not finish. Retry Restart HID Service or toggle Bluetooth."
                    publishServiceState(BluetoothState.ReadyDisconnected)
                    return@withLock false
                }
                is RegistrationResult.Registered -> {
                    recordSupportedFirmware()
                    lastRegistrationFailure = null
                    _lifecycleState.value = HidLifecycleState.Registered
                    return@withLock true
                }
                is RegistrationResult.TimedOut -> {
                    lastRegistrationFailure = HidFailure.REGISTRATION_TIMEOUT
                    Log.w(
                        "BluetoothKeyboard",
                        "No onAppStatusChanged(true) within ${result.timeoutMillis}ms; capability remains inconclusive",
                    )
                }
                is RegistrationResult.Rejected -> {
                    lastRegistrationFailure = HidFailure.REGISTRATION_REJECTED
                }
            }

            val lastFailure = lastRegistrationFailure ?: HidFailure.REGISTRATION_REJECTED
            _lifecycleState.value = HidLifecycleState.Error(lastFailure)
            publishServiceState(BluetoothState.ReadyDisconnected)
            val failureMessage = if (lastFailure == HidFailure.REGISTRATION_TIMEOUT) {
                "HID registration callback timed out; support is inconclusive. Try toggling Bluetooth."
            } else {
                "This device appears incompatible: Android repeatedly rejected HID Device registration."
            }
            if (lastFailure.indicatesLikelyDeviceIncompatibility()) {
                confirmIncompatibleVerdict(failureMessage, lastFailure)
            } else {
                _statusMessage.value = failureMessage
            }
            false
        }

    @SuppressLint("MissingPermission")
    fun restartHidService(): Unit = synchronized(connectionSelectionLock) {
        if (closed || radioMissing()) return
        logHidEvent("request restartHidService")
        proxyLossCount = 0
        if (closed || incompatibleVerdictLatched) return
        if (switchingGamepadDescriptor || sessionOperationJob?.isActive == true) return
        val capabilityJob = synchronized(capabilityCheckLock) {
            capabilityCheckGeneration.incrementAndGet()
            capabilityCheckJob.also { it?.cancel(); capabilityCheckJob = null }
        }
        connectRequestProcessor.clear()
        _connectionTargetAddress.value = null
        _hasPendingConnection.value = true
        releaseAllInputs()
        suppressIncomingConnection = true
        _lifecycleState.value = HidLifecycleState.Registering(1)
        _statusMessage.value = "Restarting local HID Service..."
        val job = managerScope.launch(start = CoroutineStart.LAZY) {
            try {
                awaitReports()
                capabilityJob?.join()
                val hid = bindHidProxy() ?: return@launch
                if (!connectionCoordinator.disconnectAll()) {
                    _lifecycleState.value = HidLifecycleState.Error(HidFailure.REGISTRATION_TIMEOUT)
                    _statusMessage.value = "The host did not disconnect for recovery. Retry or toggle Bluetooth."
                    return@launch
                }
                ensureRegistered(hid, forceReset = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("BluetoothKeyboard", "HID recovery failed (${e.javaClass.simpleName})")
                _lifecycleState.value = HidLifecycleState.Error(HidFailure.REGISTRATION_TIMEOUT)
                _statusMessage.value = "HID recovery failed. Retry or toggle Bluetooth."
            } finally {
                synchronized(connectionSelectionLock) {
                    suppressIncomingConnection = false
                    _hasPendingConnection.value = false
                    if (sessionOperationJob === coroutineContext[Job]) sessionOperationJob = null
                    if (!closed && bluetoothAdapter?.isEnabled == true) {
                        if (_lifecycleState.value is HidLifecycleState.Error) {
                            _connectedDevice.value = null
                            publishServiceState(BluetoothState.ReadyDisconnected)
                        } else {
                            publishRegisteredUiState(scheduleReconnect = false)
                        }
                    }
                }
            }
        }
        sessionOperationJob = job
        job.start()
    }

    /** Mode changes never navigate or run the startup compatibility screen. */
    @SuppressLint("MissingPermission")
    private fun switchGamepadDescriptor(): Unit = synchronized(connectionSelectionLock) {
        logHidEvent("request descriptor switch desiredMode=$gamepadDpadOutputMode")
        if (closed || incompatibleVerdictLatched || sessionOperationJob?.isActive == true || gamepadDescriptorSwitchJob?.isActive == true) return
        val host = _connectedDevice.value ?: connectRequestProcessor.pending.value?.device
            ?: gamepadModeSwitchHost.takeIf { _gamepadModeSwitchError.value != null }
        releaseAllInputs()
        gamepadModeSwitchHost = host
        switchingGamepadDescriptor = true
        synchronized(capabilityCheckLock) {
            capabilityCheckGeneration.incrementAndGet()
            capabilityCheckJob?.cancel()
            capabilityCheckJob = null
        }
        _gamepadModeSwitchError.value = null
        _gamepadModeSwitchState.value = GamepadModeSwitchState.REGISTERING
        connectRequestProcessor.clear()
        _hasPendingConnection.value = host != null
        var registeredSuccessfully = false
        val job = managerScope.launch(start = CoroutineStart.LAZY) {
            try {
                awaitReports()
                _connectedDevice.value = null
                val hid = bindHidProxy() ?: return@launch
                if (!connectionCoordinator.disconnectAll()) {
                    _gamepadModeSwitchError.value = "The previous connection did not disconnect. Try again after disconnecting the host."
                    return@launch
                }
                // Coalesce rapid toggles; each completed registration must match the latest choice.
                if (!registerLatestGamepadDescriptor(
                        selectedMode = { gamepadDpadOutputMode },
                        registeredMode = { registeredGamepadMode },
                        register = { ensureRegistered(hid, forceReset = true, forModeSwitch = true) },
                    )) return@launch
                registeredSuccessfully = true
                _gamepadModeSwitchState.value = GamepadModeSwitchState.RECONNECTING
                if (host != null && !suppressIncomingConnection &&
                    _connectionTargetAddress.value.let { it == null || it == host.address }) {
                    val result = connectionCoordinator.connect(host.address, requireFreshConnection = true)
                    if (result == ConnectionResult.CONNECTED && hid === hidDeviceProfile &&
                        appRegistrationState.value && registeredGamepadMode == gamepadDpadOutputMode &&
                        !suppressIncomingConnection && !closed) {
                        publishConnectedHost(host)
                    } else {
                        _gamepadModeSwitchError.value = "Controller mode was registered, but reconnect failed. Try reconnecting to the host."
                    }
                } else {
                    if (connectRequestProcessor.pending.value == null && sessionOperationJob?.isActive != true) _hasPendingConnection.value = false
                    publishRegisteredUiState(scheduleReconnect = false)
                }
            } catch (e: CancellationException) {
                if (!closed) _gamepadModeSwitchError.value = "Controller mode change was interrupted. Check Bluetooth and reconnect."
                throw e
            } catch (e: Exception) {
                logHidEvent("descriptor switch failed ${e.javaClass.simpleName}")
                _gamepadModeSwitchError.value = "Controller mode could not be changed. Check Bluetooth and retry."
            } finally {
                if (!registeredSuccessfully && !closed && _gamepadModeSwitchError.value == null) {
                    _gamepadModeSwitchError.value = "Controller mode could not be confirmed. Check Bluetooth and retry the mode change."
                }
                if (!closed && _connectedDevice.value == null && _serviceState.value is BluetoothState.Connected)
                    publishServiceState(BluetoothState.ReadyDisconnected)
                switchingGamepadDescriptor = false
                _gamepadModeSwitchState.value = GamepadModeSwitchState.IDLE
                if (connectRequestProcessor.pending.value == null && sessionOperationJob?.isActive != true) _hasPendingConnection.value = false
            }
        }
        gamepadDescriptorSwitchJob = job
        job.invokeOnCompletion {
            // A toggle can race the last comparison and job completion; don't lose it.
            if (registeredSuccessfully && !closed && registeredGamepadMode?.let {
                    requiresGamepadDescriptorRestart(it, gamepadDpadOutputMode)
                } == true) switchGamepadDescriptor()
        }
        job.start()
        Unit
    }

    // Read related flows together. A delayed collector must never combine an old host
    // with a new registration or a cleared switch request.
    internal fun <T> readSession(read: () -> T): T = synchronized(connectionSelectionLock) { read() }

    internal fun inputEpochFor(host: String?): Long? = synchronized(connectionSelectionLock) {
        if (host == null || _connectedDevice.value?.address != host) null else inputEpoch()
    }

    internal fun inputEpoch(): Long? = synchronized(connectionSelectionLock) {
        if (closed || suppressIncomingConnection || switchingGamepadDescriptor) return null
        val session = sessionSnapshot(_serviceState.value, _lifecycleState.value, appRegistrationState.value,
            _connectedDevice.value?.address, _connectionTargetAddress.value, _hasPendingConnection.value, checkingLink.value)
        if (session.inputEnabled) connectionEpoch.get() else null
    }

    /** Read-only diagnostic. Never send a test key, restart HID or change the chosen host. */
    @SuppressLint("MissingPermission")
    internal suspend fun checkCurrentLink(): LinkCheck = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (!context.hasBluetoothPermissions()) return@withContext LinkCheck.ACCESS
        val adapter = bluetoothAdapter ?: return@withContext LinkCheck.UNSUPPORTED
        val epoch = connectionEpoch.get()
        val profile = hidDeviceProfile
        val host = _connectedDevice.value
        val observed = try {
            when {
                !adapter.isEnabled -> LinkCheck.OFF
                _serviceState.value == BluetoothState.ProfileNotSupported -> LinkCheck.UNSUPPORTED
                profile == null || !isAppRegistered -> LinkCheck.SERVICE
                _hasPendingConnection.value || checkingLink.value -> LinkCheck.WAIT
                host == null -> LinkCheck.PAIR
                profile.getConnectionState(host) != BluetoothProfile.STATE_CONNECTED -> LinkCheck.DISCONNECTED
                inputEpoch() != epoch -> LinkCheck.WAIT
                else -> LinkCheck.READY
            }
        } catch (_: SecurityException) {
            LinkCheck.ACCESS
        } catch (_: IllegalStateException) {
            LinkCheck.UNKNOWN
        }
        if (closed || profile !== hidDeviceProfile || connectionEpoch.get() != epoch || _connectedDevice.value != host)
            LinkCheck.UNKNOWN else observed
    }

    // IME strokes can spend seconds queued before reaching the report executor.
    internal fun sendQueuedKey(epoch: Long, code: Int, press: Boolean): Boolean =
        synchronized(connectionSelectionLock) {
            if (inputEpoch() != epoch) return false
            sendKey(code, press)
            true
        }

    @SuppressLint("MissingPermission")
    fun sendKey(keyCode: Int, isPress: Boolean): Unit = synchronized(connectionSelectionLock) {
        if (inputEpoch() == null) return
        val dev = _connectedDevice.value ?: return
        
        val report = ByteArray(8)
        synchronized(activeKeys) {
            // Update local HID state variables (Modifiers or standard key codes)
            if (keyCode in 0xE0..0xE7) {
                // It's a modifier key (Left Ctrl to Right GUI)
                val bitMask = 1 shl (keyCode - 0xE0)
                activeModifiers = if (isPress) {
                    activeModifiers or bitMask
                } else {
                    activeModifiers and bitMask.inv()
                }
            } else {
                // It's a standard key
                if (isPress) {
                    // Find empty slot (0x00) or check if already placed
                    var placed = false
                    for (j in 0 until 6) {
                        if (activeKeys[j] == keyCode.toByte()) {
                            placed = true
                            break
                        }
                    }
                    if (!placed) {
                        for (j in 0 until 6) {
                            if (activeKeys[j] == 0.toByte()) {
                                activeKeys[j] = keyCode.toByte()
                                break
                            }
                        }
                    }
                } else {
                    // Key release: remove from slots and shift left
                    for (j in 0 until 6) {
                        if (activeKeys[j] == keyCode.toByte()) {
                            activeKeys[j] = 0.toByte()
                        }
                    }
                    // Compact active keys
                    val compact = ByteArray(6)
                    var writeIdx = 0
                    for (j in 0 until 6) {
                        if (activeKeys[j] != 0.toByte()) {
                            compact[writeIdx++] = activeKeys[j]
                        }
                    }
                    compact.copyInto(activeKeys)
                }
            }

            // Package report: 8 bytes
            // byte 0: Modifiers
            // byte 1: Reserved (0x00)
            // bytes 2-7: Scancodes
            report[0] = activeModifiers.toByte()
            report[1] = 0x00.toByte()
            for (j in 0 until 6) {
                report[j + 2] = activeKeys[j]
            }
        }

        // Transmit HID report
        submitReport(dev, reportId, report, retrySafe = !isPress)
    }

    @SuppressLint("MissingPermission")
    fun sendMouseReport(buttons: Byte, x: Byte, y: Byte, wheel: Byte): Unit = synchronized(connectionSelectionLock) {
        if (inputEpoch() == null) return
        val dev = _connectedDevice.value
        if (dev != null) {
            val report = ByteArray(4)
            report[0] = buttons
            report[1] = x
            report[2] = y
            report[3] = wheel
            submitReport(dev, 2, report) // Mouse report ID is 2
        }
    }

    @SuppressLint("MissingPermission")
    fun sendGamepadReport(
        buttonMask: Int,
        dpadMask: Int,
        leftXFloat: Float,
        leftYFloat: Float,
        rightXFloat: Float,
        rightYFloat: Float
    ): Unit = synchronized(connectionSelectionLock) {
        // Never encode Android buttons against a desktop descriptor while switching profiles.
        if (inputEpoch() == null) return
        if (registeredGamepadMode?.let {
                requiresGamepadDescriptorRestart(it, gamepadDpadOutputMode)
            } != false) return
        val dev = _connectedDevice.value
        if (dev != null) {
            val report = buildGamepadReport(
                buttonMask,
                dpadMask,
                leftXFloat,
                leftYFloat,
                rightXFloat,
                rightYFloat,
                gamepadDpadOutputMode,
            )
            // The report is a complete absolute snapshot, including partial releases.
            submitReport(dev, 3, report, retrySafe = true)
        }
    }



    // A sleeping host may disappear without a callback. Only check the proxy on
    // failure, off the UI thread. A rejected report alone is not proof of link loss.
    @SuppressLint("MissingPermission")
    private fun checkFailedReport(hid: BluetoothHidDevice, device: BluetoothDevice, epoch: Long) {
        if (runCatching { hid.getConnectionState(device) }.getOrNull() != BluetoothProfile.STATE_DISCONNECTED) return
        synchronized(connectionSelectionLock) {
            if (closed || hid !== hidDeviceProfile || epoch != connectionEpoch.get() ||
                _connectedDevice.value != device || _hasPendingConnection.value || suppressIncomingConnection ||
                switchingGamepadDescriptor || !appRegistrationState.value) return
            connectionEpoch.incrementAndGet()
            reconciliation?.cancel()
            reconciliation = null
            checkingLink.value = false
            _connectedDevice.value = null
            audioSweep = Any()
            resetKeyboardState()
            _lifecycleState.value = HidLifecycleState.Error(HidFailure.LINK_DROPPED)
            publishServiceState(BluetoothState.ReadyDisconnected)
        }
    }

    fun resetKeyboardState() {
        synchronized(activeKeys) {
            activeModifiers = 0
            activeKeys.fill(0)
        }
    }

    /** Release input without tearing down the Bluetooth session when its UI leaves foreground. */
    fun releaseAllInputs(): Unit = synchronized(connectionSelectionLock) {
        connectionEpoch.incrementAndGet() // Discard held-input reports that have not been sent yet.
        resetKeyboardState()
        val device = _connectedDevice.value ?: return
        submitReport(device, reportId, ByteArray(8))
        submitReport(device, 2, ByteArray(4))
        registeredGamepadMode?.let { mode ->
            submitReport(device, 3, buildGamepadReport(0, 0, 0f, 0f, 0f, 0f, mode), retrySafe = true)
        }
        submitReport(device, 4, buildConsumerControlReport(null))
    }

    // Preserve FIFO ordering without ever blocking the UI or waiting forever on a stuck binder.
    private suspend fun awaitReports() {
        val drained = CompletableDeferred<Unit>()
        try {
            reportExecutor.execute { drained.complete(Unit) }
            if (withTimeoutOrNull(250L) { drained.await() } == null) logHidEvent("release drain timeout")
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // Manager already closed.
        }
    }

    @SuppressLint("MissingPermission")
    private fun disconnectAudioProfiles(device: BluetoothDevice, sweep: Any) {
        val adapter = bluetoothAdapter ?: return
        fun stillCurrent() = !closed && audioSweep === sweep && _connectedDevice.value == device &&
            appPreferences.getBoolean(PREF_DISCONNECT_AUDIO_PROFILES, false)
        
        managerScope.launch {
            // Linux/Arch hosts often initiate A2DP audio connections asynchronously *after* HID connects.
            // We do 3 aggressive sweeps over 4 seconds to abort any incoming or established audio links.
            for (i in 0..2) {
                delay(if (i == 0) 500L else 1500L) // Sweeps at 0.5s, 2.0s, 3.5s
                if (!stillCurrent()) return@launch
                
                adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        try {
                            if (!stillCurrent()) return
                            val disconnectMethod = proxy.javaClass.getMethod("disconnect", BluetoothDevice::class.java)
                            val success = disconnectMethod.invoke(proxy, device) as Boolean
                            Log.d("BluetoothKeyboard", "Sweep $i: Disconnected A2DP profile for host, success=$success")
                        } catch (e: Exception) {
                            Log.d("BluetoothKeyboard", "Sweep $i: No A2DP profile to disconnect or reflection failed.")
                        } finally {
                            adapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
                        }
                    }
                    override fun onServiceDisconnected(profile: Int) {}
                }, BluetoothProfile.A2DP)

                adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        try {
                            if (!stillCurrent()) return
                            val disconnectMethod = proxy.javaClass.getMethod("disconnect", BluetoothDevice::class.java)
                            val success = disconnectMethod.invoke(proxy, device) as Boolean
                            Log.d("BluetoothKeyboard", "Sweep $i: Disconnected Headset profile for host, success=$success")
                        } catch (e: Exception) {
                            Log.d("BluetoothKeyboard", "Sweep $i: No Headset profile to disconnect or reflection failed.")
                        } finally {
                            adapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
                        }
                    }
                    override fun onServiceDisconnected(profile: Int) {}
                }, BluetoothProfile.HEADSET)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun close() {
        logHidEvent("manager close requested")
        synchronized(connectionSelectionLock) {
            if (closed) return
            closed = true
        }
        connectionEpoch.incrementAndGet()
        sessionOperationJob?.cancel()
        activeRegistrationAttempt = null
        connectRequestProcessor.clear()
        _hasPendingConnection.value = false
        _connectionTargetAddress.value = null
        managerJob.cancel()
        resetKeyboardState()
        appPreferences.unregisterOnSharedPreferenceChangeListener(behaviorPreferenceListener)
        stopScanning()
        if (isReceiverRegistered) {
            try {
                context.unregisterReceiver(discoveryReceiver)
            } catch (e: Exception) {
                Log.e("BluetoothKeyboard", "Error unregistering receiver (${e.javaClass.simpleName})")
            }
            isReceiverRegistered = false
        }
        if (isBondReceiverRegistered) {
            try {
                context.unregisterReceiver(bondStateReceiver)
            } catch (e: Exception) {
                Log.e("BluetoothKeyboard", "Error unregistering bond receiver (${e.javaClass.simpleName})")
            }
            isBondReceiverRegistered = false
        }
        val hid = hidDeviceProfile
        val device = _connectedDevice.value
        val mode = registeredGamepadMode
        // Pending jobs fail their epoch check. Release after any in-flight binder call,
        // before unregistering, without waiting on the UI thread.
        reportExecutor.execute {
            if (hid != null && device != null) {
                fun neutral(id: Int, bytes: ByteArray) {
                    try {
                        val payload = hostReports.encode(id, bytes) ?: return
                        if (!hid.sendReport(device, id, payload)) hid.sendReport(device, id, payload)
                    } catch (error: Exception) {
                        logHidEvent("close release id=$id failed=${error.javaClass.simpleName}")
                    }
                }
                neutral(reportId, ByteArray(8))
                neutral(2, ByteArray(4))
                mode?.let { neutral(3, buildGamepadReport(0, 0, 0f, 0f, 0f, 0f, it)) }
                neutral(4, buildConsumerControlReport(null))
            }
            if (hid != null) {
                try {
                    logHidEvent("command unregister reason=manager-close")
                    val accepted = hid.unregisterApp()
                    logHidEvent("result unregister reason=manager-close accepted=$accepted")
                } catch (e: Exception) {
                    Log.e("BluetoothKeyboard", "Error during app unregistration (${e.javaClass.simpleName})")
                }
            }
            try {
                bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
            } catch (e: Exception) {
                Log.e("BluetoothKeyboard", "Error closing profile proxy (${e.javaClass.simpleName})")
            }
            executor.shutdown()
        }
        hidDeviceProfile = null
        registrationCommandAccepted = false
        appRegistrationState.value = false
        _lifecycleState.value = HidLifecycleState.Idle
        lastConnectedDevice = null
        _connectedDevice.value = null
        managerJob.cancel()
        reportExecutor.shutdown()
    }

    @SuppressLint("MissingPermission")
    fun cleanup() {
        close()
    }

    @SuppressLint("MissingPermission")
    fun sendConsumerControl(control: ConsumerControl?): Unit = synchronized(connectionSelectionLock) {
        if (inputEpoch() == null) return
        val dev = _connectedDevice.value
        if (dev != null) {
            submitReport(dev, 4, buildConsumerControlReport(control))
        }
    }
}

/** Shed excess motion under binder backpressure. Never discard a button transition. */
internal class MouseReportBudget(private val limit: Int = 16) {
    private var pending = 0
    private var lastEpoch: Long? = null
    private var buttons: Byte = 0

    private var tail: ByteArray? = null

    @Synchronized fun barrier() { tail = null }

    @Synchronized fun begin(report: ByteArray) {
        if (tail === report) tail = null
    }

    @Synchronized fun reserve(epoch: Long, report: ByteArray): Boolean {
        val mask = report[0]
        val sameButtons = epoch == lastEpoch && mask == buttons
        // Combine only adjacent unsent, same-direction motion under pressure.
        // Never merge across a key, button edge, scroll reversal or session change.
        val previous = tail
        val motion = report[1].toInt() != 0 || report[2].toInt() != 0 || report[3].toInt() != 0
        if (pending >= limit / 2 && sameButtons && motion && previous != null &&
            (1..3).all { previous[it] * report[it] >= 0 && previous[it] + report[it] in -127..127 }) {
            for (i in 1..3) previous[i] = (previous[i] + report[i]).toByte()
            return false
        }
        if (pending >= limit && sameButtons && motion) return false
        tail = if (sameButtons && motion) report else null
        lastEpoch = epoch
        buttons = mask
        pending++
        return true
    }

    @Synchronized fun complete() {
        check(pending > 0)
        pending--
    }
}
