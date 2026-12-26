package dev.arnv.bluke.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import dev.arnv.bluke.R

/** A dedicated target leaves Space, modifier chords and glide typing alone. */
@Composable
internal fun PhonePadSwitch(active: Boolean, toggle: () -> Unit, peek: (Boolean) -> Unit, summon: () -> Unit = toggle) {
    val currentSummon by rememberUpdatedState(summon)
    val currentToggle by rememberUpdatedState(toggle)
    val currentPeek by rememberUpdatedState(peek)
    val haptic = LocalHapticFeedback.current
    val hint = stringResource(if (active) R.string.desk_hide else R.string.desk_show)
    ControlHint(hint, hoverOnly = true) {
        Box(Modifier.toolbarSurface(active).testTag("phone_pad_switch")
            .semantics {
                role = Role.Button
                selected = active
                onClick(hint) { currentToggle(); true }
            }
            // Observe only the toolbar target. No arbitration on printable keys.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(false, PointerEventPass.Initial)
                    val limit = minOf(450L, viewConfiguration.longPressTimeoutMillis)
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.singleOrNull() ?: break
                        if (!change.pressed || change.id != down.id || change.uptimeMillis - down.uptimeMillis >= limit) break
                        val delta = change.position - down.position
                        if (delta.y >= 40f * density && delta.y > kotlin.math.abs(delta.x)) {
                            change.consume()
                            currentSummon()
                            break
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { currentToggle() },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentPeek(true)
                    },
                    onPress = {
                        try { tryAwaitRelease() } finally { currentPeek(false) }
                    },
                )
            }.padding(horizontal = ToolbarPillInset),
            contentAlignment = androidx.compose.ui.Alignment.Center) {
            Icon(painterResource(if (active) R.drawable.ic_touchpad else R.drawable.ic_touchpad_off),
                hint, Modifier.size(ToolbarIconSize), tint = Color.White)
        }
    }
}
