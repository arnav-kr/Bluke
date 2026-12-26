package dev.arnv.bluke.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.HidFailure
import dev.arnv.bluke.bluetooth.LinkRecovery
import dev.arnv.bluke.bluetooth.SessionPhase
import dev.arnv.bluke.bluetooth.SessionSnapshot

internal enum class ConnectionGuide(@param:StringRes val title: Int, @param:StringRes val detail: Int, val settings: Boolean = false) {
    RECONNECTING(R.string.ui_waiting_pair, R.string.assist_reconnecting, true),
    WAITING(R.string.ui_waiting_pair, R.string.ui_waiting_pair_detail, true),
    DROPPED(R.string.ui_connection_lost, R.string.ui_link_dropped, true),
    EXISTING(R.string.ui_couldnt_connect, R.string.assist_existing, true),
    UPDATED(R.string.ui_couldnt_connect, R.string.assist_reports, true),
    RELAY(R.string.ui_couldnt_connect, R.string.relay_reconnect, true),
    PROFILE(R.string.ui_repair_a_stale_pairing, R.string.apple_repair, true),
    REPEATED(R.string.ui_couldnt_connect, R.string.repeat_reconnect, true),
    COMMAND(R.string.ui_couldnt_connect, R.string.ui_android_could_not_start_the_connection_retry_or_toggle_bluetooth, true),
    PREVIOUS(R.string.ui_couldnt_connect, R.string.ui_previous_host_has_not_disconnected_retry_connecting, true),
    REJECTED(R.string.ui_couldnt_connect, R.string.ui_rejected_detail, true),
    REMOTE(R.string.ui_service_title, R.string.remote_busy),
    SERVICE(R.string.ui_service_title, R.string.ui_service_detail),
    CHECK(R.string.ui_still_checking, R.string.ui_check_detail),
    STARTING(R.string.ui_still_checking, R.string.ui_start_detail)
}

internal fun serviceGuide(failure: HidFailure?) =
    if (failure == HidFailure.REGISTRATION_REJECTED)
        ConnectionGuide.REMOTE else ConnectionGuide.SERVICE

internal fun connectionGuide(session: SessionSnapshot, stalled: Boolean): ConnectionGuide? =
    when (session.phase) {
        SessionPhase.FAILED -> when (session.recovery) {
            LinkRecovery.EXISTING_PAIR -> ConnectionGuide.EXISTING
            LinkRecovery.REPORTS_CHANGED -> ConnectionGuide.UPDATED
            LinkRecovery.AFTER_RELAY -> ConnectionGuide.RELAY
            LinkRecovery.PROFILE_CHANGED -> ConnectionGuide.PROFILE
            LinkRecovery.REPEATED -> ConnectionGuide.REPEATED
            LinkRecovery.COMMAND -> ConnectionGuide.COMMAND
            LinkRecovery.PREVIOUS_HOST -> ConnectionGuide.PREVIOUS
            null -> if (session.failure == HidFailure.LINK_DROPPED) ConnectionGuide.DROPPED else ConnectionGuide.REJECTED
        }
        SessionPhase.RECOVER -> serviceGuide(session.failure)
        SessionPhase.CHECKING_LINK -> ConnectionGuide.CHECK.takeIf { stalled }
        SessionPhase.STARTING -> ConnectionGuide.STARTING.takeIf { stalled }
        SessionPhase.BUSY -> if (!stalled) null else if (session.target == null)
            ConnectionGuide.CHECK else if (session.awaitingBond) ConnectionGuide.WAITING else ConnectionGuide.RECONNECTING
        else -> null
    }

@Composable
internal fun ConnectionGuideCard(
    guide: ConnectionGuide, onSettings: () -> Unit, onOpenHelp: () -> Unit, onDismiss: () -> Unit,
    onRestore: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(guide.title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ui_dismiss))
                }
            }
            Text(stringResource(guide.detail), style = MaterialTheme.typography.bodyMedium)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (guide == ConnectionGuide.RELAY && onRestore != null) {
                    Button(onClick = onRestore) { Text(stringResource(R.string.pass_ble)) }
                } else if (guide.settings) TextButton(onClick = onSettings) { Text(stringResource(R.string.ui_bt_settings)) }
                TextButton(onClick = onOpenHelp) { Text(stringResource(R.string.ui_help)) }
            }
        }
    }
}
