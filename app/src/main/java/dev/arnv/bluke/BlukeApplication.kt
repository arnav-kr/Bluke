package dev.arnv.bluke

import android.app.Application
import android.bluetooth.BluetoothManager
import android.view.InputDevice
import dev.arnv.bluke.bluetooth.PairingHistory
import dev.arnv.bluke.bluetooth.RecoveryBudget
import dev.arnv.bluke.bluetooth.routes
import android.app.Activity
import android.os.Bundle
import androidx.core.content.edit
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.utils.DeveloperLogManager

internal const val EXPERIMENTS = "experimental_controls"
internal fun android.content.SharedPreferences.experimentsEnabled() = getBoolean(EXPERIMENTS, false)

class BlukeApplication : Application() {
    private val preferences by lazy { getSharedPreferences("app_prefs", MODE_PRIVATE) }
    private var recoveryHost: String? = null
    private val budget = RecoveryBudget()
    private var manual = false

    // Android does not consistently expose the bus. Protect an attached input even
    // when it could be USB. Classic registration could otherwise evict a Bluetooth input.
    private fun hasAccessory(): Boolean = runCatching {
        InputDevice.getDeviceIds().any { id ->
            val d = InputDevice.getDevice(id) ?: return@any false
            !d.isVirtual && !syntheticInput(d.name) &&
                (android.os.Build.VERSION.SDK_INT < 29 || d.isExternal) &&
                (d.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC || d.supportsSource(InputDevice.SOURCE_MOUSE) ||
                    d.supportsSource(InputDevice.SOURCE_GAMEPAD) || d.supportsSource(InputDevice.SOURCE_JOYSTICK))
        }
    }.getOrDefault(true)

    private fun freshManager() = lazy {
        BluetoothKeyboardManager(applicationContext, useBle = wirelessRelay, recoveryHost = recoveryHost)
    }
    private var bluetoothKeyboardManagerDelegate = freshManager()
    val bluetoothKeyboardManager: BluetoothKeyboardManager get() = bluetoothKeyboardManagerDelegate.value
    internal var wirelessRelay = false
        private set
    internal fun connected(manager: BluetoothKeyboardManager) {
        if (manager !== bluetoothKeyboardManager || manager.inputEpoch() == null) return
        budget.ready()
        manual = false
        recoveryHost = null
    }

    @android.annotation.SuppressLint("MissingPermission")
    internal fun fallback(manager: BluetoothKeyboardManager, address: String): Boolean {
        if (!automaticAccessories || manager !== bluetoothKeyboardManager || !manager.idleForHandoff() ||
            !hasBluetoothPermissions()) return false
        val adapter = getSystemService(BluetoothManager::class.java).adapter ?: return false
        if (!runCatching { adapter.isEnabled && adapter.bondedDevices.any { it.address == address } &&
                (wirelessRelay || adapter.bluetoothLeAdvertiser != null) }.getOrDefault(false)) return false
        val routes = manager.pairingHistory.routes(address)
        if (!routes.canFallBack(wirelessRelay, wirelessRelay && hasAccessory())) return false
        if (!manager.idleForHandoff() || !budget.switch()) return false
        selectRelay(!wirelessRelay, address)
        return true
    }

    // The Apple descriptor is available on Classic only. Never replace it silently.
    internal val automaticAccessories get() = preferences.experimentsEnabled() && !manual &&
        preferences.getBoolean("auto_connect", true) && !preferences.getBoolean(dev.arnv.bluke.bluetooth.APPLE_PROFILE, false)

    @android.annotation.SuppressLint("MissingPermission")
    internal fun prepareAccessory(
        manager: BluetoothKeyboardManager, target: BluetoothKeyboardManager.ForwardingTarget,
        automatic: Boolean, arrival: dev.arnv.bluke.bluetooth.AccessoryArrival?,
    ): Boolean {
        if (!preferences.experimentsEnabled() || wirelessRelay || manager !== bluetoothKeyboardManager || !hasBluetoothPermissions()) return false
        val address = target.host.address
        val adapter = getSystemService(BluetoothManager::class.java).adapter ?: return false
        if (!runCatching {
                adapter.isEnabled && adapter.bluetoothLeAdvertiser != null && target.host in adapter.bondedDevices
            }.getOrDefault(false)) return false
        if (automatic && (!automaticAccessories || !manager.pairingHistory.usedRelay(address) ||
            arrival != manager.recentAccessory.value ||
            arrival?.recentFor(address, android.os.SystemClock.elapsedRealtime()) != true)) return false
        if (!manager.retireClassicForAccessory(target)) return false
        selectRelay(true, address.takeIf { automatic })
        // The replacement activity may first access this lazy manager after onActivityStarted.
        bluetoothKeyboardManager.setAppInForeground(true)
        // Explicit setup may have no LE history or auto-connect disabled. Never substitute
        // another saved receiver, even if it is the only one with a previous LE session.
        if (!automatic) bluetoothKeyboardManager.relay?.select(address)
        return true
    }

    fun selectRelay(enabled: Boolean, automaticHost: String? = null) {
        if (enabled && !preferences.experimentsEnabled()) return
        if (wirelessRelay == enabled) return
        wirelessRelay = enabled
        recoveryHost = automaticHost
        manual = automaticHost == null
        if (manual) {
            budget.ready()
            preferences.edit { putBoolean("ble_transport", enabled) }
        }
        if (bluetoothKeyboardManagerDelegate.isInitialized()) {
            bluetoothKeyboardManager.close()
            bluetoothKeyboardManagerDelegate = freshManager()
        }
    }

    override fun onCreate() {
        super.onCreate()
        wirelessRelay = preferences.experimentsEnabled() && preferences.getBoolean("ble_transport", false)
        val history = PairingHistory(preferences)
        val saved = history.lastInputHost()
        if (automaticAccessories && saved != null && !wirelessRelay &&
            history.usedRelay(saved) && hasBluetoothPermissions() && hasAccessory()) {
            val adapter = getSystemService(BluetoothManager::class.java).adapter
            @android.annotation.SuppressLint("MissingPermission")
            val supported = runCatching { adapter?.bluetoothLeAdvertiser != null &&
                adapter.bondedDevices.any { it.address == saved } }.getOrDefault(false)
            wirelessRelay = history.routes(saved).chooseLe(null, true, supported)
        }
        DeveloperLogManager.init(applicationContext)
        // Visibility belongs to the whole app, not just MainActivity (settings are activities too).
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var startedActivities = 0
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                if (bluetoothKeyboardManagerDelegate.isInitialized()) bluetoothKeyboardManager.setAppInForeground(true)
            }
            override fun onActivityStopped(activity: Activity) {
                startedActivities--
                if (startedActivities == 0 && !activity.isChangingConfigurations && bluetoothKeyboardManagerDelegate.isInitialized()) {
                    bluetoothKeyboardManager.setAppInForeground(false)
                }
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    override fun onTerminate() {
        if (bluetoothKeyboardManagerDelegate.isInitialized()) {
            bluetoothKeyboardManager.close()
        }
        super.onTerminate()
    }
}
