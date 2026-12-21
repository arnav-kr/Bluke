package dev.arnv.bluke.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Button
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription


import dev.arnv.bluke.R
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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


/** How long the record of sent keys stays up after the last keystroke. */
private const val ECHO_TIMEOUT_MILLIS = 2_000L

class PhoneDraft {
    var editing by mutableStateOf(false)
    var value by mutableStateOf(TextFieldValue())
    val text get() = value.text
    var interrupted by mutableStateOf(false)
}

private data class QueuedStroke(val epoch: Long, val code: Int, val press: Boolean, val generation: Long)

/** Queued strokes (about half a second's worth) above which progress and Stop are shown. */
private const val SHOW_PROGRESS_STROKES = 100

/**
 * Types on the host with whichever keyboard app the phone has installed.
 *
 * Live uses [PhoneKeyboardBridge] for direct input. Draft keeps edits local until an
 * explicit send and hands complete batches to the same paced, session-bound queue.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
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
    draft: PhoneDraft = remember { PhoneDraft() },
    keyboardVisible: Boolean = WindowInsets.isImeVisible,
    keyboardInsets: WindowInsets = WindowInsets.ime,
    touchpad: (@Composable () -> Unit)? = null,
) {
    dev.arnv.bluke.ui.theme.MyApplicationTheme(forceDark = true) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val view = LocalView.current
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
    var clipboardCount by remember { mutableIntStateOf(0) }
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
    val noticeTimeout = androidx.compose.ui.platform.LocalAccessibilityManager.current
        ?.calculateRecommendedTimeoutMillis(ECHO_TIMEOUT_MILLIS, containsText = true) ?: ECHO_TIMEOUT_MILLIS
    LaunchedEffect(statusNotice, isSending) {
        if (!isSending && statusNotice != null) {
            delay(noticeTimeout)
            statusNotice = null
        }
    }
    LaunchedEffect(latchRevision, isSending) {
        if (isSending) return@LaunchedEffect
        delay(noticeTimeout)
        if (echo.entries.isNotEmpty()) {
            echo.clear()
            echoClears++
        }
    }

    // Admit entire batches on the main thread so a full buffer never splits a down/up pair.
    val capacity = 32768
    var generation by remember { mutableLongStateOf(0L) }
    // The matching release always uses the original host epoch. A stale pointer-up
    // must never release a newer press, even if the same device has reconnected.
    val holds = remember { HeldShortcuts() }
    var heldKeys by remember { mutableStateOf(emptyList<Int>()) }
    fun releaseShortcut() {
        holds.clear()
        heldKeys = emptyList()
    }
    val strokeQueue = remember { Channel<QueuedStroke>(capacity) }
    // pendingStrokes counts strokes queued but not yet sent. Everything that touches it runs on
    // the main thread.
    fun enqueue(epoch: Long, code: Int, press: Boolean) {
        check(strokeQueue.trySend(QueuedStroke(epoch, code, press, generation)).isSuccess)
        pendingStrokes++
    }
    LaunchedEffect(strokeQueue) {
        for ((epoch, code, press, batch) in strokeQueue) {
            // Stop may run after a suspended receive has claimed a stroke but before it resumes.
            if (batch != generation) continue
            val sent = sendKey(epoch, code, press)
            pendingStrokes = (pendingStrokes - 1).coerceAtLeast(0)
            if (!sent) {
                while (strokeQueue.tryReceive().isSuccess) { /* drain */ }
                pendingStrokes = 0
                clipboardCount = 0
                releaseAll()
                statusNotice = uiResources.getString(R.string.ui_stopped_the_rest_was_not_sent)
                continue
            }
            if (pendingStrokes == 0) clipboardCount = 0
            if (pendingStrokes == 0 && draft.editing) {
                draft.value = TextFieldValue()
                draft.interrupted = false
                statusNotice = uiResources.getString(R.string.ime_done)
            }
            // Paced so hosts do not coalesce fast repeats of the same key.
            delay(4)
        }
    }

    /** Drops whatever has not gone out yet, such as the rest of a long clipboard send. */
    val editor = remember { androidx.compose.runtime.mutableStateOf<HidInputView?>(null) }
    fun stopSending() {
        releaseShortcut()
        editor.value?.let {
            it.discardComposition()
            if (it.isAttachedToWindow) context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.restartInput(it)
        }
        latch.clear()
        latchRevision++
        if (pendingStrokes == 0) return
        generation++
        while (strokeQueue.tryReceive().isSuccess) { /* drain */ }
        pendingStrokes = 0
        clipboardCount = 0
        // The last stroke out may have been a press whose release was just dropped.
        releaseAll()
        statusNotice = uiResources.getString(R.string.ui_stopped_the_rest_was_not_sent)
    }

    LaunchedEffect(isConnected) { if (!isConnected) stopSending() }

    // Leaving the app mid-send must not keep typing into the host where nobody is watching.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, view) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stopSending()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        val focusListener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (!focused && (pendingStrokes > 0 || heldKeys.isNotEmpty())) stopSending()
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        }
    }

    val bridge = remember(hostLayout, unicodeMode) {
        PhoneKeyboardBridge(
            hostLayout = { hostLayout },
            unicodeMode = { unicodeMode },
            modifiers = latch,
            emit = { strokes ->
                releaseShortcut()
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

    fun queueText(epoch: Long, text: String) {
        releaseShortcut()
        if (text.length > 4096 || pendingStrokes > 0) {
            statusNotice = uiResources.getString(if (draft.editing) R.string.ime_limit else R.string.input_clip_limit)
            return
        }
        val translation = HidCharMap.translate(text, hostLayout, unicodeMode)
        if (translation.events.size > capacity || translation.events.isEmpty() || translation.droppedChars.isNotEmpty()) {
            statusNotice = uiResources.getString(if (translation.events.size > capacity) R.string.ime_limit else R.string.ime_invalid)
            return
        }
        if (draft.editing) draft.interrupted = true
        droppedNotice = null
        latch.clear()
        translation.events.forEach { enqueue(epoch, it.keyCode, it.isPress) }
        echo.clear()
        latchRevision++
        clipboardCount = if (draft.editing) 0 else text.codePointCount(0, text.length)
        statusNotice = null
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
        queueText(epoch, text)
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

    if (!draft.editing) DisposableEffect(inputView) {
        editor.value = inputView
        onDispose {
            inputView.discardComposition()
            editor.value = null
        }
    }

    val focus = remember { FocusRequester() }
    val softwareKeyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(inputView, draft.editing) {
        withFrameNanos { }
        if (draft.editing) {
            focus.requestFocus()
            softwareKeyboard?.show()
        } else {
            // Let the previous text input session finish requesting its hide before showing Live.
            inputView.requestFocus()
            withFrameNanos { }
            if (inputView.isAttachedToWindow) inputView.showKeyboard()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            releaseShortcut()
            strokeQueue.close()
            // A latched or mid-burst modifier must not stay held on the host after we leave.
            latch.clear()
            releaseAll()
        }
    }

    fun holdKey(def: ImeKeyBar.KeyDef): (() -> Unit)? {
        if (draft.editing || !view.hasWindowFocus() || pendingStrokes != 0) return null
        val epoch = inputEpoch() ?: return null
        inputView.flushComposition()
        if (pendingStrokes != 0) return null
        val keys = def.action.holdCodes(hostLayout)
        if (keys.isEmpty()) {
            if (def.action is ImeKeyBar.Action.Char) bridge.typeText(def.action.char.toString())
            return null
        }
        val release = holds.press(epoch, latch.active() + keys, sendKey) ?: return null
        heldKeys = holds.keys
        latch.consumeOnce()
        latchRevision++
        val soundKey = keys.last()
        val played = isSoundEnabled && soundSynth.playEdge(soundKey, true)
        if (isVibrationEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        return {
            release()
            if (played && isSoundEnabled) soundSynth.playEdge(soundKey, false)
            heldKeys = holds.keys
        }
    }
    LaunchedEffect(isConnected) { if (!isConnected) releaseShortcut() }

    fun onKeyBarPress(def: ImeKeyBar.KeyDef) {
        if (heldKeys.isNotEmpty() && def.action !is ImeKeyBar.Action.Special) {
            holdKey(def)?.invoke()
            return
        }
        inputView.flushComposition()
        when (val action = def.action) {
            ImeKeyBar.Action.Empty -> Unit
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

    var usePad by remember(sharedPrefs) { mutableStateOf(sharedPrefs.getBoolean("ime_touchpad", false)) }
    val padActive = usePad && touchpad != null && isConnected && !draft.editing
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    // Only the active editor may own an input connection. Animate its entry without
    // keeping a second, outgoing IME or touchpad alive during the transition.
    val editingMode = draft.editing
    val entry = remember { Animatable(1f) }
    var previousMode by remember { mutableStateOf(editingMode) }
    LaunchedEffect(editingMode) {
        if (previousMode != editingMode) {
            previousMode = editingMode
            entry.snapTo(0f)
            entry.animateTo(1f, motion.fastEffectsSpec())
        }
    }
    val revealEditor = Modifier.graphicsLayer {
        alpha = entry.value
        translationY = 8.dp.toPx() * (1f - entry.value)
    }
    val modes: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier.padding(horizontal = 12.dp).testTag("phone_modes"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                Row(Modifier.widthIn(max = 228.dp).fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    listOf(false, true).forEachIndexed { index, editing ->
                        val selected = draft.editing == editing
                        val base = ToggleButtonDefaults.colors()
                        val fill by animateColorAsState(
                            if (selected) base.checkedContainerColor else base.containerColor,
                            motion.fastEffectsSpec(), label = "Mode background")
                        val ink by animateColorAsState(
                            if (selected) base.checkedContentColor else base.contentColor,
                            motion.fastEffectsSpec(), label = "Mode label")
                        ToggleButton(checked = selected,
                            colors = base.copy(containerColor = fill, checkedContainerColor = fill,
                                contentColor = ink, checkedContentColor = ink), enabled = !isSending, modifier = Modifier.weight(1f).semantics { role = androidx.compose.ui.semantics.Role.RadioButton },
                            shapes = connectedChoiceShapes(index, 1),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            onCheckedChange = {
                            if (!selected) {
                                releaseShortcut()
                                inputView.discardComposition()
                                latch.clear()
                                latchRevision++
                                echo.clear()
                                composing = ""
                                statusNotice = null
                                droppedNotice = null
                                draft.editing = editing
                            } else if (!editing) inputView.showKeyboard()
                        }) {
                            if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.2f) {
                                Icon(if (editing) Icons.Default.Edit else Icons.Default.Keyboard, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(stringResource(if (editing) R.string.ime_draft else R.string.ime_live), maxLines = 1)
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = draft.editing,
                enter = fadeIn(motion.fastEffectsSpec()) + androidx.compose.animation.expandHorizontally(motion.fastSpatialSpec()),
                exit = fadeOut(motion.fastEffectsSpec()) + androidx.compose.animation.shrinkHorizontally(motion.fastSpatialSpec()),
            ) {
                if (isSending) Button(contentPadding = PaddingValues(horizontal = 16.dp), onClick = ::stopSending) { Text(stringResource(R.string.ui_stop)) }
                else Button(contentPadding = PaddingValues(horizontal = 16.dp), enabled = draft.editing && isConnected && draft.text.isNotEmpty(), onClick = {
                    val epoch = inputEpoch()
                    if (epoch != null) queueText(epoch, draft.text)
                    else statusNotice = uiResources.getString(R.string.ui_host_offline)
                }) { Text(stringResource(R.string.ime_send)) }
            }
            if (!draft.editing) {
                val active = remember(latchRevision) { latch.snapshot().values }
                val state = when {
                    ModifierLatch.State.LOCKED in active -> R.string.ime_locked
                    ModifierLatch.State.ONCE in active -> R.string.ime_once
                    else -> null
                }
                if (state != null) Text(stringResource(state), style = MaterialTheme.typography.labelMedium,
                    color = colors.primary, maxLines = 1)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.surface)
        .windowInsetsPadding(WindowInsets.safeDrawing).windowInsetsPadding(keyboardInsets)
        .testTag("phone_keyboard_view_root")) {
        val short = maxHeight < 264.dp && maxWidth >= 560.dp
        val modeName = stringResource(R.string.ui_phone_keyboard)
        val labelStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val labelWidth = remember(modeName, labelStyle, measurer, density) {
            with(density) { measurer.measure(modeName, labelStyle).size.width.toDp() }
        }
        val centerWidth = if (short) 302.dp else 8.dp
        val actionCount = when {
            draft.editing -> 3
            touchpad == null -> 4
            else -> 5
        }
        // Two navigation buttons, the action group, and a gap on each side of the center.
        val buttonWidth = ToolbarIconSize + ToolbarPillInset * 2
        val requiredWidth = ToolbarEdge * 2 + (buttonWidth + ToolbarGap) * (actionCount + 2) + centerWidth
        val showName = maxWidth >= requiredWidth + 4.dp + labelWidth
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            CompactInputToolbar(Modifier.testTag("phone_toolbar"), Color.Transparent) {
                Row(Modifier.testTag("phone_toolbar_navigation"), horizontalArrangement = Arrangement.spacedBy(ToolbarGap)) {
                    ToolbarPill(tonal = true, hint = stringResource(R.string.ui_close), onClick = { softwareKeyboard?.hide(); onClose() }) {
                        Icon(Icons.Default.Close, stringResource(R.string.ui_close), Modifier.size(ToolbarIconSize), colors.onSecondaryContainer)
                    }
                    ToolbarPill(tonal = true, hint = stringResource(R.string.ui_next_input_mode), onLongClick = { context.startActivity(Intent(context, QuickCycleActivity::class.java)) },
                        onClick = {
                            val enabled = sharedPrefs.enabledInputModes()
                            val next = (enabled.indexOfFirst { it.id == launchMode } + 1) % enabled.size
                            if (enabled[next].id != launchMode) {
                                softwareKeyboard?.hide()
                                onModeChange(enabled[next].id)
                            }
                        }) {
                        Icon(Icons.Default.PhoneAndroid, stringResource(R.string.ui_switch_mode_action), Modifier.size(ToolbarIconSize), colors.onSecondaryContainer)
                        if (showName) Text(modeName, Modifier.padding(start = 4.dp), colors.onSecondaryContainer, maxLines = 1, style = labelStyle)
                    }
                }
                if (short) modes(Modifier.width(centerWidth).padding(vertical = 5.dp))
                else Spacer(Modifier.width(centerWidth))
                Row(Modifier.testTag("phone_toolbar_actions"), horizontalArrangement = Arrangement.spacedBy(ToolbarGap)) {
                    if (!draft.editing && touchpad != null) {
                        ToolbarPill(tonal = true, hint = stringResource(if (usePad) R.string.desk_hide else R.string.desk_show), modifier = Modifier.testTag("live_pad_toggle"), onClick = {
                            usePad = !usePad
                            sharedPrefs.edit { putBoolean("ime_touchpad", usePad) }
                            if (usePad && short) inputView.hideKeyboard()
                        }) {
                            Icon(androidx.compose.ui.res.painterResource(if (usePad) R.drawable.ic_touchpad else R.drawable.ic_touchpad_off),
                                stringResource(if (usePad) R.string.desk_hide else R.string.desk_show), Modifier.size(ToolbarIconSize), colors.onSecondaryContainer)
                        }
                    }
                    if (!draft.editing) ToolbarPill(tonal = true, hint = stringResource(R.string.ui_type_the_clipboard_on_the_host), onClick = { sendClipboard(); feedback() }) {
                        Icon(Icons.Default.ContentPasteGo, stringResource(R.string.ui_type_the_clipboard_on_the_host),
                            Modifier.size(ToolbarIconSize).testTag("phone_keyboard_paste"), colors.onSecondaryContainer)
                    }
                    ToolbarPill(tonal = true, hint = stringResource(if (isSoundEnabled) R.string.ui_key_sounds_on else R.string.ui_key_sounds_off), onClick = {
                        isSoundEnabled = !isSoundEnabled
                        sharedPrefs.edit { putBoolean(PHONE_KEYBOARD_SOUND_PREFERENCE, isSoundEnabled) }
                        if (isSoundEnabled) soundSynth.playPress()
                    }) {
                        Icon(if (isSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            stringResource(if (isSoundEnabled) R.string.ui_key_sounds_on else R.string.ui_key_sounds_off),
                            Modifier.size(ToolbarIconSize).testTag("phone_keyboard_sound_toggle"), colors.onSecondaryContainer)
                    }
                    ToolbarPill(tonal = true, hint = stringResource(if (isVibrationEnabled) R.string.ui_disable_vibration else R.string.ui_enable_vibration), onClick = {
                        isVibrationEnabled = !isVibrationEnabled
                        sharedPrefs.edit { putBoolean(PHONE_KEYBOARD_VIBRATION_PREFERENCE, isVibrationEnabled) }
                        if (isVibrationEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }) {
                        VibrationIcon(isVibrationEnabled, Modifier.size(ToolbarIconSize).testTag("phone_keyboard_vibration_toggle"), colors.onSecondaryContainer)
                    }
                    ToolbarPill(tonal = true, hint = stringResource(R.string.ui_settings), onClick = {
                        context.startActivity(Intent(context, dev.arnv.bluke.KeyboardSettingsActivity::class.java).putExtra("phone_keyboard", true))
                    }) { Icon(Icons.Default.Settings, stringResource(R.string.ui_settings), Modifier.size(ToolbarIconSize), colors.onSecondaryContainer) }
                }
            }
            if (draft.editing) {
                val finished = statusNotice == stringResource(R.string.ime_done)
                val notice = when {
                    !isConnected -> stringResource(R.string.ui_host_offline)
                    isSending || finished -> null
                    statusNotice != null -> statusNotice
                    draft.interrupted -> stringResource(R.string.ui_stopped_the_rest_was_not_sent)
                    '\n' in draft.text -> stringResource(R.string.ime_lines)
                    else -> null
                }
                androidx.compose.animation.AnimatedContent(notice, label = "Draft status") { message ->
                    if (message != null) Text(message, Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
                }
                DisposableEffect(draft) {
                    // Retain the local selection when the editor is recreated, never an old IME composition.
                    onDispose { draft.value = draft.value.copy(composition = null) }
                }
                OutlinedTextField(
                    value = draft.value,
                    onValueChange = { value ->
                        if (!isSending) {
                            if (value.text != draft.text) {
                                statusNotice = null
                                draft.interrupted = false
                            }
                            draft.value = value
                        }
                    },
                    modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth().padding(12.dp)
                        .then(revealEditor).focusRequester(focus).testTag("phone_draft"),
                    // onValueChange freezes the batch. Toggling readOnly would tear down
                    // the IME, then reopen it even when the user had dismissed it.
                    placeholder = {
                        androidx.compose.animation.AnimatedContent(
                            targetState = finished && isConnected,
                            transitionSpec = {
                                fadeIn(motion.fastEffectsSpec()) + androidx.compose.animation.scaleIn(
                                    animationSpec = motion.fastSpatialSpec(), initialScale = .94f,
                                ) togetherWith fadeOut(motion.fastEffectsSpec())
                            },
                            label = "Draft sent",
                        ) { done ->
                            if (done) Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.CheckCircle, null, tint = colors.primary)
                                Text(stringResource(R.string.ime_done), color = colors.onSurface)
                            } else Text(stringResource(R.string.ime_hint))
                        }
                    },
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = true),
                    shape = MaterialTheme.shapes.large,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = MaterialTheme.colorScheme.onSurface, unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant, unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        focusedContainerColor = colors.surfaceContainerHigh,
                        unfocusedContainerColor = colors.surfaceContainerHigh,
                        focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent, cursorColor = colors.primary)
                )
            } else {
                // The rest of the screen is a target for bringing the keyboard back after it is dismissed.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(if (padActive) Modifier else Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { inputView.showKeyboard() })
                        .then(revealEditor).testTag("phone_keyboard_surface"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (padActive) {
                        Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)
                            .clip(MaterialTheme.shapes.extraLarge).background(colors.surfaceContainerHigh)
                            .testTag("live_touchpad")) {
                            touchpad?.invoke()
                        }
                    }
                    // Zero-size host for the view that actually owns the IME connection.
                    androidx.compose.runtime.key(inputView) { AndroidView(factory = { inputView }, modifier = Modifier.size(1.dp).alpha(0f)) }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.align(if (padActive) Alignment.TopCenter else Alignment.Center)
                            .padding(horizontal = 16.dp, vertical = if (padActive) 12.dp else 0.dp),
                    ) {
                        val echoEntries = remember(latchRevision, echoClears) { echo.entries }
                        if (echoEntries.isNotEmpty()) KeystrokeEchoLine(echoEntries,
                            keyRows.any { row -> row.any { it.id == "mod_cmd" || it.id.startsWith("cmd_") } })
                        if (!isConnected) {
                            Text(stringResource(R.string.ui_not_connected_nothing_is_being_sent),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val docked = keyboardInsets.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
                        if (!keyboardVisible && !docked && !isSending) {
                            FilledTonalButton(onClick = { inputView.showKeyboard() }) {
                                Icon(Icons.Default.Keyboard, null, Modifier.size(ButtonDefaults.IconSize))
                                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                Text(stringResource(R.string.ui_show_keyboard))
                            }
                        }
                        if (composing.isNotEmpty()) {
                            // Some keyboards still compose a word before committing it; show it so the
                            // wait before it reaches the host does not look like a dropped keystroke.
                            Text(
                                text = uiResources.getString(R.string.ui_composing_1_s, composing),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("phone_keyboard_composing"),
                            )
                        }
                        droppedNotice?.let { dropped ->
                            Text(
                                text = stringResource(R.string.input_unsupported, dropped.codePointCount(0, dropped.length)),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("phone_keyboard_dropped_notice"),
                            )
                        }
                        val message = statusNotice ?: if (isSending && clipboardCount > 0)
                            uiResources.getQuantityString(R.plurals.ui_typing_1_d_characters_from_the_clipboard, clipboardCount, clipboardCount)
                        else null
                        androidx.compose.animation.AnimatedContent(message, label = "Send status") { status ->
                            if (status != null) Text(
                                text = status,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("phone_keyboard_status_notice"),
                            )
                        }
                        SendProgress(pending = { pendingStrokes }, onStop = ::stopSending)
                    }
                }

            }
            if (!short) modes(Modifier.widthIn(max = 680.dp).fillMaxWidth())
            AnimatedVisibility(
                visible = !draft.editing,
                enter = expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Top) +
                    fadeIn(motion.fastEffectsSpec()),
                exit = shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Top) +
                    fadeOut(motion.fastEffectsSpec()),
            ) {
                val latchStates = remember(latchRevision) { latch.snapshot() }
                ShortcutRail(keyRows, latchStates, holdKey = ::holdKey, heldKeys = heldKeys) { _, _, def ->
                    if (!draft.editing) onKeyBarPress(def)
                }
            }
            if (!short) {
                val bottom by androidx.compose.animation.core.animateDpAsState(
                    if (draft.editing) 8.dp else 0.dp, motion.fastSpatialSpec(), label = "Draft inset")
                Spacer(Modifier.height(bottom.coerceAtLeast(0.dp)))
            }
        }
    }
}
}

@Composable
internal fun ShortcutRail(
    rows: List<List<ImeKeyBar.KeyDef>>,
    latchStates: Map<Int, ModifierLatch.State> = emptyMap(),
    selectedRow: Int = -2,
    selectedKey: Int = -1,
    holdKey: ((ImeKeyBar.KeyDef) -> (() -> Unit)?)? = null,
    heldKeys: List<Int> = emptyList(),
    onKey: (Int, Int, ImeKeyBar.KeyDef) -> Unit,
) {
    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        val columns = rows.maxOfOrNull { keys -> keys.sumOf { it.span } } ?: 0
        ShortcutGrid(columns, Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())) { unit ->
            rows.forEachIndexed { index, keys ->
                KeyBarRow(keys, latchStates, if (selectedRow == index) selectedKey else -1, unit,
                    holdKey = holdKey, heldKeys = heldKeys) { col, def ->
                    onKey(index, col, def)
                }
            }
        }
    }
}

private fun shortcutIcon(id: String) = when (id) {
    "home" -> Icons.Default.FirstPage
    "end" -> Icons.AutoMirrored.Filled.LastPage
    "pgup" -> Icons.Default.KeyboardDoubleArrowUp
    "pgdn" -> Icons.Default.KeyboardDoubleArrowDown
    "alt_tab" -> Icons.Default.FlipToFront
    "undo" -> Icons.AutoMirrored.Filled.Undo
    "redo" -> Icons.AutoMirrored.Filled.Redo
    "copy" -> Icons.Default.ContentCopy
    "paste" -> Icons.Default.ContentPaste
    "send_clipboard" -> Icons.Default.ContentPasteGo
    "cut" -> Icons.Default.ContentCut
    "save" -> Icons.Default.Save
    "select_all" -> Icons.Default.SelectAll
    "find" -> Icons.Default.Search
    "nav_back" -> Icons.AutoMirrored.Filled.ArrowBack
    "nav_fwd" -> Icons.AutoMirrored.Filled.ArrowForward
    "super" -> Icons.Default.Window
    "space" -> Icons.Default.SpaceBar
    "printscreen" -> Icons.Default.ScreenshotMonitor
    "up" -> Icons.Default.KeyboardArrowUp
    "down" -> Icons.Default.KeyboardArrowDown
    "left" -> Icons.AutoMirrored.Filled.KeyboardArrowLeft
    "right" -> Icons.AutoMirrored.Filled.KeyboardArrowRight
    "enter" -> Icons.AutoMirrored.Filled.KeyboardReturn
    "backspace", "del" -> Icons.AutoMirrored.Filled.Backspace
    "mod_shift" -> Icons.Default.KeyboardCapslock
    "tab" -> Icons.AutoMirrored.Filled.KeyboardTab
    else -> null
}


// Measure a column once in whole pixels, so a span always ends on the same
// boundary as the corresponding number of individual keys. Labels never set width.
@Composable
internal fun ShortcutGrid(
    columns: Int,
    modifier: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    content: @Composable (androidx.compose.ui.unit.Dp) -> Unit,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val count = maxOf(1, columns)
        val unit = with(androidx.compose.ui.platform.LocalDensity.current) {
            (constraints.maxWidth / count).coerceIn(40.dp.roundToPx(), 88.dp.roundToPx()).toDp()
        }
        val indicator = MaterialTheme.colorScheme.onSurfaceVariant
        Column(Modifier.drawWithContent {
            drawContent()
            if (scroll.maxValue in 1 until Int.MAX_VALUE) {
                val width = size.width * size.width / (size.width + scroll.maxValue)
                val left = (size.width - width) * scroll.value / scroll.maxValue
                drawRoundRect(indicator.copy(alpha = .65f), androidx.compose.ui.geometry.Offset(left, size.height - 3.dp.toPx()),
                    androidx.compose.ui.geometry.Size(width, 2.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
            }
        }.horizontalScroll(scroll).width(unit * count)) {
            content(unit)
        }
    }
}

@Composable
internal fun KeyBarRow(
    keys: List<ImeKeyBar.KeyDef>,
    latchStates: Map<Int, ModifierLatch.State>,
    selected: Int,
    unit: androidx.compose.ui.unit.Dp,
    cell: (Int) -> Modifier = { Modifier },
    emptySlot: (@Composable (Modifier, Int) -> Unit)? = null,
    holdKey: ((ImeKeyBar.KeyDef) -> (() -> Unit)?)? = null,
    heldKeys: List<Int> = emptyList(),
    onPress: (Int, ImeKeyBar.KeyDef) -> Unit,
) {
    Row {
        for ((index, def) in keys.withIndex()) {
            val code = when (val action = def.action) {
                is ImeKeyBar.Action.Modifier -> action.keyCode
                is ImeKeyBar.Action.Key -> action.keyCode
                is ImeKeyBar.Action.Combo -> action.keyCode
                else -> null
            }
            val state = when {
                index == selected || code in heldKeys -> ModifierLatch.State.ONCE
                else -> if (def.action is ImeKeyBar.Action.Modifier) latchStates[code] else null
            }
            val slot = Modifier.width(unit * def.span).then(cell(index))
            if (def.action == ImeKeyBar.Action.Empty) {
                if (emptySlot != null) emptySlot(slot, index) else Spacer(slot.height(48.dp))
            } else {
                val key = if (holdKey != null && def.action !is ImeKeyBar.Action.Special) {
                    val begin by rememberUpdatedState(holdKey)
                    slot.pointerInput(def.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                            if (longPress.id != down.id) return@awaitEachGesture
                            val end = begin(def)
                            try {
                                while (true) {
                                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                        .firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                }
                            } finally { end?.invoke() }
                        }
                    }
                } else slot
                KeyBarKey(def.label, state ?: ModifierLatch.State.OFF, key, def.id) { onPress(index, def) }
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
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.testTag("phone_keyboard_send_progress"),
        )
        ToolbarPill(onClick = onStop) {
            Text(
                uiResources.getString(R.string.ui_stop),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("phone_keyboard_stop_sending"),
            )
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
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                is KeystrokeEcho.Entry.Pasted -> PastedEcho(entry)
                is KeystrokeEcho.Entry.Key -> Box(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    val icon = when (entry.label) {
                        "←" -> Icons.AutoMirrored.Filled.KeyboardArrowLeft to stringResource(R.string.ui_left)
                        "→" -> Icons.AutoMirrored.Filled.KeyboardArrowRight to stringResource(R.string.ui_right)
                        "↑" -> Icons.Default.KeyboardArrowUp to stringResource(R.string.ui_up)
                        "↓" -> Icons.Default.KeyboardArrowDown to stringResource(R.string.ui_down)
                        "⌫" -> Icons.AutoMirrored.Filled.Backspace to "Backspace"
                        "⏎" -> Icons.AutoMirrored.Filled.KeyboardReturn to "Enter"
                        else -> null
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (icon != null) CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
                        ) { Icon(icon.first, icon.second, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface) }
                        val label = if (icon != null) "" else if (apple) entry.label.replace("Super+", "Cmd+") else entry.label
                        if (label.isNotEmpty() || entry.count > 1) Text(
                        text = label + if (entry.count > 1) " ×${entry.count}" else "",
                        color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** A clipboard send in the echo: what was pasted, marked as a paste rather than typing. */
@Composable
private fun PastedEcho(entry: KeystrokeEcho.Entry.Pasted) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = Modifier
            .clip(shape)
            .background(accent.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("phone_keyboard_echo_paste"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Default.ContentPaste, "Pasted", tint = accent, modifier = Modifier.size(16.dp))
        Text(
            text = entry.preview,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
        if (entry.truncated) {
            Text(
                text = "${entry.length} chars",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelSmall,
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
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onceLabel = stringResource(R.string.ime_once)
    val lockLabel = stringResource(R.string.ime_locked)
    // The dot marks a lock independently of the chosen accent.
    val background = when (latchState) {
        ModifierLatch.State.LOCKED -> accent
        ModifierLatch.State.ONCE -> MaterialTheme.colorScheme.secondaryContainer
        else -> Color.Transparent
    }
    val textColor = when (latchState) {
        ModifierLatch.State.ONCE -> MaterialTheme.colorScheme.onSecondaryContainer
        ModifierLatch.State.LOCKED -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(48.dp)
            .semantics {
                if (latchState != ModifierLatch.State.OFF)
                    stateDescription = if (latchState == ModifierLatch.State.LOCKED) lockLabel else onceLabel
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .testTag("phone_keyboard_key_$testTagSuffix"),
        contentAlignment = Alignment.Center,
    ) {
        // Keep the entire cell interactive, including the gutter between painted keys.
        Box(Modifier.matchParentSize().padding(horizontal = 3.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(background)
            .indication(interaction, androidx.compose.material3.ripple(color = textColor)))
        if (latchState == ModifierLatch.State.LOCKED) {
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 9.dp).size(4.dp)
                .background(textColor, androidx.compose.foundation.shape.CircleShape))
        }
        val symbol = shortcutIcon(testTagSuffix)
        if (symbol != null) {
            val description = ImeKeyBar.byId(testTagSuffix)?.pickerName() ?: label
            Icon(symbol, description, Modifier.size(21.dp).scale(if (testTagSuffix == "del") -1f else 1f, 1f), tint = textColor)
        } else if (label.startsWith("Cmd+")) {
            Row(Modifier.clearAndSetSemantics { contentDescription = label },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Icon(Icons.Default.KeyboardCommandKey, null, Modifier.size(15.dp), tint = textColor)
                if (testTagSuffix == "cmd_tab") {
                    Icon(Icons.AutoMirrored.Filled.KeyboardTab, null, Modifier.size(16.dp), tint = textColor)
                } else Text(label.substringAfter('+'), color = textColor, maxLines = 1,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        } else Text(
            text = label,
            color = textColor,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
