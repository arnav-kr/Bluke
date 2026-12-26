package dev.arnv.bluke.ui

import android.bluetooth.BluetoothDevice
import dev.arnv.bluke.bluetooth.ScanProgress
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.bluetooth.BluetoothState
import dev.arnv.bluke.bluetooth.HidLifecycleState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val bluetoothState: BluetoothState = BluetoothState.InitializingCapabilities,
    val statusMessage: String = "Initializing Bluetooth Controller...",
    val bondedDevices: List<BluetoothDevice> = emptyList(),
    val scannedDevices: List<BluetoothDevice> = emptyList(),
    val scan: ScanProgress = ScanProgress.IDLE,
    val connectedDevice: BluetoothDevice? = null,
    val connectionTargetAddress: String? = null,
    val capsLock: Boolean = false,
    val numLock: Boolean = true,
    val scrollLock: Boolean = false,
    val hidLifecycleState: HidLifecycleState = HidLifecycleState.Idle,
    val pending: Boolean = false,
    val registered: Boolean = false,
    val checkingLink: Boolean = false,
    val pairingTarget: String? = null,
)

class HomeViewModel(manager: BluetoothKeyboardManager) : ViewModel() {
    private fun snapshot(manager: BluetoothKeyboardManager) = manager.readSession {
        HomeUiState(
            bluetoothState = manager.serviceState.value,
            statusMessage = manager.statusMessage.value,
            bondedDevices = manager.bondedDevices.value,
            scannedDevices = manager.scannedDevices.value,
            scan = manager.scan.value,
            connectedDevice = manager.connectedDevice.value,
            connectionTargetAddress = manager.connectionTargetAddress.value,
            pending = manager.hasPendingConnection.value,
            registered = manager.isRegistered.value,
            checkingLink = manager.isCheckingLink.value,
            pairingTarget = manager.pairingTarget,
            capsLock = manager.capsLockState.value,
            numLock = manager.numLockState.value,
            scrollLock = manager.scrollLockState.value,
            hidLifecycleState = manager.lifecycleState.value,
        )
    }

    // Emissions invalidate the snapshot. Their payloads can already be out of date.
    val uiState: StateFlow<HomeUiState> = merge(
        manager.serviceState, manager.statusMessage, manager.bondedDevices, manager.scannedDevices,
        manager.scan, manager.connectedDevice, manager.capsLockState, manager.numLockState,
        manager.scrollLockState, manager.lifecycleState, manager.connectionTargetAddress,
        manager.hasPendingConnection, manager.isRegistered, manager.isCheckingLink,
    ).map { snapshot(manager) }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = snapshot(manager),
    )

    companion object {
        fun factory(manager: BluetoothKeyboardManager): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(HomeViewModel::class.java))
                    return HomeViewModel(manager) as T
                }
            }
    }
}
