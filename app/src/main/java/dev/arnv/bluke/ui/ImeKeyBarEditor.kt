package dev.arnv.bluke.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShortcutScreen(
    initialRows: List<List<String>>,
    onDismiss: () -> Unit,
    onSave: (List<List<String>>) -> Unit,
) {
    var staged by rememberSaveable { mutableStateOf(ImeKeyBar.serialize(initialRows)) }
    val rows = remember(staged) { ImeKeyBar.deserialize(staged) }
    var group by rememberSaveable { mutableStateOf("Modifiers") }
    // Subcompositions can still draw the previous frame while the picker closes.
    // Capture the selection once, alongside its rows, so a frame never mixes two revisions.
    val (selection, setSelection) = rememberSaveable { mutableStateOf(-1 to -1) }
    val (row, slot) = selection
    val adding = row >= 0 && slot == -1
    var confirm by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val current = rows.getOrNull(row).orEmpty()
    val selectedId = current.getOrNull(slot)
    val replacing = selectedId != null
    fun stage(next: List<List<String>>) { staged = ImeKeyBar.serialize(next) }
    fun update(keys: List<String>) {
        if (row == rows.size) stage(rows + listOf(keys))
        else stage(rows.mapIndexed { i, old -> if (i == row) keys else old })
    }
    fun select(index: Int, key: Int) {
        setSelection(index to key)
        group = rows.getOrNull(index)?.getOrNull(key)?.let { ImeKeyBar.byId(it)?.category } ?: "Modifiers"
        query = ""
    }
    fun clearSelection() {
        setSelection(-1 to -1)
        query = ""
    }
    fun back() {
        when {
            adding || replacing -> clearSelection()
            rows != initialRows -> confirm = true
            else -> onDismiss()
        }
    }
    BackHandler { back() }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.keys_confirm)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.keys_discard)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.keys_keep)) } })
    val scroll = rememberScrollState()
    LaunchedEffect(adding, replacing, row, slot) { scroll.scrollTo(0) }
    dev.arnv.bluke.ui.theme.MyApplicationTheme(forceDark = true) {
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.ui_extra_keys)) },
            navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back)) } })
    }, bottomBar = {
        BottomAppBar {
            TextButton(
                enabled = rows != ImeKeyBar.DEFAULT_ROWS,
                onClick = {
                    stage(ImeKeyBar.DEFAULT_ROWS)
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
            val limit = maxHeight * 0.48f
            val small = maxHeight < 360.dp
            val preview: @Composable () -> Unit = {
                Surface(Modifier.fillMaxWidth().padding(horizontal = if (small) 0.dp else 16.dp, vertical = 12.dp)
                    .heightIn(max = limit).testTag("shortcut_preview"), color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large) {
                    Box(Modifier.padding(vertical = 3.dp)) {
                        ShortcutRail(remember(rows) { ImeKeyBar.resolve(rows) }, selectedRow = row, selectedKey = slot) { index, key, _ ->
                            select(index, key)
                        }
                    }
                }
            }
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!small) preview()
                Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (small && !adding && !replacing) preview()
                    if (adding || replacing) {
                        val label = if (selectedId != null) stringResource(R.string.keys_replace,
                            ImeKeyBar.byId(selectedId)?.pickerName().orEmpty()) else stringResource(R.string.keys_add)
                        if (!small || query.isBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (replacing) {
                                IconButton(enabled = slot > 0, onClick = { update(current.move(slot, -1)); setSelection(row to (slot - 1)) }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.keys_prev))
                                }
                                IconButton(enabled = slot < current.lastIndex, onClick = { update(current.move(slot, 1)); setSelection(row to (slot + 1)) }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.keys_next))
                                }
                                IconButton(enabled = current.size > 1, onClick = {
                                    update(current.filterIndexed { i, _ -> i != slot })
                                    back()
                                }) { Icon(Icons.Default.Delete, stringResource(R.string.keys_remove)) }
                            }
                            TextButton(onClick = ::back) { Text(stringResource(R.string.keys_done)) }
                        }
                        if (replacing && query.isBlank()) {
                            var expanded by remember(row, slot) { mutableStateOf(false) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(enabled = current.size < ImeKeyBar.MAX_KEYS_PER_ROW,
                                    onClick = { select(row, -1) }, modifier = Modifier.testTag("add_key_to_row_$row")) {
                                    Icon(Icons.Default.Add, null)
                                    Text(stringResource(R.string.keys_add))
                                }
                                Spacer(Modifier.weight(1f))
                                Box {
                                    TextButton(onClick = { expanded = true }) {
                                        Text(stringResource(R.string.keys_row, row + 1))
                                        Icon(Icons.Default.ArrowDropDown, null)
                                    }
                                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                                        for (delta in listOf(-1, 1)) {
                                            val title = if (delta < 0) R.string.keys_move_up else R.string.keys_move_down
                                            DropdownMenuItem(text = { Text(stringResource(title)) },
                                                enabled = row + delta in rows.indices, onClick = {
                                                    expanded = false
                                                    stage(rows.move(row, delta))
                                                    setSelection((row + delta) to slot)
                                                })
                                        }
                                        DropdownMenuItem(text = { Text(stringResource(R.string.keys_delete)) },
                                            enabled = rows.size > 1, onClick = {
                                                expanded = false
                                                stage(rows.filterIndexed { i, _ -> i != row })
                                                clearSelection()
                                            })
                                    }
                                }
                            }
                            if (current.size == ImeKeyBar.MAX_KEYS_PER_ROW) Text(stringResource(R.string.keys_limit))
                        }
                        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("key_search"), shape = MaterialTheme.shapes.extraLarge,
                            label = { Text(stringResource(R.string.keys_search)) }, leadingIcon = { Icon(Icons.Default.Search, null) })
                        if (query.isBlank()) key(row, slot, adding) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val groups = remember(row, slot, adding) { listOf(group) + (ImeKeyBar.CATEGORIES - group) }
                                groups.forEach { category ->
                                    val heading = when (category) {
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
                                    FilterChip(selected = category == group, onClick = { group = category },
                                        label = { Text(heading) }, border = null)
                                }
                            }
                        }
                        val matches = ImeKeyBar.CATALOG.filter {
                            (replacing || it.id !in current) && if (query.isBlank()) it.category == group
                            else it.pickerName().contains(query.trim(), true) || it.label.contains(query.trim(), true) ||
                                it.id.contains(query.trim(), true)
                        }
                        if (matches.isEmpty()) Text(stringResource(R.string.keys_empty))
                        else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                matches.forEach { def ->
                                    val selected = current.getOrNull(slot) == def.id
                                    FilterChip(selected = selected, onClick = {
                                        val next = current.toMutableList()
                                        if (selectedId != null) {
                                            val other = next.indexOf(def.id)
                                            if (other >= 0) next[other] = selectedId
                                            next[slot] = def.id
                                        } else if (current.size < ImeKeyBar.MAX_KEYS_PER_ROW) next.add(def.id)
                                        update(next)
                                        back()
                                    }, label = { Text(def.pickerName()) }, border = null, modifier = Modifier.testTag("pick_${def.id}"),
                                        colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh))
                                }
                            }
                        }
                    } else {
                        Text(stringResource(R.string.keys_hint), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (rows.size < ImeKeyBar.MAX_ROWS) {
                            FilledTonalButton(onClick = { select(rows.size, -1) }, modifier = Modifier.testTag("add_key_row_btn")) {
                                Icon(Icons.Default.Add, null)
                                Text(stringResource(R.string.ui_add_row))
                            }
                        }
                    }
                }
            }
        }
    }
}
}
