package dev.arnv.bluke.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.arnv.bluke.bluetooth.ConsumerControl
import android.content.SharedPreferences
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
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

internal data class BookPanes(val left: Dp, val right: Dp, val width: Dp)
internal val LocalBook = staticCompositionLocalOf<BookPanes?> { null }
internal val LocalLaptop = staticCompositionLocalOf { false }

/** The hinge divides the information display from the entire input surface. */
@Composable
internal fun ControlPanes(
    hinge: Hinge?, showPad: Boolean,
    case: Brush = SolidColor(Color(KeyboardThemeCatalog.defaultTheme.caseArgb)),
    tablet: Boolean = showPad || hinge != null,
    toolbar: @Composable () -> Unit = {},
    upper: @Composable () -> Unit = {},
    keyboard: @Composable () -> Unit, pad: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var origin by remember(hinge?.vertical) { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize().background(case).onGloballyPositioned {
        val pos = it.positionInWindow()
        origin = (if (hinge?.vertical == true) pos.x else pos.y).toInt()
    }) {
        val maxDeckHeight = maxHeight
        val maxDeckWidth = maxWidth
        val vertical = hinge?.vertical == true
        val extent = if (vertical) maxWidth else maxHeight
        val start = with(density) { ((hinge?.start ?: 0) - origin).toDp() }
        val end = with(density) { ((hinge?.end ?: 0) - origin).toDp() }
        val split = hinge != null && start > 0.dp && end < extent && end >= start
        val first = (start - 6.dp).coerceAtLeast(0.dp)
        val second = (extent - end - 6.dp).coerceAtLeast(0.dp)
        val tabletop = split && !vertical && second >= 160.dp && first >= 96.dp
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            if (tabletop) {
                Column(Modifier.fillMaxWidth().height(first).background(Color(0xFF101114)).testTag("desk_display")) {
                    toolbar()
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { upper() }
                }
            }
            if (split && vertical && first >= 280.dp && second >= 280.dp) {
                CompositionLocalProvider(LocalBook provides BookPanes(first, second, maxWidth), LocalLaptop provides true) {
                    Column(Modifier.fillMaxSize()) {
                        toolbar()
                        Box(Modifier.weight(1f).fillMaxWidth().testTag("desk_keys")) { keyboard() }
                        if (showPad) {
                            Box(Modifier.fillMaxWidth().height(minOf(this@BoxWithConstraints.maxHeight * .35f, second * .46f, 300.dp))
                                .padding(bottom = 12.dp)) {
                                Box(Modifier.width(first).align(Alignment.CenterStart)) { upper() }
                                Box(Modifier.width(second).align(Alignment.CenterEnd)) { pad() }
                            }
                        }
                    }
                }
                return@CompositionLocalProvider
            }
            val body = when {
                tabletop -> Modifier.height(second).align(Alignment.BottomCenter)
                split && vertical -> Modifier.width(first)
                split && second > first -> Modifier.height(second).align(Alignment.BottomCenter)
                split -> Modifier.height(first)
                else -> Modifier
            }
            Column(body.fillMaxSize()) {
                if (!tabletop) toolbar()
                if (!split && tablet && maxDeckHeight > maxDeckWidth * 1.05f && showPad) {
                    Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF101114)),
                        contentAlignment = Alignment.Center) { upper() }
                }
                CompositionLocalProvider(LocalLaptop provides tablet) {
                    if (showPad && !(split && vertical)) {
                        val portrait = !split && tablet && maxDeckHeight > maxDeckWidth * 1.05f
                        Box(if (portrait) Modifier.height(maxDeckWidth * .70f) else Modifier.fillMaxSize()) {
                            LaptopDeck(keyboard, pad)
                        }
                    }
                    else Box(Modifier.fillMaxSize().testTag("desk_keys")) { keyboard() }
                }
            }
            if (split && vertical && showPad) {
                Box(Modifier.width(second).fillMaxHeight().align(Alignment.CenterEnd).padding(16.dp),
                    contentAlignment = Alignment.Center) {
                    CompositionLocalProvider(LocalLaptop provides true) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.75f)) { pad() }
                    }
                }
            }
        }
    }
}

@Composable
private fun LaptopDeck(keyboard: @Composable () -> Unit, pad: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        val shallow = maxHeight < 500.dp
        val bottom = if (shallow) 8.dp else 20.dp
        val gap = if (shallow) 2.dp else 8.dp
        val padHeight = minOf(maxHeight * .35f, maxWidth * .245f, 300.dp)
        val keysHeight = minOf(maxHeight - bottom - gap - padHeight, maxWidth * .42f).coerceAtLeast(0.dp)
        val padWidth = minOf(maxWidth * .40f, padHeight * if (shallow) 2.65f else 1.75f)
        Column(Modifier.align(Alignment.Center).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(keysHeight).testTag("desk_keys")) { keyboard() }
            Spacer(Modifier.height(gap))
            // Only the inset touch surface receives gestures. The palm rests are inert.
            Box(Modifier.width(padWidth + 112.dp).height(padHeight)) { pad() }
            Spacer(Modifier.height(bottom))
        }
    }
}

@Composable
internal fun TabletopControls(name: String, connected: Boolean, accent: Color, send: (ConsumerControl?) -> Unit) {
    val foreground = if (accent.luminance() > .18f) Color.Black else Color.White
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val compact = maxHeight < 176.dp
        val size = minOf(64.dp, ((maxWidth - 66.dp) / 6).coerceAtLeast(34.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 24.dp)) {
            if (!compact) Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(if (connected) Icons.Default.BluetoothConnected else Icons.Default.BluetoothDisabled,
                    stringResource(if (connected) R.string.ui_connected else R.string.ui_no_host), tint = Color.LightGray)
                Text(name, color = Color.White, style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (connected) Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                var held by remember { mutableStateOf(emptyList<ConsumerControl>()) }
                for ((control, icon) in listOf(
                    ConsumerControl.PREVIOUS_TRACK to Icons.Default.SkipPrevious,
                    ConsumerControl.PLAY_PAUSE to Icons.Default.PlayArrow,
                    ConsumerControl.NEXT_TRACK to Icons.Default.SkipNext,
                    ConsumerControl.MUTE to Icons.AutoMirrored.Filled.VolumeOff,
                    ConsumerControl.VOLUME_DOWN to Icons.AutoMirrored.Filled.VolumeDown,
                    ConsumerControl.VOLUME_UP to Icons.AutoMirrored.Filled.VolumeUp,
                )) {
                    if (control == ConsumerControl.MUTE) Spacer(Modifier.width(12.dp))
                    val primary = control == ConsumerControl.PLAY_PAUSE || control in held
                    val label = stringResource(control.actionLabel)
                    ControlHint(label, hoverOnly = true) {
                        RemoteIconHoldButton(label, icon, Modifier.size(if (control == ConsumerControl.PLAY_PAUSE) size + 8.dp else size),
                            containerColor = if (primary) accent else Color(0xFF292A2F),
                            contentColor = if (primary) foreground else Color.White) { down ->
                            held = if (down) held + control else held - control
                            send(held.lastOrNull())
                        }
                    }
                }
            }
        }
    }
}

internal fun SharedPreferences.clickLayout() =
    TrackpadButtonMode.entries.getOrNull(getInt("touchpad_click_layout", 0)) ?: TrackpadButtonMode.CLICKPAD

@Composable
internal fun CombinedPad(manager: BluetoothKeyboardManager, prefs: SharedPreferences, embedded: Boolean = false, dismissOnIdle: (() -> Unit)? = null, vibrate: () -> Unit) {
    var speed by remember { mutableFloatStateOf(prefs.getFloat("touchpad_sensitivity", 1f)) }
    var scroll by remember { mutableFloatStateOf(prefs.getFloat("touchpad_scroll_sensitivity", 1f)) }
    var mode by remember { mutableStateOf(prefs.clickLayout()) }
    var haptic by remember { mutableStateOf(prefs.getBoolean("touchpad_vibration_enabled", true)) }
    var expanded by remember { mutableStateOf(false) }
    var slots by remember(prefs) { mutableStateOf(PadSlots.load(prefs)) }
    var sides by remember(prefs) { mutableStateOf(PadSlots.visible(prefs)) }
    var behavior by remember(prefs) { mutableStateOf(PadModifiers.read(prefs)) }
    val host by manager.connectedDevice.collectAsState()
    val held = remember(manager, host) { HeldKeyInput(manager::sendKey) }
    val mods = remember(held, behavior) { PadModifiers(held, behavior) }
    androidx.lifecycle.compose.LifecycleResumeEffect(mods, prefs) {
        slots = PadSlots.load(prefs)
        sides = PadSlots.visible(prefs)
        behavior = PadModifiers.read(prefs)
        onPauseOrDispose { mods.clear() }
    }
    val left = sides && slots.first() != PadSlots.blank
    val right = sides && slots.last() != PadSlots.blank
    val deck = LocalLaptop.current
    val frame = if (deck) 14.dp else 28.dp
    val shape = RoundedCornerShape(frame)
    val pad = if (deck || embedded) Modifier.fillMaxSize() else Modifier
        .padding(8.dp).fillMaxSize().testTag("keyboard_trackpad")
        .clip(shape).background(Color(0xFF101114))
    androidx.activity.compose.BackHandler(enabled = expanded) { expanded = false }
    val idle = if (dismissOnIdle != null) Modifier.padIdleTimeout(expanded, dismissOnIdle) else Modifier
    BoxWithConstraints(pad.then(idle)) {
        val railWidth = padRowHeight(maxHeight).coerceIn(36.dp, 52.dp)
        val bottom = if (left || right) padRowHeight(maxHeight) else 52.dp
        Box(if (deck) Modifier.fillMaxSize().padding(horizontal = 56.dp)
            .testTag("desk_pad").clip(shape).background(Color(0xFF101114)) else Modifier.fillMaxSize()) {
            val buzz: (Long) -> Unit = { if (haptic) vibrate() }
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            val startRail = padRail(slots.first(), left, railWidth, bottom)
            val endRail = padRail(slots.last(), right, railWidth, bottom)
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize()) {
                    TouchGestureLayer(manager, speed, scroll, mode, buzz, false,
                        neutral = !embedded, padCorner = frame,
                        returnButton = dismissOnIdle != null, modifiers = mods, buttonHeight = bottom,
                        leftRail = if (rtl) endRail else startRail, rightRail = if (rtl) startRail else endRail,
                        sendPadKey = { code, down ->
                            if (down) mods.begin()
                            held.update(code, down)
                            if (!down && code !in 0xe0..0xe7) mods.finish()
                        })
                }
                if (left) Box(Modifier.align(Alignment.TopStart).padding(start = PadInset, top = PadInset, bottom = PadInset)) {
                    SideKeys(0, slots.first(), bottom, held, mods, buzz, railWidth, !embedded, frame)
                }
                if (right) Box(Modifier.align(Alignment.TopEnd).padding(end = PadInset, top = PadInset, bottom = PadInset)) {
                    SideKeys(1, slots.last(), bottom, held, mods, buzz, railWidth, !embedded, frame)
                }
            }
        }
        if (dismissOnIdle != null && !expanded) {
            FilledTonalButton(dismissOnIdle, Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                .testTag("pad_return").height(36.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF303136), contentColor = Color.White)) {
                Icon(Icons.Default.Keyboard, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.return_to_keys), maxLines = 1)
            }
        }
        // Keep Live connected to the IME. A tap outside the popup must never click the host.
        if (expanded) Box(Modifier.matchParentSize().clickable(
            interactionSource = null, indication = null, onClick = { expanded = false },
        ))
        val settingsInset = if (deck) 0.dp else padRail(slots.last(), right, railWidth, bottom).top
        Box(Modifier.align(Alignment.TopEnd).padding(end = settingsInset).padding(4.dp)) {
            val label = stringResource(R.string.pad_settings)
            ControlHint(label) {
                IconButton(onClick = { mods.clear(); expanded = !expanded }, modifier = Modifier.testTag("pad_settings")) {
                    Icon(Icons.Default.Tune, label, tint = if (embedded) MaterialTheme.colorScheme.onSurfaceVariant else androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        // Keep this panel in the pad's window. A separate popup can repeatedly measure
        // intrinsic text widths while the IME changes the available window height.
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 52.dp + settingsInset, top = 8.dp, bottom = 8.dp, start = 8.dp),
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = .96f),
            exit = androidx.compose.animation.fadeOut(),
        ) {
            val panel: @Composable () -> Unit = {
            Surface(
                modifier = Modifier.width(344.dp), shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("embedded_side_keys")
                        .clip(MaterialTheme.shapes.medium).clickable {
                            mods.clear()
                            sides = !sides
                            prefs.edit {
                                if (sides && slots.all { it == PadSlots.blank }) {
                                    slots = PadSlots.defaults
                                    putString(PadSlots.preference, ImeKeyBar.serialize(slots))
                                }
                                putBoolean(PadSlots.visibility, sides)
                            }
                        }, verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ViewSidebar, null, Modifier.size(20.dp))
                        Text(stringResource(R.string.pad_keys), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        SettingsSwitch(sides)
                    }
                    PadStepper("pad_speed", Icons.Default.Speed, stringResource(R.string.pass_speed), "${speed}×") {
                        speed = stepSpeed(speed, it)
                        prefs.edit { putFloat("touchpad_sensitivity", speed) }
                    }
                    PadStepper("pad_scroll", Icons.Default.KeyboardDoubleArrowUp, stringResource(R.string.ui_scroll_speed_title), "${scroll}×") {
                        scroll = stepSpeed(scroll, it)
                        prefs.edit { putFloat("touchpad_scroll_sensitivity", scroll) }
                    }
                    val edges = rememberScrollEdges()
                    PadStepper("pad_edges", Icons.Default.Tune, stringResource(R.string.edge_title), stringResource(edges.label)) {
                        val next = ScrollEdges.entries[(edges.ordinal + it).mod(ScrollEdges.entries.size)]
                        prefs.edit { putString(ScrollEdges.KEY, next.name) }
                    }
                    PadStepper("pad_click_layout", Icons.Default.Mouse, stringResource(R.string.ui_button_mode), mode.compactLabel(androidx.compose.ui.platform.LocalResources.current)) {
                        mode = TrackpadButtonMode.entries[(mode.ordinal + it).mod(TrackpadButtonMode.entries.size)]
                        prefs.edit { putInt("touchpad_click_layout", mode.ordinal) }
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("pad_vibration")
                        .clip(MaterialTheme.shapes.medium).clickable {
                            haptic = !haptic
                            prefs.edit { putBoolean("touchpad_vibration_enabled", haptic) }
                            if (haptic) vibrate()
                        }, verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VibrationIcon(haptic, Modifier.size(20.dp), LocalContentColor.current)
                        Text(stringResource(R.string.ui_haptics_label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        SettingsSwitch(haptic)
                    }
                }
            }
            }
            if (embedded) panel() else dev.arnv.bluke.ui.theme.MyApplicationTheme(forceDark = true) { panel() }

        }
    }
}

/** Countdown starts after the last finger lifts. Settings and holds suspend it. */
@Composable
internal fun Modifier.padIdleTimeout(expanded: Boolean, dismiss: () -> Unit): Modifier {
    var touching by remember { mutableStateOf(false) }
    var gesture by remember { mutableIntStateOf(0) }
    val currentDismiss by rememberUpdatedState(dismiss)
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(expanded, touching, gesture, focused) {
        if (focused && !expanded && !touching) {
            val ticket = gesture
            kotlinx.coroutines.delay(4000)
            if (!touching && gesture == ticket) currentDismiss()
        }
    }
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.any { it.pressed }
                if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Scroll) gesture++
                if (pressed != touching) {
                    touching = pressed
                    if (!pressed) gesture++
                }
            }
        }
    }
}

private fun stepSpeed(current: Float, direction: Int) = if (direction > 0) nextTouchpadSpeed(current)
    else touchpadSpeedSteps.lastOrNull { it < current - .01f } ?: touchpadSpeedSteps.last()

@Composable
private fun PadStepper(tag: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String, value: String, change: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(20.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.width(152.dp), verticalAlignment = Alignment.CenterVertically) {
            StepArrow(tag + "_previous", stringResource(R.string.ui_previous) + " " + label, false) { change(-1) }
            Text(value, Modifier.weight(1f).testTag(tag).clickable { change(1) }.padding(vertical = 6.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            StepArrow(tag + "_next", stringResource(R.string.ui_next) + " " + label, true) { change(1) }
        }
    }
}

@Composable
private fun StepArrow(tag: String, description: String, next: Boolean, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(44.dp).testTag(tag)) {
        Surface(Modifier.size(32.dp), shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Box(contentAlignment = Alignment.Center) {
                Icon(if (next) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    description, Modifier.size(20.dp))
            }
        }
    }
}


// Switch input ownership immediately. Only the new surface participates in drawing and hit testing.
@Composable
internal fun KeyboardSurface(pad: Boolean, tablet: Boolean, content: @Composable BoxScope.() -> Unit) {
    val previous = remember { mutableStateOf(pad) }
    val enter = remember(pad) { androidx.compose.animation.core.Animatable(if (previous.value == pad) 1f else 0f) }
    SideEffect { previous.value = pad }
    LaunchedEffect(enter) {
        if (enter.value < 1f) enter.animateTo(1f, androidx.compose.animation.core.tween(
            durationMillis = 175, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize().clip(androidx.compose.ui.graphics.RectangleShape).graphicsLayer {
        val remaining = 1f - enter.value
        alpha = 1f - remaining * .72f
        scaleX = 1f - remaining * .018f
        scaleY = scaleX
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().then(if (pad) Modifier else
            Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = if (tablet) 2.dp else 8.dp)),
            contentAlignment = Alignment.Center, content = content)
    }
}
