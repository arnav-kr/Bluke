package dev.arnv.bluke.ui

import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.bluetooth.BluetoothState
import dev.arnv.bluke.bluetooth.HidLifecycleState

@Composable
internal fun HostControl(
    manager: BluetoothKeyboardManager,
    connected: Boolean,
    name: String,
    openDevices: () -> Unit,
    compact: Boolean = false,
) {
    if (connected) {
        val status = stringResource(R.string.ui_host_connected)
        ControlHint(name.ifBlank { status }) {
            Row(Modifier.toolbarSurface().padding(horizontal = ToolbarPillInset),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BluetoothConnected, status, Modifier.size(ToolbarIconSize), tint = Color.White)
                if (!compact && name.isNotBlank()) Text(name, Modifier.widthIn(max = 102.dp), color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }
    val state by manager.serviceState.collectAsState()
    val lifecycle by manager.lifecycleState.collectAsState()
    val devices by manager.bondedDevices.collectAsState()
    val pending by manager.hasPendingConnection.collectAsState()
    val busy = pending || lifecycle is HidLifecycleState.Connecting
    val target = manager.getReconnectTarget()?.takeIf {
        it in devices && !busy && !state.blocksInputLaunch() && state !is BluetoothState.Connected &&
            lifecycle !is HidLifecycleState.Registering && lifecycle !is HidLifecycleState.BindingProxy
    }
    val label = stringResource(when {
        busy -> R.string.ui_connecting
        target != null -> R.string.ui_reconnect
        else -> R.string.ui_connect
    })
    val hint = when {
        target != null -> stringResource(R.string.ui_reconnect_to_last_host)
        busy -> label
        else -> stringResource(R.string.ui_how_to_connect)
    }
    ToolbarPill(onClick = {
        if (target != null) manager.connectDevice(target) else openDevices()
    }, hint = hint, modifier = Modifier.testTag(if (target != null) "reconnect_host_btn" else "open_devices")) {
        if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(ToolbarIconSize).semantics { contentDescription = label },
            color = Color.White, strokeWidth = 2.dp)
        else if (compact || target != null) Icon(if (target == null) Icons.AutoMirrored.Filled.BluetoothSearching else Icons.Default.Refresh,
            if (compact) hint else null, Modifier.size(ToolbarIconSize), Color.White)
        if (!compact) Text(label, Modifier.padding(start = if (busy || target != null) 4.dp else 0.dp), color = Color.White,
            fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
