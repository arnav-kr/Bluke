package dev.arnv.bluke.ui

import dev.arnv.bluke.R
import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.bluetooth.BluetoothState

@SuppressLint("MissingPermission")
internal fun LazyListScope.DeviceListSection(
    bluetoothState: BluetoothState,
    pending: Boolean,
    lifecycle: dev.arnv.bluke.bluetooth.HidLifecycleState,
    connectedDevice: BluetoothDevice?,
    connectionTargetAddress: String?,
    bondedDevices: List<BluetoothDevice>,
    scannedDevices: List<BluetoothDevice>,
    devices: HostList<BluetoothDevice>,
    showMacAddress: Boolean,
    isPairedExpanded: Boolean,
    isDiscoveredExpanded: Boolean,
    onPairedExpandedChange: (Boolean) -> Unit,
    onDiscoveredExpandedChange: (Boolean) -> Unit,
    onConnect: (BluetoothDevice) -> Unit,
    onCancel: (() -> Unit)? = null,
    onDisconnect: () -> Unit
) {
    val currentlyConnectedState = connectedDevice.takeIf { bluetoothState is BluetoothState.Connected }
    val failed = lifecycle is dev.arnv.bluke.bluetooth.HidLifecycleState.Error && !pending
    if (currentlyConnectedState != null) {
        item {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(uiResources.getString(R.string.ui_active_connection))
                DeviceRow(
                    name = currentlyConnectedState.name ?: uiResources.getString(R.string.ui_unknown_host),
                    address = currentlyConnectedState.address,
                    showAddress = showMacAddress,
                    isConnected = true,
                    bondState = currentlyConnectedState.bondState,
                    isWorking = pending && connectionTargetAddress == null,
                    shape = RoundedCornerShape(28.dp),
                    device = currentlyConnectedState,
                    onActionClick = onDisconnect
                )
            }
        }
    } else {
        val activeDeviceAttempt = (bondedDevices + scannedDevices).firstOrNull {
            it.address == connectionTargetAddress
        }
        if (activeDeviceAttempt != null) {
            item {
                val uiResources = androidx.compose.ui.platform.LocalResources.current
                Column(modifier = Modifier.fillMaxWidth()) {
                    DeviceRow(
                        name = activeDeviceAttempt.name ?: uiResources.getString(R.string.ui_unknown_host),
                        address = activeDeviceAttempt.address,
                        showAddress = showMacAddress,
                        isConnected = false,
                        bondState = activeDeviceAttempt.bondState,
                        isWorking = pending,
                        isError = failed,
                        shape = RoundedCornerShape(28.dp),
                        device = activeDeviceAttempt,
                        onCancel = onCancel,
                        onActionClick = { onConnect(activeDeviceAttempt) }
                    )
                }
            }
        }
    }

    val nonBondedDevices = devices.nearby
    if (nonBondedDevices.isNotEmpty()) {
        item {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            Column(modifier = Modifier.fillMaxWidth()) {
                CollapsibleSectionHeader(uiResources.getString(R.string.ui_discovered_devices), uiResources.getQuantityString(R.plurals.ui_d_found, nonBondedDevices.size, nonBondedDevices.size), isDiscoveredExpanded) {
                    onDiscoveredExpandedChange(!isDiscoveredExpanded)
                }
                if (isDiscoveredExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                        nonBondedDevices.forEachIndexed { index, device ->
                            DeviceRow(
                                name = device.name ?: uiResources.getString(R.string.ui_unnamed_device),
                                address = device.address,
                                showAddress = showMacAddress,
                                isConnected = false,
                                bondState = device.bondState,
                                isWorking = pending && device.address == connectionTargetAddress,
                                isError = failed && device.address == connectionTargetAddress,
                                shape = listShape(index, nonBondedDevices.lastIndex),
                                device = device,
                                onCancel = onCancel,
                                onActionClick = { onConnect(device) }
                            )
                        }
                    }
                }
            }
        }
    }

    val idleBonded = devices.paired
    if (idleBonded.isNotEmpty()) {
        item {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            Column(modifier = Modifier.fillMaxWidth()) {
                CollapsibleSectionHeader(uiResources.getString(R.string.ui_paired_devices), uiResources.getQuantityString(R.plurals.ui_d_devices, idleBonded.size, idleBonded.size), isPairedExpanded) {
                    onPairedExpandedChange(!isPairedExpanded)
                }
                if (isPairedExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                        idleBonded.forEachIndexed { index, device ->
                            DeviceRow(
                                name = device.name ?: uiResources.getString(R.string.ui_unknown_host),
                                address = device.address,
                                showAddress = showMacAddress,
                                isConnected = false,
                                bondState = device.bondState,
                                isWorking = pending && device.address == connectionTargetAddress,
                                isError = failed && device.address == connectionTargetAddress,
                                shape = listShape(index, idleBonded.lastIndex),
                                device = device,
                                onCancel = onCancel,
                                onActionClick = { onConnect(device) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 12.dp).heightIn(min = 48.dp).wrapContentHeight()
    )
}

@androidx.compose.runtime.Composable
private fun CollapsibleSectionHeader(
    title: String, count: String, expanded: Boolean, onClick: () -> Unit
) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp)
        .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(end = 4.dp),
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.2f) {
            Text(count, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp).size(18.dp)
        )
    }
}

private fun listShape(index: Int, lastIndex: Int): RoundedCornerShape {
    val topRadius = if (index == 0) 28.dp else 4.dp
    val bottomRadius = if (index == lastIndex) 28.dp else 4.dp
    return RoundedCornerShape(topStart = topRadius, topEnd = topRadius, bottomStart = bottomRadius, bottomEnd = bottomRadius)
}
