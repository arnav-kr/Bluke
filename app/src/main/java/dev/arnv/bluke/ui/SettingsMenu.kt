package dev.arnv.bluke.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MenuChevron(expanded: Boolean) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f,
        MaterialTheme.motionScheme.fastSpatialSpec(), label = "Menu chevron")
    Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(22.dp).rotate(rotation))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChoiceMenu(
    expanded: Boolean,
    dismiss: () -> Unit,
    options: List<String>,
    selected: Int,
    choose: (Int) -> Unit,
) {
    DropdownMenuPopup(expanded = expanded, onDismissRequest = dismiss) {
        DropdownMenuGroup(
            shapes = MenuDefaults.groupShape(0, 1).copy(
                shape = MaterialTheme.shapes.extraLarge,
                inactiveShape = MaterialTheme.shapes.extraLarge,
            ),
            modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
        ) {
            options.forEachIndexed { index, option ->
                SelectableDropdownMenuItem(
                    selected = index == selected,
                    shapes = MenuDefaults.itemShape(index, options.size).copy(selectedShape = androidx.compose.foundation.shape.CircleShape),
                    onClick = {
                        dismiss()
                        if (index != selected) choose(index)
                    },
                    text = { Text(option) },
                    selectedLeadingIcon = { Icon(Icons.Default.Check, null) },
                )
            }
        }
    }
}

// Selection changes the fill. Keep the outer ends and the two sides of each seam aligned.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun connectedChoiceShapes(index: Int, last: Int): ToggleButtonShapes {
    val shapes = when (index) {
        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
        last -> ButtonGroupDefaults.connectedTrailingButtonShapes()
        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
    }
    return shapes.copy(checkedShape = shapes.shape)
}
