package dev.arnv.bluke.ui
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal val GroupJoinRadius = 5.dp
internal val GroupGap = 4.dp

data class SettingsItemData(
    val title: String,
    val subtitle: String? = null,
    val icon: @Composable (() -> Unit)? = null,
    val action: @Composable (() -> Unit)? = null,
    val navigation: Boolean = false,
    val selected: Boolean? = null,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val onCheckedChange: ((Boolean) -> Unit)? = null,
    val titleContent: (@Composable () -> Unit)? = null,
    val onClick: (() -> Unit)? = null
)

@Composable
internal fun SettingsSwitch(checked: Boolean, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Switch(
        checked = checked, enabled = enabled, onCheckedChange = null,
        colors = SwitchDefaults.colors(
            checkedTrackColor = colors.primary,
            checkedThumbColor = colors.onPrimary,
            checkedIconColor = colors.primary,
            uncheckedThumbColor = colors.onSurfaceVariant,
            uncheckedIconColor = colors.surface,
        ),
        thumbContent = {
            Icon(if (checked) Icons.Default.Check else Icons.Default.Close,
                null, Modifier.size(SwitchDefaults.IconSize))
        },
    )
}

@Composable
internal fun cycleColors(selected: Boolean): CheckboxColors {
    val colors = MaterialTheme.colorScheme
    return if (selected) CheckboxDefaults.colors(
        checkedColor = colors.onSecondaryContainer,
        uncheckedColor = colors.onSecondaryContainer,
        checkmarkColor = colors.secondaryContainer,
    ) else CheckboxDefaults.colors()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsCardGroup(
    title: String? = null,
    items: List<SettingsItemData>
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() }.padding(bottom = 12.dp)
            )
        }
        Column(
            modifier = if (items.any { it.selected != null }) Modifier.selectableGroup() else Modifier,
            verticalArrangement = Arrangement.spacedBy(GroupGap),
        ) {
            items.forEachIndexed { index, item -> SettingsSegment(item, index, items.size) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsSegment(item: SettingsItemData, index: Int, count: Int) {
    val scheme = MaterialTheme.colorScheme
    // Destination chevrons distinguish navigation. Keep the group on one surface.
    val rowColor = scheme.surfaceContainer
    val colors = if (item.checked != null) ListItemDefaults.segmentedColors(
        containerColor = rowColor,
        selectedContainerColor = rowColor,
        selectedContentColor = scheme.onSurface,
        selectedSupportingContentColor = scheme.onSurfaceVariant,
        selectedLeadingContentColor = scheme.onSurfaceVariant,
        disabledContainerColor = rowColor,
    ) else ListItemDefaults.segmentedColors(
        containerColor = rowColor,
        disabledContainerColor = rowColor,
        selectedContainerColor = scheme.secondaryContainer,
        selectedContentColor = scheme.onSecondaryContainer,
        selectedSupportingContentColor = scheme.onSecondaryContainer,
        selectedLeadingContentColor = scheme.onSecondaryContainer,
        selectedTrailingContentColor = scheme.onSecondaryContainer,
        leadingContentColor = scheme.onSurfaceVariant,
        trailingContentColor = scheme.onSurfaceVariant,
    )
    val supporting: (@Composable () -> Unit)? = item.subtitle?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } }
    val label: @Composable () -> Unit = item.titleContent?.let { draw ->
        { Box(Modifier.clearAndSetSemantics { contentDescription = item.title }) { draw() } }
    } ?: { Text(item.title, style = MaterialTheme.typography.bodyLarge) }
    val leading: (@Composable () -> Unit)? = if (item.navigation && item.icon != null) {
        { Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { item.icon() } }
    } else item.icon
    val trailing: (@Composable () -> Unit)? = item.action ?: if (item.onClick != null && item.selected == null) {
        { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
    } else null
    val row = Modifier.fillMaxWidth().heightIn(min = if (item.navigation || item.subtitle != null) 72.dp else 56.dp)
    val outer = MaterialTheme.shapes.largeIncreased
    val join = androidx.compose.foundation.shape.CornerSize(GroupJoinRadius)
    val segment = outer.copy(
        topStart = if (index == 0) outer.topStart else join,
        topEnd = if (index == 0) outer.topEnd else join,
        bottomStart = if (index == count - 1) outer.bottomStart else join,
        bottomEnd = if (index == count - 1) outer.bottomEnd else join,
    )
    val baseShapes = ListItemDefaults.segmentedShapes(index, count)
    val shapes = baseShapes.copy(shape = segment, selectedShape = if (item.checked != null) segment else baseShapes.selectedShape)
    val insets = PaddingValues(horizontal = 16.dp, vertical = when {
        item.navigation -> 14.dp
        item.action != null && item.selected != null -> 8.dp
        item.subtitle != null -> 16.dp
        else -> 12.dp
    })
    when {
        item.checked != null -> SegmentedListItem(
            checked = item.checked, onCheckedChange = checkNotNull(item.onCheckedChange),
            enabled = item.enabled, colors = colors, shapes = shapes,
            contentPadding = insets, verticalAlignment = Alignment.CenterVertically,
            modifier = row.semantics { role = if (item.action == null) Role.Switch else Role.Checkbox },
            leadingContent = leading, supportingContent = supporting,
            trailingContent = item.action ?: {
                SettingsSwitch(item.checked, item.enabled)
            },
            content = label,
        )
        item.selected != null -> SegmentedListItem(
            selected = item.selected, onClick = checkNotNull(item.onClick),
            colors = colors, shapes = shapes,
            contentPadding = insets, verticalAlignment = Alignment.CenterVertically, modifier = row,
            leadingContent = leading, supportingContent = supporting,
            trailingContent = trailing, content = label,
        )
        item.onClick != null -> SegmentedListItem(
            onClick = item.onClick, colors = colors, shapes = shapes,
            contentPadding = insets, verticalAlignment = Alignment.CenterVertically, modifier = row,
            leadingContent = leading, supportingContent = supporting,
            trailingContent = trailing, content = label,
        )
        else -> SegmentedListItem(
            colors = colors, shapes = shapes,
            contentPadding = insets, verticalAlignment = Alignment.CenterVertically, modifier = row, leadingContent = leading,
            supportingContent = supporting, trailingContent = trailing, content = label,
        )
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
                modifier = Modifier.padding(start = 16.dp, bottom = 12.dp)
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                content = content
            )
        }
    }
}
