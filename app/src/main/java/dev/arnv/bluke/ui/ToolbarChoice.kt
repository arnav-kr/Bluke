package dev.arnv.bluke.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.R

internal const val TOOLBAR_MENU = "toolbar_menu"
internal const val TOUCHPAD_KEY = "keyboard_swipe_pad"

@Composable
internal fun ToolbarChoice(
    cycle: () -> Unit, choices: @Composable (close: () -> Unit) -> Unit,
    content: @Composable (tap: () -> Unit) -> Unit,
) {
    val prefs = LocalContext.current.getSharedPreferences("app_prefs", 0)
    var open by remember { mutableStateOf(false) }
    Box {
        content { if (prefs.getBoolean(TOOLBAR_MENU, false)) open = true else cycle() }
        if (open) {
            dev.arnv.bluke.ui.theme.MyApplicationTheme(forceDark = true) {
                SettingsMenu(true, { open = false },
                    Modifier.widthIn(min = 152.dp, max = 268.dp).heightIn(max = 300.dp).testTag("toolbar_choices")) {
                    choices { open = false }
                }
            }
        }
    }
}

@Composable
internal fun ToolbarOption(title: String, current: Boolean, mark: (@Composable () -> Unit)? = null, select: () -> Unit) {
    MenuChoice(title, current, mark = mark, select = select)
}

@Composable
internal fun ModeMark(mode: InputMode, tint: androidx.compose.ui.graphics.Color = LocalContentColor.current) {
    val icon = when (mode) {
        InputMode.KEYBOARD -> Icons.Default.Keyboard
        InputMode.PHONE_KEYBOARD -> Icons.Default.PhoneAndroid
        InputMode.MEDIA_PRESENTATION -> Icons.Default.OndemandVideo
        InputMode.GAMEPAD -> Icons.Default.SportsEsports
        InputMode.TOUCHPAD -> null
    }
    if (icon == null) Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_touchpad), null, tint = tint)
    else Icon(icon, null, tint = tint)
}

@Composable
internal fun ModeChoice(current: Int, change: (Int) -> Unit, customCycle: (() -> Unit)? = null, content: @Composable (() -> Unit) -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("app_prefs", 0)
    ToolbarChoice(cycle = customCycle ?: {
        val enabled = prefs.enabledInputModes()
        change(enabled[(enabled.indexOfFirst { it.id == current } + 1) % enabled.size].id)
    }, choices = { close ->
        for (mode in prefs.enabledInputModes()) {
            val title = when (mode) {
                InputMode.KEYBOARD -> R.string.ui_keyboard
                InputMode.TOUCHPAD -> R.string.ui_touchpad
                InputMode.GAMEPAD -> R.string.ui_gamepad
                InputMode.PHONE_KEYBOARD -> R.string.ui_phone_keyboard
                InputMode.MEDIA_PRESENTATION -> R.string.ui_multimedia
            }
            ToolbarOption(stringResource(title), mode.id == current, mark = { ModeMark(mode) }) {
                close()
                if (mode.id != current) change(mode.id)
            }
        }
    }, content = content)
}

@Composable
internal fun <T> PadToolbarValue(
    hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector, values: List<T>,
    value: T, label: (T) -> String, tag: String? = null, compact: Boolean = false,
    mark: (@Composable (T) -> Unit)? = null, select: (T) -> Unit,
) {
    ToolbarChoice({ select(values[(values.indexOf(value) + 1) % values.size]) }, { close ->
        for (option in values) ToolbarOption(label(option), value == option,
            mark = mark?.let { draw -> { draw(option) } }) {
            close()
            if (value != option) select(option)
        }
    }) { tap ->
        ToolbarPill(onClick = tap, hint = hint, modifier = if (tag != null) Modifier.testTag(tag) else Modifier) {
            Icon(icon, hint, Modifier.size(ToolbarIconSize), androidx.compose.ui.graphics.Color.White)
            if (!compact) Text(label(value), Modifier.padding(start = 4.dp), color = androidx.compose.ui.graphics.Color.White,
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
internal fun SpeedChoice(value: Float, change: (Float) -> Unit, scroll: Boolean, compact: Boolean = false) {
    PadToolbarValue(
        stringResource(if (scroll) R.string.ui_scroll_sensitivity_sx else R.string.ui_pointer_sensitivity_sx, value.toString()),
        if (scroll) Icons.Default.KeyboardDoubleArrowUp else Icons.Default.Speed,
        touchpadSpeedSteps, value, { "${it}×" }, compact = compact, select = change)
}
