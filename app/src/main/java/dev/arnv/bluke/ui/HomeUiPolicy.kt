package dev.arnv.bluke.ui

import dev.arnv.bluke.bluetooth.BluetoothState

internal fun shouldShowDiscoveredHost(address: String, bondedAddresses: Set<String>, activeAddress: String?): Boolean =
    address !in bondedAddresses && address != activeAddress

internal fun shouldShowGamepadGuide(mode: Int, guideSeen: Boolean): Boolean =
    mode == InputMode.GAMEPAD.id && !guideSeen

internal fun BluetoothState.blocksInputLaunch(): Boolean =
    this is BluetoothState.InitializingCapabilities ||
        this is BluetoothState.CheckingCapabilities ||
        this is BluetoothState.BluetoothOff ||
        this is BluetoothState.PermissionRequired ||
        this is BluetoothState.Unsupported ||
        this is BluetoothState.ProfileNotSupported

internal fun shouldShowBluetoothErrorToast(
    bluetoothState: BluetoothState,
    lifecycle: dev.arnv.bluke.bluetooth.HidLifecycleState,
): Boolean = !bluetoothState.blocksInputLaunch() &&
    lifecycle is dev.arnv.bluke.bluetooth.HidLifecycleState.Error &&
    (lifecycle.failure == dev.arnv.bluke.bluetooth.HidFailure.CONNECTION_REJECTED ||
        lifecycle.failure == dev.arnv.bluke.bluetooth.HidFailure.LINK_DROPPED)
