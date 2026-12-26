package dev.arnv.bluke.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal const val PREVIOUS_LAYOUT = "previous_character_layout"

internal fun recentLayout(current: KeyboardCharacterLayout, previous: String?): KeyboardCharacterLayout {
    return KeyboardCharacterLayout.entries.firstOrNull { it.preferenceValue == previous } ?: current
}

@Composable
internal fun KeyboardLayoutSwitcherOverlay(
    visible: Boolean,
    selectedLayout: KeyboardCharacterLayout,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(visible, modifier) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
            Text(selectedLayout.displayName, Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
        }
    }
}
