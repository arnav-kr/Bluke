package dev.arnv.bluke.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.BuildConfig
import dev.arnv.bluke.R

internal fun openCreatorSupport(context: android.content.Context) {
    if (!BuildConfig.DIRECT_SUPPORT) return
    val url = "https://buymeacoffee.com/arnavkr"
    try {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, url.toUri()))
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, url, android.widget.Toast.LENGTH_LONG).show()
    }
}

internal fun shouldShowReleaseNotes(previous: Int, current: Int, onboarded: Boolean) =
    onboarded && previous in 0 until current

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReleaseNotesSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        ReleaseNotesContent(onDismiss = onDismiss)
    }
}

@Composable
internal fun ReleaseNotesContent(support: Boolean = BuildConfig.DIRECT_SUPPORT, onDismiss: () -> Unit) {
    var history by rememberSaveable { mutableStateOf(false) }
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable { mutableStateOf(false) }
    val highlights = androidx.compose.ui.res.stringArrayResource(R.array.release_summary)
    val details = androidx.compose.ui.res.stringArrayResource(R.array.release_details)
    val archive = androidx.compose.ui.res.stringArrayResource(R.array.release_archive)
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Text(stringResource(R.string.ui_changelog) + " · " + BuildConfig.VERSION_NAME,
                    Modifier.semantics { heading() }, style = type.headlineSmall)
            }
            items(highlights.size) { index ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Check, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                    Text(highlights[index], style = type.bodyLarge, color = colors.onSurface)
                }
            }
            item {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(R.string.release_details_label))
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                }
            }
            if (expanded) items(details.size) { ReleaseLine(details[it]) }
            item {
                TextButton(onClick = { history = !history }) {
                    Text(stringResource(R.string.release_previous))
                    Icon(if (history) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                }
            }
            if (history) items(archive.size) { ReleaseLine(archive[it]) }
        }
        val context = LocalContext.current
        Row(Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            if (support) {
                Row(Modifier.weight(1f)) {
                    TextButton(onClick = { openCreatorSupport(context) },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)) {
                        Icon(Icons.Outlined.Coffee, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ui_buy_me_a_coffee))
                    }
                }
            } else Spacer(Modifier.weight(1f))
            Button(onClick = onDismiss) { Text(stringResource(R.string.ui_got_it)) }
        }
    }
}

@Composable
private fun ReleaseLine(line: String) {
    val type = MaterialTheme.typography
    when {
        line.startsWith("## ") -> Text(line.drop(3), Modifier.semantics { heading() }, style = type.titleLarge)
        line.startsWith("### ") -> Text(line.drop(4), Modifier.semantics { heading() },
            style = type.titleMedium, color = MaterialTheme.colorScheme.primary)
        else -> Text(line, style = type.bodyLarge)
    }
}
