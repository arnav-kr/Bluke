package dev.arnv.bluke

import android.os.Build
import android.os.Bundle
import android.content.Intent
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.bluetooth.BluetoothState
import dev.arnv.bluke.sound.KeyboardSoundSynthesizer
import dev.arnv.bluke.sound.migrateSoundPreferences
import dev.arnv.bluke.data.migrateKeyboardCustomizationPreferences
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import dev.arnv.bluke.ui.HomeScreen

interface RemoteVolumeKeyHost {
    fun setRemoteVolumeKeyHandler(handler: ((keyCode: Int, isPressed: Boolean) -> Unit)?)
}

// A private instance of Home keeps the paused dashboard and accessory selections on the back stack.
class PassthroughHostActivity : MainActivity() {
    companion object { const val PREVIOUS = "previous_host" }
}

open class MainActivity : BlukeActivity(), RemoteVolumeKeyHost {
    private lateinit var btManager: BluetoothKeyboardManager
    private lateinit var soundSynth: KeyboardSoundSynthesizer
    private var remoteVolumeKeyHandler: ((keyCode: Int, isPressed: Boolean) -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        if (!::btManager.isInitialized || isDestroyed) return@registerForActivityResult
        // Notify Bluetooth service to re-check status after user interaction
        btManager.checkBluetoothCapabilities()
        ensureBluetoothSessionService()
    }

    private val tileRequest = androidx.compose.runtime.mutableStateOf(false)

    private fun handleTile(intent: Intent) {
        if (intent.action == ACTION_OPEN_KEYBOARD) {
            tileRequest.value = true
            intent.action = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTile(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val sharedPrefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        migrateSoundPreferences(sharedPrefs)
        migrateKeyboardCustomizationPreferences(sharedPrefs)
        if (!sharedPrefs.getBoolean("has_seen_onboarding", false)) {
            startActivity(android.content.Intent(this, OnboardingActivity::class.java).setAction(intent.action))
            finish()
            return
        }

        val app = application as BlukeApplication
        btManager = app.bluetoothKeyboardManager
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                btManager.serviceState.collect {
                    ensureBluetoothSessionService()
                }
            }
        }
        // Compose already renders a pending state. Never block the first frame on a Bluetooth callback.
        soundSynth = KeyboardSoundSynthesizer(applicationContext)

        if (savedInstanceState == null && !hasBluetoothPermissions()) {
            permissionLauncher.launch(requiredBluetoothPermissions())
        }

        handleTile(intent)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                HomeScreen(
                    btManager = btManager,
                    recoverConnection = { address ->
                        if (!isFinishing && hasWindowFocus() &&
                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && app.fallback(btManager, address)) {
                            stopService(Intent(this@MainActivity, BluetoothSessionService::class.java))
                            startActivity(Intent(this@MainActivity, MainActivity::class.java).addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        }
                    },
                    switchConnection = { enabled ->
                        if (app.wirelessRelay != enabled && !isFinishing) {
                            stopService(Intent(this@MainActivity, BluetoothSessionService::class.java))
                            app.selectRelay(enabled)
                            startActivity(Intent(this@MainActivity, MainActivity::class.java).addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        }
                    },
                    soundSynth = soundSynth,
                    openKeyboard = tileRequest.value,
                    consumeKeyboardRequest = { tileRequest.value = false },
                    pickingHost = this@MainActivity is PassthroughHostActivity,
                    previousHost = intent.getStringExtra(PassthroughHostActivity.PREVIOUS),
                    returnToDashboard = { finishAfterTransition() },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::btManager.isInitialized) {
            btManager.relay?.resume()
            ensureBluetoothSessionService()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::btManager.isInitialized) btManager.releaseAllInputs()
    }

    override fun onStop() {
        if (::btManager.isInitialized) {
            btManager.releaseAllInputs()
            if (!isChangingConfigurations && !btManager.isAppVisible() && btManager.connectedDevice.value == null && !btManager.hasPendingConnection.value) {
                stopService(android.content.Intent(this, BluetoothSessionService::class.java))
            }
        }
        super.onStop()
    }

    private fun ensureBluetoothSessionService() {
        if (::btManager.isInitialized && btManager.relay != null) return
        if (!::btManager.isInitialized || !btManager.isAppVisible()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        when (btManager.serviceState.value) {
            BluetoothState.BluetoothOff, BluetoothState.PermissionRequired,
            BluetoothState.Unsupported, BluetoothState.ProfileNotSupported -> return
            else -> Unit
        }
        try {
            androidx.core.content.ContextCompat.startForegroundService(
                this, android.content.Intent(this, BluetoothSessionService::class.java),
            )
        } catch (e: RuntimeException) {
            android.util.Log.w("BluetoothSession", "Could not start connection notification", e)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::btManager.isInitialized) {
            btManager.checkBluetoothCapabilities()
            ensureBluetoothSessionService()
        }
        if (::soundSynth.isInitialized) {
            soundSynth.reloadSelectedSoundPack()
        }
    }

    // Route a physical press once. A mode change between down and up must not
    // forward an orphan release or transfer a repeat to the next host.
    private val capturedVolume = mutableMapOf<Int, Long>()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val handler = remoteVolumeKeyHandler
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event.repeatCount == 0) {
                capturedVolume.remove(keyCode)
                if (handler != null) {
                    capturedVolume[keyCode] = event.downTime
                    handler(keyCode, true)
                    return true
                }
            } else if (capturedVolume[keyCode] == event.downTime) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (capturedVolume[keyCode] == event.downTime) {
            capturedVolume.remove(keyCode)
            remoteVolumeKeyHandler?.invoke(keyCode, false)
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun setRemoteVolumeKeyHandler(
        handler: ((keyCode: Int, isPressed: Boolean) -> Unit)?,
    ) {
        remoteVolumeKeyHandler = handler
    }

    override fun onDestroy() {
        remoteVolumeKeyHandler = null
        super.onDestroy()
        if (::soundSynth.isInitialized) {
            soundSynth.release()
        }
    }
}
