package dev.arnv.bluke.ui

import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.SessionSnapshot
import dev.arnv.bluke.bluetooth.SessionPhase
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.bluetooth.BluetoothState
import dev.arnv.bluke.bluetooth.HidFailure
import dev.arnv.bluke.bluetooth.HidLifecycleState

internal fun shouldOfferHidRestart(state: HidLifecycleState): Boolean =
    state is HidLifecycleState.Error && when (state.failure) {
        HidFailure.BINDING_REJECTED,
        HidFailure.BINDING_TIMEOUT,
        HidFailure.REGISTRATION_REJECTED,
        HidFailure.REGISTRATION_TIMEOUT -> true
        HidFailure.CONNECTION_REJECTED, HidFailure.LINK_DROPPED -> false
    }

internal fun hidStatusLabel(state: BluetoothState, lifecycle: HidLifecycleState): Int = when {
    state is BluetoothState.PermissionRequired -> R.string.ui_permission_denied
    state is BluetoothState.BluetoothOff -> R.string.ui_bluetooth_off
    lifecycle is HidLifecycleState.BindingProxy -> R.string.ui_starting_hid
    lifecycle is HidLifecycleState.Registering -> R.string.ui_starting_hid
    lifecycle is HidLifecycleState.Connecting -> R.string.ui_connecting
    shouldOfferHidRestart(lifecycle) -> R.string.ui_offline
    state is BluetoothState.Connected -> R.string.ui_connected
    state is BluetoothState.PairingMode -> R.string.ui_ready
    else -> R.string.ui_offline
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun StatusHeaderCard(
    bluetoothState: BluetoothState,
    hidLifecycleState: HidLifecycleState,
    isScanning: Boolean,
    onToggleScan: () -> Unit,
    onRestartHid: () -> Unit,
    session: SessionSnapshot? = null,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val label = when (session?.phase) {
        SessionPhase.CONNECTED -> R.string.ui_connected
        SessionPhase.CHECKING_LINK -> R.string.ui_checking_link
        SessionPhase.STARTING -> R.string.ui_starting_hid
        SessionPhase.BUSY -> if (session.target != null) R.string.ui_connecting else R.string.ui_updating_connection
        SessionPhase.READY -> R.string.ui_ready
        SessionPhase.RECOVER, SessionPhase.FAILED -> R.string.ui_offline
        else -> hidStatusLabel(bluetoothState, hidLifecycleState)
    }
    val blocked = session?.let { !it.canOpenControls } ?: (
        bluetoothState.blocksInputLaunch() || shouldOfferHidRestart(hidLifecycleState) ||
            hidLifecycleState is HidLifecycleState.Registering || hidLifecycleState is HidLifecycleState.BindingProxy ||
            hidLifecycleState is HidLifecycleState.Connecting)
    val title = when {
        blocked -> label
        isScanning -> R.string.ui_scanning
        session?.phase == SessionPhase.FAILED -> R.string.ui_offline
        session?.inputEnabled == true -> R.string.ui_connected
        else -> R.string.ui_ready_to_scan
    }
    val device = (bluetoothState as? BluetoothState.Connected)?.deviceName
        ?.takeIf { session?.inputEnabled == true && !isScanning && it.isNotBlank() }
    val showStatus = device != null || title != label
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            val stacked = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width < 350.dp ||
                androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
            val scan: @Composable () -> Unit = {
                Button(
                    onClick = onToggleScan,
                    enabled = !blocked || (isScanning && !bluetoothState.blocksInputLaunch()),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isScanning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (isScanning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = if (isScanning) Icons.Default.Close else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isScanning) uiResources.getString(R.string.ui_stop) else uiResources.getString(R.string.ui_scan), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Bluetooth, contentDescription = uiResources.getString(R.string.ui_bluetooth), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device ?: stringResource(title),
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(when {
                                blocked -> R.string.ui_wait_for_bluetooth
                                session?.inputEnabled == true && !isScanning -> R.string.ui_controls_ready
                                else -> R.string.ui_scan_nearby_devices
                            }),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!stacked && !showStatus) {
                    Spacer(Modifier.width(8.dp))
                    scan()
                }
            }
            if (showStatus) {
                Spacer(Modifier.height(16.dp))
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    val dot = when (label) {
                        R.string.ui_connected -> androidx.compose.ui.graphics.Color(0xFF4CAF50)
                        R.string.ui_offline -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Row(Modifier.clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    scan()
                }
            } else if (stacked) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { scan() }
            }
            if (shouldOfferHidRestart(hidLifecycleState) && !bluetoothState.blocksInputLaunch()) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRestartHid,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 20.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.ui_restart_hid_service), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
