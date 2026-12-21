package dev.arnv.bluke.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager

private val PanelColor = Color(0xFF1B1B20)
private val BarColor = Color(0xFF16161A)
private val KeyColor = Color(0xFF3A3A40)
private val SpecialKeyColor = Color(0xFF2A2A30)
private val KeyPressedColor = Color(0xFF5C5C66)
private val KeyTextColor = Color(0xFFF4F4F6)

private val FunctionRowHeight = 30.dp
private val KeyRowHeight = 40.dp

private class KeyActions(
    val onPress: () -> Unit,
    val onRelease: () -> Unit,
    val onTap: () -> Unit,
)

/**
 * Slim strip that sits directly above whichever keyboard is in use. It shows the modifiers that
 * are currently latched (tap one to release it), switches between the built-in PC keyboard and
 * the phone's own keyboard (voice typing, emoji, other languages), and collapses the keyboard.
 */
@Composable
internal fun DefaultKeyboardBar(
    activeModifiers: List<Pair<StickyModifier, ModifierState>>,
    onClearModifier: (StickyModifier) -> Unit,
    isSystemKeyboard: Boolean,
    onSwitchKeyboard: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
    /** Extra keys shown next to the modifier chips, used for what a phone keyboard lacks. */
    extraKeys: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(BarColor)
            .height(34.dp)
            .padding(horizontal = 8.dp)
            .testTag("default_keyboard_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        activeModifiers.forEach { (activeModifier, state) ->
            ModifierChip(
                which = activeModifier,
                state = state,
                onClick = { onClearModifier(activeModifier) },
            )
        }
        extraKeys()
        Spacer(Modifier.weight(1f))

        val switchLabel = if (isSystemKeyboard) "PC keyboard" else "Phone keyboard"
        val switchDescription = if (isSystemKeyboard) {
            "Switch to the built-in PC keyboard"
        } else {
            "Switch to the phone keyboard for voice typing and emoji"
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.10f))
                .clickable(onClickLabel = switchDescription, onClick = onSwitchKeyboard)
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("default_keyboard_switch"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = switchLabel,
                color = KeyTextColor,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = "Hide keyboard",
            tint = KeyTextColor,
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClickLabel = "Hide keyboard", onClick = onHide)
                .padding(3.dp)
                .testTag("default_keyboard_hide"),
        )
    }
}

/**
 * A key on the bar above the phone keyboard, for the keys a phone keyboard has no room for:
 * Esc, Tab and the latching modifiers. [latched] is null for a plain key.
 */
@Composable
internal fun SystemKeyChip(
    label: String,
    description: String,
    latched: ModifierLatch.State?,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val on = latched != null && latched != ModifierLatch.State.OFF
    val locked = latched == ModifierLatch.State.LOCKED
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (locked) primary else Color.White.copy(alpha = 0.10f))
            .border(1.dp, if (on) primary else Color.Transparent, shape)
            .semantics {
                contentDescription = when {
                    locked -> "$description locked"
                    on -> "$description on"
                    else -> description
                }
            }
            .clickable(onClickLabel = description, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("default_system_key_$label"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (locked) MaterialTheme.colorScheme.onPrimary else KeyTextColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun ModifierChip(
    which: StickyModifier,
    state: ModifierState,
    onClick: () -> Unit,
) {
    val name = when (which) {
        StickyModifier.CTRL -> "Ctrl"
        StickyModifier.ALT -> "Alt"
        StickyModifier.WIN -> "Win"
        StickyModifier.SHIFT -> "Shift"
    }
    val primary = MaterialTheme.colorScheme.primary
    val locked = state == ModifierState.LOCKED
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (locked) primary else Color.Transparent)
            .border(1.dp, primary, shape)
            .semantics {
                contentDescription = if (locked) "$name locked" else "$name on"
            }
            .clickable(onClickLabel = "Release $name", onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("default_modifier_chip_$name"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            color = if (locked) MaterialTheme.colorScheme.onPrimary else KeyTextColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * The built-in PC-style keyboard: bar on top, then the key grid. See DefaultKeyboardModel.kt for
 * the layout. Keys go to the host as real HID key presses, so holding a key repeats it on the
 * host, and latched modifiers are really held down there. Everything is released when this
 * leaves the screen.
 */
@Composable
internal fun BuiltInKeyboardPanel(
    btManager: BluetoothKeyboardManager,
    hostLayout: HostLayouts.HostLayout,
    triggerVibration: (Long) -> Unit,
    onSwitchToSystemKeyboard: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Read inside touch handlers, so it is a State object rather than a delegated property.
    val modsState = remember { mutableStateOf(StickyModifiers()) }
    // Keys that borrowed a Shift or AltGr press for their own symbol (shift, altGr), until their
    // finger lifts.
    val borrowed = remember { mutableMapOf<String, Pair<Boolean, Boolean>>() }
    var layer by remember { mutableStateOf(DefaultKeyboardLayer.LETTERS) }
    val capsLockOn by btManager.capsLockState.collectAsState()

    val send: (List<DefaultHidEvent>) -> Unit = { events ->
        events.forEach { btManager.sendKey(it.keyCode, it.isPress) }
    }

    DisposableEffect(btManager) {
        onDispose {
            releaseAllModifierEvents().forEach { btManager.sendKey(it.keyCode, it.isPress) }
        }
    }

    val mods = modsState.value
    val uppercase = capsLockOn xor (mods.shift != ModifierState.OFF)
    // The legends stay QWERTY, but each key presses what the host's layout reads as that legend.
    val rows = remember(layer, hostLayout) {
        defaultKeyboardRows(layer).map { row -> row.map { it.forHostLayout(hostLayout) } }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelColor)
            .testTag("default_builtin_keyboard"),
    ) {
        DefaultKeyboardBar(
            activeModifiers = mods.active(),
            onClearModifier = { cleared ->
                val change = modsState.value.clear(cleared)
                modsState.value = change.state
                send(change.events)
            },
            isSystemKeyboard = false,
            onSwitchKeyboard = onSwitchToSystemKeyboard,
            onHide = onHide,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 3.dp),
        ) {
            rows.forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (rowIndex == 0) FunctionRowHeight else KeyRowHeight),
                ) {
                    row.forEach { def ->
                        if (def.kind == DefaultKeyKind.SPACER) {
                            Spacer(Modifier.weight(def.weight))
                        } else {
                            val actions: KeyActions = when (def.kind) {
                                DefaultKeyKind.CHARACTER, DefaultKeyKind.ACTION -> KeyActions(
                                    onPress = {
                                        triggerVibration(10)
                                        val result = keyDown(def, modsState.value)
                                        borrowed[def.id] = result.addedShift to result.addedAltGr
                                        modsState.value = result.state
                                        send(result.events)
                                    },
                                    onRelease = {
                                        val (addedShift, addedAltGr) =
                                            borrowed.remove(def.id) ?: (false to false)
                                        send(keyUp(def, addedShift, addedAltGr))
                                    },
                                    onTap = {},
                                )
                                DefaultKeyKind.MODIFIER -> KeyActions(
                                    onPress = { triggerVibration(10) },
                                    onRelease = {},
                                    onTap = {
                                        val tapped = def.modifier
                                        if (tapped != null) {
                                            val change = modsState.value
                                                .onModifierTap(tapped, SystemClock.uptimeMillis())
                                            modsState.value = change.state
                                            send(change.events)
                                        }
                                    },
                                )
                                DefaultKeyKind.LAYER_TOGGLE -> KeyActions(
                                    onPress = { triggerVibration(10) },
                                    onRelease = {},
                                    onTap = {
                                        layer = if (layer == DefaultKeyboardLayer.LETTERS) {
                                            DefaultKeyboardLayer.SYMBOLS
                                        } else {
                                            DefaultKeyboardLayer.LETTERS
                                        }
                                    },
                                )
                                DefaultKeyKind.SPACER -> KeyActions({}, {}, {})
                            }
                            // Keyed by layer so a key's pressed state never leaks into the
                            // different key that takes its place when the layer changes.
                            key(layer, def.id) {
                                DefaultKeyCap(
                                    def = def,
                                    label = def.displayLabel(uppercase),
                                    isFunctionRow = rowIndex == 0,
                                    modifierState = def.modifier?.let { mods.stateOf(it) }
                                        ?: ModifierState.OFF,
                                    isLit = def.id == "caps" && capsLockOn,
                                    actions = actions,
                                    modifier = Modifier
                                        .weight(def.weight)
                                        .fillMaxHeight(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DefaultKeyCap(
    def: DefaultKeyDef,
    label: String,
    isFunctionRow: Boolean,
    modifierState: ModifierState,
    isLit: Boolean,
    actions: KeyActions,
    modifier: Modifier = Modifier,
) {
    val currentActions by rememberUpdatedState(actions)
    var isPressed by remember { mutableStateOf(false) }

    val primary = MaterialTheme.colorScheme.primary
    val filled = modifierState == ModifierState.LOCKED || isLit
    val armed = modifierState == ModifierState.ONE_SHOT
    val container = when {
        filled -> primary
        isPressed -> KeyPressedColor
        def.kind == DefaultKeyKind.CHARACTER -> KeyColor
        else -> SpecialKeyColor
    }
    val content = if (filled) MaterialTheme.colorScheme.onPrimary else KeyTextColor
    val shape = RoundedCornerShape(6.dp)
    val fontSize = when {
        def.kind == DefaultKeyKind.CHARACTER -> 17.sp
        isFunctionRow -> 11.sp
        else -> 12.sp
    }

    Box(
        modifier = modifier
            .testTag("default_key_${def.id}")
            .semantics(mergeDescendants = true) {
                contentDescription = def.description
                role = Role.Button
                onClick {
                    currentActions.onPress()
                    currentActions.onRelease()
                    currentActions.onTap()
                    true
                }
            }
            // Placed before the padding, so the touch area covers the gaps between keys too.
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        currentActions.onPress()
                        try {
                            tryAwaitRelease()
                        } finally {
                            isPressed = false
                            currentActions.onRelease()
                        }
                    },
                    onTap = { currentActions.onTap() },
                )
            }
            .padding(1.5.dp)
            .clip(shape)
            .background(container)
            .then(if (armed) Modifier.border(1.5.dp, primary, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val arrow = def.arrow
        if (arrow != null) {
            // One icon turned to each direction, so all four arrows are guaranteed to match.
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = null,
                tint = content,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(arrow.degrees),
            )
        } else {
            Text(
                text = label,
                color = content,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}
