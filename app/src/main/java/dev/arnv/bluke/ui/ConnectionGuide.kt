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
import dev.arnv.bluke.bluetooth.SessionPhase
import dev.arnv.bluke.bluetooth.SessionSnapshot

internal enum class ConnectionGuide(@param:StringRes val title: Int, @param:StringRes val detail: Int, val settings: Boolean = false) {
    WAITING(R.string.ui_waiting_pair, R.string.ui_waiting_pair_detail, true),
    DROPPED(R.string.ui_connection_lost, R.string.ui_link_dropped, true),
    REJECTED(R.string.ui_couldnt_connect, R.string.ui_rejected_detail, true),
    SERVICE(R.string.ui_service_title, R.string.ui_service_detail),
    CHECK(R.string.ui_still_checking, R.string.ui_check_detail),
    STARTING(R.string.ui_still_checking, R.string.ui_start_detail)
}

internal fun connectionGuide(session: SessionSnapshot, stalled: Boolean): ConnectionGuide? =
    when (session.phase) {
        SessionPhase.FAILED -> if (session.failure == HidFailure.LINK_DROPPED)
            ConnectionGuide.DROPPED else ConnectionGuide.REJECTED
        SessionPhase.RECOVER -> ConnectionGuide.SERVICE
        SessionPhase.CHECKING_LINK -> ConnectionGuide.CHECK.takeIf { stalled }
        SessionPhase.STARTING -> ConnectionGuide.STARTING.takeIf { stalled }
        SessionPhase.BUSY -> if (!stalled) null else if (session.target == null)
            ConnectionGuide.CHECK else ConnectionGuide.WAITING
        else -> null
    }

@Composable
internal fun ConnectionGuideCard(
    guide: ConnectionGuide, onSettings: () -> Unit, onOpenHelp: () -> Unit, onDismiss: () -> Unit,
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
                if (guide.settings) TextButton(onClick = onSettings) { Text(stringResource(R.string.ui_bt_settings)) }
                TextButton(onClick = onOpenHelp) { Text(stringResource(R.string.ui_help)) }
            }
        }
    }
}
