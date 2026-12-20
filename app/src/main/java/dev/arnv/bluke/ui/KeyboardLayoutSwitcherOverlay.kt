package dev.arnv.bluke.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.foundation.layout.PaddingValues

import dev.arnv.bluke.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KeyboardLayoutSwitcherOverlay(
    visible: Boolean,
    selectedLayout: KeyboardCharacterLayout,
    modifier: Modifier = Modifier,
    onSelect: (KeyboardCharacterLayout) -> Unit = {},
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = MaterialTheme.shapes.extraLarge,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = uiResources.getString(R.string.ui_typing_layout),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    val layouts = KeyboardCharacterLayout.entries
                    layouts.forEachIndexed { index, layout ->
                        val reveal = remember { BringIntoViewRequester() }
                        // Shift+Space can select a layout outside the scroll viewport.
                        if (layout == selectedLayout) LaunchedEffect(layout) { reveal.bringIntoView() }
                        ToggleButton(
                            modifier = Modifier.bringIntoViewRequester(reveal),
                            checked = layout == selectedLayout,
                            onCheckedChange = { onSelect(layout) },
                            shapes = connectedChoiceShapes(index, layouts.lastIndex),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) { Text(layout.displayName) }
                    }
                }
                Text(
                    text = uiResources.getString(R.string.ui_host_input_source_s, selectedLayout.hostLayoutName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
