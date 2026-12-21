@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import dev.arnv.bluke.ui.MenuChevron
import dev.arnv.bluke.ui.rememberEditorFocus
import dev.arnv.bluke.ui.SettingsMenu

import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import dev.arnv.bluke.R
import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.SettingsSegment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.Restore
import androidx.compose.ui.platform.testTag
import dev.arnv.bluke.ui.theme.formatOpaqueHexColor
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import dev.arnv.bluke.ui.GroupGap
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.arnv.bluke.data.CYCLE_KEYBOARD_THEMES_PREFERENCE
import dev.arnv.bluke.data.KEYBOARD_GEOMETRY_PREFERENCE
import dev.arnv.bluke.data.KeyboardThemeRepository
import dev.arnv.bluke.ui.CUSTOM_KEYBOARD_THEME_PREFIX
import dev.arnv.bluke.ui.KeyColorCategory
import dev.arnv.bluke.ui.KeyLayoutInfo
import dev.arnv.bluke.ui.KeyboardCharacterLayout
import dev.arnv.bluke.ui.KeyboardGeometry
import dev.arnv.bluke.ui.KeyboardKeyStyle
import dev.arnv.bluke.ui.KeyboardThemeCatalog
import dev.arnv.bluke.ui.KeyboardThemeDefinition
import dev.arnv.bluke.ui.KeyboardView
import dev.arnv.bluke.ui.VisualColorPicker
import dev.arnv.bluke.ui.normalizedCycleSelection
import dev.arnv.bluke.ui.selectedOrFirstEnabled
import dev.arnv.bluke.ui.toggledCycleSelection
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import java.util.UUID
import kotlin.math.roundToInt

class KeyboardThemesActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
                val repository = remember { KeyboardThemeRepository(this) }
                val loadedThemes by androidx.compose.runtime.produceState<List<KeyboardThemeDefinition>?>(null, repository) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.listCustomThemes() }
                }
                val writes = androidx.compose.runtime.rememberCoroutineScope()
                var writing by remember { mutableStateOf(false) }
                fun writeTheme(operation: suspend () -> Unit) {
                    if (writing) return
                    writing = true
                    writes.launch {
                        try {
                            operation()
                        } catch (_: java.io.IOException) {
                            android.widget.Toast.makeText(this@KeyboardThemesActivity,
                                getString(R.string.ui_failed_to_save_s, getString(R.string.ui_keyboard_themes)),
                                android.widget.Toast.LENGTH_LONG).show()
                        } finally {
                            writing = false
                        }
                    }
                }
                val initialThemes = loadedThemes ?: return@MyApplicationTheme
                var customThemes by remember { mutableStateOf(initialThemes) }
                var editingTheme by remember { mutableStateOf<KeyboardThemeDefinition?>(null) }
                var pendingDelete by remember { mutableStateOf<KeyboardThemeDefinition?>(null) }
                val preferences = remember { getSharedPreferences("app_prefs", MODE_PRIVATE) }
                val initialThemeIds = remember { (KeyboardThemeCatalog.builtIns + customThemes).map { it.id } }
                val initialCycleThemes = remember {
                    normalizedCycleSelection(preferences.getStringSet(CYCLE_KEYBOARD_THEMES_PREFERENCE, null), initialThemeIds)
                }
                var cycleThemes by remember {
                    mutableStateOf(initialCycleThemes)
                }
                val storedThemeId = remember { repository.selectedThemeId() }
                var selectedThemeId by remember {
                    mutableStateOf(selectedOrFirstEnabled(storedThemeId, initialCycleThemes, initialThemeIds)!!)
                }
                LaunchedEffect(Unit) {
                    if (selectedThemeId != storedThemeId) repository.selectTheme(selectedThemeId)
                }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

                fun beginCopy(source: KeyboardThemeDefinition) {
                    editingTheme = source.copy(
                        id = "$CUSTOM_KEYBOARD_THEME_PREFIX${UUID.randomUUID()}",
                        name = "${source.name} copy",
                        editable = true,
                    )
                }

                BackHandler(enabled = editingTheme != null) { editingTheme = null }
                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        androidx.compose.material3.LargeFlexibleTopAppBar(
                            title = { Text(if (editingTheme == null) uiResources.getString(R.string.ui_keyboard_themes) else uiResources.getString(R.string.ui_edit_keyboard_theme)) },
                            navigationIcon = {
                                IconButton(onClick = {
                                    if (editingTheme == null) finish() else editingTheme = null
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiResources.getString(R.string.ui_back))
                                }
                            },
                            scrollBehavior = scrollBehavior,
                        )
                    },
                ) { padding ->
                    dev.arnv.bluke.ui.SettingsPages(editingTheme, null) { theme ->
                        if (theme == null) {
                            KeyboardThemeLibrary(
                                modifier = Modifier.padding(padding),
                                selectedThemeId = selectedThemeId,
                                customThemes = customThemes,
                                cycleThemes = cycleThemes,
                                onCreate = { beginCopy(repository.selectedTheme()) },
                                onSelect = { selected ->
                                    val nextCycle = cycleThemes + selected.id
                                    cycleThemes = nextCycle
                                    preferences.edit { putStringSet(CYCLE_KEYBOARD_THEMES_PREFERENCE, nextCycle) }
                                    repository.selectTheme(selected.id)
                                    selectedThemeId = selected.id
                                },
                                onCopy = ::beginCopy,
                                onEdit = { editingTheme = it },
                                onDelete = { pendingDelete = it },
                                onCycleToggle = { id ->
                                    val nextCycle = toggledCycleSelection(cycleThemes, id)
                                    val themeIds = (KeyboardThemeCatalog.builtIns + customThemes).map { it.id }
                                    val nextSelected = selectedOrFirstEnabled(selectedThemeId, nextCycle, themeIds)!!
                                    cycleThemes = nextCycle
                                    selectedThemeId = nextSelected
                                    repository.selectTheme(nextSelected)
                                    preferences.edit { putStringSet(CYCLE_KEYBOARD_THEMES_PREFERENCE, nextCycle) }
                                },
                            )
                        } else {
                            KeyboardThemeEditor(
                                modifier = Modifier.padding(padding),
                                initialTheme = theme,
                                initialGeometry = KeyboardGeometry.fromPreference(
                                    getSharedPreferences("app_prefs", MODE_PRIVATE)
                                        .getString(KEYBOARD_GEOMETRY_PREFERENCE, null),
                                ),
                                onCancel = { editingTheme = null },
                                onSave = { updated ->
                                    writeTheme {
                                        val saved = withContext(Dispatchers.IO) { repository.save(updated) }
                                        withContext(Dispatchers.IO) { repository.selectTheme(saved.id) }
                                        selectedThemeId = saved.id
                                        customThemes = withContext(Dispatchers.IO) { repository.listCustomThemes() }
                                        cycleThemes = cycleThemes + saved.id
                                        preferences.edit { putStringSet(CYCLE_KEYBOARD_THEMES_PREFERENCE, cycleThemes) }
                                        editingTheme = null
                                    }
                                },
                            )
                        }
                    }
                }

                pendingDelete?.let { themeToDelete ->
                    AlertDialog(
                        onDismissRequest = { pendingDelete = null },
                        title = { Text(stringResource(R.string.ui_delete_s, themeToDelete.name)) },
                        text = { Text(stringResource(R.string.ui_this_removes_the_custom_keyboard_theme_built_in_themes_are_not_affected)) },
                        confirmButton = {
                            TextButton(onClick = {
                                writeTheme {
                                    withContext(Dispatchers.IO) { repository.delete(themeToDelete.id) }
                                    customThemes = withContext(Dispatchers.IO) { repository.listCustomThemes() }
                                    val themeIds = (KeyboardThemeCatalog.builtIns + customThemes).map { it.id }
                                    val nextCycle = normalizedCycleSelection(cycleThemes - themeToDelete.id, themeIds)
                                    val nextSelected = selectedOrFirstEnabled(repository.selectedThemeId(), nextCycle, themeIds)!!
                                    cycleThemes = nextCycle
                                    selectedThemeId = nextSelected
                                    withContext(Dispatchers.IO) { repository.selectTheme(nextSelected) }
                                    preferences.edit { putStringSet(CYCLE_KEYBOARD_THEMES_PREFERENCE, nextCycle) }
                                    pendingDelete = null
                                }
                            }) { Text(stringResource(R.string.ui_delete)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.ui_cancel)) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyboardThemeLibrary(
    modifier: Modifier,
    selectedThemeId: String,
    customThemes: List<KeyboardThemeDefinition>,
    cycleThemes: Set<String>,
    onCreate: () -> Unit,
    onSelect: (KeyboardThemeDefinition) -> Unit,
    onCopy: (KeyboardThemeDefinition) -> Unit,
    onEdit: (KeyboardThemeDefinition) -> Unit,
    onDelete: (KeyboardThemeDefinition) -> Unit,
    onCycleToggle: (String) -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = uiResources.getString(R.string.ui_choose_a_keyboard_look_layout_and_letter_arrangement_stay_independent),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        item {
            val selectedThemeName = (customThemes + KeyboardThemeCatalog.builtIns)
                .firstOrNull { it.id == selectedThemeId }
                ?.name
                ?: uiResources.getString(R.string.ui_selected_theme)
            FilledTonalButton(
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(16.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(stringResource(R.string.ui_create_from_s, selectedThemeName), style = MaterialTheme.typography.titleMedium)
                    Text(
                        uiResources.getString(R.string.ui_makes_an_editable_copy_the_original_theme_stays_unchanged),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (customThemes.isNotEmpty()) {
            item { ThemeSectionTitle(uiResources.getString(R.string.ui_your_themes)) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    customThemes.forEachIndexed { index, theme ->
                        KeyboardThemeCard(
                            theme = theme,
                            selected = selectedThemeId == theme.id,
                            includedInCycle = theme.id in cycleThemes,
                            canRemoveFromCycle = theme.id !in cycleThemes || cycleThemes.size > 1,
                            index = index,
                            count = customThemes.size,
                            onSelect = { onSelect(theme) },
                            onCopy = { onCopy(theme) },
                            onEdit = { onEdit(theme) },
                            onDelete = { onDelete(theme) },
                            onCycleToggle = { onCycleToggle(theme.id) },
                        )
                    }
                }
            }
        }
        item { ThemeSectionTitle(uiResources.getString(R.string.ui_built_in_themes)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                KeyboardThemeCatalog.builtIns.forEachIndexed { index, theme ->
                    KeyboardThemeCard(
                        theme = theme,
                        selected = selectedThemeId == theme.id,
                        includedInCycle = theme.id in cycleThemes,
                        canRemoveFromCycle = theme.id !in cycleThemes || cycleThemes.size > 1,
                        index = index,
                        count = KeyboardThemeCatalog.builtIns.size,
                        onSelect = { onSelect(theme) },
                        onCopy = { onCopy(theme) },
                        onCycleToggle = { onCycleToggle(theme.id) },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ThemeSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun KeyboardThemeCard(
    theme: KeyboardThemeDefinition,
    selected: Boolean,
    includedInCycle: Boolean,
    canRemoveFromCycle: Boolean,
    index: Int,
    count: Int,
    onSelect: () -> Unit,
    onCopy: () -> Unit,
    onCycleToggle: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    var menuExpanded by remember(theme.id) { mutableStateOf(false) }
    SettingsSegment(SettingsItemData(
        title = theme.name,
        selected = selected,
        onClick = onSelect,
        icon = { KeyboardThemeSwatches(theme) },
        action = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val include = stringResource(R.string.ui_include_in_toolbar_cycle) + ", " + theme.name
                Checkbox(
                    colors = dev.arnv.bluke.ui.cycleColors(selected),
                    modifier = Modifier.semantics { contentDescription = include },
                    checked = includedInCycle,
                    enabled = canRemoveFromCycle,
                    onCheckedChange = { onCycleToggle() },
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = uiResources.getString(R.string.ui_more_options_for_s, theme.name))
                    }
                    SettingsMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ui_copy)) },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onCopy()
                            },
                        )
                        onEdit?.let { edit ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.ui_edit)) },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    edit()
                                },
                            )
                        }
                        onDelete?.let { delete ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.ui_delete)) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    delete()
                                },
                            )
                        }
                    }
                }
            }
        },
    ), index, count)
}

@Composable
private fun KeyboardThemeSwatches(theme: KeyboardThemeDefinition) {
    Row(horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
        KeyboardThemeCatalog.previewColors(theme).forEach { color ->
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

private enum class ThemeEditTarget(val label: Int) {
    CASE(R.string.ui_case_label),
    PLATE(R.string.ui_background),
    ALPHA(R.string.ui_alpha_keys),
    MODIFIER(R.string.ui_control_keys),
    ACCENT(R.string.ui_accent_keys),
    KEY(R.string.ui_one_key),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyboardThemeEditor(
    modifier: Modifier,
    initialTheme: KeyboardThemeDefinition,
    initialGeometry: KeyboardGeometry,
    onCancel: () -> Unit,
    onSave: (KeyboardThemeDefinition) -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    var name by remember(initialTheme.id) { mutableStateOf(initialTheme.name) }
    var plateArgb by remember(initialTheme.id) { mutableIntStateOf(initialTheme.plateArgb) }
    var caseArgb by remember(initialTheme.id) { mutableIntStateOf(initialTheme.caseArgb) }
    var caseMetallic by remember(initialTheme.id) { mutableStateOf(initialTheme.caseMetallic) }
    var alphaStyle by remember(initialTheme.id) { mutableStateOf(initialTheme.alphaStyle) }
    var modifierStyle by remember(initialTheme.id) { mutableStateOf(initialTheme.modifierStyle) }
    var accentStyle by remember(initialTheme.id) { mutableStateOf(initialTheme.accentStyle) }
    val overrides = remember(initialTheme.id) { mutableStateMapOf<String, KeyboardKeyStyle>().apply { putAll(initialTheme.keyOverrides) } }
    var previewGeometry by remember(initialTheme.id) { mutableStateOf(initialGeometry) }
    var target by remember(initialTheme.id) { mutableStateOf(ThemeEditTarget.ALPHA) }
    var previousTarget by remember(initialTheme.id) { mutableStateOf(ThemeEditTarget.ALPHA) }
    var selectedKey by remember(initialTheme.id) { mutableStateOf<KeyLayoutInfo?>(null) }

    fun groupStyleFor(key: KeyLayoutInfo): KeyboardKeyStyle = when (key.category) {
        KeyColorCategory.ALPHA -> alphaStyle
        KeyColorCategory.MOD -> modifierStyle
        KeyColorCategory.ACCENT -> accentStyle
    }

    fun updateTargetStyle(transform: (KeyboardKeyStyle) -> KeyboardKeyStyle) {
        when (target) {
            ThemeEditTarget.ALPHA -> alphaStyle = transform(alphaStyle)
            ThemeEditTarget.MODIFIER -> modifierStyle = transform(modifierStyle)
            ThemeEditTarget.ACCENT -> accentStyle = transform(accentStyle)
            ThemeEditTarget.KEY -> selectedKey?.let { key ->
                overrides[key.styleId] = transform(overrides[key.styleId] ?: groupStyleFor(key))
            }
            ThemeEditTarget.PLATE -> Unit
            ThemeEditTarget.CASE -> Unit
        }
    }

    val previewTheme = KeyboardThemeDefinition(
        id = initialTheme.id,
        name = name,
        plateArgb = plateArgb,
        caseArgb = caseArgb,
        caseMetallic = caseMetallic,
        alphaStyle = alphaStyle,
        modifierStyle = modifierStyle,
        accentStyle = accentStyle,
        keyOverrides = overrides.toMap(),
        editable = true,
    )
    val selectedStyle = when (target) {
        ThemeEditTarget.ALPHA -> alphaStyle
        ThemeEditTarget.MODIFIER -> modifierStyle
        ThemeEditTarget.ACCENT -> accentStyle
        ThemeEditTarget.KEY -> selectedKey?.let { overrides[it.styleId] ?: groupStyleFor(it) }
        ThemeEditTarget.PLATE -> null
        ThemeEditTarget.CASE -> null
    }

    val editorFocus = rememberEditorFocus()
    Column(modifier.fillMaxSize().imePadding().then(editorFocus.container)) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val focus = androidx.compose.ui.platform.LocalFocusManager.current
            androidx.compose.material3.OutlinedTextField(
                shape = MaterialTheme.shapes.medium,
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.ui_theme_name)) },
                singleLine = true,
                isError = name.isBlank(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().then(editorFocus.field),
            )
            var enlarged by remember { mutableStateOf(false) }
            ThemeEditorSection(
                title = uiResources.getString(R.string.ui_live_preview),
                supportingText = uiResources.getString(R.string.ui_pick_a_geometry_to_preview_this_does_not_change_the_layout_saved_on_the_),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        EditorMenu(KeyboardGeometry.entries, previewGeometry, { stringResource(it.labelRes) }) {
                            if (it != previewGeometry) {
                                previewGeometry = it
                                selectedKey = null
                                if (target == ThemeEditTarget.KEY) target = ThemeEditTarget.ALPHA
                            }
                        }
                    }
                    IconButton(onClick = { enlarged = !enlarged }) {
                        Icon(if (enlarged) Icons.Default.ZoomOut else Icons.Default.ZoomIn,
                            stringResource(if (enlarged) R.string.preview_out else R.string.preview_in))
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().animateContentSize()) {
                        val width = if (enlarged) maxOf(maxWidth, 780.dp) else maxWidth
                        val height = if (enlarged) 300.dp else 154.dp
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val viewport = maxWidth
                        val scroll = rememberScrollState()
                        LaunchedEffect(enlarged, previewGeometry, viewport) {
                            val key = selectedKey?.takeIf { enlarged && target == ThemeEditTarget.KEY }
                            if (key == null || width <= viewport) {
                                scroll.scrollTo(0)
                            } else {
                                val keys = dev.arnv.bluke.ui.KeyboardLayouts.getLayout(
                                    previewGeometry, KeyboardCharacterLayout.US_QWERTY).flatten()
                                val columns = keys.maxOf { it.x + it.widthRatio }
                                val rows = keys.maxOf { it.y + it.heightRatio }
                                val unit = minOf((width - 24.dp) / columns, (height - 24.dp) / rows)
                                val offset = (width - viewport) / 2 + unit * (key.x + key.widthRatio / 2 - columns / 2)
                                scroll.scrollTo(with(density) { offset.coerceIn(0.dp, width - viewport).roundToPx() })
                            }
                        }
                        Box(Modifier.testTag("theme_preview").horizontalScroll(scroll,
                            reverseScrolling = androidx.compose.ui.platform.LocalLayoutDirection.current ==
                                androidx.compose.ui.unit.LayoutDirection.Rtl).width(width).height(height)) {
                            KeyboardView(
                                geometry = previewGeometry,
                                theme = previewTheme,
                                characterLayout = KeyboardCharacterLayout.US_QWERTY,
                                activePressedKeys = emptyList(),
                                isCapsLockActive = false,
                                isNumLockActive = false,
                                isScrollLockActive = false,
                                selectedStyleId = selectedKey?.styleId?.takeIf { target == ThemeEditTarget.KEY },
                                onKeySelected = { key ->
                                    focus.clearFocus()
                                    if (target == ThemeEditTarget.KEY && selectedKey?.styleId == key.styleId) {
                                        selectedKey = null
                                        target = previousTarget
                                    } else {
                                        if (target != ThemeEditTarget.KEY) previousTarget = target
                                        selectedKey = key
                                        target = ThemeEditTarget.KEY
                                    }
                                },
                                onKeyPressChange = { _, _ -> },
                            )
                        }
                    }
                }
                Text(
                    uiResources.getString(R.string.ui_tap_a_key_for_a_one_key_override_or_edit_a_key_group_below),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ThemeEditorSection(
                title = uiResources.getString(R.string.ui_customize_keys),
                supportingText = uiResources.getString(R.string.ui_change_the_keyboard_case_background_a_whole_key_group_or_the_selected_ke),
            ) {
                EditorMenu(
                    ThemeEditTarget.entries.filter { it != ThemeEditTarget.KEY || selectedKey != null },
                    target,
                    { part ->
                        if (part == ThemeEditTarget.KEY) stringResource(R.string.ui_key_s,
                            selectedKey?.legend?.ifBlank { "Space" }.orEmpty())
                        else stringResource(part.label)
                    },
                ) {
                    if (target != ThemeEditTarget.KEY) previousTarget = target
                    target = it
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                androidx.compose.runtime.key(target, selectedKey?.styleId) {
                    if (target == ThemeEditTarget.CASE) {
                        Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                            ThemeColorRow(stringResource(R.string.ui_keyboard_case), caseArgb,
                                initialTheme.caseArgb, 0, 2, preview = { ColorSample(it, plateArgb, alphaStyle, "A") }) { caseArgb = it }
                            SettingsSegment(SettingsItemData(
                                title = stringResource(R.string.ui_metallic_finish),
                                checked = caseMetallic,
                                onCheckedChange = { caseMetallic = it },
                            ), 1, 2)
                        }
                    } else if (target == ThemeEditTarget.PLATE) {
                        ThemeColorRow(stringResource(R.string.ui_keyboard_background), plateArgb, initialTheme.plateArgb,
                            preview = { ColorSample(caseArgb, it, alphaStyle, "A") }) { plateArgb = it }
                    } else if (selectedStyle != null) {
                        val original = when (target) {
                            ThemeEditTarget.KEY -> selectedKey?.let { initialTheme.keyOverrides[it.styleId] ?: groupStyleFor(it) }
                            ThemeEditTarget.ALPHA -> initialTheme.alphaStyle
                            ThemeEditTarget.MODIFIER -> initialTheme.modifierStyle
                            ThemeEditTarget.ACCENT -> initialTheme.accentStyle
                            else -> null
                        } ?: selectedStyle
                        val legend = when (target) {
                            ThemeEditTarget.KEY -> selectedKey?.legend.orEmpty().ifBlank { "Space" }
                            ThemeEditTarget.ACCENT -> "Esc"
                            ThemeEditTarget.MODIFIER -> "Ctrl"
                            else -> "A"
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ThemeColorRow(stringResource(R.string.ui_key_color), selectedStyle.backgroundArgb,
                                original.backgroundArgb, 0, 2, preview = {
                                    ColorSample(caseArgb, plateArgb, selectedStyle.copy(backgroundArgb = it), legend)
                                }) { color -> updateTargetStyle { it.copy(backgroundArgb = color) } }
                            ThemeColorRow(stringResource(R.string.ui_key_text_color), selectedStyle.legendArgb,
                                original.legendArgb, 1, 2, preview = {
                                    ColorSample(caseArgb, plateArgb, selectedStyle.copy(legendArgb = it), legend)
                                }) { color -> updateTargetStyle { it.copy(legendArgb = color) } }
                        }
                        if (target == ThemeEditTarget.KEY && selectedKey?.styleId?.let { it in overrides } == true) {
                            TextButton(
                                onClick = { selectedKey?.let { overrides.remove(it.styleId) } },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.ui_reset_this_key_to_its_group))
                            }
                        }
                        val sizeLabel = stringResource(R.string.ui_text_size_d, (selectedStyle.legendScale * 100).roundToInt())
                        Text(sizeLabel, style = MaterialTheme.typography.titleSmall)
                        val slider = remember { androidx.compose.material3.SliderState(selectedStyle.legendScale, 0, 0.7f..1.5f) }
                        slider.value = selectedStyle.legendScale
                        Slider(
                            state = slider,
                            modifier = Modifier.semantics { contentDescription = sizeLabel },
                            onValueChange = { scale -> updateTargetStyle { it.copy(legendScale = scale) } },
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.ui_cancel))
            }
            Button(
                enabled = name.isNotBlank(),
                onClick = { onSave(previewTheme.copy(name = name.trim())) },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Palette, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_save))
            }
        }
    }
}

@Composable
private fun ThemeEditorSection(
    title: String,
    supportingText: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.animateContentSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    supportingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}

@Composable
private fun <T> EditorMenu(items: List<T>, selected: T, label: @Composable (T) -> String, choose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Box {
        FilledTonalButton(
            onClick = { focus.clearFocus(); open = true },
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(label(selected), Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            MenuChevron(open)
        }
        dev.arnv.bluke.ui.ChoiceMenu(open, { open = false }, items.map { label(it) }, items.indexOf(selected)) {
            choose(items[it])
        }
    }
}

@Composable
private fun ColorSample(case: Int, plate: Int, style: KeyboardKeyStyle, legend: String) {
    val compact = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height < with(androidx.compose.ui.platform.LocalDensity.current) { 500.dp.roundToPx() }
    val unit = if (compact) 38.dp else 54.dp
    Box(Modifier.fillMaxWidth().testTag("color_sample")
        .background(Color(case), MaterialTheme.shapes.large).padding(8.dp)
        .background(Color(plate), MaterialTheme.shapes.medium).padding(4.dp),
        contentAlignment = Alignment.Center) {
        dev.arnv.bluke.ui.KeyCap(legend, "", if (legend.length > 1) unit * 2 else unit, unit, false,
            Color(style.backgroundArgb), Color(style.legendArgb), unit, legendScale = style.legendScale)
    }
}

@Composable
private fun ThemeColorRow(
    label: String, value: Int, original: Int, index: Int = 0, count: Int = 1,
    preview: @Composable (Int) -> Unit, change: (Int) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    SettingsSegment(SettingsItemData(
        title = label, subtitle = formatOpaqueHexColor(value),
        icon = { Box(Modifier.size(32.dp).background(Color(value), CircleShape)) },
        action = {
            IconButton(enabled = value != original, onClick = { change(original) }) {
                Icon(Icons.Default.Restore, stringResource(R.string.reset_theme_color, label))
            }
        },
        onClick = { editing = true },
    ), index, count)
    if (editing) {
        var draft by remember { mutableIntStateOf(value) }
        var valid by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { preview(draft) },
            text = {
                val hexFocus = rememberEditorFocus()
                Column(hexFocus.container.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VisualColorPicker(label, draft, editorFocus = hexFocus, onValidityChange = { valid = it }) { draft = it }
                }
            },
            confirmButton = {
                Button(enabled = valid, onClick = {
                    if (draft != value) change(draft)
                    editing = false
                }) { Text(stringResource(R.string.ui_done)) }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.ui_cancel)) } },
        )
    }
}
