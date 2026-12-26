package dev.arnv.bluke.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.*
import kotlinx.coroutines.delay

internal data class HostList<T>(val paired: List<T>, val nearby: List<T>, val hidden: Int, val revealed: Int = 0)

internal fun <T> visibleHosts(
    paired: List<T>, nearby: List<T>, active: String?, reveal: Boolean,
    address: (T) -> String, matches: (T) -> Boolean,
): HostList<T> {
    val known = paired.distinctBy(address)
    val bonds = known.map(address).toSet()
    var hidden = 0
    fun accept(host: T): Boolean {
        if (matches(host)) return true
        hidden++
        return reveal
    }
    val saved = known.filter { address(it) != active && accept(it) }
    val found = nearby.distinctBy(address).filter {
        shouldShowDiscoveredHost(address(it), bonds, active) && accept(it)
    }
    return if (reveal) HostList(saved, found, 0, hidden) else HostList(saved, found, hidden)
}

internal enum class PairingHint(val title: Int, val detail: Int) {
    FIRST(R.string.ui_connect_a_new_host, R.string.pair_first),
    SEARCH(R.string.ui_scanning, R.string.assist_pair),
    EMPTY(R.string.scan_empty, R.string.pair_first),
    FILTERED(R.string.scan_filtered, R.string.pair_filtered),
    ERROR(R.string.scan_failed, R.string.pair_first),
    VISIBLE(R.string.visible_now, R.string.visible_steps),
    DENIED(R.string.visible_denied, R.string.pair_first),
    EXPIRED(R.string.visible_ended, R.string.pair_first),
    FOUND(R.string.pair_choose, R.string.ui_accept_the_matching_pairing_prompt_on_both_devices),
    BONDED(R.string.ui_ready, R.string.pair_saved),
}

internal fun pairingHint(
    phase: SessionPhase, scan: ScanProgress, devices: HostList<*>, visibility: PairingHint? = null
): PairingHint? = when {
    phase != SessionPhase.READY && phase != SessionPhase.FAILED -> null
    scan == ScanProgress.SEARCHING -> PairingHint.SEARCH
    scan == ScanProgress.ERROR -> PairingHint.ERROR
    phase == SessionPhase.FAILED && scan == ScanProgress.IDLE && visibility == null -> null
    scan == ScanProgress.COMPLETE && devices.nearby.isNotEmpty() && visibility == PairingHint.VISIBLE -> PairingHint.FOUND
    visibility != null -> visibility
    devices.nearby.isNotEmpty() -> PairingHint.FOUND
    devices.hidden > 0 && (devices.paired.isEmpty() || scan == ScanProgress.COMPLETE) -> PairingHint.FILTERED
    scan == ScanProgress.COMPLETE -> PairingHint.EMPTY
    phase == SessionPhase.FAILED -> null
    devices.paired.isEmpty() -> PairingHint.FIRST
    else -> null
}

internal fun visibilityRemaining(end: Long, now: Long): Int =
    ((end - now).coerceAtLeast(0L) + 999L).div(1000L).toInt()

// The OS timeout alarm can be delivered late. The duration only drives the estimate.
internal fun visibilityHint(discoverable: Boolean, newBond: Boolean): PairingHint = when {
    newBond -> PairingHint.BONDED
    discoverable -> PairingHint.VISIBLE
    else -> PairingHint.EXPIRED
}

private fun SessionPhase.canMonitorVisibility() = this == SessionPhase.READY ||
    this == SessionPhase.FAILED || this == SessionPhase.CONNECTED

internal class PhoneVisibility(
    val hint: PairingHint?, val name: String, val seconds: Int, val requesting: Boolean,
    val request: () -> Unit, val reset: () -> Unit, val visible: Boolean = hint == PairingHint.VISIBLE,
)

@SuppressLint("MissingPermission")
internal fun isPhoneVisible(adapter: BluetoothAdapter?): Boolean =
    runCatching { adapter?.scanMode }.getOrNull() == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE

// Android controls the visibility window. Never enable Bluetooth or accept a bond ourselves.
@SuppressLint("MissingPermission")
@Composable
internal fun rememberPhoneVisibility(state: HomeUiState, stopScan: () -> Unit): PhoneVisibility {
    val context = LocalContext.current
    val adapter = remember(context) { context.getSystemService(BluetoothManager::class.java)?.adapter }
    var end by rememberSaveable { mutableLongStateOf(0L) }
    var requesting by rememberSaveable { mutableStateOf(false) }
    var hint by rememberSaveable { mutableStateOf<PairingHint?>(null) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var previous by rememberSaveable { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        requesting = false
        now = SystemClock.elapsedRealtime()
        end = when {
            result.resultCode > 0 -> now + result.resultCode * 1000L
            isPhoneVisible(adapter) -> now // Settings may have enabled visibility independently.
            else -> 0L
        }
        hint = if (end != 0L) PairingHint.VISIBLE else PairingHint.DENIED
    }
    val phase = state.session().phase
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.lifecycle.compose.LifecycleResumeEffect(phase, adapter) {
        if (phase.canMonitorVisibility() && !requesting && end == 0L && isPhoneVisible(adapter)) {
            previous = state.bondedDevices.size
            now = SystemClock.elapsedRealtime()
            end = now
            hint = PairingHint.VISIBLE
        }
        onPauseOrDispose { }
    }
    val resumed by lifecycleOwner.lifecycle.currentStateAsState()
    LaunchedEffect(phase, end, state.bondedDevices.size, requesting, resumed) {
        if (phase == SessionPhase.BLOCKED) {
            end = 0L
            hint = null
        } else if (end != 0L && resumed.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            while (true) {
                now = SystemClock.elapsedRealtime()
                val showing = isPhoneVisible(adapter)
                hint = visibilityHint(showing, state.bondedDevices.size > previous)
                if (!showing) {
                    end = 0L
                    break
                }
                delay(1000)
            }
        }
    }
    val name = remember(end) { if (end > 0) runCatching { adapter?.name }.getOrNull().orEmpty() else "" }
    return PhoneVisibility(hint, name, visibilityRemaining(end, now), requesting, request = {
        if (!requesting && (phase == SessionPhase.READY || phase == SessionPhase.FAILED)) {
            stopScan()
            previous = state.bondedDevices.size
            requesting = true
            try {
                launcher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120))
            } catch (_: android.content.ActivityNotFoundException) {
                requesting = false
                hint = PairingHint.DENIED
            } catch (_: SecurityException) {
                requesting = false
                hint = PairingHint.DENIED
            }
        }
    }, reset = { hint = null; end = 0L }, visible = end != 0L)
}

private enum class PairAction { SCAN, STOP, REVEAL, HIDE, VISIBLE, END, BLE, HELP }

@Composable
internal fun DiscoveryPanel(
    hint: PairingHint?, hidden: Int, visibility: PhoneVisibility,
    scan: () -> Unit, reveal: () -> Unit, help: () -> Unit,
    session: SessionSnapshot = SessionSnapshot(SessionPhase.READY),
    service: BluetoothState = BluetoothState.ReadyDisconnected,
    scanning: Boolean = hint == PairingHint.SEARCH, revealed: Int = 0, useBle: (() -> Unit)? = null,
    wireless: Boolean = false, resumeAdvertising: (() -> Unit)? = null,
) {
    val visible = visibility.visible
    val context = LocalContext.current
    var ending by remember(visible) { mutableStateOf(false) }
    if (ending && visible) AlertDialog(
        onDismissRequest = { ending = false },
        title = { Text(stringResource(R.string.end_visibility)) },
        text = { Text(stringResource(R.string.end_visibility_detail)) },
        confirmButton = { TextButton({
            ending = false
            runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
                .onFailure { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
        }) { Text(stringResource(R.string.ui_bt_settings)) } },
        dismissButton = { TextButton({ ending = false }) { Text(stringResource(R.string.ui_cancel)) } },
    )
    val primary = when {
        scanning -> PairAction.STOP
        hint == PairingHint.FILTERED && hidden > 0 && !visible -> PairAction.REVEAL
        hint == PairingHint.EMPTY && !visible && (!wireless || resumeAdvertising != null) -> PairAction.VISIBLE
        else -> PairAction.SCAN
    }
    val alternatives = buildList {
        if ((visible || primary != PairAction.SCAN) && !scanning) add(PairAction.SCAN)
        if (visible) add(PairAction.END)
        if (revealed > 0) add(PairAction.HIDE)
        if (primary != PairAction.REVEAL && hidden > 0) add(PairAction.REVEAL)
        if (!visible && primary != PairAction.VISIBLE && !session.inputEnabled && (!wireless || resumeAdvertising != null)) add(PairAction.VISIBLE)
        if (useBle != null && !visible && !scanning) add(PairAction.BLE)
        add(PairAction.HELP)
    }
    var expanded by remember(hint, hidden, revealed, session.phase, visible) { mutableStateOf(false) }
    val labels = mapOf(
        PairAction.SCAN to stringResource(R.string.ui_scan),
        PairAction.STOP to stringResource(R.string.ui_stop),
        PairAction.VISIBLE to stringResource(R.string.make_visible),
        PairAction.REVEAL to stringResource(R.string.reveal_hosts, hidden),
        PairAction.HIDE to stringResource(R.string.hide_hosts, revealed),
        PairAction.END to stringResource(R.string.end_visibility),
        PairAction.BLE to stringResource(R.string.pass_ble),
        PairAction.HELP to stringResource(R.string.ui_help),
    )
    fun perform(action: PairAction) {
        expanded = false
        when (action) {
            PairAction.SCAN, PairAction.STOP -> scan()
            PairAction.REVEAL, PairAction.HIDE -> reveal()
            PairAction.END -> ending = true
            PairAction.VISIBLE -> if (resumeAdvertising != null) resumeAdvertising() else visibility.request()
            PairAction.BLE -> useBle?.invoke()
            PairAction.HELP -> help()
        }
    }
    val more = stringResource(R.string.ui_more_options_for_s, stringResource(R.string.ui_bluetooth))
    StatusHeaderCard(service, HidLifecycleState.Idle, scanning, scan, {}, session,
        guidance = hint, visibility = visibility, endVisibility = { ending = true },
        options = {
            Box {
                IconButton(onClick = { expanded = true }) { Icon(Icons.Default.MoreVert, more) }
                SettingsMenu(expanded, { expanded = false }) {
                    alternatives.forEach { action ->
                        DropdownMenuItem(text = { Text(labels.getValue(action)) },
                            enabled = !visibility.requesting,
                            leadingIcon = { Icon(action.icon(), null) }, onClick = { perform(action) })
                    }
                }
            }
        },
        primaryAction = if (primary == PairAction.SCAN || primary == PairAction.STOP) null else {
            {
                Button(onClick = { perform(primary) }, enabled = !visibility.requesting,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(labels.getValue(primary), textAlign = TextAlign.Center)
                }
            }
        })
}

private fun PairAction.icon() = when (this) {
    PairAction.SCAN -> Icons.Default.Search
    PairAction.STOP -> Icons.Default.Close
    PairAction.REVEAL -> Icons.Default.FilterAltOff
    PairAction.HIDE -> Icons.Default.FilterAlt
    PairAction.END -> Icons.Default.VisibilityOff
    PairAction.VISIBLE -> Icons.Default.Visibility
    PairAction.BLE -> Icons.Default.Bluetooth
    PairAction.HELP -> Icons.AutoMirrored.Filled.HelpOutline
}
