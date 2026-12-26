package dev.arnv.bluke.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.IconButton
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
    explainPairing: Boolean = false,
    showingWaitingGuide: Boolean = false,
    guidance: PairingHint? = null,
    visibility: PhoneVisibility? = null,
    endVisibility: (() -> Unit)? = null,
    options: (@Composable () -> Unit)? = null,
    primaryAction: (@Composable () -> Unit)? = null,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val label = when (session?.phase) {
        SessionPhase.CONNECTED -> R.string.ui_connected
        SessionPhase.CHECKING_LINK -> R.string.ui_checking_link
        SessionPhase.STARTING -> R.string.ui_starting_hid
        SessionPhase.BUSY -> if (session.target != null) R.string.ui_connecting else R.string.ui_updating_connection
        // FAILED describes the last host attempt. Registration and radio are still ready.
        SessionPhase.READY, SessionPhase.FAILED -> R.string.ui_ready
        SessionPhase.RECOVER -> R.string.ui_offline
        else -> hidStatusLabel(bluetoothState, hidLifecycleState)
    }
    val blocked = session?.let { !it.canOpenControls } ?: (
        bluetoothState.blocksInputLaunch() || shouldOfferHidRestart(hidLifecycleState) ||
            hidLifecycleState is HidLifecycleState.Registering || hidLifecycleState is HidLifecycleState.BindingProxy ||
            hidLifecycleState is HidLifecycleState.Connecting)
    val title = when {
        blocked -> label
        isScanning -> R.string.ui_scanning
        guidance != null -> guidance.title
        session?.inputEnabled == true -> R.string.ui_connected
        else -> R.string.ui_ready_to_scan
    }
    val device = (bluetoothState as? BluetoothState.Connected)?.deviceName
        ?.takeIf { session?.inputEnabled == true && !isScanning && it.isNotBlank() }
    val visible = visibility?.visible == true
    val showStatus = options != null || device != null || title != label
    val waiting = explainPairing && session?.phase == SessionPhase.BUSY
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().animateContentSize().padding(16.dp)) {
            val stacked = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width < 350.dp ||
                androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
            val separateDetail = stacked && (options != null || waiting)
            val detail = stringResource(when {
                guidance == PairingHint.EMPTY -> R.string.pair_reverse
                guidance != null -> guidance.detail
                explainPairing && session?.phase == SessionPhase.BUSY && session.target != null -> session.waitDetail
                blocked -> R.string.ui_wait_for_bluetooth
                session?.inputEnabled == true && !isScanning -> R.string.ui_controls_ready
                else -> R.string.ui_scan_nearby_devices
            })
            val scan: @Composable () -> Unit = primaryAction ?: {
                Button(
                    onClick = onToggleScan,
                    enabled = visibility?.requesting != true && (!blocked || (isScanning && !bluetoothState.blocksInputLaunch())),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isScanning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (isScanning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = if (isScanning) Icons.Default.Close else Icons.Default.Search,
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
                        if (isScanning) androidx.compose.material3.CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device ?: stringResource(title),
                            maxLines = if (options != null) 4 else 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!separateDetail && !showingWaitingGuide) Text(detail, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (options != null) Box(Modifier.align(Alignment.Top)) { options() }
                if (!stacked && !showStatus && !waiting) {
                    Spacer(Modifier.width(8.dp))
                    scan()
                }
            }
            if (separateDetail && !showingWaitingGuide) {
                Spacer(Modifier.height(12.dp))
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (showStatus) {
                Spacer(Modifier.height(16.dp))
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (options != null && !visible && guidance != null &&
                        guidance != PairingHint.FIRST && guidance != PairingHint.FOUND) Arrangement.End else Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (visible) {
                        Row(Modifier.clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(start = 12.dp, end = 4.dp).heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Visibility, stringResource(R.string.visible_now),
                                Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
                            Text(visibility.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            if (visibility.seconds > 0) {
                                Box(Modifier.width(1.dp).height(16.dp).background(MaterialTheme.colorScheme.outlineVariant))
                                Text("%d:%02d".format(visibility.seconds / 60, visibility.seconds % 60),
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            if (endVisibility != null) IconButton(onClick = endVisibility) {
                                Icon(Icons.Default.Info,
                                    uiResources.getString(R.string.end_visibility), Modifier.size(20.dp))
                            }
                        }
                    }
                    if (!visible && (guidance == null || guidance == PairingHint.FIRST || guidance == PairingHint.FOUND)) {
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
                    }
                    if (!visible || isScanning) scan()
                }
            } else if (stacked && !waiting) {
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
