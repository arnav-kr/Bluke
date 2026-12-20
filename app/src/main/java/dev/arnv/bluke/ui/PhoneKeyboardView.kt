package dev.arnv.bluke.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Button
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription


import dev.arnv.bluke.R
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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

private val PhoneKeyboardCanvasColor = Color(0xFF1D1D1D)

/** How long the record of sent keys stays up after the last keystroke. */
private const val ECHO_TIMEOUT_MILLIS = 4_000L

class PhoneDraft {
    var editing by mutableStateOf(false)
    var text by mutableStateOf("")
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
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val view = LocalView.current
    val compact = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width < 388.dp ||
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
    var generation by remember { mutableLongStateOf(0L) }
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
                releaseAll()
                statusNotice = uiResources.getString(R.string.ui_stopped_the_rest_was_not_sent)
                continue
            }
            if (pendingStrokes == 0 && draft.editing) {
                draft.text = ""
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
            if (!focused && pendingStrokes > 0) stopSending()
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
        statusNotice = if (draft.editing) null else uiResources.getQuantityString(R.plurals.ui_typing_1_d_characters_from_the_clipboard, text.codePointCount(0, text.length), text.codePointCount(0, text.length))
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
        } else inputView.showKeyboard()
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
            .windowInsetsPadding(keyboardInsets)
            .testTag("phone_keyboard_view_root"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CompactInputToolbar {
            Row(Modifier.testTag("phone_toolbar_navigation"), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ToolbarPill(onClick = {
                    softwareKeyboard?.hide()
                    onClose()
                }) {
                    Icon(Icons.Default.Close, uiResources.getString(R.string.ui_close), tint = Color.White, modifier = Modifier.size(16.dp))
                    if (!compact && androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width >= 460.dp) {
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.ui_close), color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                ToolbarPill(
                    onClick = {
                        val enabled = sharedPrefs.enabledInputModes()
                        val index = enabled.indexOfFirst { it.id == launchMode }
                        softwareKeyboard?.hide()
                        onModeChange(enabled[(index + 1) % enabled.size].id)
                    },
                    onLongClick = {
                        context.startActivity(Intent(context, QuickCycleActivity::class.java))
                    },
                ) {
                    Icon(Icons.Default.PhoneAndroid, uiResources.getString(R.string.ui_switch_mode_action), tint = Color.White, modifier = Modifier.size(16.dp))
                    if (!compact && androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width >= 460.dp) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            uiResources.getString(R.string.ui_phone_keyboard),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Row(Modifier.testTag("phone_toolbar_actions"), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!draft.editing) ToolbarPill(onClick = {
                    sendClipboard()
                    feedback()
                }) {
                    Icon(Icons.Default.ContentPasteGo, stringResource(R.string.ui_type_the_clipboard_on_the_host),
                        tint = Color.White, modifier = Modifier.size(16.dp).testTag("phone_keyboard_paste"))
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
                        modifier = Modifier.size(16.dp).testTag("phone_keyboard_sound_toggle"),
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
                        modifier = Modifier.size(16.dp).testTag("phone_keyboard_vibration_toggle"),
                    )
                }
                ToolbarPill(onClick = {
                    context.startActivity(Intent(context, dev.arnv.bluke.KeyboardSettingsActivity::class.java))
                }) {
                    Icon(Icons.Default.Settings, stringResource(R.string.ui_settings), tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("phone_modes"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f).selectableGroup().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                listOf(false, true).forEach { editing ->
                    val selected = draft.editing == editing
                    ToggleButton(checked = selected, enabled = !isSending,
                        shapes = if (editing) ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else ButtonGroupDefaults.connectedLeadingButtonShapes(),
                        modifier = Modifier.semantics { role = Role.RadioButton },
                        onCheckedChange = {
                            if (!selected) {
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
                        Icon(if (editing) Icons.Default.Edit else Icons.Default.Keyboard, null,
                            Modifier.size(ToggleButtonDefaults.IconSize))
                        Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                        Text(stringResource(if (editing) R.string.ime_draft else R.string.ime_live))
                    }
                }
            }
            if (draft.editing) {
                if (isSending) Button(onClick = ::stopSending) { Text(stringResource(R.string.ui_stop)) }
                else Button(enabled = isConnected && draft.text.isNotEmpty(), onClick = {
                    val epoch = inputEpoch()
                    if (epoch != null) queueText(epoch, draft.text)
                    else statusNotice = uiResources.getString(R.string.ui_host_offline)
                }) { Text(stringResource(R.string.ime_send)) }
            } else {
                Text(hostLayout.displayName + if (unicodeMode != UnicodeEntry.UnicodeEntryMode.OFF) " + ${unicodeMode.displayName}" else "",
                    Modifier.widthIn(max = 124.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium, color = Color.LightGray)
            }
        }
        if (draft.editing) {
            val notice = when {
                !isConnected -> stringResource(R.string.ui_host_offline)
                isSending -> null
                statusNotice != null -> statusNotice
                draft.interrupted -> stringResource(R.string.ui_stopped_the_rest_was_not_sent)
                '\n' in draft.text -> stringResource(R.string.ime_lines)
                else -> null
            }
            if (notice != null) Text(notice, Modifier.padding(horizontal = 16.dp), color = Color.White, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = draft.text,
                onValueChange = { draft.text = it; statusNotice = null; draft.interrupted = false },
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)
                    .fillMaxWidth().weight(1f)
                    .focusRequester(focus).testTag("phone_draft"),
                readOnly = isSending,
                placeholder = { Text(stringResource(R.string.ime_hint)) },
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = true),
                shape = MaterialTheme.shapes.large,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedPlaceholderColor = Color.LightGray, unfocusedPlaceholderColor = Color.LightGray,
                    focusedContainerColor = Color.White.copy(alpha = 0.08f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent, cursorColor = Color.White)
            )
        } else {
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
                    if (echoEntries.isNotEmpty()) KeystrokeEchoLine(echoEntries,
                        keyRows.any { row -> row.any { it.id == "mod_cmd" || it.id.startsWith("cmd_") } })
                    if (!isConnected) {
                        Text(stringResource(R.string.ui_not_connected_nothing_is_being_sent),
                            style = MaterialTheme.typography.bodyMedium, color = Color.LightGray)
                    }
                    if (!keyboardVisible && !isSending) {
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
                    statusNotice?.let { status ->
                        Text(
                            text = status,
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall,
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
            val rows = remember(keyRows, compact) {
                val extra = listOf("backspace", "enter").filter { id -> keyRows.flatten().none { it.id == id } }
                    .map { checkNotNull(ImeKeyBar.byId(it)) }
                val paired = List(2) { row -> keyRows.getOrNull(row).orEmpty() + listOfNotNull(extra.getOrNull(row)) }
                if (compact) listOf(paired.first()) + paired.last().chunked(3) else paired.filter { it.isNotEmpty() }
            }
            CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (compact && rows.first().isNotEmpty()) KeyBarRow(rows.first(), latchStates, ::onKeyBarPress)
                    keyRows.drop(2).forEach { KeyBarRow(it, latchStates, ::onKeyBarPress) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            rows.drop(if (compact) 1 else 0).forEach { KeyBarRow(it, latchStates, ::onKeyBarPress) }
                        }
                        ArrowCluster(onPress = ::onKeyBarPress)
                    }
                }
            }
        }
    }
}

private val iconKeys = setOf("home", "end", "copy", "paste", "up", "left", "right", "down", "tab", "backspace", "enter", "mod_shift")

@Composable
private fun KeyBarRow(
    keys: List<ImeKeyBar.KeyDef>,
    latchStates: Map<Int, ModifierLatch.State>,
    onPress: (ImeKeyBar.KeyDef) -> Unit,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val keyWidth = with(density) {
        keys.maxOf { if (it.id in iconKeys) 0 else measurer.measure(it.label, style).size.width }.toDp() + 6.dp
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val rowWidth = maxOf(maxWidth, maxOf(36.dp, keyWidth) * keys.size + 4.dp * (keys.size - 1))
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
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.testTag("phone_keyboard_send_progress"),
        )
        ToolbarPill(onClick = onStop) {
            Text(
                uiResources.getString(R.string.ui_stop),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("phone_keyboard_stop_sending"),
            )
        }
    }
}

/** The arrows as an inverted T with fixed physical directions. */
@Composable
private fun ArrowCluster(onPress: (ImeKeyBar.KeyDef) -> Unit) {
    val (up, left, down, right) = ImeKeyBar.ARROW_CLUSTER
    Column(
        modifier = Modifier.testTag("phone_keyboard_arrows"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        @Composable
        fun Arrow(def: ImeKeyBar.KeyDef) = KeyBarKey(
            label = def.label,
            latchState = ModifierLatch.State.OFF,
            modifier = Modifier.width(40.dp),
            testTagSuffix = def.id,
        ) { onPress(def) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Arrow(checkNotNull(ImeKeyBar.byId("home")))
            Arrow(up)
            Arrow(checkNotNull(ImeKeyBar.byId("end")))
        }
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
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                is KeystrokeEcho.Entry.Pasted -> PastedEcho(entry)
                is KeystrokeEcho.Entry.Key -> Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.12f))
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
                        ) { Icon(icon.first, icon.second, Modifier.size(22.dp), tint = Color.White) }
                        val label = if (icon != null) "" else if (apple) entry.label.replace("Super+", "Cmd+") else entry.label
                        if (label.isNotEmpty() || entry.count > 1) Text(
                        text = label + if (entry.count > 1) " ×${entry.count}" else "",
                        color = Color.White,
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
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
        if (entry.truncated) {
            Text(
                text = "${entry.length} chars",
                color = Color.White.copy(alpha = 0.6f),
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
        ModifierLatch.State.ONCE -> accent.copy(alpha = 0.22f)
        else -> Color.Transparent
    }
    val textColor = if (latchState == ModifierLatch.State.LOCKED) MaterialTheme.colorScheme.onPrimary else Color.White
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .semantics {
                if (latchState != ModifierLatch.State.OFF)
                    stateDescription = if (latchState == ModifierLatch.State.LOCKED) lockLabel else onceLabel
            }
            .clickable(onClick = onClick)
            .testTag("phone_keyboard_key_$testTagSuffix"),
        contentAlignment = Alignment.Center,
    ) {
        if (latchState == ModifierLatch.State.LOCKED) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(4.dp)
                .background(textColor, androidx.compose.foundation.shape.CircleShape))
        }
        val symbol = when (testTagSuffix) {
            "home" -> Icons.Default.FirstPage to label
            "end" -> Icons.AutoMirrored.Filled.LastPage to label
            "copy" -> Icons.Default.ContentCopy to label
            "paste" -> Icons.Default.ContentPaste to label
            "up" -> Icons.Default.KeyboardArrowUp to stringResource(R.string.ui_up)
            "down" -> Icons.Default.KeyboardArrowDown to stringResource(R.string.ui_down)
            "left" -> Icons.AutoMirrored.Filled.KeyboardArrowLeft to stringResource(R.string.ui_left)
            "right" -> Icons.AutoMirrored.Filled.KeyboardArrowRight to stringResource(R.string.ui_right)
            "enter" -> Icons.AutoMirrored.Filled.KeyboardReturn to label
            "backspace" -> Icons.AutoMirrored.Filled.Backspace to label
            "mod_shift" -> Icons.Default.KeyboardCapslock to label
            "tab" -> Icons.AutoMirrored.Filled.KeyboardTab to label
            else -> null
        }
        if (symbol != null) CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
        ) { Icon(symbol.first, symbol.second, Modifier.size(21.dp), tint = textColor) }
        else Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
