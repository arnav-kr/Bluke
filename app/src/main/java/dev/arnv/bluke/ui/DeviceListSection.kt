package dev.arnv.bluke.ui

import dev.arnv.bluke.R
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.FontWeight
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
    isScanning: Boolean,
    showMacAddress: Boolean,
    hideUnknownDevices: Boolean,
    hideUnsupportedDevices: Boolean,
    isPairedExpanded: Boolean,
    isDiscoveredExpanded: Boolean,
    onPairedExpandedChange: (Boolean) -> Unit,
    onDiscoveredExpandedChange: (Boolean) -> Unit,
    onConnect: (BluetoothDevice) -> Unit,
    onDisconnect: () -> Unit
) {
    val currentlyConnectedState = connectedDevice.takeIf { bluetoothState is BluetoothState.Connected }
    val failed = lifecycle is dev.arnv.bluke.bluetooth.HidLifecycleState.Error && !pending
    if (currentlyConnectedState != null) {
        item {
            val resourceContext = androidx.compose.ui.platform.LocalContext.current
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(resourceContext.getString(R.string.ui_active_connection))
                DeviceRow(
                    name = currentlyConnectedState.name ?: resourceContext.getString(R.string.ui_unknown_host),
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
                val resourceContext = androidx.compose.ui.platform.LocalContext.current
                Column(modifier = Modifier.fillMaxWidth()) {
                    SectionTitle(resourceContext.getString(if (pending) R.string.ui_connecting else R.string.ui_connect))
                    DeviceRow(
                        name = activeDeviceAttempt.name ?: resourceContext.getString(R.string.ui_unknown_host),
                        address = activeDeviceAttempt.address,
                        showAddress = showMacAddress,
                        isConnected = false,
                        bondState = activeDeviceAttempt.bondState,
                        isWorking = pending,
                        isError = failed,
                        shape = RoundedCornerShape(28.dp),
                        device = activeDeviceAttempt,
                        onActionClick = { onConnect(activeDeviceAttempt) }
                    )
                }
            }
        }
    }

    val activeDeviceMac = currentlyConnectedState?.address
        ?: connectionTargetAddress
    val idleBonded = bondedDevices.filter { device ->
        device.address != activeDeviceMac &&
            (!hideUnknownDevices || !device.name.isNullOrBlank()) &&
            (!hideUnsupportedDevices || classifyDevice(device.name, device).isSupported)
    }
    if (idleBonded.isNotEmpty()) {
        item {
            val resourceContext = androidx.compose.ui.platform.LocalContext.current
            Column(modifier = Modifier.fillMaxWidth()) {
                CollapsibleSectionHeader(resourceContext.getString(R.string.ui_paired_devices), resourceContext.resources.getQuantityString(R.plurals.ui_d_devices, idleBonded.size, idleBonded.size), isPairedExpanded) {
                    onPairedExpandedChange(!isPairedExpanded)
                }
                if (isPairedExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                        idleBonded.forEachIndexed { index, device ->
                            DeviceRow(
                                name = device.name ?: resourceContext.getString(R.string.ui_unknown_host),
                                address = device.address,
                                showAddress = showMacAddress,
                                isConnected = false,
                                bondState = device.bondState,
                                isWorking = pending && device.address == connectionTargetAddress,
                                isError = failed && device.address == connectionTargetAddress,
                                shape = listShape(index, idleBonded.lastIndex),
                                device = device,
                                onActionClick = { onConnect(device) }
                            )
                        }
                    }
                }
            }
        }
    } else if (bondedDevices.isEmpty()) {
        item {
            val resourceContext = androidx.compose.ui.platform.LocalContext.current
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(resourceContext.getString(R.string.ui_paired_devices))
                Text(
                    text = resourceContext.getString(R.string.ui_no_paired_devices_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                )
            }
        }
    }

    val bondedAddresses = bondedDevices.map { it.address }.toSet()
    val nonBondedDevices = scannedDevices.distinctBy { it.address }.filter { device ->
        shouldShowDiscoveredHost(device.address, bondedAddresses, activeDeviceMac) &&
            (!hideUnknownDevices || !device.name.isNullOrBlank()) &&
            (!hideUnsupportedDevices || classifyDevice(device.name, device).isSupported)
    }
    if (nonBondedDevices.isNotEmpty() || isScanning) {
        item {
            val resourceContext = androidx.compose.ui.platform.LocalContext.current
            Column(modifier = Modifier.fillMaxWidth()) {
                CollapsibleSectionHeader(resourceContext.getString(R.string.ui_discovered_devices), resourceContext.resources.getQuantityString(R.plurals.ui_d_found, nonBondedDevices.size, nonBondedDevices.size), isDiscoveredExpanded) {
                    onDiscoveredExpandedChange(!isDiscoveredExpanded)
                }
                if (isDiscoveredExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                        nonBondedDevices.forEachIndexed { index, device ->
                            DeviceRow(
                                name = device.name ?: resourceContext.getString(R.string.ui_unnamed_device),
                                address = device.address,
                                showAddress = showMacAddress,
                                isConnected = false,
                                bondState = device.bondState,
                                isWorking = pending && device.address == connectionTargetAddress,
                                isError = failed && device.address == connectionTargetAddress,
                                shape = listShape(index, nonBondedDevices.lastIndex),
                                device = device,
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
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, bottom = 8.dp)
    )
}

@androidx.compose.runtime.Composable
private fun CollapsibleSectionHeader(title: String, count: String, expanded: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 12.dp, end = 12.dp, bottom = 8.dp, top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(count, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp).size(18.dp)
            )
        }
    }
}

private fun listShape(index: Int, lastIndex: Int): RoundedCornerShape {
    val topRadius = if (index == 0) 28.dp else 4.dp
    val bottomRadius = if (index == lastIndex) 28.dp else 4.dp
    return RoundedCornerShape(topStart = topRadius, topEnd = topRadius, bottomStart = bottomRadius, bottomEnd = bottomRadius)
}
