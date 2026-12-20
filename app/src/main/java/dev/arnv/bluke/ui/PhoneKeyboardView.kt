package dev.arnv.bluke.ui

import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.R
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import dev.arnv.bluke.QuickCycleActivity
import dev.arnv.bluke.sound.KeyboardSoundSynthesizer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

const val HOST_LAYOUT_PREFERENCE = "host_layout"
const val UNICODE_ENTRY_MODE_PREFERENCE = "unicode_entry_mode"
private const val PHONE_KEYBOARD_SOUND_PREFERENCE = "phone_keyboard_sound_enabled"
private const val PHONE_KEYBOARD_VIBRATION_PREFERENCE = "phone_keyboard_vibration_enabled"

private val PhoneKeyboardCanvasColor = Color(0xFF1D1D1D)

/** How long the record of sent keys stays up after the last keystroke. */
private const val ECHO_TIMEOUT_MILLIS = 4_000L

private data class QueuedStroke(val epoch: Long, val code: Int, val press: Boolean)

/** Queued strokes (about half a second's worth) above which progress and Stop are shown. */
private const val SHOW_PROGRESS_STROKES = 100

/**
 * Types on the host with whichever keyboard app the phone has installed.
 *
 * There is no text box: keystrokes go straight to the host as they are made (see
 * [PhoneKeyboardBridge] for why), and the host's own screen is where the text appears. Above the
 * keyboard sits a user-configurable bar of the keys a phone keyboard lacks - Ctrl, Alt, Esc, arrows,
 * F-keys - see [ImeKeyBar].
 */
@Composable
fun PhoneKeyboardView(
    isConnected: Boolean,
    sharedPrefs: SharedPreferences,
    soundSynth: KeyboardSoundSynthesizer,
    launchMode: Int,
    onModeChange: (Int) -> Unit,
    onClose: () -> Unit,
    inputEpoch: () -> Long?,
    sendKey: (epoch: Long, keyCode: Int, isPress: Boolean) -> Boolean,
    /** Lets go of every key and modifier on the host. */
    releaseAll: () -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val view = LocalView.current
    val compact = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width < 380.dp ||
        androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f

    val hostLayout = remember(sharedPrefs) {
        HostLayouts.byId(sharedPrefs.getString(HOST_LAYOUT_PREFERENCE, null))
    }
    val unicodeMode = remember(sharedPrefs) {
        UnicodeEntry.UnicodeEntryMode.byId(sharedPrefs.getString(UNICODE_ENTRY_MODE_PREFERENCE, null))
    }
    val keyRows = remember(sharedPrefs) { ImeKeyBar.resolve(ImeKeyBar.load(sharedPrefs)) }

    // Off by default: the phone keyboard already clicks and buzzes for its own keys, and doubling
    // that up is the more common complaint. These cover the key bar too, which has no other feedback.
    var isSoundEnabled by remember {
        mutableStateOf(sharedPrefs.getBoolean(PHONE_KEYBOARD_SOUND_PREFERENCE, false))
    }
    var isVibrationEnabled by remember {
        // Until toggled here, follow the app-wide haptics choice from Look & Feel.
        mutableStateOf(
            sharedPrefs.getBoolean(
                PHONE_KEYBOARD_VIBRATION_PREFERENCE,
                sharedPrefs.getBoolean("haptics_enabled", true),
            )
        )
    }

    var droppedNotice by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var composing by remember { mutableStateOf("") }

    // ModifierLatch is plain state mutated from the InputConnection too; bumping this after every
    // keystroke is what lets the key bar redraw when a one-shot modifier is used up.
    var latchRevision by remember { mutableIntStateOf(0) }
    val latch = remember { ModifierLatch() }
    val echo = remember { KeystrokeEcho() }
    var echoClears by remember { mutableIntStateOf(0) }
    // Declared ahead of the stroke queue so the echo can stay up while a long send drains.
    var pendingStrokes by remember { mutableIntStateOf(0) }
    // Derived, so the screen only recomposes when sending starts or stops, not on every stroke.
    val isSending by remember { derivedStateOf { pendingStrokes > 0 } }
    LaunchedEffect(latchRevision, isSending) {
        if (isSending) return@LaunchedEffect
        delay(ECHO_TIMEOUT_MILLIS)
        if (echo.entries.isNotEmpty()) {
            echo.clear()
            echoClears++
        }
    }

    // Admit entire batches on the main thread so a full buffer never splits a down/up pair.
    val capacity = 32768
    val strokeQueue = remember { Channel<QueuedStroke>(capacity) }
    // pendingStrokes counts strokes queued but not yet sent. Everything that touches it runs on
    // the main thread.
    fun enqueue(epoch: Long, code: Int, press: Boolean) {
        check(strokeQueue.trySend(QueuedStroke(epoch, code, press)).isSuccess)
        pendingStrokes++
    }
    LaunchedEffect(strokeQueue) {
        for ((epoch, code, press) in strokeQueue) {
            val sent = sendKey(epoch, code, press)
            pendingStrokes = (pendingStrokes - 1).coerceAtLeast(0)
            if (!sent) {
                statusNotice = uiResources.getString(R.string.ui_stopped_the_rest_was_not_sent)
                continue
            }
            // Paced so hosts do not coalesce fast repeats of the same key.
            delay(4)
        }
    }

    /** Drops whatever has not gone out yet, such as the rest of a long clipboard send. */
    val editor = remember { androidx.compose.runtime.mutableStateOf<HidInputView?>(null) }
    fun stopSending() {
        editor.value?.let {
            it.discardComposition()
            if (it.isAttachedToWindow) context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.restartInput(it)
        }
        latch.clear()
        latchRevision++
        if (pendingStrokes == 0) return
        while (strokeQueue.tryReceive().isSuccess) Unit
        pendingStrokes = 0
        // The last stroke out may have been a press whose release was just dropped.
        releaseAll()
        statusNotice = uiResources.getString(R.string.ui_stopped_the_rest_was_not_sent)
    }

    LaunchedEffect(isConnected) { if (!isConnected) stopSending() }

    // Leaving the app mid-send must not keep typing into the host where nobody is watching.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stopSending()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bridge = remember(hostLayout, unicodeMode) {
        PhoneKeyboardBridge(
            hostLayout = { hostLayout },
            unicodeMode = { unicodeMode },
            modifiers = latch,
            emit = { strokes ->
                val epoch = inputEpoch()
                droppedNotice = null
                statusNotice = when {
                    epoch == null -> uiResources.getString(R.string.ui_host_offline)
                    strokes.size > capacity - pendingStrokes -> uiResources.getString(R.string.input_clip_limit)
                    else -> {
                        strokes.forEach { enqueue(epoch, it.first, it.second) }
                        null
                    }
                }
                latchRevision++
            },
            onDropped = { droppedNotice = it },
            echo = echo,
        )
    }

    val feedback = {
        if (isSoundEnabled) soundSynth.playPress()
        if (isVibrationEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun sendClipboard() {
        editor.value?.flushComposition()
        val epoch = inputEpoch() ?: run {
            statusNotice = uiResources.getString(R.string.ui_host_offline)
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).text?.toString().orEmpty()
        } else ""
        if (text.isEmpty()) {
            statusNotice = uiResources.getString(R.string.ui_clipboard_is_empty)
            return
        }
        if (text.length > 4096 || pendingStrokes > 0) {
            statusNotice = uiResources.getString(R.string.input_clip_limit)
            return
        }
        // Typed as plain text: a modifier latched for the next key should not turn a pasted
        // password into a string of shortcuts.
        val translation = HidCharMap.translate(text, hostLayout, unicodeMode)
        if (translation.events.size > capacity) {
            statusNotice = uiResources.getString(R.string.input_clip_limit)
            return
        }
        latch.clear()
        translation.events.forEach { enqueue(epoch, it.keyCode, it.isPress) }
        echo.clear()
        latchRevision++
        statusNotice = uiResources.getQuantityString(R.plurals.ui_typing_1_d_characters_from_the_clipboard, text.codePointCount(0, text.length), text.codePointCount(0, text.length))
        droppedNotice = translation.droppedChars.takeIf { it.isNotEmpty() }
    }

    val inputView = remember(bridge) {
        HidInputView(
            context = context,
            bridge = bridge,
            onComposingChanged = { composing = it },
            onKeystroke = { feedback() },
            onPaste = {
                sendClipboard()
                feedback()
            },
        )
    }

    DisposableEffect(inputView) {
        editor.value = inputView
        onDispose {
            inputView.discardComposition()
            editor.value = null
        }
    }

    // Bring the keyboard up as soon as the mode opens - it is the whole point of the mode. The
    // short delay lets the view attach first; some OEM keyboards ignore an earlier request.
    LaunchedEffect(inputView) {
        delay(150)
        inputView.showKeyboard()
    }

    DisposableEffect(Unit) {
        onDispose {
            strokeQueue.close()
            // A latched or mid-burst modifier must not stay held on the host after we leave.
            latch.clear()
            releaseAll()
        }
    }

    fun onKeyBarPress(def: ImeKeyBar.KeyDef) {
        inputView.flushComposition()
        when (val action = def.action) {
            is ImeKeyBar.Action.Key -> bridge.tapKey(action.keyCode)
            is ImeKeyBar.Action.Combo -> bridge.tapKey(action.keyCode, action.modifiers)
            is ImeKeyBar.Action.Char -> bridge.typeText(action.char.toString())
            is ImeKeyBar.Action.Modifier -> {
                latch.tap(action.keyCode)
                latchRevision++
            }
            is ImeKeyBar.Action.Special -> when (action.builtin) {
                ImeKeyBar.Action.Builtin.SEND_CLIPBOARD -> sendClipboard()
            }
        }
        feedback()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PhoneKeyboardCanvasColor)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            // Keeps the key bar directly above the soft keyboard.
            .imePadding()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("phone_keyboard_view_root"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        ) {
            ToolbarPill(onClick = {
                inputView.hideKeyboard()
                onClose()
            }) {
                Icon(Icons.Default.Close, uiResources.getString(R.string.ui_close), tint = Color.White, modifier = Modifier.size(12.dp))
                if (!compact) {
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.ui_close), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            ToolbarPill(
                onClick = {
                    val enabled = sharedPrefs.enabledInputModes()
                    val index = enabled.indexOfFirst { it.id == launchMode }.coerceAtLeast(0)
                    inputView.hideKeyboard()
                    onModeChange(enabled[(index + 1) % enabled.size].id)
                },
                onLongClick = {
                    context.startActivity(Intent(context, QuickCycleActivity::class.java))
                },
            ) {
                Icon(Icons.Default.PhoneAndroid, uiResources.getString(R.string.ui_switch_mode_action), tint = Color.White, modifier = Modifier.size(12.dp))
                if (!compact) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        uiResources.getString(R.string.ui_phone_keyboard),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            ToolbarPill(onClick = {
                sendClipboard()
                feedback()
            }) {
                Icon(
                    Icons.Default.ContentPaste,
                    uiResources.getString(R.string.ui_type_the_clipboard_on_the_host),
                    tint = Color.White,
                    modifier = Modifier.size(12.dp).testTag("phone_keyboard_paste"),
                )
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.ui_phone_clipboard), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            ToolbarPill(onClick = {
                isSoundEnabled = !isSoundEnabled
                sharedPrefs.edit { putBoolean(PHONE_KEYBOARD_SOUND_PREFERENCE, isSoundEnabled) }
                if (isSoundEnabled) soundSynth.playPress()
            }) {
                Icon(
                    if (isSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    if (isSoundEnabled) uiResources.getString(R.string.ui_key_sounds_on) else uiResources.getString(R.string.ui_key_sounds_off),
                    tint = Color.White.copy(alpha = if (isSoundEnabled) 1f else 0.5f),
                    modifier = Modifier.size(14.dp).testTag("phone_keyboard_sound_toggle"),
                )
            }
            ToolbarPill(onClick = {
                isVibrationEnabled = !isVibrationEnabled
                sharedPrefs.edit { putBoolean(PHONE_KEYBOARD_VIBRATION_PREFERENCE, isVibrationEnabled) }
                if (isVibrationEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }) {
                Icon(
                    Icons.Default.Vibration,
                    if (isVibrationEnabled) uiResources.getString(R.string.ui_vibration_on) else uiResources.getString(R.string.ui_vibration_off),
                    tint = Color.White.copy(alpha = if (isVibrationEnabled) 1f else 0.5f),
                    modifier = Modifier.size(14.dp).testTag("phone_keyboard_vibration_toggle"),
                )
            }
            ToolbarPill(onClick = { inputView.showKeyboard() }) {
                Icon(Icons.Default.Keyboard, uiResources.getString(R.string.ui_show_keyboard), tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }

        // The rest of the screen is a target for bringing the keyboard back after it is dismissed.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { inputView.showKeyboard() }
                .testTag("phone_keyboard_surface"),
            contentAlignment = Alignment.Center,
        ) {
            // Zero-size host for the view that actually owns the IME connection.
            androidx.compose.runtime.key(inputView) { AndroidView(factory = { inputView }, modifier = Modifier.size(1.dp).alpha(0f)) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                val echoEntries = remember(latchRevision, echoClears) { echo.entries }
                KeystrokeEchoLine(echoEntries, keyRows.any { row -> row.any { it.id == "mod_cmd" || it.id.startsWith("cmd_") } })
                Text(
                    text = if (isConnected) {
                        uiResources.getString(R.string.ui_typing_straight_into_the_host_as_1_s, hostLayout.displayName) +
                            if (unicodeMode != UnicodeEntry.UnicodeEntryMode.OFF) " + ${unicodeMode.displayName}" else ""
                    } else {
                        uiResources.getString(R.string.ui_not_connected_nothing_is_being_sent)
                    },
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = uiResources.getString(R.string.ui_watch_the_host_s_screen_tap_here_if_the_keyboard_goes_away),
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
                if (composing.isNotEmpty()) {
                    // Some keyboards still compose a word before committing it; show it so the
                    // wait before it reaches the host does not look like a dropped keystroke.
                    Text(
                        text = uiResources.getString(R.string.ui_composing_1_s, composing),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        modifier = Modifier.testTag("phone_keyboard_composing"),
                    )
                }
                droppedNotice?.let { dropped ->
                    Text(
                        text = stringResource(R.string.input_unsupported, dropped.codePointCount(0, dropped.length)),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("phone_keyboard_dropped_notice"),
                    )
                }
                statusNotice?.let { status ->
                    Text(
                        text = status,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("phone_keyboard_status_notice"),
                    )
                }
                SendProgress(pending = { pendingStrokes }, onStop = ::stopSending)
            }
        }

        // Everything here goes to the *host*: "Back" is the host's back navigation (Alt+Left),
        // not this phone's back gesture.
        val latchStates = remember(latchRevision) { latch.snapshot() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (compact) {
                keyRows.forEach { KeyBarRow(it, latchStates, ::onKeyBarPress) }
                KeyBarRow(listOf("left", "up", "down", "right").map { checkNotNull(ImeKeyBar.byId(it)) },
                    latchStates, ::onKeyBarPress)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        keyRows.take(2).forEach { KeyBarRow(it, latchStates, ::onKeyBarPress) }
                    }
                    ArrowCluster(onPress = ::onKeyBarPress)
                }
                keyRows.drop(2).forEach { KeyBarRow(it, latchStates, ::onKeyBarPress) }
            }
        }
    }
}

@Composable
private fun KeyBarRow(
    keys: List<ImeKeyBar.KeyDef>,
    latchStates: Map<Int, ModifierLatch.State>,
    onPress: (ImeKeyBar.KeyDef) -> Unit,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val keyWidth = with(density) { keys.maxOf { measurer.measure(it.label, style).size.width }.toDp() + 8.dp }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val rowWidth = maxOf(maxWidth, keyWidth * keys.size + 4.dp * (keys.size - 1))
        Row(Modifier.horizontalScroll(rememberScrollState()).width(rowWidth),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (def in keys) {
                val state = (def.action as? ImeKeyBar.Action.Modifier)?.let { latchStates[it.keyCode] }
                KeyBarKey(def.label, state ?: ModifierLatch.State.OFF, Modifier.weight(1f), def.id) { onPress(def) }
            }
        }
    }
}

/**
 * How much of a long send (a clipboard, usually) is still queued, with a way to stop it. Takes the
 * count as a lambda so only this line redraws as it ticks down, not the whole screen.
 */
@Composable
private fun SendProgress(pending: () -> Int, onStop: () -> Unit) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val left = pending()
    if (left <= SHOW_PROGRESS_STROKES) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = uiResources.getQuantityString(R.plurals.ui_sending_1_d_keystrokes_to_go, left, left),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 11.sp,
            modifier = Modifier.testTag("phone_keyboard_send_progress"),
        )
        ToolbarPill(onClick = onStop) {
            Text(
                uiResources.getString(R.string.ui_stop),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("phone_keyboard_stop_sending"),
            )
        }
    }
}

/** The arrows as an inverted T on their own tinted panel, so they read as one control. */
@Composable
private fun ArrowCluster(onPress: (ImeKeyBar.KeyDef) -> Unit) {
    val (up, left, down, right) = ImeKeyBar.ARROW_CLUSTER
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .padding(4.dp)
            .testTag("phone_keyboard_arrows"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        @Composable
        fun Arrow(def: ImeKeyBar.KeyDef) = KeyBarKey(
            label = def.label,
            latchState = ModifierLatch.State.OFF,
            modifier = Modifier.width(40.dp),
            testTagSuffix = def.id,
            fontSize = 18.sp,
        ) { onPress(def) }
        Arrow(up)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Arrow(left)
            Arrow(down)
            Arrow(right)
        }
    }
}

/**
 * What was just sent, newest on the right: typed text as it would appear, other keys as labelled
 * caps. Scrolled to the end so the latest keystroke is always in view.
 */
@Composable
private fun KeystrokeEchoLine(entries: List<KeystrokeEcho.Entry>, apple: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .horizontalScroll(rememberScrollState(), reverseScrolling = true)
            .testTag("phone_keyboard_echo"),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entries.forEach { entry ->
            when (entry) {
                is KeystrokeEcho.Entry.Text -> Text(
                    text = entry.text,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                is KeystrokeEcho.Entry.Pasted -> PastedEcho(entry)
                is KeystrokeEcho.Entry.Key -> Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = (if (apple) entry.label.replace("Super+", "Cmd+") else entry.label) +
                            if (entry.count > 1) " ×${entry.count}" else "",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** A clipboard send in the echo: what was pasted, marked as a paste rather than typing. */
@Composable
private fun PastedEcho(entry: KeystrokeEcho.Entry.Pasted) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("phone_keyboard_echo_paste"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Default.ContentPaste, "Pasted", tint = accent, modifier = Modifier.size(16.dp))
        Text(
            text = entry.preview,
            color = Color.White,
            fontSize = 18.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
        if (entry.truncated) {
            Text(
                text = "${entry.length} chars",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun KeyBarKey(
    label: String,
    latchState: ModifierLatch.State,
    modifier: Modifier = Modifier,
    /** Distinguishes keys that share a label. */
    testTagSuffix: String,
    fontSize: TextUnit = 11.sp,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    // ONCE is outlined, LOCKED is filled, so the two are told apart at a glance.
    val background = when (latchState) {
        ModifierLatch.State.LOCKED -> accent
        else -> Color.White.copy(alpha = 0.12f)
    }
    val border = when (latchState) {
        ModifierLatch.State.OFF -> Color.White.copy(alpha = 0.08f)
        else -> accent
    }
    val textColor = if (latchState == ModifierLatch.State.LOCKED) MaterialTheme.colorScheme.onPrimary else Color.White
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .border(if (latchState == ModifierLatch.State.OFF) 1.dp else 2.dp, border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag("phone_keyboard_key_$testTagSuffix"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
