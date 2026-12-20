package dev.arnv.bluke.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

data class SettingsItemData(
    val title: String,
    val subtitle: String? = null,
    val icon: @Composable (() -> Unit)? = null,
    val action: @Composable (() -> Unit)? = null,
    val selected: Boolean? = null,
    val onClick: (() -> Unit)? = null
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsCardGroup(
    title: String? = null,
    items: List<SettingsItemData>
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp, top = 8.dp)
            )
        }
        val colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedSupportingContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            items.forEachIndexed { index, item ->
                val shapes = ListItemDefaults.segmentedShapes(index, items.size)
                val supporting: (@Composable () -> Unit)? = item.subtitle?.let { { Text(it) } }
                val row = Modifier.fillMaxWidth().heightIn(min = if (supporting == null) 56.dp else 72.dp)
                when {
                    item.onClick == null -> SegmentedListItem(
                        colors = colors, shapes = shapes, modifier = row, leadingContent = item.icon,
                        supportingContent = supporting, trailingContent = item.action,
                    ) { Text(item.title) }
                    item.selected != null -> SegmentedListItem(
                        selected = item.selected, onClick = item.onClick, colors = colors, shapes = shapes,
                        modifier = row, leadingContent = item.icon, supportingContent = supporting,
                        trailingContent = item.action,
                    ) { Text(item.title) }
                    else -> SegmentedListItem(
                        onClick = item.onClick, colors = colors, shapes = shapes, modifier = row,
                        leadingContent = item.icon, supportingContent = supporting, trailingContent = item.action,
                    ) { Text(item.title) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsGroup(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 32.dp, bottom = 8.dp, top = 8.dp)
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                content = content
            )
        }
    }
}

@Composable
fun SettingsItem(
    title: String,
    subtitle: String? = null,
    icon: @Composable (() -> Unit)? = null,
    action: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .heightIn(min = if (subtitle == null) 56.dp else 72.dp).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier.padding(end = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (action != null) {
            Box(modifier = Modifier.padding(start = 16.dp)) {
                action()
            }
        }
    }
}
