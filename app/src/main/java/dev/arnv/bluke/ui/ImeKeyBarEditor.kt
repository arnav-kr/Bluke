@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.R

@Composable
internal fun ImeKeyBar.KeyDef.pickerName() = when (id) {
    "super" -> stringResource(R.string.keys_windows)
    "mod_super" -> stringResource(R.string.keys_super_chord)
    "up" -> stringResource(R.string.ui_up)
    "down" -> stringResource(R.string.ui_down)
    "left" -> stringResource(R.string.ui_left)
    "right" -> stringResource(R.string.ui_right)
    "del" -> stringResource(R.string.ui_delete)
    "backspace" -> stringResource(R.string.keys_backspace)
    "pgup" -> stringResource(R.string.keys_page_up)
    "pgdn" -> stringResource(R.string.keys_page_down)
    "send_clipboard" -> stringResource(R.string.keys_phone_clip)
    "printscreen" -> stringResource(R.string.keys_screenshot)
    else -> label
}

private fun <T> List<T>.move(index: Int, direction: Int): List<T> =
    if (index !in indices || index + direction !in indices) this else
        toMutableList().apply { add(index + direction, removeAt(index)) }

internal data class KeySlot(val row: Int, val index: Int)

internal fun removeShortcut(rows: List<List<String>>, from: KeySlot, fixed: Boolean = false): List<List<String>> {
    val row = rows.getOrNull(from.row) ?: return rows
    val key = row.getOrNull(from.index) ?: return rows
    if (key == ImeKeyBar.GAP) return rows
    val replacement = row.flatMapIndexed { i, value ->
        if (i == from.index) List(ImeKeyBar.span(value)) { ImeKeyBar.GAP } else listOf(value)
    }
    if (!fixed && replacement.all { it == ImeKeyBar.GAP }) {
        return if (rows.size == 1) rows else rows.filterIndexed { i, _ -> i != from.row }
    }
    return rows.mapIndexed { i, old -> if (i == from.row) replacement else old }
}

internal fun moveShortcut(rows: List<List<String>>, from: KeySlot, to: KeySlot, fixed: Boolean = false): List<List<String>> {
    val source = rows.getOrNull(from.row) ?: return rows
    val target = rows.getOrNull(to.row) ?: return rows
    val key = source.getOrNull(from.index) ?: return rows
    val other = target.getOrNull(to.index) ?: return rows
    if (key == ImeKeyBar.GAP || from == to) return rows
    val result = rows.toMutableList()
    if (from.row == to.row && other != ImeKeyBar.GAP) {
        result[from.row] = source.move(from.index, to.index - from.index)
    } else {
        if (from.row != to.row) {
            if (target.any { ImeKeyBar.id(it) == ImeKeyBar.id(key) } ||
                (other != ImeKeyBar.GAP && source.any { ImeKeyBar.id(it) == ImeKeyBar.id(other) })) return rows
        }
        // Keep cell geometry when exchanging assignments. A gap leaves every
        // column of the outgoing key free to fill independently.
        fun place(row: List<String>, slot: Int, value: String) = row.flatMapIndexed { i, old ->
            if (i != slot) listOf(old)
            else if (value == ImeKeyBar.GAP) List(ImeKeyBar.span(old)) { ImeKeyBar.GAP }
            else listOf(ImeKeyBar.assign(value, old))
        }
        result[to.row] = place(target, to.index, key)
        result[from.row] = place(result[from.row], from.index, other)
    }
    if (fixed) return result
    return result.filter { row -> row.any { it != ImeKeyBar.GAP } }
}

@Composable
private fun VacantSlot(modifier: Modifier, label: String, selected: Boolean, pad: Boolean = false, onClick: () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(modifier.then(if (pad) Modifier else Modifier.height(48.dp)).semantics { contentDescription = label }
        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize().padding(if (pad) 1.dp else 5.dp)) {
            drawRoundRect(color, cornerRadius = CornerRadius(10.dp.toPx()),
                style = Stroke(if (selected) 2.dp.toPx() else 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
        }
    }
}

@Composable
private fun EditableRail(
    rows: List<List<String>>,
    selectedRow: Int,
    selectedKey: Int,
    select: (Int, Int) -> Unit,
    onMove: (List<List<String>>) -> Unit,
    padLayout: TrackpadButtonMode?,
) {
    val pad = padLayout != null
    val keys = remember(rows) { ImeKeyBar.resolve(rows) }
    val bounds = remember(rows) { mutableMapOf<KeySlot, Rect>() }
    val scroll = rememberScrollState()
    val haptic = LocalHapticFeedback.current
    val horizontal = rememberScrollState()
    val density = LocalDensity.current
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val indicator = MaterialTheme.colorScheme.onSurfaceVariant
    var source by remember(rows) { mutableStateOf<KeySlot?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    fun target() = bounds.entries.firstOrNull { pointer + viewport.topLeft in it.value }?.key
    fun outside() = pointer.x !in 0f..viewport.width || pointer.y !in 0f..viewport.height
    val over = if (source == null || outside()) null else target()
    val canRemove = remember(rows) { rows.size > 1 || rows.single().count { it != ImeKeyBar.GAP } > 1 }
    if (source != null) {
        val edge = with(density) { 16.dp.toPx() }
        fun direction(position: Float, size: Float) = when {
            position in 0f..edge -> -1
            position in (size - edge)..size -> 1
            else -> 0
        }
        val dy = direction(pointer.y, viewport.height)
        val dx = direction(pointer.x, viewport.width)
        // Request frames only while an edge can actually scroll.
        if (!outside() && (dy != 0 || dx != 0)) LaunchedEffect(dy, dx) {
            var previous = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val step = (now - previous).coerceAtMost(50_000_000L) * 0.00000032f * density.density
                previous = now
                val vertical = if (dy == 0) 0f else scroll.scrollBy(dy * step)
                val sideways = if (dx == 0) 0f else horizontal.scrollBy(dx * step)
                if (vertical == 0f && sideways == 0f) break
            }
        }
    }
    val remove = stringResource(R.string.keys_remove)
    val edit = selectedRow == -1
    Box(Modifier.fillMaxWidth().onGloballyPositioned { viewport = it.boundsInRoot() }
        .pointerInput(rows, edit) {
            if (!edit) return@pointerInput
            // Let a quick swipe reach the scroll containers. Once a key is picked up,
            // intercept movement before either nested scroll can take the gesture.
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                pointer = down.position
                val start = target()?.takeIf { rows[it.row][it.index] != ImeKeyBar.GAP } ?: return@awaitEachGesture
                val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                if (held.id != down.id) return@awaitEachGesture
                source = start
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.singleOrNull() ?: break
                        if (change.id != down.id || change.isConsumed) break
                        pointer = change.position
                        change.consume()
                        if (!change.pressed) {
                            if (outside()) onMove(removeShortcut(rows, start, pad))
                            else target()?.let { onMove(moveShortcut(rows, start, it, pad)) }
                            break
                        }
                    }
                } finally {
                    source = null
                }
            }
        }) {
        if (pad) {
            CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                val bottom = 48.dp
                // Round each slot and gap independently, just as PadColumn measures them.
                val gridHeight = with(LocalDensity.current) {
                    (bottom.roundToPx() * PadSlots.count + GroupGap.roundToPx() * (PadSlots.count - 1)).toDp()
                }
                Row(Modifier.fillMaxWidth().padding(PadInset).height(gridHeight), horizontalArrangement = Arrangement.spacedBy(GroupGap)) {
                    keys.forEachIndexed { side, column ->
                        PadColumn(bottom, width = bottom) {
                            column.forEachIndexed { index, def ->
                                val position = KeySlot(side, index)
                                val selected = position == over || (side == selectedRow && index == selectedKey)
                                val edge = stringResource(if (side == 0) R.string.ui_left else R.string.ui_right)
                                val slot = stringResource(R.string.pad_slot, edge, index + 1)
                                val cell = Modifier.fillMaxSize().onGloballyPositioned { bounds[position] = it.boundsInRoot() }
                                if (def.action == ImeKeyBar.Action.Empty) {
                                    VacantSlot(cell.testTag("gap_${side}_$index"), slot, selected, pad = true) { select(side, index) }
                                } else {
                                    val name = def.pickerName()
                                    Surface({ select(side, index) }, modifier = cell.testTag("side_${side}_$index").semantics {
                                        contentDescription = "$slot · $name"
                                        customActions = listOf(CustomAccessibilityAction(remove) {
                                            onMove(removeShortcut(rows, position, true)); true
                                        })
                                    }, shape = padSlotShape(side, index, rows[side]),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest) {
                                        Box(contentAlignment = Alignment.Center) { PadLegend(def, LocalContentColor.current) }
                                    }
                                }
                            }
                        }
                        if (side == 0) Column(Modifier.weight(1f).fillMaxHeight()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.TouchApp, null, Modifier.size(30.dp), MaterialTheme.colorScheme.outline)
                            }
                            val buttons = padLayout?.buttonMasks.orEmpty()
                            if (buttons.isNotEmpty()) {
                                Row(Modifier.height(bottom).testTag("pad_preview_buttons"),
                                    horizontalArrangement = Arrangement.spacedBy(GroupGap)) {
                                    buttons.forEach { mask ->
                                        Surface(Modifier.weight(1f).fillMaxHeight().testTag("preview_mouse_$mask"),
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(PadSeam),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest) {}
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else ShortcutGrid(rows.maxOf(ImeKeyBar::columns), Modifier.fillMaxWidth().drawWithContent {
            drawContent()
            if (scroll.maxValue > 0 && scroll.maxValue < Int.MAX_VALUE) {
                val height = size.height * size.height / (size.height + scroll.maxValue)
                val top = (size.height - height) * scroll.value / scroll.maxValue
                drawRoundRect(indicator, Offset(size.width - 4.dp.toPx(), top),
                    androidx.compose.ui.geometry.Size(3.dp.toPx(), height), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
            }
        }.verticalScroll(scroll).padding(horizontal = 4.dp, vertical = 3.dp), horizontal) { unit ->
            keys.forEachIndexed { index, row ->
                val selected = when (index) {
                    over?.row -> over.index
                    selectedRow -> selectedKey
                    else -> -1
                }
                KeyBarRow(row, emptyMap(), selected, unit, cell = { key ->
                    val position = KeySlot(index, key)
                    Modifier.onGloballyPositioned { bounds[position] = it.boundsInRoot() }
                        .semantics {
                            if (edit && canRemove && row[key].action != ImeKeyBar.Action.Empty) {
                                customActions = listOf(CustomAccessibilityAction(remove) {
                                    onMove(removeShortcut(rows, position))
                                    true
                                })
                            }
                        }
                }, emptySlot = { modifier, key ->
                    VacantSlot(modifier.testTag("gap_${index}_$key"), stringResource(R.string.empty_key_slot, index + 1, key + 1),
                        selected == key) { select(index, key) }
                }) { key, _ -> select(index, key) }
            }
        }
        source?.let { slot ->
            val removing = canRemove && outside()
            val colors = MaterialTheme.colorScheme
            // Separate popup layers escape the rounded preview clip without moving
            // the card or intercepting the pointer that owns this drag.
            if (canRemove) androidx.compose.ui.window.Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, viewport.height.toInt() + with(density) { 8.dp.roundToPx() }),
            ) {
                Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.width(with(density) { viewport.width.toDp() })
                    .testTag("shortcut_drop_hint"),
                    color = if (removing) colors.error else colors.errorContainer) {
                    Text(stringResource(if (removing) R.string.key_release else R.string.key_drop),
                        Modifier.padding(14.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
            androidx.compose.ui.window.Popup(alignment = Alignment.TopStart, offset = with(density) {
                IntOffset(pointer.x.toInt() - 28.dp.roundToPx(), pointer.y.toInt() - 68.dp.roundToPx())
            }) {
                Surface(Modifier.testTag("shortcut_drag_key"), shape = MaterialTheme.shapes.medium,
                    color = if (removing) colors.error else colors.primary, shadowElevation = 4.dp) {
                    Text(keys[slot.row][slot.index].pickerName(), Modifier.padding(12.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShortcutScreen(
    initialRows: List<List<String>>,
    onDismiss: () -> Unit,
    padLayout: TrackpadButtonMode? = null,
    onSave: (List<List<String>>) -> Unit,
) {
    val pad = padLayout != null
    val original = remember(initialRows) { ImeKeyBar.serialize(if (pad) initialRows else ImeKeyBar.grid(initialRows)) }
    var staged by rememberSaveable { mutableStateOf(original) }
    val rows = remember(staged) { if (pad) PadSlots.decode(staged) else ImeKeyBar.deserialize(staged) }
    val defaults = if (pad) PadSlots.defaults else ImeKeyBar.DEFAULT_ROWS
    val capacity = ImeKeyBar.columns(rows.first())
    // Subcompositions can still draw the previous frame while the picker closes.
    // Capture the selection once, alongside its rows, so a frame never mixes two revisions.
    val (selection, setSelection) = rememberSaveable { mutableStateOf(-1 to -1) }
    val (row, slot) = selection
    val adding = row >= 0 && (slot == -1 || rows.getOrNull(row)?.getOrNull(slot) == ImeKeyBar.GAP)
    var confirm by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val current = rows.getOrNull(row).orEmpty()
    val selectedId = current.getOrNull(slot)?.takeUnless { it == ImeKeyBar.GAP }?.let(ImeKeyBar::id)
    val replacing = selectedId != null
    var managing by rememberSaveable { mutableStateOf(false) }
    var undo by rememberSaveable { mutableStateOf<String?>(null) }
    fun stage(next: List<List<String>>) {
        val updated = ImeKeyBar.serialize(next)
        if (updated != staged) {
            undo = staged
            staged = updated
        }
    }
    fun update(keys: List<String>) {
        if (row == rows.size) stage(rows + listOf(keys + List(capacity - 1) { ImeKeyBar.GAP }))
        else stage(rows.mapIndexed { i, old -> if (i == row) keys else old })
    }
    fun select(index: Int, key: Int) {
        setSelection(index to key)
        query = ""
    }
    fun clearSelection() {
        setSelection(-1 to -1)
        query = ""
    }
    fun back() {
        when {
            adding || replacing -> clearSelection()
            managing -> managing = false
            staged != original -> confirm = true
            else -> onDismiss()
        }
    }
    BackHandler { back() }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.keys_confirm)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.keys_discard)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.keys_keep)) } })
    val scroll = rememberScrollState()
    LaunchedEffect(managing, adding, replacing, row, slot) { scroll.scrollTo(0) }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(if (pad) R.string.pad_keys else if (managing) R.string.manage_rows else R.string.ui_extra_keys)) },
            actions = {
                if (!adding && !replacing && undo != null) IconButton(onClick = {
                    undo?.let { staged = it }
                    undo = null
                }, modifier = Modifier.testTag("undo_keys")) {
                    Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo_keys))
                }
                if (managing) TextButton(onClick = ::back) { Text(stringResource(R.string.keys_done)) }
            },
            navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back)) } })
    }, bottomBar = {
        if (!adding && !replacing && !managing) BottomAppBar {
            TextButton(
                enabled = rows != defaults,
                onClick = {
                    stage(defaults)
                    clearSelection()
                }, modifier = Modifier.testTag("reset_key_rows_btn")
            ) {
                Text(stringResource(R.string.ui_reset_keys))
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = { onSave(rows) }, modifier = Modifier.padding(end = 12.dp).testTag("save_key_rows_btn")) {
                Text(stringResource(R.string.ui_save))
            }
        }
    }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            val limit = if (pad) 320.dp else maxHeight * 0.48f
            val small = maxHeight < 360.dp
            val preview: @Composable () -> Unit = {
                Surface(Modifier.fillMaxWidth().padding(horizontal = if (small) 0.dp else 12.dp, vertical = 12.dp)
                    .heightIn(max = limit).testTag("shortcut_preview"), color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large) {
                    EditableRail(rows, row, slot, ::select, ::stage, padLayout)
                }
            }
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!small && !managing && (!pad || (!adding && !replacing))) preview()
                Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) editor@{
                    if (small && !adding && !replacing && !managing) preview()
                    if (managing) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.key_slots_count, capacity),
                                Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                            IconButton(enabled = capacity > 1 && rows.all { it.last() == ImeKeyBar.GAP },
                                modifier = Modifier.testTag("fewer_slots"),
                                onClick = { stage(rows.map { it.dropLast(1) }) }) {
                                Icon(Icons.Default.Remove, stringResource(R.string.remove_slot))
                            }
                            IconButton(enabled = capacity < ImeKeyBar.MAX_KEYS_PER_ROW,
                                modifier = Modifier.testTag("more_slots"),
                                onClick = { stage(rows.map { it + ImeKeyBar.GAP }) }) {
                                Icon(Icons.Default.Add, stringResource(R.string.add_slot))
                            }
                        }
                        rows.forEachIndexed { index, keys ->
                            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                                Column(Modifier.padding(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.keys_row, index + 1),
                                            Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                                        for (delta in listOf(-1, 1)) {
                                            IconButton(enabled = index + delta in rows.indices,
                                                onClick = { stage(rows.move(index, delta)) }) {
                                                Icon(if (delta < 0) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                                    stringResource(if (delta < 0) R.string.keys_move_up else R.string.keys_move_down))
                                            }
                                        }
                                        IconButton(enabled = rows.size > 1, modifier = Modifier.testTag("remove_row_$index"),
                                            onClick = { stage(rows.filterIndexed { i, _ -> i != index }) }) {
                                            Icon(Icons.Default.Delete, stringResource(R.string.keys_delete))
                                        }
                                    }
                                    ShortcutGrid(rows.maxOf(ImeKeyBar::columns), Modifier.fillMaxWidth()) { unit ->
                                        KeyBarRow(ImeKeyBar.resolve(listOf(keys)).single(), emptyMap(), -1, unit,
                                            emptySlot = { modifier, key ->
                                                VacantSlot(modifier, stringResource(R.string.empty_key_slot, index + 1, key + 1), false) {
                                                    managing = false
                                                    select(index, key)
                                                }
                                            }) { key, _ ->
                                            managing = false
                                            select(index, key)
                                        }
                                    }
                                }
                            }
                        }
                        return@editor
                    }
                    if (adding || replacing) {
                        val label = if (pad) stringResource(R.string.pad_slot, stringResource(if (row == 0) R.string.ui_left else R.string.ui_right), slot + 1)
                            else if (selectedId != null) stringResource(R.string.keys_replace,
                            ImeKeyBar.byId(selectedId)?.pickerName().orEmpty()) else if (row == rows.size) stringResource(R.string.keys_add) else stringResource(R.string.add_to_row, row + 1)
                        if (!small || query.isBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (replacing && pad) {
                                IconButton(onClick = { stage(removeShortcut(rows, KeySlot(row, slot), true)); clearSelection() }) {
                                    Icon(Icons.Default.Delete, stringResource(R.string.keys_remove))
                                }
                            } else if (replacing) {
                                IconButton(enabled = slot > 0, onClick = { update(current.move(slot, -1)); setSelection(row to (slot - 1)) }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.keys_prev))
                                }
                                IconButton(enabled = slot < current.lastIndex, onClick = { update(current.move(slot, 1)); setSelection(row to (slot + 1)) }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.keys_next))
                                }

                            }
                            TextButton(onClick = ::back) { Text(stringResource(R.string.keys_done)) }
                        }
                        if (!pad && replacing && query.isBlank()) {
                            val width = ImeKeyBar.span(current[slot])
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val wider = ImeKeyBar.resize(current, slot, 1)
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.key_width, width), style = MaterialTheme.typography.bodyMedium)
                                    if (wider == current) Text(stringResource(R.string.key_width_hint),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(enabled = width > 1, modifier = Modifier.testTag("key_narrow"),
                                    onClick = {
                                        val narrower = ImeKeyBar.resize(current, slot, -1)
                                        update(narrower)
                                        setSelection(row to narrower.indexOfFirst { ImeKeyBar.id(it) == selectedId })
                                    }) {
                                    Icon(Icons.Default.Remove, stringResource(R.string.narrow_key))
                                }
                                IconButton(enabled = wider != current, modifier = Modifier.testTag("key_widen"), onClick = {
                                    update(wider)
                                    setSelection(row to wider.indexOfFirst { ImeKeyBar.id(it) == selectedId })
                                }) { Icon(Icons.Default.Add, stringResource(R.string.widen_key)) }
                            }
                        }
                        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("key_search"), shape = MaterialTheme.shapes.extraLarge,
                            label = { Text(stringResource(R.string.keys_search)) }, leadingIcon = { Icon(Icons.Default.Search, null) })
                        val filter = query.trim()
                        val matches = ImeKeyBar.CATALOG.filter { def ->
                            (!pad || PadSlots.supports(def)) && (replacing || current.none { ImeKeyBar.id(it) == def.id }) &&
                                (filter.isEmpty() || def.pickerName().contains(filter, true) ||
                                    def.label.contains(filter, true) || def.id.contains(filter, true))
                        }
                        if (matches.isEmpty()) Text(stringResource(R.string.keys_empty))
                        for ((category, options) in matches.groupBy { it.category }.entries.sortedBy {
                            if (pad) when (it.key) { "Modifiers" -> 0; "Function" -> 1; "Shortcuts" -> 2; else -> 3 }
                            else if (it.key == "Symbols") 1 else 0
                        }) {
                            val section = when (category) {
                                    "Modifiers" -> stringResource(R.string.keys_modifiers)
                                    "Navigation" -> stringResource(R.string.keys_navigation)
                                    "Editing" -> stringResource(R.string.keys_editing)
                                    "Shortcuts" -> stringResource(R.string.keys_shortcuts)
                                    "Symbols" -> stringResource(R.string.keys_symbols)
                                    "Function" -> stringResource(R.string.keys_function)
                                    "Actions" -> stringResource(R.string.keys_actions)
                                    "Apple" -> stringResource(R.string.keys_command)
                                    else -> category
                                }
                            Text(section, Modifier.padding(top = 8.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                options.forEach { def ->
                                    val selected = selectedId == def.id
                                    val other = current.indexOfFirst { ImeKeyBar.id(it) == def.id }
                                    FilledTonalButton(onClick = {
                                        val next = current.toMutableList()
                                        if (selectedId != null) {
                                            if (other >= 0) next[other] = ImeKeyBar.assign(selectedId, current[other])
                                            next[slot] = ImeKeyBar.assign(def.id, current[slot])
                                        } else if (slot >= 0) next[slot] = def.id else next.add(def.id)
                                        update(next)
                                        back()
                                    }, modifier = Modifier.testTag("pick_${def.id}"),
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        shape = MaterialTheme.shapes.medium,
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        if (!selected && other >= 0) {
                                            Icon(Icons.Default.SwapHoriz, stringResource(R.string.swap_key), Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        Text(def.pickerName())
                                    }
                                }
                            }
                        }
                    } else if (pad) {
                        Text(stringResource(R.string.pad_keys_hint), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(stringResource(R.string.keys_hint), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (rows.size < ImeKeyBar.MAX_ROWS) {
                                FilledTonalButton(onClick = { select(rows.size, -1) }, modifier = Modifier.testTag("add_key_row_btn")) {
                                    Icon(Icons.Default.Add, null)
                                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                    Text(stringResource(R.string.ui_add_row))
                                }
                            }
                            TextButton(onClick = { managing = true }, modifier = Modifier.testTag("manage_rows")) {
                                Text(stringResource(R.string.manage_rows))
                            }
                        }
                    }
                }
            }
        }
    }
}
