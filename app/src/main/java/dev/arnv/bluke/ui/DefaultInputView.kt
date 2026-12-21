package dev.arnv.bluke.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.arnv.bluke.RemoteVolumeKeyHost
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.bluetooth.ConsumerControl
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

private val DefaultScreenColor = Color(0xFF141218)
private val DefaultMediaKeyColor = Color(0xFF333333)
private val DefaultMediaKeyContentColor = Color(0xFFF4F4F6)

/** Height of one row of buttons above the trackpad. */
private val DefaultKeyRowHeight = 44.dp

/** True when the person last chose the phone's own keyboard over the built-in PC keyboard. */
private const val PREF_USE_PHONE_KEYBOARD = "default_input_use_phone_keyboard"

/**
 * "Default" input mode, portrait only, three stacked sections of different sizes:
 *
 *  1. two slim rows of buttons: previous track, play/pause, next track and the pointer speed on
 *     top; lock PC, Alt+Tab, show desktop and mute below,
 *  2. a large trackpad that takes all the space the other two leave over,
 *  3. a keyboard, collapsible: by default the built-in PC-style keyboard (function keys,
 *     arrows, navigation keys, a numbers and symbols layer), or the phone's own system keyboard
 *     as an alternative for voice typing, emoji and other languages.
 *
 * The built-in keyboard sends real HID key presses (see [BuiltInKeyboardPanel]). The system
 * keyboard is handled the way Phone Keyboard mode handles it: an invisible [HidInputView] turns
 * everything it types into keystrokes right away ([PhoneKeyboardBridge]), translated for the host
 * layout chosen in Keyboard settings. Both keyboards follow that same layout.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun DefaultInputView(
    btManager: BluetoothKeyboardManager,
    sharedPrefs: SharedPreferences,
) {
    val context = LocalContext.current
    val isImeVisible = WindowInsets.isImeVisible

    val hostLayout = remember(sharedPrefs) {
        HostLayouts.byId(sharedPrefs.getString(HOST_LAYOUT_PREFERENCE, null))
    }
    val unicodeMode = remember(sharedPrefs) {
        UnicodeEntry.UnicodeEntryMode.byId(sharedPrefs.getString(UNICODE_ENTRY_MODE_PREFERENCE, null))
    }

    // Same preferences the standalone Touchpad mode uses, so tuning it there applies here too.
    val isVibrationEnabled = remember { sharedPrefs.getBoolean("touchpad_vibration_enabled", true) }
    var sensitivity by remember { mutableFloatStateOf(sharedPrefs.getFloat("touchpad_sensitivity", 1.5f)) }
    val scrollSensitivity = remember { sharedPrefs.getFloat("touchpad_scroll_sensitivity", 1.0f) }

    @Suppress("DEPRECATION")
    val triggerVibration: (Long) -> Unit = { milliseconds ->
        if (isVibrationEnabled) {
            try {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(VibrationEffect.createOneShot(milliseconds, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (_: Exception) {
                // Haptics are optional; a vibrator error must never break input.
            }
        }
    }

    fun cycleSensitivity() {
        sensitivity = nextTouchpadSpeed(sensitivity)
        sharedPrefs.edit { putFloat("touchpad_sensitivity", sensitivity) }
    }

    var usePhoneKeyboard by remember { mutableStateOf(sharedPrefs.getBoolean(PREF_USE_PHONE_KEYBOARD, false)) }
    // Whether the built-in keyboard is expanded. The phone keyboard reports this through the IME.
    var builtInVisible by remember { mutableStateOf(true) }
    val isKeyboardVisible = if (usePhoneKeyboard) isImeVisible else builtInVisible

    // Everything the phone keyboard types becomes strokes here, drained in order by one consumer
    // and paced a few milliseconds apart so a host does not merge fast repeats of one key.
    val strokeQueue = remember { Channel<Pair<Int, Boolean>>(Channel.UNLIMITED) }
    LaunchedEffect(strokeQueue) {
        for ((code, press) in strokeQueue) {
            btManager.sendKey(code, press)
            delay(4)
        }
    }
    // One-tap shortcuts (Win+L, Alt+Tab ...) go through their own queue so two quick taps on the
    // same button play one after the other instead of mixing their key presses together.
    val shortcutQueue = remember { Channel<List<DefaultHidEvent>>(Channel.UNLIMITED) }
    LaunchedEffect(shortcutQueue) {
        for (events in shortcutQueue) {
            for (event in events) {
                btManager.sendKey(event.keyCode, event.isPress)
                delay(SHORTCUT_STEP_MILLIS)
            }
        }
    }
    fun sendShortcut(events: List<DefaultHidEvent>) {
        shortcutQueue.trySend(events)
    }
    val latch = remember { ModifierLatch() }
    // The latch is plain state mutated outside composition; bumping this redraws the key bar.
    var latchRevision by remember { mutableIntStateOf(0) }
    var droppedNotice by remember { mutableStateOf<String?>(null) }
    val bridge = remember(hostLayout, unicodeMode) {
        PhoneKeyboardBridge(
            hostLayout = { hostLayout },
            unicodeMode = { unicodeMode },
            modifiers = latch,
            emit = { strokes ->
                strokes.forEach { strokeQueue.trySend(it) }
                droppedNotice = null
                latchRevision++
            },
            onDropped = { droppedNotice = it },
        )
    }

    fun sendClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(context).toString()
        } else ""
        if (text.isEmpty()) return
        // Typed as plain text, so a latched modifier cannot turn it into a string of shortcuts.
        val translation = HidCharMap.translate(text, hostLayout, unicodeMode)
        translation.events.forEach { strokeQueue.trySend(it.keyCode to it.isPress) }
        droppedNotice = translation.droppedChars.takeIf { it.isNotEmpty() }
    }

    val inputView = remember(bridge) {
        HidInputView(
            context = context,
            bridge = bridge,
            onComposingChanged = {},
            onKeystroke = { triggerVibration(10) },
            onPaste = { sendClipboard() },
        )
    }

    fun showKeyboard() {
        if (usePhoneKeyboard) {
            inputView.showKeyboard()
        } else {
            builtInVisible = true
        }
    }

    fun hideKeyboard() {
        if (usePhoneKeyboard) {
            inputView.hideKeyboard()
        } else {
            builtInVisible = false
        }
    }

    fun switchKeyboard() {
        val next = !usePhoneKeyboard
        // Ask the phone keyboard to close now, while the input view is still on screen. Once the
        // screen has switched to the PC keyboard a hide request no longer reaches it, and the
        // phone keyboard would stay up underneath the PC keyboard.
        if (!next) inputView.hideKeyboard()
        usePhoneKeyboard = next
        builtInVisible = true
        sharedPrefs.edit().putBoolean(PREF_USE_PHONE_KEYBOARD, next).apply()
    }

    // Open straight into the typing layout, as if the keyboard were part of the screen, and make
    // sure only one of the two keyboards is ever up. The short delay lets the view attach first;
    // some keyboards ignore an earlier request.
    val imeStillVisible by rememberUpdatedState(isImeVisible)
    LaunchedEffect(usePhoneKeyboard, inputView) {
        if (usePhoneKeyboard) {
            delay(150)
            inputView.showKeyboard()
        } else {
            inputView.hideKeyboard()
            // A keyboard that was still opening can ignore the first request; ask once more.
            delay(250)
            if (imeStillVisible) inputView.hideKeyboard()
        }
    }

    // Leaving the screen mid-press must never leave a key or media button held on the host.
    DisposableEffect(btManager) {
        onDispose {
            strokeQueue.close()
            shortcutQueue.close()
            latch.clear()
            btManager.sendConsumerControl(null)
            btManager.releaseAllInputs()
        }
    }

    // The phone's volume buttons control the host's volume while this screen is in the
    // foreground, the same way they do in Multimedia mode. Unlike Multimedia mode this is
    // always on here and does not depend on the "Volume buttons control host volume" setting.
    val lifecycleOwner = LocalLifecycleOwner.current
    val volumeKeyHost = remember(context) { context.findDefaultVolumeKeyHost() }
    var isForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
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
    DisposableEffect(volumeKeyHost, isForeground, btManager) {
        if (isForeground) {
            volumeKeyHost?.setRemoteVolumeKeyHandler { keyCode, isPressed ->
                consumerControlForHardwareVolumeKey(keyCode)?.let { control ->
                    btManager.sendConsumerControl(if (isPressed) control else null)
                }
            }
        }
        onDispose {
            volumeKeyHost?.setRemoteVolumeKeyHandler(null)
            btManager.sendConsumerControl(null)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DefaultScreenColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding() // Shrinks the layout above the phone keyboard instead of hiding behind it.
            .testTag("default_input_root"),
    ) {
        // 1. Two rows of buttons: slim and fixed height, four equal buttons each.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DefaultKeyRowHeight)
                    .testTag("default_media_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DefaultMediaKey(
                    label = "Previous track",
                    icon = Icons.Default.SkipPrevious,
                    control = ConsumerControl.PREVIOUS_TRACK,
                    btManager = btManager,
                    triggerVibration = triggerVibration,
                    modifier = Modifier.weight(1f),
                )
                DefaultMediaKey(
                    label = "Play or pause",
                    icon = Icons.Default.PlayArrow,
                    control = ConsumerControl.PLAY_PAUSE,
                    btManager = btManager,
                    triggerVibration = triggerVibration,
                    modifier = Modifier.weight(1f),
                )
                DefaultMediaKey(
                    label = "Next track",
                    icon = Icons.Default.SkipNext,
                    control = ConsumerControl.NEXT_TRACK,
                    btManager = btManager,
                    triggerVibration = triggerVibration,
                    modifier = Modifier.weight(1f),
                )
                // Same pointer speed the Touchpad mode has: each tap steps up, the top wraps around.
                DefaultActionKey(
                    label = "${sensitivity}x",
                    description = "Pointer sensitivity ${sensitivity}x. Tap to change.",
                    icon = Icons.Default.Speed,
                    triggerVibration = triggerVibration,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("default_sensitivity"),
                    onActivate = { cycleSensitivity() },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DefaultKeyRowHeight)
                    .testTag("default_shortcut_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DefaultActionKey(
                    label = "Lock PC",
                    description = "Lock the computer (Windows plus L)",
                    icon = Icons.Default.Lock,
                    triggerVibration = triggerVibration,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("default_lock_pc"),
                    onActivate = { sendShortcut(lockPcEvents(hostLayout)) },
                )
                DefaultActionKey(
                    label = "Alt+Tab",
                    description = "Switch window (Alt plus Tab)",
                    icon = Icons.Default.FilterNone,
                    triggerVibration = triggerVibration,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("default_alt_tab"),
                    onActivate = { sendShortcut(altTabEvents()) },
                )
                DefaultActionKey(
                    label = "Desktop",
                    description = "Show the desktop (Windows plus D)",
                    icon = Icons.Default.DesktopWindows,
                    triggerVibration = triggerVibration,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("default_show_desktop"),
                    onActivate = { sendShortcut(showDesktopEvents(hostLayout)) },
                )
                DefaultMediaKey(
                    label = "Mute",
                    icon = Icons.AutoMirrored.Filled.VolumeOff,
                    control = ConsumerControl.MUTE,
                    btManager = btManager,
                    triggerVibration = triggerVibration,
                    modifier = Modifier.weight(1f),
                    showLabel = true,
                )
            }
        }

        // 2. Trackpad: takes everything the button rows and the keyboard leave.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(10.dp),
                    spotColor = Color.Black.copy(alpha = 0.5f),
                    ambientColor = Color.Black,
                )
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E1E1E))
                .border(1.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                .testTag("default_touch_surface"),
        ) {
            TouchGestureLayer(
                btManager = btManager,
                sensitivity = sensitivity,
                scrollSensitivity = scrollSensitivity,
                buttonMode = TrackpadButtonMode.CLICKPAD,
                triggerVibration = triggerVibration,
                showNumpadLed = false,
            )

            // Zero-size host for the view that owns the phone keyboard's connection. It stays on
            // screen for both keyboards. If it were removed along with the phone keyboard it would
            // have no window to send "hide" to, and that keyboard would stay open under the PC one.
            AndroidView(
                factory = { inputView },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(1.dp)
                    .alpha(0f),
            )

            // The keyboard was collapsed (or the phone keyboard hidden with Back); this brings it back.
            if (!isKeyboardVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable(onClickLabel = "Show keyboard") { showKeyboard() }
                        .testTag("default_show_keyboard"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Keyboard,
                        contentDescription = "Show keyboard",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        // 3. The keyboard.
        if (usePhoneKeyboard) {
            // The phone keyboard sits below this Column's bottom edge (see imePadding above).
            // The bar goes right above it, and the invisible field is what the keyboard types into.
            if (isImeVisible) {
                val latchStates = remember(latchRevision) { latch.snapshot() }
                DefaultKeyboardBar(
                    activeModifiers = emptyList(),
                    onClearModifier = {},
                    isSystemKeyboard = true,
                    onSwitchKeyboard = { switchKeyboard() },
                    onHide = { hideKeyboard() },
                    extraKeys = {
                        SystemKeyChip("Esc", "Escape", null) { bridge.tapKey(KeyboardLayouts.KEY_ESC) }
                        SystemKeyChip("Tab", "Tab", null) { bridge.tapKey(KeyboardLayouts.KEY_TAB) }
                        listOf(
                            Triple("Ctrl", "Control", KeyboardLayouts.MOD_LCTRL),
                            Triple("Alt", "Alt", KeyboardLayouts.MOD_LALT),
                            Triple("Win", "Windows or Command", KeyboardLayouts.MOD_LWIN),
                        ).forEach { (name, description, code) ->
                            SystemKeyChip(
                                label = name,
                                description = description,
                                latched = latchStates[code] ?: ModifierLatch.State.OFF,
                            ) {
                                latch.tap(code)
                                latchRevision++
                            }
                        }
                        SystemKeyChip("Paste", "Type the clipboard on the host", null) { sendClipboard() }
                    },
                )
            }
            droppedNotice?.let { dropped ->
                Text(
                    text = "Skipped \"$dropped\" - not on a ${hostLayout.displayName} keyboard",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        } else if (builtInVisible) {
            BuiltInKeyboardPanel(
                btManager = btManager,
                hostLayout = hostLayout,
                triggerVibration = triggerVibration,
                onSwitchToSystemKeyboard = { switchKeyboard() },
                onHide = { hideKeyboard() },
            )
        }
    }
}

@Composable
private fun DefaultMediaKey(
    label: String,
    icon: ImageVector,
    control: ConsumerControl,
    btManager: BluetoothKeyboardManager,
    triggerVibration: (Long) -> Unit,
    modifier: Modifier,
    showLabel: Boolean = false,
) {
    RemoteHoldButton(
        label = label,
        icon = icon,
        modifier = modifier,
        fillHeight = true,
        showLabel = showLabel,
        cornerRadius = 12.dp,
        showBorder = false,
        containerColor = DefaultMediaKeyColor,
        contentColor = DefaultMediaKeyContentColor,
        onPressFeedback = { triggerVibration(15) },
        onPressedChange = { pressed ->
            btManager.sendConsumerControl(if (pressed) control else null)
        },
    )
}

/**
 * A button that does one thing each time it is tapped (a shortcut, a setting step), as opposed to
 * a media key that stays held while the finger is down. Looks the same as [DefaultMediaKey].
 */
@Composable
private fun DefaultActionKey(
    label: String,
    description: String,
    icon: ImageVector,
    triggerVibration: (Long) -> Unit,
    modifier: Modifier,
    onActivate: () -> Unit,
) {
    RemoteHoldButton(
        label = label,
        description = description,
        icon = icon,
        modifier = modifier,
        fillHeight = true,
        showLabel = true,
        cornerRadius = 12.dp,
        showBorder = false,
        containerColor = DefaultMediaKeyColor,
        contentColor = DefaultMediaKeyContentColor,
        onPressFeedback = { triggerVibration(15) },
        onPressedChange = { pressed -> if (pressed) onActivate() },
    )
}

private tailrec fun Context.findDefaultVolumeKeyHost(): RemoteVolumeKeyHost? = when (this) {
    is RemoteVolumeKeyHost -> this
    is ContextWrapper -> if (baseContext === this) null else baseContext.findDefaultVolumeKeyHost()
    else -> null
}
