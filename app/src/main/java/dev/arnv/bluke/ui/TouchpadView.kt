package dev.arnv.bluke.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import androidx.compose.ui.res.painterResource
import androidx.core.content.edit
import dev.arnv.bluke.R
import dev.arnv.bluke.QuickCycleActivity
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class TrackpadButtonMode(val displayName: Int, val buttonMasks: List<Int>) {
    CLICKPAD(R.string.ui_clickpad, emptyList()),
    TWO_BUTTONS(R.string.ui_message_2_button_l_r, listOf(1, 2)),
    THREE_BUTTONS(R.string.ui_message_3_button_l_m_r, listOf(1, 4, 2));

    fun compactLabel(resources: android.content.res.Resources): String = when (this) {
        CLICKPAD -> resources.getString(displayName)
        TWO_BUTTONS -> "L | R"
        THREE_BUTTONS -> "L | M | R"
    }
}

@SuppressLint("MissingPermission")
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun TouchpadView(
    btManager: BluetoothKeyboardManager,
    onClose: () -> Unit,
    launchMode: Int,
    onModeChange: (Int) -> Unit,
    sharedPrefs: SharedPreferences,
    caseBrush: Brush,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    // Preferences & Config States
    var buttonMode by remember { mutableStateOf(sharedPrefs.clickLayout()) }

    var isVibrationEnabled by remember {
        mutableStateOf(sharedPrefs.getBoolean("touchpad_vibration_enabled", true))
    }
    var sensitivity by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("touchpad_sensitivity", 1f))
    }
    var scrollSensitivity by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("touchpad_scroll_sensitivity", 1.0f))
    }
    androidx.compose.runtime.DisposableEffect(sharedPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
            buttonMode = prefs.clickLayout()
            isVibrationEnabled = prefs.getBoolean("touchpad_vibration_enabled", true)
            sensitivity = prefs.getFloat("touchpad_sensitivity", 1f)
            scrollSensitivity = prefs.getFloat("touchpad_scroll_sensitivity", 1f)
        }
        sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sharedPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var sideKeys by remember { mutableStateOf(PadSlots.load(sharedPrefs)) }
    var showSides by remember { mutableStateOf(PadSlots.visible(sharedPrefs)) }
    var showNumbers by rememberSaveable { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(sharedPrefs) {
        sideKeys = PadSlots.load(sharedPrefs)
        showSides = PadSlots.visible(sharedPrefs)
        onPauseOrDispose {}
    }
    fun editSides() {
        context.startActivity(Intent(context, dev.arnv.bluke.KeyboardSettingsActivity::class.java)
            .putExtra("keyboard_page", dev.arnv.bluke.KeyboardDialog.PAD_KEYS.name))
    }
    // Haptic buzz function using Android's Vibrator
    @Suppress("DEPRECATION")
    val triggerVibration = { milliseconds: Long ->
        if (isVibrationEnabled) {
            try {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(VibrationEffect.createOneShot(milliseconds, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (_: Exception) {
                // Fail-safe catch for security/hardware vibration errors
            }
        }
    }

    val held = remember(btManager) { HeldKeyInput(btManager::sendKey) }
    var behavior by remember { mutableStateOf(PadModifiers.read(sharedPrefs)) }
    val host by btManager.connectedDevice.collectAsState()
    val mods = remember(held, behavior, host) { PadModifiers(held, behavior) }
    androidx.lifecycle.compose.LifecycleResumeEffect(mods) {
        behavior = PadModifiers.read(sharedPrefs)
        onPauseOrDispose { mods.clear() }
    }
    val simulateKeyPress = { keyCode: Int, isPress: Boolean ->
        if (isPress) mods.begin()
        held.update(keyCode, isPress)
        if (!isPress && keyCode !in 0xe0..0xe7) mods.finish()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(caseBrush)
            .navigationBarsPadding()
            .testTag("touchpad_view_root")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            
            // 1. Sleek Frosted Settings Bar for Touchpad (replaces standard Keyboard bar)
            CompactInputToolbar {
                // Left side actions: close and switch modes
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ToolbarGap)
                ) {
                    // Exit Button
                    ControlHint(uiResources.getString(R.string.ui_close)) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .clickable { onClose() }
                                .padding(horizontal = ToolbarPillInset)
                                .testTag("exit_touchpad_btn"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = uiResources.getString(R.string.ui_exit),
                                tint = Color.White,
                                modifier = Modifier.size(ToolbarIconSize)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = uiResources.getString(R.string.ui_close),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Rotating Mode Switcher (cycles active connection modes)
                    ModeChoice(launchMode, { onModeChange(it); triggerVibration(25) }) { tap ->
                        ControlHint(uiResources.getString(R.string.ui_next_input_mode), hoverOnly = true) {
                            Row(
                                modifier = Modifier
                                    .toolbarSurface()
                                    .combinedClickable(
                                        onClickLabel = uiResources.getString(R.string.ui_next_input_mode),
                                        onLongClickLabel = uiResources.getString(R.string.ui_configure_input_mode_cycle),
                                        onClick = tap,
                                        onLongClick = {
                                            context.startActivity(Intent(context, QuickCycleActivity::class.java))
                                        },
                                    )
                                    .padding(horizontal = ToolbarPillInset)
                                    .testTag("touchpad_mode_cycle_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mouse,
                                    contentDescription = uiResources.getString(R.string.ui_switch_mode),
                                    tint = Color.White,
                                    modifier = Modifier.size(ToolbarIconSize)
                                )
                                Text(
                                    text = uiResources.getString(R.string.ui_touchpad),
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Connection status
                    val connectedDevNow by btManager.connectedDevice.collectAsState()
                    val isConnected = connectedDevNow != null
                    val deviceName = (connectedDevNow ?: btManager.getReconnectTarget())?.name ?: uiResources.getString(R.string.ui_no_host)
                    HostControl(btManager, isConnected, deviceName, onClose)
                }

                // Touchpad controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ToolbarGap)
                ) {
                    val sideLabel = uiResources.getString(R.string.pad_keys)
                    ToolbarPill(onClick = {
                        mods.clear()
                        showSides = !showSides
                        sharedPrefs.edit {
                            if (showSides && sideKeys.all { it == PadSlots.blank }) {
                                sideKeys = PadSlots.defaults
                                putString(PadSlots.preference, ImeKeyBar.serialize(sideKeys))
                            }
                            putBoolean(PadSlots.visibility, showSides)
                        }
                        triggerVibration(15)
                    }, onLongClick = ::editSides, longClickLabel = uiResources.getString(R.string.ui_edit_layout),
                        hint = sideLabel, modifier = Modifier.testTag("side_keys_toggle").semantics { selected = showSides }) {
                        SideKeysIcon(showSides, sideLabel)
                    }
                    ToolbarPill(onClick = { showNumbers = !showNumbers; triggerVibration(15) },
                        hint = uiResources.getString(R.string.ui_numpad),
                        modifier = Modifier.testTag("led_numpad_toggle").semantics { selected = showNumbers }) {
                        PadNumberIcon(showNumbers, uiResources.getString(R.string.ui_numpad), Modifier.size(ToolbarIconSize), Color.White)
                    }
                    PadToolbarValue(
                        uiResources.getString(R.string.ui_button_mode), Icons.Default.Mouse,
                        TrackpadButtonMode.entries, buttonMode, { it.compactLabel(uiResources) }, tag = "pad_layout_switch",
                        mark = { ButtonModeMark(it) }
                    ) {
                        buttonMode = it
                        sharedPrefs.edit { putInt("touchpad_click_layout", it.ordinal) }
                        triggerVibration(15)
                    }
                    SpeedChoice(sensitivity, {
                        sensitivity = it
                        sharedPrefs.edit { putFloat("touchpad_sensitivity", it) }
                        triggerVibration(15)
                    }, false)
                    SpeedChoice(scrollSensitivity, {
                        scrollSensitivity = it
                        sharedPrefs.edit { putFloat("touchpad_scroll_sensitivity", it) }
                        triggerVibration(15)
                    }, true)

                    // Vibration Toggle
                    ControlHint(uiResources.getString(if (isVibrationEnabled) R.string.ui_disable_vibration else R.string.ui_enable_vibration)) {
                        Box(
                            modifier = Modifier
                                .width(36.dp).toolbarSurface()
                                .clickable {
                                    val active = !isVibrationEnabled
                                    isVibrationEnabled = active
                                    sharedPrefs.edit { putBoolean("touchpad_vibration_enabled", active) }
                                    if (active) {
                                        triggerVibration(50)
                                    }
                                }
                                .testTag("vibration_toggle"),
                            contentAlignment = Alignment.Center
                        ) {
                            VibrationIcon(isVibrationEnabled, Modifier.size(ToolbarIconSize))
                        }
                    }
                    ModeSettings(dev.arnv.bluke.KeyboardSettingsActivity::class.java, dev.arnv.bluke.KeyboardDialog.TOUCHPAD)
                }
            }

            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            val left = showSides && sideKeys[0].any { it != ImeKeyBar.GAP }
            val right = showSides && sideKeys[1].any { it != ImeKeyBar.GAP }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(PadFrameRadius))
                .background(Color(0xFF101114))) {
                val bottom = if (left || right) padRowHeight(maxHeight) else 52.dp
                val startRail = padRail(sideKeys.first(), left, 54.dp, bottom)
                val endRail = padRail(sideKeys.last(), right, 54.dp, bottom)
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().testTag("glass_touch_surface")) {
                        TouchGestureLayer(btManager, sensitivity, scrollSensitivity, buttonMode,
                            triggerVibration, showNumbers, padCorner = PadFrameRadius, neutral = true,
                            toolbarNumbers = true, buttonHeight = bottom, sendPadKey = simulateKeyPress, modifiers = mods,
                            leftRail = if (rtl) endRail else startRail, rightRail = if (rtl) startRail else endRail)
                    }
                    if (left) Box(Modifier.align(Alignment.TopStart).padding(start = PadInset, top = PadInset, bottom = PadInset)) {
                        SideKeys(0, sideKeys[0], bottom, held, mods, triggerVibration)
                    }
                    if (right) Box(Modifier.align(Alignment.TopEnd).padding(end = PadInset, top = PadInset, bottom = PadInset)) {
                        SideKeys(1, sideKeys[1], bottom, held, mods, triggerVibration)
                    }
                }
            }
        }
    }
}

internal fun numpadStrokes(label: String, layout: HostLayouts.HostLayout): List<Pair<Int, Boolean>> {
    val keys = NumpadInput.keysFor(label, layout)
    return keys.map { it to true } + keys.asReversed().map { it to false }
}

internal enum class ScrollEdges(val label: Int, val vertical: Boolean, val horizontal: Boolean) {
    OFF(R.string.edge_none, false, false),
    VERTICAL(R.string.edge_vertical, true, false),
    HORIZONTAL(R.string.edge_horizontal, false, true),
    BOTH(R.string.edge_both, true, true);

    companion object {
        const val KEY = "scroll_edges"
        fun read(prefs: android.content.SharedPreferences) =
            entries.firstOrNull { it.name == prefs.getString(KEY, null) } ?: VERTICAL
    }
}

@Composable
internal fun rememberScrollEdges(): ScrollEdges {
    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("app_prefs", 0)
    var edges by remember(prefs) { mutableStateOf(ScrollEdges.read(prefs)) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { source, key ->
            if (key == ScrollEdges.KEY || key == null) edges = ScrollEdges.read(source)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return edges
}

internal enum class EdgeStyle(val label: Int) {
    FADE(R.string.edge_fade), DOTS(R.string.edge_dots), ARROWS(R.string.edge_arrows)
}

internal data class EdgeAppearance(val right: Boolean = false, val top: Boolean = false,
    val style: EdgeStyle = EdgeStyle.FADE,
    val verticalPercent: Int = 90, val horizontalPercent: Int = 90) {
    fun save(prefs: android.content.SharedPreferences) {
        prefs.edit {
            putBoolean("edge_right", right)
            putBoolean("edge_top", top)
            putString("edge_style", style.name)
            putInt("edge_vertical_length", verticalPercent)
            putInt("edge_horizontal_length", horizontalPercent)
        }
    }
}

@Composable
internal fun rememberEdgeAppearance(): EdgeAppearance {
    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("app_prefs", 0)
    fun read() = EdgeAppearance(prefs.getBoolean("edge_right", false), prefs.getBoolean("edge_top", false),
        EdgeStyle.entries.find { it.name == prefs.getString("edge_style", null) } ?: EdgeStyle.FADE,
        prefs.getInt("edge_vertical_length", 90).coerceIn(25, 100),
        prefs.getInt("edge_horizontal_length", 90).coerceIn(25, 100))
    var appearance by remember(prefs) { mutableStateOf(read()) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key.startsWith("edge_")) appearance = read()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return appearance
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.indicator(
    start: Offset, end: Offset, brush: androidx.compose.ui.graphics.Brush, ink: Color, width: Float, style: EdgeStyle,
) {
    val delta = end - start
    val length = delta.getDistance()
    val axis = delta / length
    val across = Offset(-axis.y, axis.x)
    val cap = androidx.compose.ui.graphics.StrokeCap.Round
    when (style) {
        EdgeStyle.FADE -> drawLine(brush, start, end, width)
        EdgeStyle.DOTS -> {
            val count = (length / 6.dp.toPx()).toInt().coerceAtLeast(2)
            for (i in 0..count) drawCircle(ink, width * .65f, start + delta * (i.toFloat() / count))
        }
        EdgeStyle.ARROWS -> {
            val gap = axis * 9.dp.toPx()
            drawLine(ink, start + gap, end - gap, width * .75f, cap)
            val arm = across * 3.dp.toPx()
            val step = axis * 3.dp.toPx()
            for (sign in listOf(-1f, 1f)) {
                drawLine(ink, start, start + step + arm * sign, 1.5.dp.toPx(), cap)
                drawLine(ink, end, end - step + arm * sign, 1.5.dp.toPx(), cap)
            }
        }
    }
}

// The painted rail and gesture start zone share the same ends. Leave the corners for taps.
// Percentages refer to usable travel after reserving the corner controls.
internal fun androidx.compose.ui.unit.Density.railRange(
    length: Float, percent: Int, reserveTop: Boolean, cross: Boolean, reserveEnd: Boolean = false,
): ClosedFloatingPointRange<Float> {
    val end = if (reserveEnd) minOf(54.dp.toPx(), length * .45f) else minOf(if (cross) 34.dp.toPx() else 16.dp.toPx(), length * .24f)
    val start = if (reserveTop) minOf(54.dp.toPx(), length * .54f) else end
    val travel = (length - start - end).coerceAtLeast(0f)
    val inset = (travel * (1f - percent.coerceIn(25, 100) / 100f) / 2f)
        .coerceAtMost(((travel - 24.dp.toPx()) / 2).coerceAtLeast(0f))
    return start + inset..length - end - inset
}

@Composable
internal fun EdgePreview(edges: ScrollEdges, style: EdgeAppearance) {
    val ink = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val hint = androidx.compose.ui.res.stringResource(R.string.edge_try)
    var active by remember(edges, style) { mutableStateOf<Boolean?>(null) }
    var position by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 460.dp).fillMaxWidth().aspectRatio(16f / 9f)
            .testTag("edge_preview").clip(MaterialTheme.shapes.large).background(surface)
            .pointerInput(edges, style) {
                // Only touches starting on a live rail belong to the preview. Keep page scroll everywhere else.
                awaitEachGesture {
                    val down = awaitFirstDown(false, PointerEventPass.Initial)
                    val point = down.position
                    val both = edges == ScrollEdges.BOTH
                    val vertical = edges.vertical &&
                        (if (style.right) size.width - point.x else point.x) in 0f..32.dp.toPx() &&
                        point.y in railRange(size.height.toFloat(), style.verticalPercent, false, both)
                    val horizontal = edges.horizontal &&
                        (if (style.top) point.y else size.height - point.y) in 0f..32.dp.toPx() &&
                        point.x in railRange(size.width.toFloat(), style.horizontalPercent, false, both)
                    if (!horizontal && !vertical) return@awaitEachGesture
                    down.consume()
                    active = vertical
                    position = if (vertical) point.y else point.x
                    try {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            position = if (vertical) change.position.y else change.position.x
                        }
                    } finally { active = null }
                }
            }, contentAlignment = Alignment.Center) {
            Text(hint, Modifier.padding(horizontal = 40.dp, vertical = 32.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                fun drawAxis(vertical: Boolean, length: Float, percent: Int) {
                    val range = railRange(length, percent, false, edges == ScrollEdges.BOTH)
                    val inset = 18.dp.toPx()
                    fun point(v: Float) = if (vertical) Offset(if (style.right) size.width - inset else inset, v)
                        else Offset(v, if (style.top) inset else size.height - inset)
                    val start = point(range.start)
                    val end = point(range.endInclusive)
                    val brush = Brush.linearGradient(listOf(ink.copy(alpha = 0f), ink, ink.copy(alpha = 0f)), start, end)
                    indicator(start, end, brush, ink, (if (active == vertical) 4.dp else 2.dp).toPx(), style.style)
                    if (active == vertical) {
                        val cursor = point(position.coerceIn(range))
                        drawCircle(ink.copy(alpha = .16f), 14.dp.toPx(), cursor)
                        drawCircle(ink, 5.dp.toPx(), cursor)
                    }
                }
                if (edges.vertical) drawAxis(true, size.height, style.verticalPercent)
                if (edges.horizontal) drawAxis(false, size.width, style.horizontalPercent)
            }
        }
    }
}

@Composable
internal fun RailLengths(edges: ScrollEdges, style: EdgeAppearance, save: (EdgeAppearance) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(androidx.compose.ui.res.stringResource(R.string.rail_length), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        @Composable fun axis(title: Int, value: Int, tag: String, update: (Int) -> Unit) {
            val label = androidx.compose.ui.res.stringResource(title)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("$value%", style = MaterialTheme.typography.labelLarge)
            }
            Slider(value.toFloat(), { update(it.roundToInt()) }, modifier = Modifier.testTag(tag)
                .semantics { contentDescription = label }, valueRange = 25f..100f, steps = 14)
        }
        if (edges.vertical) axis(R.string.edge_vertical, style.verticalPercent, "vertical_length") {
            save(style.copy(verticalPercent = it))
        }
        if (edges.horizontal) axis(R.string.edge_horizontal, style.horizontalPercent, "horizontal_length") {
            save(style.copy(horizontalPercent = it))
        }
    }
}

@Composable
internal fun TouchGestureLayer(
    btManager: BluetoothKeyboardManager,
    sensitivity: Float,
    scrollSensitivity: Float,
    buttonMode: TrackpadButtonMode,
    triggerVibration: (Long) -> Unit,
    showNumpadLed: Boolean,
    padCorner: androidx.compose.ui.unit.Dp = 10.dp,
    neutral: Boolean = false,
    edges: ScrollEdges = rememberScrollEdges(),
    appearance: EdgeAppearance = rememberEdgeAppearance(),
    toolbarNumbers: Boolean = false,
    buttonHeight: androidx.compose.ui.unit.Dp = 52.dp,
    returnButton: Boolean = false,
    hasSettings: Boolean = true,
    modifiers: PadModifiers? = null,
    leftRail: PadRail = PadRail(),
    rightRail: PadRail = PadRail(),
    sendPadKey: (Int, Boolean) -> Unit = btManager::sendKey,
    zoom: (Byte) -> Unit = btManager::zoomByWheel,
    sendPan: (Byte) -> Unit = btManager::sendHorizontalScroll,
    sendMouse: (Byte, Byte, Byte, Byte) -> Unit = btManager::sendMouseReport,
) {
    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("app_prefs", 0)
    var layout by remember(prefs) { mutableStateOf(NumpadInput.hostLayout(prefs)) }
    var accelerate by remember(prefs) { mutableStateOf(prefs.getBoolean("touchpad_acceleration", false)) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { source, key ->
            if (key == null || key == HOST_LAYOUT_PREFERENCE || key == KEYBOARD_CHARACTER_LAYOUT_PREFERENCE) {
                layout = NumpadInput.hostLayout(source)
            }
            if (key == null || key == "touchpad_acceleration") {
                accelerate = source.getBoolean("touchpad_acceleration", false)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    // Tracking points and states for reliable swipe gesture translation
    var lastActivePointerId by remember { mutableStateOf<PointerId?>(null) }
    var accumulatedX by remember { mutableFloatStateOf(0f) }
    var accumulatedY by remember { mutableFloatStateOf(0f) }
    var lastPointX by remember { mutableFloatStateOf(0f) }
    var lastPointY by remember { mutableFloatStateOf(0f) }

    // Tap tracking
    val pointerDownInfo = remember { mutableMapOf<PointerId, Pair<Long, Offset>>() }
    var activeHorizontal by remember { mutableStateOf<Boolean?>(null) }
    var buttonGesture by remember { mutableStateOf(false) }
    var maxPointersInTap by remember { mutableIntStateOf(0) }
    val gestureScope = rememberCoroutineScope()
    val currentVibration by rememberUpdatedState(triggerVibration)
    var localKeypad by rememberSaveable { mutableStateOf(false) }
    val keypad = if (toolbarNumbers || showNumpadLed) showNumpadLed else localKeypad
    val topRailOffset = if (returnButton && appearance.top) 48.dp else 0.dp
    val cells = remember { mutableMapOf<String, androidx.compose.ui.layout.LayoutCoordinates>() }
    val keyAction by rememberUpdatedState(sendPadKey)
    val lit = remember(keypad) { mutableStateOf<String?>(null) }
    val pulse = remember(keypad, gestureScope) {
        var clear: kotlinx.coroutines.Job? = null
        fun feedback(label: String?) {
            clear?.cancel()
            if (label == null) {
                clear = gestureScope.launch { kotlinx.coroutines.delay(100); lit.value = null }
            } else {
                lit.value = label
                currentVibration(12)
            }
        }
        ::feedback
    }
    var highlight by remember { mutableStateOf(prefs.getBoolean("pad_highlight", true)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(prefs) {
        highlight = prefs.getBoolean("pad_highlight", true)
        onPauseOrDispose {}
    }
    val tapDrag = remember(btManager, sensitivity, scrollSensitivity, buttonMode, keypad, modifiers) {
        TouchpadTapDragGesture(gestureScope,
            sendButton = {
                if (it.toInt() != 0) modifiers?.begin()
                sendMouse(it, 0, 0, 0)
                if (it.toInt() == 0) modifiers?.finish()
            },
            vibrate = { currentVibration(it) })
    }

    // Visual pointer (touchpad thumb) tracking states
    var isTouchActive by remember { mutableStateOf(false) }
    var activeTouchPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var touchCount by remember { mutableIntStateOf(0) }
    var activeMouseButton by remember { mutableStateOf<Byte>(0) }
    val buttons = buttonMode.buttonMasks
    val leftKeys = leftRail.width > 0.dp
    val rightKeys = rightRail.width > 0.dp
    val padContent = Modifier.fillMaxSize().absolutePadding(left = leftRail.width, right = rightRail.width)
    val buttonSpace = if (buttons.isEmpty()) 0.dp else buttonHeight + PadInset * 2
    val hitBoxes = remember(buttons) { mutableMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    val origin = remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }

    DisposableEffect(btManager, tapDrag) {
        onDispose {
            tapDrag.cancel()
            // Pointer cancellation (mode change, rotation, backgrounding) must never strand a host button down.
            sendMouse(0, 0, 0, 0)
        }
    }

    val thumbActiveAlpha by animateFloatAsState(
        targetValue = if (isTouchActive) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "thumbAlpha"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (touchCount >= 2) 0.78f else (if (isTouchActive) 0.88f else 1.0f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "thumbScale"
    )

    val uiResources = androidx.compose.ui.platform.LocalResources.current
    fun clickButton(mask: Byte): Boolean {
        if (isTouchActive || btManager.inputEpoch() == null) return false
        modifiers?.begin()
        sendMouse(mask, 0, 0, 0)
        sendMouse(0, 0, 0, 0)
        modifiers?.finish()
        return true
    }
    fun wheelAction(label: Int, amount: Byte, horizontal: Boolean = false) = CustomAccessibilityAction(
        uiResources.getString(R.string.scroll_rail) + " " + uiResources.getString(label)
    ) {
        if (isTouchActive || activeHorizontal != null || activeMouseButton.toInt() != 0 || btManager.inputEpoch() == null) false
        else {
            modifiers?.begin()
            if (horizontal) sendPan(amount) else sendMouse(0, 0, 0, amount)
            modifiers?.finish()
            true
        }
    }
    fun moveAction(label: Int, dx: Byte, dy: Byte) = CustomAccessibilityAction(uiResources.getString(label)) {
        if (isTouchActive || btManager.inputEpoch() == null) false else {
            sendMouse(0, dx, dy, 0)
            true
        }
    }
    Box(Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (keypad) Modifier else Modifier.semantics {
                contentDescription = uiResources.getString(R.string.ui_touchpad_mode)
                onClick(label = uiResources.getString(R.string.ui_left_mouse_button)) { clickButton(1) }
                customActions = listOfNotNull(
                    CustomAccessibilityAction(uiResources.getString(R.string.ui_right_mouse_button)) { clickButton(2) },
                    wheelAction(R.string.ui_up, 3), wheelAction(R.string.ui_down, -3),
                    if (edges.horizontal) wheelAction(R.string.ui_left, -3, true) else null,
                    if (edges.horizontal) wheelAction(R.string.ui_right, 3, true) else null,
                    moveAction(R.string.ui_left, -16, 0), moveAction(R.string.ui_right, 16, 0),
                    moveAction(R.string.ui_up, 0, -16), moveAction(R.string.ui_down, 0, 16),
                )
            })
            .onGloballyPositioned { origin.value = it }
            .pointerInput(sensitivity, scrollSensitivity, buttonMode, keypad, edges, appearance, accelerate, layout.id, modifiers, topRailOffset, buttonSpace, leftRail, rightRail) {
                val candidate = PadKeyGesture(gestureScope, viewConfiguration.longPressTimeoutMillis,
                    { code, down -> keyAction(code, down) }, pulse)
                val pair = PadPairGesture(density)
                var suppressTap = false
                val held = mutableMapOf<PointerId, Int>()
                var railOwner: PointerId? = null
                var wheelRemainder = 0f
                var railPosition = 0f
                var horizontal = false
                val tapSlopPx = TouchpadGesturePolicy.TAP_SLOP_DP.dp.toPx()
                try {
                awaitPointerEventScope {
                    while (true) {
                        // Read physical presses before Button's tap recognizer. Accessibility and
                        // keyboard activation still use onClick. A held pointer owns its button
                        // until lift even if it slides away or a second finger moves the cursor.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        // Only a fresh first contact can claim the rail. Keep that ownership
                        // until all fingers lift, even when the thumb moves outside the strip.
                        if (railOwner == null && !isTouchActive && held.isEmpty()) {
                            val down = event.changes.singleOrNull()
                            val innerWidth = size.width - leftRail.width.roundToPx() - rightRail.width.roundToPx()
                            if (down != null && down.changedToDown() && innerWidth >= 180.dp.toPx()) {
                                val area = size.height - buttonSpace.toPx()
                                val point = down.position.copy(x = down.position.x - leftRail.width.roundToPx())
                                val verticalHit = edges.vertical && area >= 80.dp.toPx() &&
                                    (if (appearance.right) innerWidth - point.x else point.x) in 0f..32.dp.toPx() && point.y in railRange(area, appearance.verticalPercent, !toolbarNumbers, edges.horizontal)
                                val horizontalHit = edges.horizontal && area >= 80.dp.toPx() &&
                                    (if (appearance.top) point.y - topRailOffset.toPx() else area - point.y) in 0f..32.dp.toPx() &&
                                    point.x in railRange(innerWidth.toFloat(), appearance.horizontalPercent, !toolbarNumbers && appearance.top, edges.vertical, reserveEnd = hasSettings && !toolbarNumbers && appearance.top)
                                if (verticalHit || horizontalHit) {
                                    tapDrag.cancel()
                                    horizontal = horizontalHit
                                    railOwner = down.id
                                    wheelRemainder = 0f
                                    railPosition = if (horizontal) down.position.x else point.y
                                }
                            }
                        }
                        if (railOwner != null) {
                            val owner = event.changes.firstOrNull { it.id == railOwner }
                            if (owner != null) {
                                val position = if (horizontal) owner.position.x else owner.position.y
                                wheelRemainder += (position - railPosition) * scrollSensitivity / 9.dp.toPx()
                                railPosition = position
                                val ticks = wheelRemainder.toInt().coerceIn(-127, 127)
                                if (ticks != 0) {
                                    modifiers?.begin()
                                    if (horizontal) sendPan(ticks.toByte()) else sendMouse(0, 0, 0, ticks.toByte())
                                    wheelRemainder -= ticks
                                }
                            }
                            activeHorizontal = horizontal.takeIf { owner?.pressed == true }
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) { railOwner = null; modifiers?.finish() }
                            continue
                        }
                        val changes = if (buttons.isEmpty()) event.changes else event.changes.filterNot { change ->
                            if (change.changedToDown()) {
                                val point = change.position + (origin.value?.positionInRoot() ?: Offset.Zero)
                                hitBoxes.entries.firstOrNull { point in it.value }?.let {
                                    tapDrag.cancel()
                                    held[change.id] = it.key
                                    buttonGesture = true
                                }
                            }
                            if (change.id !in held) return@filterNot false
                            change.consume()
                            if (!change.pressed) held.remove(change.id)
                            val mask = held.values.fold(0) { bits, bit -> bits or bit }.toByte()
                            if (mask != activeMouseButton) {
                                activeMouseButton = mask
                                if (mask.toInt() != 0) modifiers?.begin()
                                sendMouse(mask, 0, 0, 0)
                                if (mask.toInt() == 0) modifiers?.finish()
                                currentVibration(if (change.pressed) 25 else 15)
                            }
                            true
                        }

                        if (keypad) {
                            val change = changes.singleOrNull()
                            if (change == null || buttonGesture || maxPointersInTap > 1) {
                                candidate.cancel()
                            } else if (change.changedToDown()) {
                                val point = change.position + (origin.value?.positionInRoot() ?: Offset.Zero)
                                val label = cells.entries.firstOrNull { (_, cell) ->
                                    cell.isAttached && point in cell.boundsInRoot()
                                }?.key
                                if (label != null) candidate.begin(change.position, label, NumpadInput.keysFor(label, layout))
                            } else if (candidate.pending) {
                                if (candidate.moved(change.position, viewConfiguration.touchSlop)) {
                                    candidate.cancel()
                                    suppressTap = true
                                } else if (!change.pressed) {
                                    if (change.changedToUp()) candidate.commit() else candidate.cancel()
                                }
                            }
                        }

                        // Determine active pointers
                        val pressedChanges = changes.filter { it.pressed }
                        val downCount = pressedChanges.size
                        touchCount = downCount
                        isTouchActive = downCount > 0
                        if (highlight && downCount > 0) activeTouchPoints = pressedChanges.map { it.position }
                        if (downCount > maxPointersInTap) {
                            maxPointersInTap = downCount
                        }

                        // 1. Process Down Events for Taps
                        changes.forEach { change ->
                            if (change.pressed && !change.previousPressed) {
                                pointerDownInfo[change.id] = change.uptimeMillis to change.position
                                
                                if (!keypad && pointerDownInfo.size == 1 && !buttonGesture) {
                                    tapDrag.down(change.uptimeMillis, change.position.x, change.position.y)
                                } else {
                                    tapDrag.cancel()
                                }
                            }
                        }

                        if (downCount != 2) pair.reset()
                        if (downCount == 1) {
                            val pointer = pressedChanges.first()
                            
                            if (candidate.pending || lastActivePointerId != pointer.id || !pointer.previousPressed) {
                                lastActivePointerId = pointer.id
                                accumulatedX = 0f
                                accumulatedY = 0f
                                lastPointX = pointer.position.x
                                lastPointY = pointer.position.y
                            } else {
                                val dx = pointer.position.x - lastPointX
                                val dy = pointer.position.y - lastPointY
                                val gain = if (accelerate) pointerGain(sensitivity,
                                    kotlin.math.sqrt(dx * dx + dy * dy) / density,
                                    pointer.uptimeMillis - pointer.previousUptimeMillis) else sensitivity
                                accumulatedX += dx * gain
                                accumulatedY += dy * gain

                                // Compose delivers frame-batched motion. A second 10 ms
                                // gate skips frames at 120 Hz. Keep only subpixel residue.
                                val sendX = accumulatedX.roundToInt()
                                val sendY = accumulatedY.roundToInt()
                                if (sendX != 0 || sendY != 0) {
                                    val mask = if (tapDrag.move()) 1.toByte() else activeMouseButton
                                    sendTouchpadDelta(mask, sendX, sendY, sendMouse)
                                    accumulatedX -= sendX
                                    accumulatedY -= sendY
                                }
                                lastPointX = pointer.position.x
                                lastPointY = pointer.position.y
                            }

                        } else if (downCount == 2) {
                            // Rebase the remaining finger after a two-finger scroll.
                            lastActivePointerId = null
                            accumulatedX = 0f
                            accumulatedY = 0f
                            val result = pair.update(pressedChanges[0].position, pressedChanges[1].position, scrollSensitivity)
                            if (pair.claimed) suppressTap = true
                            if (result.scroll != 0 || result.pan != 0) modifiers?.begin()
                            if (result.zoom != 0) {
                                zoom(result.zoom.toByte())
                                currentVibration(9)
                            } else if (result.scroll != 0) {
                                sendMouse(activeMouseButton, 0, 0, result.scroll.toByte())
                            } else if (result.pan != 0) sendPan(result.pan.toByte())

                        } else {
                            lastActivePointerId = null
                            
                            val sendX = accumulatedX.roundToInt().coerceIn(-127, 127)
                            val sendY = accumulatedY.roundToInt().coerceIn(-127, 127)
                            if (sendX != 0 || sendY != 0) {
                                // Flushing a sub-frame remainder on lift cannot start a drag.
                                if (tapDrag.dragging) {
                                    sendMouse(1, sendX.toByte(), sendY.toByte(), 0)
                                } else {
                                    sendMouse(activeMouseButton, sendX.toByte(), sendY.toByte(), 0)
                                }
                            }

                            accumulatedX = 0f
                            accumulatedY = 0f
                        }

                        // A quick loop can end at its starting point. Once any finger
                        // leaves tap slop, the whole gesture stays a movement until lift.
                        if (!suppressTap) suppressTap = changes.any { change ->
                            val start = pointerDownInfo[change.id]?.second ?: return@any false
                            (change.position - start).getDistanceSquared() > tapSlopPx * tapSlopPx
                        }

                        // 3. Process Up Events for Taps (Clicks)
                        changes.forEach { change ->
                            if (change.changedToUp()) {
                                val downInfo = pointerDownInfo.remove(change.id)
                                if (tapDrag.release()) {
                                    activeMouseButton = 0
                                } else if (downInfo != null) {
                                    val duration = change.uptimeMillis - downInfo.first
                                    val dx = change.position.x - downInfo.second.x
                                    val dy = change.position.y - downInfo.second.y
                                    val distanceSq = dx * dx + dy * dy

                                    if (TouchpadGesturePolicy.isTap(
                                        durationMillis = duration,
                                        distanceSquaredPx = distanceSq,
                                        tapSlopPx = tapSlopPx,
                                    )) {
                                        if (downCount == 0 && !buttonGesture && !suppressTap && (!keypad || maxPointersInTap > 1)) {
                                            suppressTap = true // One click even on simultaneous releases.
                                            triggerVibration(20)

                                            val clickButton = if (maxPointersInTap >= 3) 4 else if (maxPointersInTap == 2) 2 else 1

                                            if (clickButton == 1) {
                                                // Match main: defer the click so tap-then-drag holds a
                                                // single press instead of starting with a double-click.
                                                tapDrag.queueClick(change.uptimeMillis, change.position.x, change.position.y)
                                            } else {
                                                // Multi-finger click (Right/Middle click): send immediately
                                                modifiers?.begin()
                                                sendMouse(clickButton.toByte(), 0, 0, 0)
                                                sendMouse(0, 0, 0, 0)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (downCount == 0 && held.isEmpty()) {
                            modifiers?.finish()
                            suppressTap = false
                            maxPointersInTap = 0
                            buttonGesture = false
                        }
                    }
                }
                } finally {
                    candidate.cancel()
                    // A cancelled pointer handler may remain composed (for example after
                    // changing sensitivity). Never leave a delayed click or held button behind.
                    tapDrag.cancel()
                    sendMouse(0, 0, 0, 0)
                    modifiers?.finish()
                    activeMouseButton = 0
                    pointerDownInfo.clear()
                    activeHorizontal = null
                    lastActivePointerId = null
                    buttonGesture = false
                    maxPointersInTap = 0
                    accumulatedX = 0f
                    accumulatedY = 0f
                    isTouchActive = false
                    touchCount = 0
                    activeTouchPoints = emptyList()
                }
            }
    ) {
        val restingColors = if (neutral) ButtonDefaults.buttonColors(containerColor = PadButtonFill)
            else ButtonDefaults.filledTonalButtonColors()
        val pressedColors = if (neutral) ButtonDefaults.buttonColors(containerColor = PadButtonDown)
            else ButtonDefaults.buttonColors()
        if (edges != ScrollEdges.OFF) {
            val verticalWidth by animateFloatAsState(if (activeHorizontal == false) 4f else 2f,
                spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium), label = "Vertical edge")
            val horizontalWidth by animateFloatAsState(if (activeHorizontal == true) 4f else 2f,
                spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium), label = "Horizontal edge")
            val ink = if (neutral) Color(0xFFC1C2C6) else restingColors.contentColor
            val stops = remember(ink) { listOf(0f, .44f, .68f, .44f, 0f).map { ink.copy(alpha = it) } }
            Spacer(padContent.drawWithCache {
                val area = size.height - buttonSpace.toPx()
                if (size.width < 180.dp.toPx() || area < 80.dp.toPx()) return@drawWithCache onDrawBehind {}
                val inset = 18.dp.toPx()
                val railX = if (toolbarNumbers) inset else 24.dp.toPx()
                val x = if (appearance.right) size.width - railX else railX
                val y = if (appearance.top) inset + topRailOffset.toPx() else area - inset
                val v = railRange(area, appearance.verticalPercent, !toolbarNumbers, edges.horizontal)
                val h = railRange(size.width, appearance.horizontalPercent, !toolbarNumbers && appearance.top, edges.vertical, reserveEnd = hasSettings && !toolbarNumbers && appearance.top)
                val top = Offset(x, v.start)
                val bottom = Offset(x, v.endInclusive)
                val left = Offset(h.start, y)
                val right = Offset(h.endInclusive, y)
                val verticalBrush = androidx.compose.ui.graphics.Brush.linearGradient(stops, top, bottom)
                val horizontalBrush = androidx.compose.ui.graphics.Brush.linearGradient(stops, left, right)
                onDrawBehind {
                    if (edges.vertical) indicator(top, bottom, verticalBrush, ink.copy(alpha = .64f), verticalWidth.dp.toPx(), appearance.style)
                    if (edges.horizontal) indicator(left, right, horizontalBrush, ink.copy(alpha = .64f), horizontalWidth.dp.toPx(), appearance.style)
                }
            })
        }
        if (buttons.isNotEmpty()) {
            val inset = PadInset
            val outside = maxOf(PadSeam, padCorner - inset)
            // Mouse buttons have physical left/right positions in every locale.
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().absolutePadding(
                    left = if (leftRail.bottom > 0.dp) leftRail.bottom + GroupGap else inset,
                    right = if (rightRail.bottom > 0.dp) rightRail.bottom + GroupGap else inset,
                    top = inset, bottom = inset).height(buttonHeight),
                horizontalArrangement = Arrangement.Absolute.spacedBy(GroupGap),
            ) {
                for (mask in buttons) {
                    val label = uiResources.getString(when (mask) {
                        1 -> R.string.ui_left_mouse_button
                        2 -> R.string.ui_right_mouse_button
                        else -> R.string.ui_middle_mouse_button
                    })
                    val pressed = activeMouseButton.toInt() and mask != 0
                    val shape = androidx.compose.foundation.shape.AbsoluteRoundedCornerShape(
                        topLeft = PadSeam, topRight = PadSeam,
                        bottomLeft = if (mask == 1 && leftRail.bottom == 0.dp) outside else PadSeam,
                        bottomRight = if (mask == 2 && rightRail.bottom == 0.dp) outside else PadSeam,
                    )
                    Box(Modifier.weight(1f).fillMaxHeight().testTag("mouse_$mask")
                        .onGloballyPositioned { hitBoxes[mask] = it.boundsInRoot() }
                        .clip(shape)
                        .background(if (pressed) pressedColors.containerColor else restingColors.containerColor)
                        .semantics { contentDescription = label }
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { clickButton(mask.toByte()) })
                }
            }
        }
        if (keypad) Box(padContent) { PadNumbers(cells, layout, edges, appearance, buttons.isNotEmpty(), neutral,
            buttonSpace = buttonSpace, hasSettings = hasSettings, lit = lit.value, feedback = pulse,
            embedded = !toolbarNumbers, leftKeys = leftKeys, rightKeys = rightKeys, returnButton = returnButton) { code, down ->
            keyAction(code, down)
        } }
        val glow = if (neutral) Color.White else MaterialTheme.colorScheme.primary
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val opacity = thumbActiveAlpha.coerceIn(0f, 1f)
            if (highlight && opacity > 0f) {
                val radius = 12.dp.toPx() * thumbScale
                activeTouchPoints.forEach { point ->
                    drawCircle(glow, radius, point, alpha = opacity * .10f)
                    drawCircle(glow, radius * .48f, point, alpha = opacity * .32f)
                }
            }
        }
    }
    val startRail = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) rightRail else leftRail
    if (!toolbarNumbers) ControlPadToggle(keypad, neutral, Modifier.align(Alignment.TopStart).padding(start = startRail.top)) {
        localKeypad = !localKeypad
        currentVibration(15)
    }

    }
}

internal fun sendTouchpadDelta(mask: Byte, x: Int, y: Int, send: (Byte, Byte, Byte, Byte) -> Unit) {
    // Split long swipes along the same line. Bound work even for an invalid sensor sample.
    val dx = x.coerceIn(-2032, 2032)
    val dy = y.coerceIn(-2032, 2032)
    val count = (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) + 126) / 127
    var previousX = 0
    var previousY = 0
    for (index in 1..count) {
        val nextX = dx * index / count
        val nextY = dy * index / count
        send(mask, (nextX - previousX).toByte(), (nextY - previousY).toByte(), 0)
        previousX = nextX
        previousY = nextY
    }
}
