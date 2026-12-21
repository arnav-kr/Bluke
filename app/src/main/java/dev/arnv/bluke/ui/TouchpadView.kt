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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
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
import dev.arnv.bluke.data.KeyboardThemeRepository
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class TrackpadButtonMode(val displayName: Int) {
    CLICKPAD(R.string.ui_clickpad),
    TWO_BUTTONS(R.string.ui_message_2_button_l_r),
    THREE_BUTTONS(R.string.ui_message_3_button_l_m_r)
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
    var showNumpadLed by rememberSaveable { mutableStateOf(false) }
    var isVibrationEnabled by remember {
        mutableStateOf(sharedPrefs.getBoolean("touchpad_vibration_enabled", true))
    }
    var sensitivity by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("touchpad_sensitivity", 1.5f))
    }
    var scrollSensitivity by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("touchpad_scroll_sensitivity", 1.0f))
    }
    var modifierPosition by remember {
        mutableStateOf(
            TouchpadModifierPosition.fromPreference(
                sharedPrefs.getString(TOUCHPAD_MODIFIER_POSITION_PREFERENCE, null),
            ),
        )
    }
    val keyboardTheme = remember(context) { KeyboardThemeRepository(context).selectedTheme() }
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

    // Capture standard top-row numeric inputs for keyboard emulation
    val simulateKeyPress = { keyCode: Int, isPress: Boolean ->
        run {
            if (isPress) {
                triggerVibration(15)
                btManager.sendKey(keyCode, true)
            } else {
                btManager.sendKey(keyCode, false)
            }
        }
        Unit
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
                    ControlHint(uiResources.getString(R.string.ui_next_input_mode), hoverOnly = true) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .combinedClickable(
                                    onClickLabel = uiResources.getString(R.string.ui_next_input_mode),
                                    onLongClickLabel = uiResources.getString(R.string.ui_configure_input_mode_cycle),
                                    onClick = {
                                        val enabledModes = sharedPrefs.enabledInputModes().map(InputMode::id)
                                        val currentIndexInEnabled = enabledModes.indexOf(launchMode)
                                        val nextIndex = (currentIndexInEnabled + 1) % enabledModes.size
                                        val nextMode = enabledModes[nextIndex]
                                        onModeChange(nextMode)
                                        triggerVibration(25)
                                    },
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
                                text = uiResources.getString(R.string.ui_touchpad_mode),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Connection status
                    val connectedDevNow by btManager.connectedDevice.collectAsState()
                    val isConnected = connectedDevNow != null
                    val deviceName = (connectedDevNow ?: btManager.getReconnectTarget())?.name ?: uiResources.getString(R.string.ui_no_host)
                    val statusLedColor = if (isConnected) Color(0xFF39FF14) else Color(0xFFFF9800)
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusLedColor)
                    )
                    Text(
                        text = deviceName,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif
                    )
                }

                ReconnectHostButton(btManager, iconOnly = true)

                // Right side configurations: Trackpad Button layout, Numpad LED toggle, Case Color, Sensitivity, Vibration haptics
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ToolbarGap)
                ) {
                    ControlHint(uiResources.getString(R.string.ui_modifier_key_position)) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .clickable {
                                    modifierPosition = modifierPosition.next()
                                    sharedPrefs.edit {
                                        putString(
                                            TOUCHPAD_MODIFIER_POSITION_PREFERENCE,
                                            modifierPosition.preferenceValue,
                                        )
                                    }
                                    triggerVibration(15)
                                }
                                .padding(horizontal = ToolbarPillInset)
                                .testTag("touchpad_modifier_position"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Default.Keyboard, uiResources.getString(R.string.ui_modifier_key_position), tint = Color.White, modifier = Modifier.size(ToolbarIconSize))
                            Text(
                                uiResources.getString(modifierPosition.displayName),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    ControlHint(uiResources.getString(R.string.ui_numpad)) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .clickable {
                                    showNumpadLed = !showNumpadLed
                                    triggerVibration(30)
                                }
                                .padding(horizontal = ToolbarPillInset)
                                .testTag("led_numpad_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (showNumpadLed) {
                                Icon(
                                    imageVector = Icons.Default.Dialpad,
                                    contentDescription = uiResources.getString(R.string.ui_led_pad),
                                    tint = Color.White,
                                    modifier = Modifier.size(ToolbarIconSize)
                                )
                            } else {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_dialpad_off),
                                    contentDescription = uiResources.getString(R.string.ui_led_pad),
                                    tint = Color.White,
                                    modifier = Modifier.size(ToolbarIconSize)
                                )
                            }
                            Text(
                                text = uiResources.getString(R.string.ui_numpad),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Button Partition Mode selector
                    ControlHint(uiResources.getString(R.string.ui_button_mode)) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .clickable {
                                    val values = TrackpadButtonMode.entries
                                    val nextMode = values[(buttonMode.ordinal + 1) % values.size]
                                    buttonMode = nextMode
                                    sharedPrefs.edit { putInt("touchpad_click_layout", nextMode.ordinal) }
                                    triggerVibration(15)
                                }
                                .padding(horizontal = ToolbarPillInset),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mouse,
                                contentDescription = uiResources.getString(R.string.ui_button_mode),
                                tint = Color.White,
                                modifier = Modifier.size(ToolbarIconSize)
                            )
                            Text(
                                text = uiResources.getString(buttonMode.displayName),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Mouse Sensitivity pill rotation (1.0x, 1.5x, 2.0x, 2.5x)
                    ControlHint(uiResources.getString(R.string.ui_sensitivity)) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .clickable {
                                    val currentSens = nextTouchpadSpeed(sensitivity)
                                    sensitivity = currentSens
                                    sharedPrefs.edit { putFloat("touchpad_sensitivity", currentSens) }
                                    triggerVibration(15)
                                }
                                .padding(horizontal = ToolbarPillInset),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = uiResources.getString(R.string.ui_sensitivity),
                                tint = Color.White,
                                modifier = Modifier.size(ToolbarIconSize)
                            )
                            Text(
                                text = "${sensitivity}x",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Scroll Speed pill rotation (1.0x, 1.5x, 2.0x, 2.5x)
                    ControlHint(uiResources.getString(R.string.ui_scroll_speed_title)) {
                        Row(
                            modifier = Modifier
                                .toolbarSurface()
                                .clickable {
                                    val currentScroll = nextTouchpadSpeed(scrollSensitivity)
                                    scrollSensitivity = currentScroll
                                    sharedPrefs.edit { putFloat("touchpad_scroll_sensitivity", currentScroll) }
                                    triggerVibration(15)
                                }
                                .padding(horizontal = ToolbarPillInset),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardDoubleArrowUp,
                                contentDescription = uiResources.getString(R.string.ui_scroll_speed_title),
                                tint = Color.White,
                                modifier = Modifier.size(ToolbarIconSize)
                            )
                            Text(
                                text = "${scrollSensitivity}x",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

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
                }
            }

            // 2. Large Glass-like Centered Touchpad Surface
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (modifierPosition == TouchpadModifierPosition.LEFT) {
                    TouchpadModifierRail(
                        modifier = Modifier.width(72.dp).fillMaxHeight(),
                        rightHandKeys = false,
                        theme = keyboardTheme,
                        btManager = btManager,
                        triggerVibration = triggerVibration,
                    )
                }

                // Glass panel plate backing container with high-end polished styling
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .shadow(
                            elevation = 4.dp,
                            shape = RoundedCornerShape(10.dp),
                            spotColor = Color.Black.copy(alpha = 0.5f),
                            ambientColor = Color.Black
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1E1E1E))
                        .border(1.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                        .testTag("glass_touch_surface")
                ) {
                    
                    // Gesture and move touch capture layer
                    TouchGestureLayer(
                        btManager = btManager,
                        sensitivity = sensitivity,
                        scrollSensitivity = scrollSensitivity,
                        buttonMode = buttonMode,
                        triggerVibration = triggerVibration,
                        showNumpadLed = showNumpadLed,
                        neutral = true,
                    )

                    // Asus-Style backlit LED number keyboard overlay (absolutely drawn over the trackpad background area)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showNumpadLed,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .padding(12.dp)
                            ) {
                                NumpadLedGrid(onKeyPress = simulateKeyPress, layout = HostLayouts.byId(sharedPrefs.getString(HOST_LAYOUT_PREFERENCE, null)))
                            }
                    }
                }

                if (modifierPosition == TouchpadModifierPosition.RIGHT) {
                    TouchpadModifierRail(
                        modifier = Modifier.width(72.dp).fillMaxHeight(),
                        rightHandKeys = true,
                        theme = keyboardTheme,
                        btManager = btManager,
                        triggerVibration = triggerVibration,
                    )
                }
            }
        }
    }
}

@Composable
private fun TouchpadModifierRail(
    modifier: Modifier,
    rightHandKeys: Boolean,
    theme: KeyboardThemeDefinition,
    btManager: BluetoothKeyboardManager,
    triggerVibration: (Long) -> Unit,
) {
    val keys = if (rightHandKeys) {
        listOf("Ctrl" to 0xE4, "Shift" to 0xE5, "Alt" to 0xE6, "Meta" to 0xE7)
    } else {
        listOf("Ctrl" to 0xE0, "Shift" to 0xE1, "Alt" to 0xE2, "Meta" to 0xE3)
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        keys.forEach { (label, keyCode) ->
            MechanicalModifierKey(
                label = label,
                keyCode = keyCode,
                style = if (label == "Meta") theme.accentStyle else theme.modifierStyle,
                btManager = btManager,
                triggerVibration = triggerVibration,
            )
        }
    }
}

@Composable
private fun MechanicalModifierKey(
    label: String,
    keyCode: Int,
    style: KeyboardKeyStyle,
    btManager: BluetoothKeyboardManager,
    triggerVibration: (Long) -> Unit,
) {
    var isPressed by remember { mutableStateOf(false) }
    DisposableEffect(btManager, keyCode) {
        onDispose {
            if (isPressed) btManager.sendKey(keyCode, false)
        }
    }
    KeyCap(
        legend = label,
        shiftedLegend = "",
        width = 68.dp,
        height = 68.dp,
        isPressed = isPressed,
        keyBgColor = Color(style.backgroundArgb),
        legendColor = Color(style.legendArgb),
        legendScale = style.legendScale,
        baseUnitWidth = 68.dp,
        modifier = Modifier.semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = label
            selected = isPressed
            onClick {
                if (isPressed) false else {
                    btManager.sendKey(keyCode, true)
                    btManager.sendKey(keyCode, false)
                    true
                }
            }
        }.pointerInput(keyCode) {
            detectTapGestures(
                onPress = {
                    isPressed = true
                    triggerVibration(12)
                    btManager.sendKey(keyCode, true)
                    try {
                        tryAwaitRelease()
                    } finally {
                        btManager.sendKey(keyCode, false)
                        isPressed = false
                    }
                },
            )
        },
    )
}

internal fun numpadStrokes(label: String, layout: HostLayouts.HostLayout): List<Pair<Int, Boolean>> {
    val usage = when (label) {
        "Num" -> 0x53
        "/" -> 0x54
        "*" -> 0x55
        "-" -> 0x56
        "+" -> 0x57
        "Enter" -> 0x58
        "0" -> 0x62
        "." -> 0x63
        "⌫" -> 0x2A
        "%", "=" -> return HidCharMap.translate(label, layout).events.map { it.keyCode to it.isPress }
        else -> 0x58 + label.toInt().also { require(it in 1..9) }
    }
    return listOf(usage to true, usage to false)
}

@Composable
fun NumpadLedGrid(onKeyPress: (Int, Boolean) -> Unit, layout: HostLayouts.HostLayout) {
    fun tap(label: String) {
        numpadStrokes(label, layout).forEach { (key, pressed) -> onKeyPress(key, pressed) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 8.dp)
        ) {
            val cols = listOf(
                listOf("7", "4", "1", "0"),
                listOf("8", "5", "2", "."),
                listOf("9", "6", "3", "%"),
                listOf("/", "*", "-", "+")
            )
            
            cols.forEach { col ->
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    col.forEach { char ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { tap(char) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = char,
                                color = Color(0xFFD0D0D0),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif
                            )
                        }
                    }
                }
            }
            
            // 5th Column (Backspace, Enter, =)
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val keys5th = listOf(
                    "Num" to 1f,
                    "⌫" to 1f,
                    "Enter" to 1f,
                    "=" to 1f
                )
                keys5th.forEach { (char, weight) ->
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxWidth()
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { tap(char) },
                        contentAlignment = Alignment.Center
                    ) { 
                        Text(
                            text = char,
                            color = Color(0xFFD0D0D0),
                            fontSize = if (char == "Enter") 12.sp else 16.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                }
            }
        }

        val lineColor = Color(0xFFD0D0D0).copy(alpha = 0.15f)
        // Draw intersecting background lines (grid)
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 8.dp)
        ) {
            val strokeParams = 1.dp.toPx()
            
            // 4 vertical lines (1/5, 2/5, 3/5, 4/5)
            for (i in 1..4) {
                val x = size.width * (i / 5f)
                drawLine(
                    color = lineColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = strokeParams
                )
            }
            // 3 horizontal lines (1/4, 2/4, 3/4)
            for (i in 1..3) {
                val y = size.height * (i / 4f)
                val endX = size.width
                drawLine(
                    color = lineColor,
                    start = Offset(0f, y),
                    end = Offset(endX, y),
                    strokeWidth = strokeParams
                )
            }
        }
    }
}

@Composable
fun TouchGestureLayer(
    btManager: BluetoothKeyboardManager,
    sensitivity: Float,
    scrollSensitivity: Float,
    buttonMode: TrackpadButtonMode,
    triggerVibration: (Long) -> Unit,
    showNumpadLed: Boolean,
    padCorner: androidx.compose.ui.unit.Dp = 10.dp,
    neutral: Boolean = false,
    sendMouse: (Byte, Byte, Byte, Byte) -> Unit = btManager::sendMouseReport,
) {
    // Tracking points and states for reliable swipe gesture translation
    var lastActivePointerId by remember { mutableStateOf<PointerId?>(null) }
    var accumulatedX by remember { mutableFloatStateOf(0f) }
    var accumulatedY by remember { mutableFloatStateOf(0f) }
    var lastPointX by remember { mutableFloatStateOf(0f) }
    var lastPointY by remember { mutableFloatStateOf(0f) }

    // Multi-touch tracking
    var isTwoFingerActive by remember { mutableStateOf(false) }
    var lastTwoFingerY by remember { mutableFloatStateOf(0f) }
    var accumulatedScrollY by remember { mutableFloatStateOf(0f) }

    // Tap tracking
    val pointerDownInfo = remember { mutableMapOf<PointerId, Pair<Long, Offset>>() }
    var scrollFinger by remember { mutableStateOf<Float?>(null) }
    var buttonGesture by remember { mutableStateOf(false) }
    var maxPointersInTap by remember { mutableIntStateOf(0) }
    val gestureScope = rememberCoroutineScope()
    val currentVibration by rememberUpdatedState(triggerVibration)
    val tapDrag = remember(btManager, sensitivity, scrollSensitivity, buttonMode, showNumpadLed) {
        TouchpadTapDragGesture(gestureScope,
            sendButton = { sendMouse(it, 0, 0, 0) },
            vibrate = { currentVibration(it) })
    }

    // Rate limiting to prevent Bluetooth L2CAP packet flooding
    var lastReportTime by remember { mutableLongStateOf(0L) }

    // Visual pointer (touchpad thumb) tracking states
    var isTouchActive by remember { mutableStateOf(false) }
    var activeTouchPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var touchCount by remember { mutableIntStateOf(0) }
    var activeMouseButton by remember { mutableStateOf<Byte>(0) }
    val buttons = remember(buttonMode, showNumpadLed) {
        when {
            showNumpadLed || buttonMode == TrackpadButtonMode.CLICKPAD -> emptyList()
            buttonMode == TrackpadButtonMode.TWO_BUTTONS -> listOf(1, 2)
            else -> listOf(1, 4, 2)
        }
    }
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
        targetValue = if (isTouchActive && !showNumpadLed) 0.85f else 0f,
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
        sendMouse(mask, 0, 0, 0)
        sendMouse(0, 0, 0, 0)
        return true
    }
    fun wheelAction(label: Int, amount: Byte) = CustomAccessibilityAction(
        uiResources.getString(R.string.scroll_rail) + " " + uiResources.getString(label)
    ) {
        if (isTouchActive || scrollFinger != null || activeMouseButton.toInt() != 0 || btManager.inputEpoch() == null) false
        else { sendMouse(0, 0, 0, amount); true }
    }
    fun moveAction(label: Int, dx: Byte, dy: Byte) = CustomAccessibilityAction(uiResources.getString(label)) {
        if (isTouchActive || btManager.inputEpoch() == null) false else {
            sendMouse(0, dx, dy, 0)
            true
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (showNumpadLed) Modifier else Modifier.semantics {
                contentDescription = uiResources.getString(R.string.ui_touchpad_mode)
                onClick(label = uiResources.getString(R.string.ui_left_mouse_button)) { clickButton(1) }
                customActions = listOf(
                    CustomAccessibilityAction(uiResources.getString(R.string.ui_right_mouse_button)) { clickButton(2) },
                    wheelAction(R.string.ui_up, 3), wheelAction(R.string.ui_down, -3),
                    moveAction(R.string.ui_left, -16, 0), moveAction(R.string.ui_right, 16, 0),
                    moveAction(R.string.ui_up, 0, -16), moveAction(R.string.ui_down, 0, 16),
                )
            })
            .onGloballyPositioned { origin.value = it }
            .pointerInput(sensitivity, scrollSensitivity, buttonMode, showNumpadLed) {
                val held = mutableMapOf<PointerId, Int>()
                var railOwner: PointerId? = null
                var wheelRemainder = 0f
                var railY = 0f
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
                        if (railOwner == null && !showNumpadLed && !isTouchActive && held.isEmpty()) {
                            val down = event.changes.singleOrNull()
                            val bottom = size.height - (if (buttons.isEmpty()) 12.dp else 68.dp).toPx()
                            if (down != null && down.changedToDown() && down.position.x in 0f..32.dp.toPx() &&
                                down.position.y in 12.dp.toPx()..bottom && size.width >= 180.dp.toPx()) {
                                tapDrag.cancel()
                                railOwner = down.id
                                wheelRemainder = 0f
                                railY = down.position.y
                            }
                        }
                        if (railOwner != null) {
                            val owner = event.changes.firstOrNull { it.id == railOwner }
                            if (owner != null) {
                                wheelRemainder += (owner.position.y - railY) * scrollSensitivity / 9.dp.toPx()
                                railY = owner.position.y
                                val ticks = wheelRemainder.toInt().coerceIn(-127, 127)
                                if (ticks != 0) {
                                    sendMouse(0, 0, 0, ticks.toByte())
                                    wheelRemainder -= ticks
                                }
                            }
                            scrollFinger = if (owner?.pressed == true) railY else null
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) railOwner = null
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
                                sendMouse(mask, 0, 0, 0)
                                currentVibration(if (change.pressed) 25 else 15)
                            }
                            true
                        }

                        if (showNumpadLed) {
                            isTouchActive = false
                            touchCount = 0
                            continue
                        }

                        // Determine active pointers
                        val pressedChanges = changes.filter { it.pressed }
                        val downCount = pressedChanges.size
                        touchCount = downCount
                        isTouchActive = downCount > 0
                        if (downCount > 0) activeTouchPoints = pressedChanges.map { it.position }
                        if (downCount > maxPointersInTap) {
                            maxPointersInTap = downCount
                        }

                        // 1. Process Down Events for Taps
                        changes.forEach { change ->
                            if (change.pressed && !change.previousPressed) {
                                pointerDownInfo[change.id] = change.uptimeMillis to change.position
                                
                                if (pointerDownInfo.size == 1 && !buttonGesture) {
                                    tapDrag.down(change.uptimeMillis, change.position.x, change.position.y)
                                } else {
                                    tapDrag.cancel()
                                }
                            }
                        }

                        if (downCount == 1) {
                            isTwoFingerActive = false
                            accumulatedScrollY = 0f
                            val pointer = pressedChanges.first()
                            
                            if (lastActivePointerId != pointer.id || !pointer.previousPressed) {
                                lastActivePointerId = pointer.id
                                accumulatedX = 0f
                                accumulatedY = 0f
                                lastPointX = pointer.position.x
                                lastPointY = pointer.position.y
                            } else {
                                accumulatedX += (pointer.position.x - lastPointX) * sensitivity
                                accumulatedY += (pointer.position.y - lastPointY) * sensitivity

                                val now = android.os.SystemClock.uptimeMillis()
                                if (now - lastReportTime >= 10L) {
                                    val sendX = accumulatedX.roundToInt().coerceIn(-127, 127)
                                    val sendY = accumulatedY.roundToInt().coerceIn(-127, 127)

                                    if (sendX != 0 || sendY != 0) {
                                        if (tapDrag.move()) {
                                            sendMouse(1, sendX.toByte(), sendY.toByte(), 0)
                                        } else {
                                            sendMouse(activeMouseButton, sendX.toByte(), sendY.toByte(), 0)
                                        }
                                        accumulatedX -= sendX
                                        accumulatedY -= sendY
                                        lastReportTime = now
                                    }
                                }

                                lastPointX = pointer.position.x
                                lastPointY = pointer.position.y
                            }

                        } else if (downCount == 2) {
                            val pressedList = changes.filter { it.pressed }
                            if (pressedList.size == 2) {
                                val currentYAverage = (pressedList[0].position.y + pressedList[1].position.y) / 2f
                                if (!isTwoFingerActive) {
                                    isTwoFingerActive = true
                                    accumulatedScrollY = 0f
                                    lastTwoFingerY = currentYAverage
                                } else {
                                    accumulatedScrollY += (currentYAverage - lastTwoFingerY) * 0.06f * scrollSensitivity
                                    val now = android.os.SystemClock.uptimeMillis()
                                    if (now - lastReportTime >= 10L) {
                                        val sendScroll = accumulatedScrollY.roundToInt().coerceIn(-127, 127)
                                        if (sendScroll != 0) {
                                            sendMouse(activeMouseButton, 0, 0, sendScroll.toByte())
                                            accumulatedScrollY -= sendScroll
                                            lastReportTime = now
                                        }
                                    }
                                    lastTwoFingerY = currentYAverage
                                }
                            }
                        } else {
                            isTwoFingerActive = false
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
                            val sendScroll = accumulatedScrollY.roundToInt().coerceIn(-127, 127)
                            if (sendScroll != 0) {
                                sendMouse(activeMouseButton, 0, 0, sendScroll.toByte())
                            }
                            accumulatedX = 0f
                            accumulatedY = 0f
                            accumulatedScrollY = 0f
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
                                        if (downCount == 0 && !buttonGesture) {
                                            triggerVibration(20)

                                            val clickButton = if (maxPointersInTap >= 3) 4 else if (maxPointersInTap == 2) 2 else 1

                                            if (clickButton == 1) {
                                                // Match main: defer the click so tap-then-drag holds a
                                                // single press instead of starting with a double-click.
                                                tapDrag.queueClick(change.uptimeMillis, change.position.x, change.position.y)
                                            } else {
                                                // Multi-finger click (Right/Middle click): send immediately
                                                sendMouse(clickButton.toByte(), 0, 0, 0)
                                                sendMouse(0, 0, 0, 0)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (downCount == 0 && held.isEmpty()) {
                            maxPointersInTap = 0
                            buttonGesture = false
                        }
                    }
                }
                } finally {
                    // A cancelled pointer handler may remain composed (for example after
                    // changing sensitivity). Never leave a delayed click or held button behind.
                    tapDrag.cancel()
                    sendMouse(0, 0, 0, 0)
                    activeMouseButton = 0
                    pointerDownInfo.clear()
                    scrollFinger = null
                    lastActivePointerId = null
                    buttonGesture = false
                    maxPointersInTap = 0
                    accumulatedX = 0f
                    accumulatedY = 0f
                    accumulatedScrollY = 0f
                    isTwoFingerActive = false
                    isTouchActive = false
                    touchCount = 0
                    activeTouchPoints = emptyList()
                }
            }
    ) {
        if (!showNumpadLed) {
            val thickness by animateFloatAsState(if (scrollFinger == null) 3f else 9f,
                spring(stiffness = Spring.StiffnessMedium), label = "Scroll rail width")
            val railInk = if (neutral) Color.White else MaterialTheme.colorScheme.onSurface
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val top = 12.dp.toPx()
                val bottom = size.height - (if (buttons.isEmpty()) 12.dp else 68.dp).toPx()
                if (size.width >= 180.dp.toPx() && bottom > top) {
                    val x = 18.dp.toPx()
                    drawLine(railInk.copy(alpha = .32f), Offset(x, top), Offset(x, bottom), 3.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                    val length = minOf(24.dp.toPx(), (bottom - top) / 2)
                    val y = (scrollFinger ?: (top + bottom) / 2).coerceIn(top + length, bottom - length)
                    drawLine(railInk.copy(alpha = if (scrollFinger == null) .54f else .95f),
                        Offset(x, y - length), Offset(x, y + length), thickness.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
        if (buttons.isNotEmpty()) {
            val inset = 6.dp
            val outside = maxOf(GroupJoinRadius, padCorner - inset)
            // Mouse buttons have physical left/right positions in every locale.
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(inset).height(52.dp),
                horizontalArrangement = Arrangement.Absolute.spacedBy(GroupGap),
            ) {
                for (mask in buttons) {
                    val label = uiResources.getString(when (mask) {
                        1 -> R.string.ui_left_mouse_button
                        2 -> R.string.ui_right_mouse_button
                        else -> R.string.ui_middle_mouse_button
                    })
                    val pressed = activeMouseButton.toInt() and mask != 0
                    FilledTonalButton(
                        onClick = { clickButton(mask.toByte()) },
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("mouse_$mask")
                            .onGloballyPositioned { hitBoxes[mask] = it.boundsInRoot() }
                            .semantics { contentDescription = label },
                        contentPadding = PaddingValues(0.dp),
                        shape = androidx.compose.foundation.shape.AbsoluteRoundedCornerShape(
                            topLeft = GroupJoinRadius, topRight = GroupJoinRadius,
                            bottomLeft = if (mask == 1) outside else GroupJoinRadius,
                            bottomRight = if (mask == 2) outside else GroupJoinRadius,
                        ),
                        colors = when {
                            neutral -> ButtonDefaults.buttonColors(
                                containerColor = if (pressed) Color(0xFF868686) else Color(0xFF424242))
                            pressed -> ButtonDefaults.buttonColors()
                            else -> ButtonDefaults.filledTonalButtonColors()
                        },
                    ) {}
                }
            }
        }

        // Keep the last coordinates through lift-off. Pointer motion only invalidates drawing.
        val halo = if (neutral) Color(0xFF505050) else MaterialTheme.colorScheme.primaryContainer
        val ink = if (neutral) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val opacity = thumbActiveAlpha.coerceIn(0f, 1f)
            if (opacity > 0f && !showNumpadLed) {
                val radius = 24.dp.toPx() * thumbScale
                activeTouchPoints.forEach { point ->
                    drawCircle(halo, radius, point, alpha = opacity * .8f)
                    drawCircle(ink, radius, point, alpha = opacity * .72f,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                    drawCircle(ink, 4.dp.toPx(), point, alpha = opacity)
                }
            }
        }
    }
}
