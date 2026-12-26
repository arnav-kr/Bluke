package dev.arnv.bluke

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.arnv.bluke.bluetooth.*
import dev.arnv.bluke.ui.*
import kotlinx.coroutines.delay

// Receivers subscribe one report at a time. Don't announce each transient partial set.
@Composable
internal fun settledInputs(attempt: Long, missing: List<Int>): Boolean {
    var stable by remember(attempt, missing) { mutableStateOf(false) }
    LaunchedEffect(attempt, missing) {
        delay(5000)
        stable = true
    }
    return stable
}

@Composable
internal fun RelayRecoveryHelp(ble: BleRelay) {
    val context = LocalContext.current
    fun settings(permission: Boolean = false) {
        val destination = if (permission) Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${context.packageName}".toUri()) else Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        runCatching { context.startActivity(destination) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }
    if (ble.status == RelayStatus.Ready) {
        val missing = listOf(1 to R.string.ui_keyboard, 2 to R.string.ui_touchpad_mode,
            3 to R.string.ui_controller, 4 to R.string.ui_multimedia).filterNot { ble.supports(setOf(it.first)) }
        if (missing.isNotEmpty() && settledInputs(ble.attempt, missing.map { it.first })) {
            val names = missing.map { stringResource(it.second) }
            Text(stringResource(R.string.ble_partial, names.joinToString()), Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else if (!ble.paused) {
        RelayWaitingCard(ble.status, ble.issue, ble.advertisedName, ble.looping, retry = {
            when (ble.issue) {
                RelayIssue.ACCESS -> settings(true)
                RelayIssue.RADIO -> settings()
                else -> ble.start()
            }
        }, openBluetooth = { settings() }, compact = true)
    }
}

@Composable
internal fun RelayWaitingCard(relayState: RelayStatus?, relayIssue: RelayIssue?,
    advertisedName: String?, looping: Boolean, retry: () -> Unit, openBluetooth: () -> Unit, compact: Boolean = false) {
    var triedRestart by remember { mutableStateOf(false) }
    val advertising = relayState == RelayStatus.Advertising
    val waiting = advertising || relayState == RelayStatus.AwaitingInput
    var delayed by remember(relayState, triedRestart) { mutableStateOf(false) }
    LaunchedEffect(relayState, triedRestart) {
        if (waiting) {
            delay(15_000)
            delayed = true
        }
    }
    val advice = relayAdvice(relayState, delayed, triedRestart, looping)
    if (compact && advice == RelayAdvice.WAIT && relayState != RelayStatus.Failed) return
    if (compact) Spacer(Modifier.height(12.dp))
    SettingsCardGroup(items = listOf(
        SettingsItemData(stringResource(when (relayState) {
            RelayStatus.Failed -> R.string.ui_couldnt_connect
            RelayStatus.Advertising -> R.string.visible_now
            else -> R.string.ui_connecting
        }),
            when {
                relayState == RelayStatus.Failed -> stringResource(when (relayIssue) {
                    RelayIssue.ACCESS -> R.string.assist_permission
                    RelayIssue.RADIO -> R.string.assist_off
                    RelayIssue.DROPPED -> R.string.pass_reconnect
                    RelayIssue.UNSUPPORTED -> R.string.assist_unavailable
                    RelayIssue.STALLED -> R.string.ui_check_detail
                    else -> R.string.assist_unavailable
                })
                advice == RelayAdvice.FLAPPING -> stringResource(R.string.ble_repeated_drop)
                advice == RelayAdvice.PHONE -> stringResource(R.string.ble_phone_retry)
                advice == RelayAdvice.RECEIVER -> stringResource(R.string.pass_ble_slow)
                relayState == RelayStatus.AwaitingInput -> stringResource(R.string.pass_ble_wait_input)
                !advertising -> stringResource(R.string.ui_connecting)
                advertisedName != null -> stringResource(R.string.pass_pair_named, advertisedName)
                else -> stringResource(R.string.pass_pair)
            },
            icon = { Icon(if (advertising) Icons.Default.Visibility else Icons.Default.Bluetooth, null) },
            )
    ))
    if (relayState == RelayStatus.Failed) {
                TextButton(retry) { Text(stringResource(when (relayIssue) {
                    RelayIssue.RADIO -> R.string.ui_bt_settings
                    RelayIssue.ACCESS -> R.string.ui_open_settings
                    else -> R.string.pass_retry
                })) }
    }
    if (advice == RelayAdvice.RETRY || advice == RelayAdvice.PHONE || advice == RelayAdvice.FLAPPING) {
        val restart = advice == RelayAdvice.RETRY
        TextButton(onClick = {
            if (restart) {
                triedRestart = true
                retry()
            } else openBluetooth()
        }, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(if (restart) R.string.pass_retry else R.string.ui_bt_settings))
        }
    }
}
