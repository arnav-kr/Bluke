package dev.arnv.bluke.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.hardware.SensorManager
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import android.view.KeyEvent
import android.view.OrientationEventListener
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.arnv.bluke.QuickCycleActivity
import dev.arnv.bluke.R
import dev.arnv.bluke.RemoteVolumeKeyHost
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.bluetooth.ConsumerControl
import kotlin.math.abs
import kotlin.math.min

private val RemoteCanvasColor = Color(0xFF1D1D1D)
private val RemoteButtonColor = Color(0xFF333333)
private val RemoteTouchpadColor = Color(0xFF333333)
private val RemoteContentColor = Color(0xFFF4F4F6)

internal enum class MultimediaPosture {
    LANDSCAPE, PORTRAIT_HELD, REVERSE_LANDSCAPE, REVERSE_PORTRAIT;

    fun next() = entries[(ordinal + 1) % entries.size]
    val base get() = entries[ordinal % 2]
    val reversed get() = ordinal >= 2
}

internal fun multimediaPostureForDegrees(
    degrees: Int,
    current: MultimediaPosture,
): MultimediaPosture {
    if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN) return current
    val normalized = ((degrees % 360) + 360) % 360
    fun distanceTo(target: Int): Int {
        val direct = abs(normalized - target)
        return min(direct, 360 - direct)
    }
    return MultimediaPosture.entries.firstOrNull { distanceTo((it.ordinal * 90 + 270) % 360) <= POSTURE_ENTRY_DEGREES }
        ?: current
}

// OrientationEventListener measures from the natural top. Our canvas is already
// rotated by Android, including reverse landscape and landscape-native tablets.
internal fun relativeMediaAngle(degrees: Int, displayQuarterTurns: Int): Int =
    if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN) degrees
    else (degrees + displayQuarterTurns * 90 + 270) % 360

internal fun consumerControlForHardwareVolumeKey(keyCode: Int): ConsumerControl? = when (keyCode) {
    KeyEvent.KEYCODE_VOLUME_UP -> ConsumerControl.VOLUME_UP
    KeyEvent.KEYCODE_VOLUME_DOWN -> ConsumerControl.VOLUME_DOWN
    else -> null
}

@Composable
internal fun MediaPresentationView(
    btManager: BluetoothKeyboardManager,
    onClose: () -> Unit,
    launchMode: Int,
    onModeChange: (Int) -> Unit,
    sharedPrefs: SharedPreferences,
    isConnected: Boolean,
    postureOverride: MultimediaPosture? = null,
    feedback: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var manual by rememberSaveable { mutableStateOf(false) }
    var pending by remember { mutableStateOf<MultimediaPosture?>(null) }
    var isForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    var posture by rememberSaveable { mutableStateOf(MultimediaPosture.LANDSCAPE) }
    var sensitivity by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("media_pointer_speed", 1f))
    }
    var scrollSensitivity by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("touchpad_scroll_sensitivity", 1f))
    }
    val view = androidx.compose.ui.platform.LocalView.current
    var isVibrationEnabled by remember(sharedPrefs) {
        mutableStateOf(sharedPrefs.getBoolean("multimedia_vibration_enabled", sharedPrefs.getBoolean("haptics_enabled", true)))
    }
    val performFeedback by androidx.compose.runtime.rememberUpdatedState(feedback ?: {
        view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        Unit
    })
    fun triggerVibration(@Suppress("UNUSED_PARAMETER") milliseconds: Long) {
        if (isVibrationEnabled) performFeedback()
    }

    DisposableEffect(context, postureOverride, manual, isForeground) {
        if (postureOverride != null || manual || !isForeground) {
            onDispose {}
        } else {
            val listener = object : OrientationEventListener(context, SensorManager.SENSOR_DELAY_UI) {
                override fun onOrientationChanged(orientation: Int) {
                    val angle = relativeMediaAngle(orientation, view.display?.rotation ?: 0)
                    pending = multimediaPostureForDegrees(angle, posture).takeUnless { it == posture }
                }
            }
            if (listener.canDetectOrientation()) listener.enable()
            onDispose { listener.disable(); pending = null }
        }
    }
    // A motionless phone can stop producing sensor events before the dwell expires.
    LaunchedEffect(pending, manual, isForeground) {
        val target = pending ?: return@LaunchedEffect
        if (!manual && isForeground) {
            kotlinx.coroutines.delay(POSTURE_STABILITY_MILLIS)
            if (pending == target && !manual) posture = target
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isForeground = true
                Lifecycle.Event.ON_STOP -> isForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val orientation = if (manual) posture else postureOverride ?: posture
    val resolvedPosture = orientation.base
    val rotate: () -> Unit = {
        pending = null
        manual = true
        posture = orientation.next()
        triggerVibration(15)
    }
    val cycleSensitivity = {
        sensitivity = nextTouchpadSpeed(sensitivity)
        sharedPrefs.edit { putFloat("media_pointer_speed", sensitivity) }
        triggerVibration(15)
    }
    val cycleScrollSensitivity = {
        scrollSensitivity = nextTouchpadSpeed(scrollSensitivity)
        sharedPrefs.edit { putFloat("touchpad_scroll_sensitivity", scrollSensitivity) }
        triggerVibration(15)
    }
    val cycleMode = {
        val enabled = sharedPrefs.enabledInputModes()
        val index = enabled.indexOfFirst { it.id == launchMode }
        onModeChange(enabled[(index + 1) % enabled.size].id)
    }
    val toggleVibration = {
        isVibrationEnabled = !isVibrationEnabled
        sharedPrefs.edit { putBoolean("multimedia_vibration_enabled", isVibrationEnabled) }
        triggerVibration(35)
    }
    val rootModifier = Modifier
        .fillMaxSize()
        .mediaDirection(orientation)
        .background(RemoteCanvasColor)
        .testTag("media_presentation_view_root")

    key(orientation) {
        if (resolvedPosture == MultimediaPosture.LANDSCAPE) {
            Column(modifier = rootModifier) {
                MultimediaTopBar(
                    btManager = btManager,
                    onClose = onClose,
                    launchMode = launchMode,
                    onModeChange = onModeChange,
                    sharedPrefs = sharedPrefs,
                    isConnected = isConnected,
                    sensitivity = sensitivity,
                    onSensitivityChange = cycleSensitivity,
                    scrollSensitivity = scrollSensitivity,
                    onScrollSensitivityChange = cycleScrollSensitivity,
                    isVibrationEnabled = isVibrationEnabled,
                    onToggleVibration = toggleVibration,
                    rotationControl = { RotationControl(manual, rotate) { manual = false } },
                )
                MultimediaControlCanvas(
                    btManager = btManager,
                    posture = resolvedPosture,
                    sensitivity = sensitivity,
                    scrollSensitivity = scrollSensitivity,
                    triggerVibration = ::triggerVibration,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            Row(modifier = rootModifier) {
                MultimediaUprightBar(
                    btManager = btManager,
                    onClose = onClose,
                    onModeChange = cycleMode,
                    isConnected = isConnected,
                    sensitivity = sensitivity,
                    onSensitivityChange = cycleSensitivity,
                    scrollSensitivity = scrollSensitivity,
                    onScrollSensitivityChange = cycleScrollSensitivity,
                    isVibrationEnabled = isVibrationEnabled,
                    onToggleVibration = toggleVibration,
                    rotationControl = { RotationControl(manual, rotate) { manual = false } },
                )
                MultimediaControlCanvas(
                    btManager = btManager,
                    posture = resolvedPosture,
                    sensitivity = sensitivity,
                    scrollSensitivity = scrollSensitivity,
                    triggerVibration = ::triggerVibration,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun MultimediaControlCanvas(
    btManager: BluetoothKeyboardManager,
    posture: MultimediaPosture,
    sensitivity: Float,
    scrollSensitivity: Float,
    triggerVibration: (Long) -> Unit,
    modifier: Modifier,
) {
    BoxWithConstraints(
        modifier = modifier.padding(
            start = if (posture == MultimediaPosture.LANDSCAPE) 32.dp else 24.dp,
            top = if (posture == MultimediaPosture.LANDSCAPE) 4.dp else 28.dp,
            end = if (posture == MultimediaPosture.LANDSCAPE) 13.dp else 23.dp,
            bottom = if (posture == MultimediaPosture.LANDSCAPE) 22.dp else 28.dp,
        ),
    ) {
        val compact = maxHeight < 280.dp
        val controlWidth = when {
            posture == MultimediaPosture.PORTRAIT_HELD -> 48.5f.dp
            compact -> 46.dp
            else -> 52.dp
        }
        val controlHeight = when {
            posture == MultimediaPosture.PORTRAIT_HELD -> 70.dp
            compact -> 46.dp
            else -> 52.dp
        }
        val horizontalGap = when {
            posture == MultimediaPosture.PORTRAIT_HELD -> 7.5f.dp
            compact -> 7.dp
            else -> 8.dp
        }
        val verticalGap = if (compact) 7.dp else 8.dp
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 24.dp),
        ) {
            MultimediaButtonDeck(
                btManager = btManager,
                posture = posture,
                buttonWidth = controlWidth,
                buttonHeight = controlHeight,
                horizontalGap = horizontalGap,
                verticalGap = verticalGap,
                triggerVibration = triggerVibration,
                modifier = Modifier
                    .weight(if (posture == MultimediaPosture.LANDSCAPE) 1.025f else 1f)
                    .fillMaxHeight(),
            )
            MultimediaPointerDeck(
                btManager = btManager,
                posture = posture,
                sensitivity = sensitivity,
                scrollSensitivity = scrollSensitivity,
                triggerVibration = triggerVibration,
                compact = compact,
                modifier = Modifier
                    .weight(if (posture == MultimediaPosture.LANDSCAPE) 0.975f else 1.08f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun MultimediaButtonDeck(
    btManager: BluetoothKeyboardManager,
    posture: MultimediaPosture,
    buttonWidth: Dp,
    buttonHeight: Dp,
    horizontalGap: Dp,
    verticalGap: Dp,
    triggerVibration: (Long) -> Unit,
    modifier: Modifier,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val contentRotation = if (posture == MultimediaPosture.PORTRAIT_HELD) -90f else 0f
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(horizontalGap * 3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val mediaRows = if (posture == MultimediaPosture.LANDSCAPE) {
            landscapeMediaRows
        } else {
            portraitHeldMediaRows
        }
        Column(verticalArrangement = Arrangement.spacedBy(verticalGap)) {
            mediaRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(horizontalGap)) {
                    row.forEach { action ->
                        MultimediaActionButton(
                            action = action,
                            btManager = btManager,
                            width = buttonWidth,
                            height = buttonHeight,
                            contentRotation = contentRotation,
                            triggerVibration = triggerVibration,
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(verticalGap)) {
            Row(
                modifier = Modifier.width(buttonWidth * 3 + horizontalGap * 2),
                horizontalArrangement = Arrangement.Center,
            ) {
                MultimediaActionButton(
                    RemoteAction.Key(uiResources.getString(R.string.ui_up), Icons.Default.KeyboardArrowUp, KeyboardLayouts.KEY_UP),
                    btManager,
                    buttonWidth,
                    buttonHeight,
                    triggerVibration = triggerVibration,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(horizontalGap)) {
                MultimediaActionButton(
                    RemoteAction.Key(uiResources.getString(R.string.ui_left), Icons.AutoMirrored.Filled.KeyboardArrowLeft, KeyboardLayouts.KEY_LEFT),
                    btManager,
                    buttonWidth,
                    buttonHeight,
                    triggerVibration = triggerVibration,
                )
                MultimediaActionButton(
                    RemoteAction.Key("OK", null, KeyboardLayouts.KEY_ENTER),
                    btManager,
                    buttonWidth,
                    buttonHeight,
                    contentRotation,
                    triggerVibration,
                )
                MultimediaActionButton(
                    RemoteAction.Key(uiResources.getString(R.string.ui_right), Icons.AutoMirrored.Filled.KeyboardArrowRight, KeyboardLayouts.KEY_RIGHT),
                    btManager,
                    buttonWidth,
                    buttonHeight,
                    triggerVibration = triggerVibration,
                )
            }
            Row(
                modifier = Modifier.width(buttonWidth * 3 + horizontalGap * 2),
                horizontalArrangement = Arrangement.Center,
            ) {
                MultimediaActionButton(
                    RemoteAction.Key(uiResources.getString(R.string.ui_down), Icons.Default.KeyboardArrowDown, KeyboardLayouts.KEY_DOWN),
                    btManager,
                    buttonWidth,
                    buttonHeight,
                    triggerVibration = triggerVibration,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(horizontalGap)) {
                MultimediaActionButton(
                    RemoteAction.Key(uiResources.getString(R.string.ui_back), null, KeyboardLayouts.KEY_BACKSPACE),
                    btManager,
                    buttonWidth,
                    buttonHeight,
                    contentRotation,
                    triggerVibration,
                )
                MultimediaActionButton(
                    RemoteAction.Key(uiResources.getString(R.string.ui_start), null, KeyboardLayouts.KEY_F5),
                    btManager,
                    buttonWidth,
                    buttonHeight,
                    contentRotation,
                    triggerVibration,
                )
                MultimediaActionButton(
                    RemoteAction.Key(uiResources.getString(R.string.ui_menu), null, KEY_APPLICATION),
                    btManager,
                    buttonWidth,
                    buttonHeight,
                    contentRotation,
                    triggerVibration,
                )
            }
        }
    }
}

@Composable
private fun MultimediaPointerDeck(
    btManager: BluetoothKeyboardManager,
    posture: MultimediaPosture,
    sensitivity: Float,
    scrollSensitivity: Float,
    triggerVibration: (Long) -> Unit,
    compact: Boolean,
    modifier: Modifier,
) {
    val gap = if (compact) 7.dp else 8.dp
    val navigationWidth = if (compact) 52.dp else 60.dp
    val mouseThickness = if (compact) 38.dp else 42.dp
    if (posture == MultimediaPosture.LANDSCAPE) {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                MultimediaTouchpad(
                    posture,
                    btManager,
                    sensitivity,
                    scrollSensitivity,
                    triggerVibration,
                    Modifier.weight(1f).fillMaxWidth(),
                )
                MouseButtonRow(btManager, Modifier.fillMaxWidth().height(mouseThickness), gap, triggerVibration)
            }
            SlideNavigationColumn(btManager, Modifier.width(navigationWidth).fillMaxHeight(), gap, triggerVibration)
        }
    } else {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                SlideNavigationRow(btManager, Modifier.fillMaxWidth().height(mouseThickness), gap, triggerVibration)
                MultimediaTouchpad(
                    posture,
                    btManager,
                    sensitivity,
                    scrollSensitivity,
                    triggerVibration,
                    Modifier.weight(1f).fillMaxWidth(),
                )
            }
            MouseButtonColumn(btManager, Modifier.width(mouseThickness).fillMaxHeight(), gap, triggerVibration)
        }
    }
}

@Composable
private fun MultimediaTouchpad(
    posture: MultimediaPosture,
    btManager: BluetoothKeyboardManager,
    sensitivity: Float,
    scrollSensitivity: Float,
    triggerVibration: (Long) -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(RemoteTouchpadColor)
            .testTag("multimedia_touchpad"),
    ) {
        Box(Modifier.fillMaxSize().then(
            if (posture == MultimediaPosture.PORTRAIT_HELD) Modifier.uprightMedia() else Modifier
        )) {
            TouchGestureLayer(
                btManager = btManager,
                sensitivity = sensitivity,
                scrollSensitivity = scrollSensitivity,
                buttonMode = TrackpadButtonMode.CLICKPAD,
                triggerVibration = triggerVibration,
                showNumpadLed = false,
            )
        }
    }
}

@Composable
private fun SlideNavigationColumn(
    btManager: BluetoothKeyboardManager,
    modifier: Modifier,
    gap: Dp,
    triggerVibration: (Long) -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        MultimediaActionButton(
            RemoteAction.Key(uiResources.getString(R.string.ui_previous_slide), Icons.Default.KeyboardArrowUp, KeyboardLayouts.KEY_PAGEUP),
            btManager,
            Modifier.weight(1f).fillMaxWidth(),
            triggerVibration = triggerVibration,
        )
        MultimediaActionButton(
            RemoteAction.Key(uiResources.getString(R.string.ui_next_slide), Icons.Default.KeyboardArrowDown, KeyboardLayouts.KEY_PAGEDOWN),
            btManager,
            Modifier.weight(1f).fillMaxWidth(),
            triggerVibration = triggerVibration,
        )
    }
}

@Composable
private fun SlideNavigationRow(
    btManager: BluetoothKeyboardManager,
    modifier: Modifier,
    gap: Dp,
    triggerVibration: (Long) -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
        MultimediaActionButton(
            RemoteAction.Key(uiResources.getString(R.string.ui_previous_slide), Icons.AutoMirrored.Filled.KeyboardArrowLeft, KeyboardLayouts.KEY_PAGEUP),
            btManager,
            Modifier.weight(1f).fillMaxHeight(),
            triggerVibration = triggerVibration,
        )
        MultimediaActionButton(
            RemoteAction.Key(uiResources.getString(R.string.ui_next_slide), Icons.AutoMirrored.Filled.KeyboardArrowRight, KeyboardLayouts.KEY_PAGEDOWN),
            btManager,
            Modifier.weight(1f).fillMaxHeight(),
            triggerVibration = triggerVibration,
        )
    }
}

@Composable
private fun MouseButtonRow(
    btManager: BluetoothKeyboardManager,
    modifier: Modifier,
    gap: Dp,
    triggerVibration: (Long) -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
        MouseHoldButton(uiResources.getString(R.string.ui_left_mouse_button), 0x01, btManager, Modifier.weight(1f).fillMaxHeight(), triggerVibration)
        MouseHoldButton(uiResources.getString(R.string.ui_middle_mouse_button), 0x04, btManager, Modifier.weight(1f).fillMaxHeight(), triggerVibration)
        MouseHoldButton(uiResources.getString(R.string.ui_right_mouse_button), 0x02, btManager, Modifier.weight(1f).fillMaxHeight(), triggerVibration)
    }
}

@Composable
private fun MouseButtonColumn(
    btManager: BluetoothKeyboardManager,
    modifier: Modifier,
    gap: Dp,
    triggerVibration: (Long) -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        MouseHoldButton(uiResources.getString(R.string.ui_left_mouse_button), 0x01, btManager, Modifier.weight(1f).fillMaxWidth(), triggerVibration)
        MouseHoldButton(uiResources.getString(R.string.ui_middle_mouse_button), 0x04, btManager, Modifier.weight(1f).fillMaxWidth(), triggerVibration)
        MouseHoldButton(uiResources.getString(R.string.ui_right_mouse_button), 0x02, btManager, Modifier.weight(1f).fillMaxWidth(), triggerVibration)
    }
}

@Composable
private fun MouseHoldButton(
    label: String,
    mask: Int,
    btManager: BluetoothKeyboardManager,
    modifier: Modifier,
    triggerVibration: (Long) -> Unit,
) {
    RemoteHoldButton(
        label = label,
        icon = null,
        modifier = modifier,
        fillHeight = true,
        showLabel = false,
        cornerRadius = 8.dp,
        showBorder = false,
        containerColor = RemoteButtonColor,
        contentColor = RemoteContentColor,
        onPressFeedback = { triggerVibration(15) },
        onPressedChange = { pressed ->
            btManager.sendMouseReport(if (pressed) mask.toByte() else 0, 0, 0, 0)
        },
    )
}

@Composable
private fun MultimediaActionButton(
    action: RemoteAction,
    btManager: BluetoothKeyboardManager,
    width: Dp,
    height: Dp,
    contentRotation: Float = 0f,
    triggerVibration: (Long) -> Unit,
) {
    Box(Modifier.width(width).height(height)) {
        MultimediaActionButton(action, btManager, Modifier.fillMaxSize(), contentRotation, triggerVibration)
    }
}

@Composable
private fun MultimediaActionButton(
    action: RemoteAction,
    btManager: BluetoothKeyboardManager,
    modifier: Modifier,
    contentRotation: Float = 0f,
    triggerVibration: (Long) -> Unit,
) {
    RemoteHoldButton(
        label = action.label,
        icon = action.icon,
        modifier = modifier,
        fillHeight = true,
        showLabel = action.icon == null,
        contentRotation = contentRotation,
        cornerRadius = 8.dp,
        showBorder = false,
        containerColor = RemoteButtonColor,
        contentColor = RemoteContentColor,
        onPressFeedback = { triggerVibration(15) },
        onPressedChange = { pressed ->
            when (action) {
                is RemoteAction.Consumer -> {
                    btManager.sendConsumerControl(if (pressed) action.control else null)
                }
                is RemoteAction.Key -> btManager.sendKey(action.keyCode, pressed)
            }
        },
    )
}

private sealed interface RemoteAction {
    val label: String
    val icon: ImageVector?

    data class Consumer(
        override val label: String,
        override val icon: ImageVector,
        val control: ConsumerControl,
    ) : RemoteAction

    data class Key(
        override val label: String,
        override val icon: ImageVector?,
        val keyCode: Int,
    ) : RemoteAction
}

private val muteAction = RemoteAction.Consumer("Mute", Icons.AutoMirrored.Filled.VolumeOff, ConsumerControl.MUTE)
private val volumeUpAction @Composable get() = RemoteAction.Consumer(androidx.compose.ui.res.stringResource(R.string.ui_volume_up), Icons.AutoMirrored.Filled.VolumeUp, ConsumerControl.VOLUME_UP)
private val volumeDownAction @Composable get() = RemoteAction.Consumer(androidx.compose.ui.res.stringResource(R.string.ui_volume_down), Icons.AutoMirrored.Filled.VolumeDown, ConsumerControl.VOLUME_DOWN)
private val previousAction @Composable get() = RemoteAction.Consumer(androidx.compose.ui.res.stringResource(R.string.ui_previous_track), Icons.Default.SkipPrevious, ConsumerControl.PREVIOUS_TRACK)
private val playAction @Composable get() = RemoteAction.Consumer(androidx.compose.ui.res.stringResource(R.string.ui_play_or_pause), Icons.Default.PlayArrow, ConsumerControl.PLAY_PAUSE)
private val nextAction @Composable get() = RemoteAction.Consumer(androidx.compose.ui.res.stringResource(R.string.ui_next_track), Icons.Default.SkipNext, ConsumerControl.NEXT_TRACK)
private val escapeAction = RemoteAction.Key("Esc", null, KeyboardLayouts.KEY_ESC)
private val homeAction @Composable get() = RemoteAction.Key(androidx.compose.ui.res.stringResource(R.string.ui_home), null, KeyboardLayouts.KEY_HOME)
private val endAction @Composable get() = RemoteAction.Key(androidx.compose.ui.res.stringResource(R.string.ui_end), null, KeyboardLayouts.KEY_END)
private val pageUpAction = RemoteAction.Key("PgUp", null, KeyboardLayouts.KEY_PAGEUP)
private val pageDownAction = RemoteAction.Key("PgDn", null, KeyboardLayouts.KEY_PAGEDOWN)
private val blackAction @Composable get() = RemoteAction.Key(androidx.compose.ui.res.stringResource(R.string.ui_black), null, KeyboardLayouts.KEY_B)

private val landscapeMediaRows @Composable get() = listOf(
    listOf(muteAction, volumeDownAction, volumeUpAction),
    listOf(previousAction, playAction, nextAction),
    listOf(escapeAction, homeAction, endAction),
    listOf(pageUpAction, pageDownAction, blackAction),
)

// Content is rotated -90 degrees when held upright, so later rows appear further to the
// user's left. Next sits above Play and Previous below it so they read Previous, Play, Next.
private val portraitHeldMediaRows @Composable get() = listOf(
    listOf(muteAction, volumeUpAction, volumeDownAction),
    listOf(nextAction, escapeAction, blackAction),
    listOf(playAction, pageDownAction, endAction),
    listOf(previousAction, pageUpAction, homeAction),
)

@Composable
private fun MultimediaUprightBar(
    btManager: BluetoothKeyboardManager,
    onClose: () -> Unit,
    onModeChange: () -> Unit,
    isConnected: Boolean,
    sensitivity: Float,
    onSensitivityChange: () -> Unit,
    scrollSensitivity: Float,
    onScrollSensitivityChange: () -> Unit,
    isVibrationEnabled: Boolean,
    onToggleVibration: () -> Unit,
    rotationControl: @Composable () -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val hostStatusDescription = if (isConnected) uiResources.getString(R.string.ui_host_connected) else uiResources.getString(R.string.ui_host_offline)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val edge = with(density) {
        maxOf(WindowInsets.displayCutout.getLeft(this, androidx.compose.ui.unit.LayoutDirection.Ltr),
            WindowInsets.displayCutout.getRight(this, androidx.compose.ui.unit.LayoutDirection.Ltr),
            WindowInsets.systemBarsIgnoringVisibility.getLeft(this, androidx.compose.ui.unit.LayoutDirection.Ltr)).toDp()
    }.coerceAtLeast(12.dp)
    val compact = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height < with(density) { 415.dp.roundToPx() } || density.fontScale > 1.15f
    Box(Modifier.padding(start = edge).width(38.dp).fillMaxHeight().uprightMedia()) {
        CompactInputToolbar {
            Row(horizontalArrangement = Arrangement.spacedBy(ToolbarGap), verticalAlignment = Alignment.CenterVertically) {
                ToolbarPill(hint = uiResources.getString(R.string.ui_close_multimedia), onClick = onClose) {
                    Icon(Icons.Default.Close, uiResources.getString(R.string.ui_close_multimedia), Modifier.size(ToolbarIconSize), Color.White)
                }
                ToolbarPill(hint = uiResources.getString(R.string.ui_next_input_mode), onClick = onModeChange, onLongClick = {
                    context.startActivity(Intent(context, QuickCycleActivity::class.java))
                }) {
                    Icon(Icons.Default.PlayArrow, uiResources.getString(R.string.ui_switch_input_mode), Modifier.size(ToolbarIconSize), Color.White)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ToolbarGap), verticalAlignment = Alignment.CenterVertically) {
                if (!compact) Box(Modifier.padding(horizontal = 4.dp).size(8.dp).clip(CircleShape)
                    .background(if (isConnected) Color(0xFF39FF14) else Color(0xFFFF9800))
                    .semantics { contentDescription = hostStatusDescription })
                ReconnectHostButton(btManager, iconOnly = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ToolbarGap), verticalAlignment = Alignment.CenterVertically) {
                rotationControl()
                MediaAdjustments(sensitivity, onSensitivityChange, scrollSensitivity, onScrollSensitivityChange,
                    isVibrationEnabled, onToggleVibration, compact)
            }
        }
    }
}

// The activity stays landscape. Rotate the measured child so Compose also maps every
// pointer (including scroll, drag and hit testing) into the visible control's axes.
internal fun Modifier.mediaDirection(orientation: MultimediaPosture): Modifier =
    graphicsLayer { rotationZ = if (orientation.reversed) 180f else 0f }

internal fun Modifier.uprightMedia(): Modifier = layout { measurable, bounds ->
    val child = measurable.measure(Constraints(
        minWidth = bounds.minHeight, maxWidth = bounds.maxHeight,
        minHeight = bounds.minWidth, maxHeight = bounds.maxWidth,
    ))
    layout(child.height, child.width) {
        child.placeWithLayer((child.height - child.width) / 2, (child.width - child.height) / 2) {
            rotationZ = -90f
        }
    }
}

@Composable
private fun MultimediaTopBar(
    btManager: BluetoothKeyboardManager,
    onClose: () -> Unit,
    launchMode: Int,
    onModeChange: (Int) -> Unit,
    sharedPrefs: SharedPreferences,
    isConnected: Boolean,
    sensitivity: Float,
    onSensitivityChange: () -> Unit,
    scrollSensitivity: Float,
    onScrollSensitivityChange: () -> Unit,
    isVibrationEnabled: Boolean,
    onToggleVibration: () -> Unit,
    rotationControl: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val connectedDevice by btManager.connectedDevice.collectAsState()
    val hostLabel = try {
        (connectedDevice ?: btManager.getReconnectTarget())?.name ?: uiResources.getString(R.string.ui_no_host)
    } catch (_: SecurityException) {
        if (isConnected) uiResources.getString(R.string.ui_host) else uiResources.getString(R.string.ui_no_host)
    }
    val hostStatusDescription = uiResources.getString(if (isConnected) R.string.ui_host_connected else R.string.ui_host_offline)
    CompactInputToolbar {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ToolbarGap),
        ) {
            ToolbarPill(hint = uiResources.getString(R.string.ui_close), onClick = onClose) {
                Icon(Icons.Default.Close, uiResources.getString(R.string.ui_close), tint = Color.White, modifier = Modifier.size(ToolbarIconSize))
                Spacer(Modifier.width(4.dp))
                Text(uiResources.getString(R.string.ui_close), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            ToolbarPill(hint = uiResources.getString(R.string.ui_next_input_mode), onClick = {
                    val enabled = sharedPrefs.enabledInputModes()
                    val index = enabled.indexOfFirst { it.id == launchMode }
                    onModeChange(enabled[(index + 1) % enabled.size].id)
                },
                onLongClick = {
                    context.startActivity(Intent(context, QuickCycleActivity::class.java))
                },
            ) {
                Icon(Icons.Default.PlayArrow, uiResources.getString(R.string.ui_switch_mode_action), tint = Color.White, modifier = Modifier.size(ToolbarIconSize))
                Spacer(Modifier.width(4.dp))
                Text(uiResources.getString(R.string.ui_multimedia), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isConnected) Color(0xFF39FF14) else Color(0xFFFF9800))
                    .semantics {
                        contentDescription = hostStatusDescription
                    },
            )
            Text(hostLabel, modifier = Modifier.widthIn(max = 128.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            ReconnectHostButton(btManager, iconOnly = true)
            if (!isConnected) {
                Text(androidx.compose.ui.platform.LocalResources.current.getString(R.string.ui_offline_marker), color = Color.White.copy(alpha = 0.72f), fontSize = 9.sp)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ToolbarGap),
        ) {
            rotationControl()
            MediaAdjustments(sensitivity, onSensitivityChange, scrollSensitivity, onScrollSensitivityChange,
                isVibrationEnabled, onToggleVibration)
        }
    }
}

@Composable
private fun MediaAdjustments(
    sensitivity: Float,
    onSensitivityChange: () -> Unit,
    scrollSensitivity: Float,
    onScrollSensitivityChange: () -> Unit,
    isVibrationEnabled: Boolean,
    onToggleVibration: () -> Unit,
    compact: Boolean = false,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    ToolbarPill(hint = uiResources.getString(R.string.ui_pointer_sensitivity_sx, sensitivity.toString()), onClick = onSensitivityChange) {
        Icon(Icons.Default.Speed, uiResources.getString(R.string.ui_pointer_sensitivity_sx, sensitivity.toString()),
            Modifier.size(ToolbarIconSize), Color.White)
        if (!compact) Text("${sensitivity}x", Modifier.padding(start = 4.dp), color = Color.White, fontSize = 11.sp)
    }
    ToolbarPill(hint = uiResources.getString(R.string.ui_scroll_sensitivity_sx, scrollSensitivity.toString()), onClick = onScrollSensitivityChange) {
        Icon(Icons.Default.KeyboardArrowUp, uiResources.getString(R.string.ui_scroll_sensitivity_sx, scrollSensitivity.toString()),
            Modifier.size(ToolbarIconSize), Color.White)
        if (!compact) Text("${scrollSensitivity}x", Modifier.padding(start = 4.dp), color = Color.White, fontSize = 11.sp)
    }
    ToolbarPill(hint = uiResources.getString(if (isVibrationEnabled) R.string.ui_disable_vibration else R.string.ui_enable_vibration), onClick = onToggleVibration) {
        VibrationIcon(isVibrationEnabled, Modifier.size(ToolbarIconSize))
    }
}

private const val KEY_APPLICATION = 0x65
@Composable
private fun RotationControl(manual: Boolean, rotate: () -> Unit, auto: () -> Unit) {
    val label = androidx.compose.ui.res.stringResource(if (manual) R.string.media_rotate_locked else R.string.media_rotate)
    ToolbarPill(hint = label, onClick = rotate, onLongClick = auto, selected = manual,
        longClickLabel = androidx.compose.ui.res.stringResource(R.string.theme_auto), modifier = Modifier.testTag("rotate_media")) {
        Icon(Icons.Default.ScreenRotation, label, Modifier.size(ToolbarIconSize), Color.White)
    }
    if (manual) {
        val follow = androidx.compose.ui.res.stringResource(R.string.theme_auto)
        ToolbarPill(hint = follow, onClick = auto, modifier = Modifier.testTag("auto_media")) {
            Text(follow, color = Color.White, fontSize = 10.sp)
        }
    }
}

private const val POSTURE_ENTRY_DEGREES = 14
internal const val POSTURE_STABILITY_MILLIS = 700L

internal tailrec fun Context.findRemoteVolumeKeyHost(): RemoteVolumeKeyHost? = when (this) {
    is RemoteVolumeKeyHost -> this
    is ContextWrapper -> if (baseContext === this) null else baseContext.findRemoteVolumeKeyHost()
    else -> null
}
