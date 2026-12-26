package dev.arnv.bluke.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismissRequest) {
        MenuPanel(modifier.heightIn(max = 480.dp), content)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MenuPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenuGroup(
        shapes = MenuDefaults.groupShape(0, 1).copy(
            shape = MaterialTheme.shapes.extraLarge,
            inactiveShape = MaterialTheme.shapes.extraLarge,
        ),
        modifier = modifier.verticalScroll(rememberScrollState()),
        // Material adds 4.dp on either side of the selected pill inside its row.
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MenuChoice(
    title: String,
    current: Boolean,
    modifier: Modifier = Modifier,
    mark: (@Composable () -> Unit)? = null,
    select: () -> Unit,
) {
    SelectableDropdownMenuItem(
        selected = current,
        modifier = modifier.heightIn(min = 48.dp),
        shapes = MenuDefaults.itemShape(0, 1).copy(selectedShape = androidx.compose.foundation.shape.CircleShape),
        onClick = select,
        text = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                mark?.invoke()
                Text(title, Modifier.weight(1f))
                Box(Modifier.size(20.dp)) {
                    if (current) Icon(Icons.Default.Check, null)
                }
            }
        },
        selectedLeadingIcon = null,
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
    mark: (@Composable (Int) -> Unit)? = null,
    choose: (Int) -> Unit,
) {
    SettingsMenu(expanded, dismiss) {
        options.forEachIndexed { index, option ->
            MenuChoice(option, index == selected, mark = mark?.let { draw -> { draw(index) } }) {
                dismiss()
                if (index != selected) choose(index)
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
