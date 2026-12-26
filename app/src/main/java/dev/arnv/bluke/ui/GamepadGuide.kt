package dev.arnv.bluke.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GamepadGuide(cancel: () -> Unit, open: () -> Unit) {
    BoxWithConstraints(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp), contentAlignment = Alignment.Center) {
        val compact = maxHeight < 420.dp
        val gap = if (compact) 12.dp else 20.dp
        Surface(Modifier.widthIn(max = 600.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.SportsEsports, null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.ui_before_using_the_gamepad), Modifier.semantics { heading() },
                            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall)
                    }
                    Text(stringResource(R.string.ui_choose_native_for_windows_linux_games_android_for_games_on_android_or_we),
                        style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.ui_on_windows_some_newer_games_accept_only_xbox_xinput_controllers_bluke_is),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    dev.arnv.bluke.ui.GamepadHint(R.string.help_mixed_gamepad)
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onClick = cancel) { Text(stringResource(R.string.ui_not_now)) }
                    Button(onClick = open) { Text(stringResource(R.string.ui_open_gamepad)) }
                }
            }
        }
    }
}
