package dev.arnv.bluke.ui

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import dev.arnv.bluke.bluetooth.GAMEPAD_GUIDE_BUTTON_INDEX
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import dev.arnv.bluke.R
import org.json.JSONObject
import kotlin.math.roundToInt

@Composable
private fun DeckSymbol(console: ConsoleConfig, code: Int) {
    when (code) {
        FACE -> Icon(Icons.Default.Apps, stringResource(R.string.deck_face))
        HAT -> Icon(Icons.Default.Gamepad, stringResource(R.string.ui_direction_pad))
        LEFT_AXIS, RIGHT_AXIS -> Text(if (code == LEFT_AXIS) "L" else "R", style = MaterialTheme.typography.labelLarge)
        GAMEPAD_GUIDE_BUTTON_INDEX -> Icon(Icons.Default.Home, console.guideButton.name(LocalResources.current))
        else -> {
            val button = console.deckButton(code)
            val text = button.name(LocalResources.current)
            Box(Modifier.semantics { contentDescription = text }) { PadMark(button, LocalContentColor.current) }
        }
    }
}

@Composable
internal fun DeckEditor(prefs: SharedPreferences, initial: ControllerDeck, back: () -> Unit) {
    var data by rememberSaveable(initial.id) { mutableStateOf(initial.encode().toString()) }
    val deck = remember(data) { ControllerDeck.decode(JSONObject(data)) }
    var name by rememberSaveable(initial.id) { mutableStateOf(initial.name) }
    var selected by rememberSaveable { mutableIntStateOf(initial.parts.firstOrNull { it.code == FACE }?.code ?: initial.parts.first().code) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>() }
    val part = deck.parts.find { it.code == selected }
    val saved = remember { prefs.decks() }
    val available = remember(deck) { deckParts.filter { code -> deck.parts.none { it.sources and DeckPart(code, 0, 0).sources != 0 } } }
    val nameValid = name.isNotBlank() && saved.none { it.id != deck.id && it.name.equals(name.trim(), true) } &&
        CONSOLES.none { it.name.equals(name.trim(), true) }
    fun stage(candidate: ControllerDeck?) {
        if (candidate == null || candidate == deck) return
        if (history.size == 32) history.removeAt(0)
        history.add(data)
        data = candidate.encode().toString()
    }
    androidx.activity.compose.BackHandler { back() }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ui_delete_s, initial.name)) },
        confirmButton = { TextButton({ if (prefs.saveDeck(initial, remove = true)) back() }) { Text(stringResource(R.string.ui_delete)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.ui_cancel)) } })
    Scaffold { insets ->
        Column(Modifier.padding(insets).fillMaxSize().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back)) }
                Text(stringResource(R.string.ui_edit_layout), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                IconButton({ data = history.removeAt(history.lastIndex) }, enabled = history.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo_keys))
                }
                Button({ if (prefs.saveDeck(deck.copy(name = name.trim()))) back() },
                    enabled = nameValid && deck.parts.isNotEmpty(), modifier = Modifier.testTag("deck_save")) {
                    Text(stringResource(R.string.ui_save))
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { if (it.length <= 28 && it.none(Char::isISOControl)) name = it },
                    label = { Text(stringResource(R.string.ui_layout)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), isError = !nameValid)
                Text(stringResource(R.string.deck_hint), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    BoxWithConstraints(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer).padding(6.dp)) {
                        val unit = maxWidth / COLS
                        val step = with(LocalDensity.current) { unit.toPx() }
                        Box(Modifier.fillMaxWidth().height(unit * ROWS).testTag("deck_grid")) {
                            for (y in 0 until ROWS) for (x in 0 until COLS) {
                                val candidate = part?.copy(x = x, y = y) ?: DeckPart(selected, x, y)
                                val target = remember(deck, selected) { deck.replace(selected, candidate) }
                                Box(Modifier.offset(unit * x, unit * y).size(unit).padding(1.dp)
                                    .clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .testTag("cell_${x}_$y").clickable(enabled = target != null) { stage(target) },
                                    contentAlignment = Alignment.Center) {
                                    if (target != null) Box(Modifier.size(5.dp).background(MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small))
                                }
                            }
                            deck.parts.forEach { item -> key(item.code) {
                                var drag by remember { mutableStateOf(Offset.Zero) }
                                fun moved() = deck.replace(item.code, item.copy(x = item.x + (drag.x / step).roundToInt(),
                                    y = item.y + (drag.y / step).roundToInt()))
                                val active = item.code == selected
                                val palette = MaterialTheme.colorScheme
                                val fill = when {
                                    drag != Offset.Zero && moved() == null -> palette.errorContainer
                                    active -> palette.primary
                                    else -> palette.secondaryContainer
                                }
                                Surface(onClick = { selected = item.code }, color = fill, shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.zIndex(if (drag == Offset.Zero) 0f else 1f)
                                        .offset(unit * item.x, unit * item.y)
                                        .offset { IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) }
                                        .size(unit * item.span).padding(1.dp).testTag("part_${item.code}")
                                        .pointerInput(deck, step) {
                                            detectDragGestures(onDragStart = { selected = item.code },
                                                onDragCancel = { drag = Offset.Zero },
                                                onDragEnd = { val result = moved(); drag = Offset.Zero; stage(result) }
                                            ) { change, delta -> change.consume(); drag += delta }
                                        }) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (item.code == FACE) FaceSlots(deck.console, item.turn) { key ->
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                PadMark(key, LocalContentColor.current)
                                            }
                                        } else Box(Modifier.rotate(item.turn * 90f)) { DeckSymbol(deck.console, item.code) }
                                    }
                                }
                            } }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { DeckSymbol(deck.console, selected) }
                    if (part != null) {
                        val resized = deck.replace(selected, part.copy(span = if (part.span == part.minSpan) part.span + 1 else part.minSpan))
                        IconButton({ stage(resized) }, enabled = resized != null) {
                            Icon(Icons.Default.AspectRatio, stringResource(R.string.ui_resize))
                        }
                        if (selected !in listOf(HAT, LEFT_AXIS, RIGHT_AXIS)) IconButton({
                            stage(deck.replace(selected, part.copy(turn = (part.turn + 1) % 4)))
                        }) { Icon(Icons.AutoMirrored.Filled.RotateRight, stringResource(R.string.media_rotate)) }
                        if (selected == FACE) TextButton({ stage(deck.splitFace()); selected = deck.console.faceBottom.mappingId }) {
                            Text(stringResource(R.string.deck_split))
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton({ stage(deck.replace(selected, null)) }) {
                            Icon(Icons.Default.Delete, stringResource(R.string.keys_remove))
                        }
                    } else Text(stringResource(R.string.deck_place), style = MaterialTheme.typography.bodyMedium)
                }
                if (available.isNotEmpty()) {
                    Text(stringResource(R.string.deck_add), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        available.forEach { code ->
                            FilledTonalIconToggleButton(checked = selected == code, onCheckedChange = { selected = code },
                                modifier = Modifier.size(48.dp).testTag("add_$code")) { DeckSymbol(deck.console, code) }
                        }
                    }
                }
                if (saved.any { it.id == deck.id }) TextButton({ confirm = true }) {
                    Text(stringResource(R.string.ui_delete), color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun FaceSlots(config: ConsoleConfig, turn: Int, content: @Composable (ButtonDef) -> Unit) {
    val positions = listOf(Alignment.TopCenter, Alignment.CenterEnd, Alignment.BottomCenter, Alignment.CenterStart)
    Box(Modifier.fillMaxSize()) {
        listOf(config.faceTop, config.faceRight, config.faceBottom, config.faceLeft).forEachIndexed { i, key ->
            Box(Modifier.align(positions[(i + turn) % 4]).fillMaxSize(1f / 3)) { content(key) }
        }
    }
}

@Composable
internal fun LiveDeck(
    deck: ControllerDeck, held: Int, press: (Int) -> Unit, release: (Int) -> Unit,
    move: (Boolean, Float, Float) -> Unit, hat: (Int) -> Unit, tapStick: (Int) -> Unit,
) {
    val config = deck.console
    val controls = remember(config) { (config.controls() + config.guideButton + config.shareButton).associateBy { it.mappingId } }
    @Composable fun button(def: ButtonDef, turn: Int = 0) {
        val pressed = held and (1 shl def.mappingId) != 0
        val title = def.name(LocalResources.current)
        Box(Modifier.fillMaxSize().padding(2.dp).testTag("custom_pad_${def.mappingId}")
            .background(if (pressed) Color(0xff555963) else Color(0xff393a40), RoundedCornerShape(28))
            .gamepadButtonTouch(title, pressed, { press(def.mappingId) }, { release(def.mappingId) }, {}),
            contentAlignment = Alignment.Center) {
            Box(Modifier.rotate(turn * 90f)) {
                if (def.mappingId == GAMEPAD_GUIDE_BUTTON_INDEX) Icon(Icons.Default.Home, null, tint = Color.White)
                else PadMark(def, Color.White, large = true)
            }
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val step = minOf(maxWidth / COLS, maxHeight / ROWS)
            Box(Modifier.size(step * COLS, step * ROWS)) {
                deck.parts.forEach { cell -> key(cell.code) {
                    val side = step * cell.span
                    Box(Modifier.offset(step * cell.x, step * cell.y).size(side), contentAlignment = Alignment.Center) {
                        when (cell.code) {
                            FACE -> FaceSlots(config, cell.turn) { button(it) }
                            HAT -> ScaledPadPart(side, 114.dp) { GamepadDpad(config.leftStickAboveDpad, hat) }
                            LEFT_AXIS, RIGHT_AXIS -> {
                                val left = cell.code == LEFT_AXIS
                                val bit = if (left) 10 else 11
                                ScaledPadPart(side, 108.dp) {
                                    GamepadAnalogStick(if (left) "L" else "R", { held and (1 shl bit) != 0 },
                                        onMove = { x, y -> move(left, x, y) }, onStickClick = { tapStick(bit) })
                                }
                            }
                            else -> button(controls.getValue(cell.code), cell.turn)
                        }
                    }
                } }
            }
        }
    }
}

@Composable
private fun ScaledPadPart(size: Dp, natural: Dp, content: @Composable () -> Unit) {
    val scale = size / natural
    Box(Modifier.requiredSize(natural).graphicsLayer { scaleX = scale; scaleY = scale }) { content() }
}
