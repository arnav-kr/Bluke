package dev.arnv.bluke.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.SwapVert
import android.content.SharedPreferences
import androidx.compose.material3.*
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.map

internal data class Hinge(val vertical: Boolean, val start: Int, val end: Int)

@Composable
internal fun activeHinge(): Hinge? {
    val activity = LocalActivity.current ?: return null
    return remember(activity) {
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).map { info ->
            info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull {
                it.isSeparating || it.occlusionType == FoldingFeature.OcclusionType.FULL
            }?.let { fold ->
                val b = fold.bounds
                if (fold.orientation == FoldingFeature.Orientation.VERTICAL) Hinge(true, b.left, b.right)
                else Hinge(false, b.top, b.bottom)
            }
        }
    }.collectAsStateWithLifecycle(initialValue = null).value
}

/** Keep each input surface in its own pane. A flat tablet puts the pad below the keys. */
@Composable
internal fun ControlPanes(hinge: Hinge?, showPad: Boolean,
    keyboard: @Composable () -> Unit, pad: @Composable () -> Unit) {
    val density = LocalDensity.current
    var origin by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned {
        val pos = it.positionInWindow()
        origin = (if (hinge?.vertical == true) pos.x else pos.y).toInt()
    }) {
        val vertical = hinge?.vertical == true
        val extent = if (vertical) maxWidth else maxHeight
        val start = hinge?.let { with(density) { (it.start - origin).toDp() } } ?: (extent * 0.58f)
        val end = hinge?.let { with(density) { (it.end - origin).toDp() } } ?: start
        val split = start > 0.dp && end < extent && end >= start && (hinge != null || showPad)
        val gap = 8.dp
        val first = if (split) (start - gap).coerceAtLeast(0.dp) else extent
        val second = (extent - end - gap).coerceAtLeast(0.dp)
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Box((if (vertical) Modifier.width(first).fillMaxHeight() else Modifier.height(first).fillMaxWidth())
                .testTag("desk_keys"), contentAlignment = Alignment.Center) { keyboard() }
            if (split && showPad) {
                Box((if (vertical) Modifier.width(second).fillMaxHeight().align(Alignment.CenterEnd)
                    else Modifier.height(second).fillMaxWidth().align(Alignment.BottomCenter))
                    .padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.widthIn(max = 1040.dp).heightIn(max = 420.dp).fillMaxSize().testTag("desk_pad")) { pad() }
                }
            }
        }
    }
}

internal fun SharedPreferences.clickLayout() =
    TrackpadButtonMode.entries.getOrNull(getInt("touchpad_click_layout", 0)) ?: TrackpadButtonMode.CLICKPAD

@Composable
internal fun CombinedPad(manager: BluetoothKeyboardManager, prefs: SharedPreferences, embedded: Boolean = false, vibrate: () -> Unit) {
    var speed by remember { mutableFloatStateOf(prefs.getFloat("touchpad_sensitivity", 1.5f)) }
    var scroll by remember { mutableFloatStateOf(prefs.getFloat("touchpad_scroll_sensitivity", 1f)) }
    var mode by remember { mutableStateOf(prefs.clickLayout()) }
    var haptic by remember { mutableStateOf(prefs.getBoolean("touchpad_vibration_enabled", true)) }
    var expanded by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.extraLarge
    val pad = if (embedded) Modifier.fillMaxSize() else Modifier.widthIn(max = 780.dp)
        .fillMaxSize().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
    androidx.activity.compose.BackHandler(enabled = expanded) { expanded = false }
    Box(pad) {
        TouchGestureLayer(manager, speed, scroll, mode, { if (haptic) vibrate() }, false, padCorner = 28.dp)
        // Keep Live connected to the IME. A tap outside the popup must never click the host.
        if (expanded) Box(Modifier.matchParentSize().clickable(
            interactionSource = null, indication = null, onClick = { expanded = false },
        ))
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
            val label = stringResource(R.string.pad_settings)
            ControlHint(label) {
                IconButton(onClick = { expanded = !expanded }, modifier = Modifier.testTag("pad_settings")) {
                    Icon(Icons.Default.Tune, label, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // Keep this panel in the pad's window. A separate popup can repeatedly measure
        // intrinsic text widths while the IME changes the available window height.
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 52.dp, top = 8.dp, bottom = 8.dp, start = 8.dp),
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = .96f),
            exit = androidx.compose.animation.fadeOut(),
        ) {
            Surface(
                modifier = Modifier.width(264.dp), shape = shape, shadowElevation = 4.dp,
                color = if (embedded) MaterialTheme.colorScheme.surfaceContainerHighest
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    DropdownMenuItem(
                        modifier = Modifier.testTag("pad_speed"),
                        leadingIcon = { Icon(Icons.Default.Speed, null) },
                        text = { Text(stringResource(R.string.ui_pointer_sensitivity_sx, speed.toString())) },
                        onClick = {
                            speed = nextTouchpadSpeed(speed)
                            prefs.edit { putFloat("touchpad_sensitivity", speed) }
                        },
                    )
                    DropdownMenuItem(
                        modifier = Modifier.testTag("pad_scroll"),
                        leadingIcon = { Icon(Icons.Default.SwapVert, null) },
                        text = { Text(stringResource(R.string.ui_scroll_sensitivity_sx, scroll.toString())) },
                        onClick = {
                            scroll = nextTouchpadSpeed(scroll)
                            prefs.edit { putFloat("touchpad_scroll_sensitivity", scroll) }
                        },
                    )
                    DropdownMenuItem(
                        modifier = Modifier.testTag("pad_click_layout"),
                        leadingIcon = { Icon(Icons.Default.Mouse, null) },
                        text = { Text(stringResource(mode.displayName)) },
                        onClick = {
                            mode = TrackpadButtonMode.entries[(mode.ordinal + 1) % TrackpadButtonMode.entries.size]
                            prefs.edit { putInt("touchpad_click_layout", mode.ordinal) }
                        },
                    )
                    DropdownMenuItem(
                        modifier = Modifier.testTag("pad_vibration"),
                        leadingIcon = { VibrationIcon(haptic, Modifier.size(22.dp), LocalContentColor.current) },
                        text = { Text(stringResource(R.string.ui_haptics_label)) },
                        trailingIcon = { SettingsSwitch(haptic) },
                        onClick = {
                            haptic = !haptic
                            prefs.edit { putBoolean("touchpad_vibration_enabled", haptic) }
                            if (haptic) vibrate()
                        },
                    )
                }
            }
        }
    }
}
