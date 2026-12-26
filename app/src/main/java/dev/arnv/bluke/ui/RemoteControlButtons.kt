package dev.arnv.bluke.ui

import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.rememberTooltipState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.bluetooth.ConsumerControl

@Composable
internal fun ConsumerButton(
    label: String,
    icon: ImageVector,
    control: ConsumerControl,
    btManager: BluetoothKeyboardManager,
    modifier: Modifier,
    fillHeight: Boolean = false,
) {
    RemoteHoldButton(
        label = label,
        icon = icon,
        modifier = modifier,
        fillHeight = fillHeight,
        onPressedChange = { pressed -> btManager.sendConsumerControl(if (pressed) control else null) },
    )
}

@Composable
internal fun KeyboardButton(
    label: String,
    keyCode: Int,
    btManager: BluetoothKeyboardManager,
    modifier: Modifier,
    fillHeight: Boolean = false,
) {
    RemoteHoldButton(
        label = label,
        icon = null,
        modifier = modifier,
        fillHeight = fillHeight,
        onPressedChange = { pressed -> btManager.sendKey(keyCode, pressed) },
    )
}

@Composable
internal fun RemoteHoldButton(
    label: String,
    icon: ImageVector?,
    modifier: Modifier,
    fillHeight: Boolean = false,
    showLabel: Boolean = true,
    contentRotation: Float = 0f,
    cornerRadius: Dp = 16.dp,
    showBorder: Boolean = true,
    containerColor: Color? = null,
    contentColor: Color? = null,
    onPressFeedback: () -> Unit = {},
    onPressedChange: (Boolean) -> Unit,
) {
    val currentPressHandler by rememberUpdatedState(onPressedChange)
    val currentPressFeedback by rememberUpdatedState(onPressFeedback)
    val resolvedContainerColor = containerColor ?: MaterialTheme.colorScheme.secondaryContainer
    val resolvedContentColor = contentColor ?: MaterialTheme.colorScheme.onSecondaryContainer
    var isPressed by remember { mutableStateOf(false) }
    val animatedContainerColor by animateColorAsState(
        targetValue = if (isPressed) {
            lerp(resolvedContainerColor, resolvedContentColor, 0.16f)
        } else {
            resolvedContainerColor
        },
        animationSpec = tween(durationMillis = 60),
        label = "remoteButtonPressColor",
    )
    Column(
        modifier = modifier
            .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier.height(62.dp))
            .clip(RoundedCornerShape(cornerRadius))
            .background(animatedContainerColor)
            .then(
                if (showBorder) {
                    Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(cornerRadius),
                    )
                } else {
                    Modifier
                },
            )
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    currentPressFeedback()
                    currentPressHandler(true)
                    currentPressHandler(false)
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        currentPressFeedback()
                        currentPressHandler(true)
                        try {
                            tryAwaitRelease()
                        } finally {
                            isPressed = false
                            currentPressHandler(false)
                        }
                    },
                )
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Icon(
                icon,
                null,
                tint = resolvedContentColor,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = contentRotation },
            )
        }
        if (showLabel) {
            Text(
                label,
                modifier = Modifier.graphicsLayer { rotationZ = contentRotation },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = resolvedContentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun RemoteIconHoldButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    containerColor: Color? = null,
    contentColor: Color? = null,
    onPressedChange: (Boolean) -> Unit,
) {
    val currentPressHandler by rememberUpdatedState(onPressedChange)
    val resolvedContainerColor = containerColor ?: if (emphasized) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val resolvedContentColor = contentColor ?: if (emphasized) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(resolvedContainerColor)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    currentPressHandler(true)
                    currentPressHandler(false)
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        currentPressHandler(true)
                        try {
                            tryAwaitRelease()
                        } finally {
                            currentPressHandler(false)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = resolvedContentColor, modifier = Modifier.size(24.dp))
    }
}

internal val InputToolbarButtonSize = 28.dp
internal val ToolbarIconSize = 18.dp
internal val ToolbarGap = 6.dp
internal val ToolbarPillInset = 9.dp
internal val ToolbarEdge = 8.dp

// Reserve space even when long labels make the row scroll.
private object ToolbarArrangement : Arrangement.Horizontal by Arrangement.SpaceBetween {
    override val spacing = ToolbarGap
}

internal fun Modifier.toolbarSurface(selected: Boolean = false, enabled: Boolean = true) = this
    .height(InputToolbarButtonSize)
    .clip(RoundedCornerShape(8.dp))
    .background(Color.White.copy(alpha = if (!enabled) 0.08f else if (selected) 0.32f else 0.15f))

@Composable
internal fun CompactInputToolbar(
    modifier: Modifier = Modifier,
    barColor: Color = Color.Black.copy(alpha = 0.45f),
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(barColor)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ToolbarEdge),
        horizontalArrangement = ToolbarArrangement,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ToolbarPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    tonal: Boolean = false,
    hint: String? = null,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    ControlHint(hint, hoverOnly = onLongClick != null) {
        Row(
            modifier = modifier
                .then(if (tonal) Modifier.height(InputToolbarButtonSize)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                else Modifier.toolbarSurface(selected))
                .then(
                    if (onLongClick == null) {
                        Modifier.clickable(onClick = onClick)
                    } else {
                        Modifier.combinedClickable(
                            onClickLabel = hint,
                            onLongClickLabel = longClickLabel ?: androidx.compose.ui.res.stringResource(dev.arnv.bluke.R.string.ui_configure_input_mode_cycle),
                            onClick = onClick, onLongClick = onLongClick,
                        )
                    },
                )
                .padding(horizontal = ToolbarPillInset),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
internal fun VibrationIcon(enabled: Boolean, modifier: Modifier = Modifier, tint: Color = Color.White) {
    val label = androidx.compose.ui.res.stringResource(if (enabled) dev.arnv.bluke.R.string.ui_disable_vibration
        else dev.arnv.bluke.R.string.ui_enable_vibration)
    if (enabled) androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Vibration, label, modifier, tint)
    else androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(dev.arnv.bluke.R.drawable.ic_vibration_off),
        label, modifier, tint)
}


@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ControlHint(label: String?, hoverOnly: Boolean = false, reveal: Any? = null, content: @Composable () -> Unit) {
    if (label == null) {
        content()
        return
    }
    val state = rememberTooltipState()
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // Re-entering a layout must not replay a previous selection.
    if (hoverOnly) {
        val initialReveal = remember { reveal }
        androidx.compose.runtime.LaunchedEffect(reveal) {
            if (reveal != null && reveal !== initialReveal) state.show()
        }
    }
    if (hoverOnly) {
        val hovered by source.collectIsHoveredAsState()
        androidx.compose.runtime.LaunchedEffect(hovered) {
            if (hovered) {
                kotlinx.coroutines.delay(400)
                state.show()
            } else state.dismiss()
        }
    }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(androidx.compose.material3.TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = state,
        enableUserInput = !hoverOnly,
        focusable = false,
        modifier = if (hoverOnly) Modifier.hoverable(source) else Modifier,
        content = content,
    )
}

@Composable
internal fun ModeSettings(destination: Class<*>, page: dev.arnv.bluke.KeyboardDialog? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val label = androidx.compose.ui.res.stringResource(dev.arnv.bluke.R.string.ui_settings)
    ToolbarPill(hint = label, onClick = {
        context.startActivity(android.content.Intent(context, destination).apply {
            page?.let { putExtra("keyboard_page", it.name) }
        })
    }) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Settings, label,
            Modifier.size(ToolbarIconSize), Color.White)
    }
}
