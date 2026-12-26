@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import dev.arnv.bluke.ui.MenuChevron
import dev.arnv.bluke.ui.touchpadSpeedSteps
import dev.arnv.bluke.ui.TrackpadButtonMode
import dev.arnv.bluke.ui.ScrollEdges
import dev.arnv.bluke.ui.EdgeStyle
import dev.arnv.bluke.ui.clickLayout

import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.arnv.bluke.ui.HOST_LAYOUT_PREFERENCE
import dev.arnv.bluke.ui.HostLayouts
import dev.arnv.bluke.ui.ImeKeyBar
import dev.arnv.bluke.ui.PadSlots
import dev.arnv.bluke.ui.ShortcutScreen
import dev.arnv.bluke.ui.KEYBOARD_CHARACTER_LAYOUT_PREFERENCE
import dev.arnv.bluke.ui.KeyboardCharacterLayout
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.UNICODE_ENTRY_MODE_PREFERENCE
import dev.arnv.bluke.ui.UnicodeEntry
import dev.arnv.bluke.ui.theme.MyApplicationTheme

class KeyboardSettingsActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
                var menus by remember { mutableStateOf(preferences.getBoolean(dev.arnv.bluke.ui.TOOLBAR_MENU, false)) }
                var touchpadKey by remember { mutableStateOf(preferences.getBoolean(dev.arnv.bluke.ui.TOUCHPAD_KEY, false)) }
                var keySensitivity by remember { mutableFloatStateOf(preferences.getFloat("key_sensitivity", 6f)) }
                var modifiers by remember { androidx.compose.runtime.mutableIntStateOf(dev.arnv.bluke.ui.ModifierMode.read(preferences).ordinal) }
                var shortcut by remember { androidx.compose.runtime.mutableIntStateOf(preferences.getInt("space_mode", 1)) }
                val modifierChoices = listOf(R.string.mod_hold, R.string.mod_once, R.string.mod_lock).map { uiResources.getString(it) }
                val spaceChoices = listOf(R.string.space_local, R.string.space_remote).map { uiResources.getString(it) }
                var lockSyncMode by remember { mutableStateOf(preferences.getString("lock_sync_mode", "host") ?: "host") }
                val lockChoices = listOf(R.string.ui_host_controlled, R.string.ui_local_on_this_phone)
                    .map { uiResources.getString(it) }
                fun chooseLock(index: Int) {
                    lockSyncMode = if (index == 0) "host" else "device"
                    preferences.edit { putString("lock_sync_mode", lockSyncMode) }
                }
                fun chooseShortcut(index: Int) {
                    shortcut = index
                    preferences.edit { putInt("space_mode", index) }
                }
                var characterLayout by remember {
                    mutableStateOf(KeyboardCharacterLayout.fromPreference(preferences.getString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, null)))
                }
                var hostLayout by remember {
                    mutableStateOf(HostLayouts.byId(preferences.getString(HOST_LAYOUT_PREFERENCE, null)))
                }
                var unicodeMode by remember {
                    mutableStateOf(UnicodeEntry.UnicodeEntryMode.byId(preferences.getString(UNICODE_ENTRY_MODE_PREFERENCE, null)))
                }
                var keyBarRows by remember { mutableStateOf(ImeKeyBar.load(preferences)) }
                val phone = intent.getBooleanExtra("phone_keyboard", false)
                var dialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(KeyboardDialog.entries.firstOrNull {
                    it.name == intent.getStringExtra("keyboard_page")
                }) }
                fun closeEditor() {
                    if (intent.hasExtra("keyboard_page")) finish() else dialog = null
                }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
                val pageScroll = rememberScrollState()
                dev.arnv.bluke.ui.SettingsPages(dialog, null) { page ->
                    if (page == KeyboardDialog.PAD_KEYS) {
                        fun exitSides() {
                            if (intent.getStringExtra("keyboard_page") == KeyboardDialog.PAD_KEYS.name) finish()
                            else dialog = KeyboardDialog.TOUCHPAD
                        }
                        ShortcutScreen(remember { PadSlots.load(preferences) }, ::exitSides, padLayout = preferences.clickLayout()) { rows ->
                            preferences.edit {
                                putString(PadSlots.preference, ImeKeyBar.serialize(rows))
                                putBoolean(PadSlots.visibility, rows.any { column -> column.any { it != dev.arnv.bluke.ui.ImeKeyBar.GAP } })
                            }
                            exitSides()
                        }
                        return@SettingsPages
                    }
                    if (page == KeyboardDialog.EXTRA_KEYS) {
                        ShortcutScreen(keyBarRows, ::closeEditor) { rows ->
                            ImeKeyBar.save(preferences, rows)
                            keyBarRows = ImeKeyBar.load(preferences)
                            closeEditor()
                        }
                        return@SettingsPages
                    }

                    if (page == null) Scaffold(
                        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                        topBar = {
                            androidx.compose.material3.LargeFlexibleTopAppBar(
                                title = { Text(stringResource(if (phone) R.string.ui_phone_keyboard else R.string.ui_keyboard)) },
                                navigationIcon = {
                                    IconButton(onClick = ::finish) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiResources.getString(R.string.ui_back))
                                    }
                                },
                                scrollBehavior = scrollBehavior,
                            )
                        },
                    ) { padding ->
                        Column(
                            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(pageScroll),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Spacer(Modifier.height(8.dp))
                            if (!phone) {
                                SettingsCardGroup(items = listOf(
                                    SettingsItemData(
                                        title = uiResources.getString(R.string.ui_phone_keyboard),
                                        subtitle = uiResources.getString(R.string.keys_edit),
                                        onClick = { startActivity(Intent(this@KeyboardSettingsActivity, KeyboardSettingsActivity::class.java)
                                            .putExtra("phone_keyboard", true)) },
                                    )
                                ))
                                SettingsGroup(title = uiResources.getString(R.string.ui_behaviour)) {
                                    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                                        Text(stringResource(R.string.ui_key_touch_area), style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            uiResources.getString(R.string.ui_broader_values_make_keys_easier_to_hit_but_can_increase_adjacent_key_pre),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        val slider = remember { androidx.compose.material3.SliderState(keySensitivity, 9, 0f..10f) }
                                        slider.value = keySensitivity
                                        Slider(
                                            state = slider,
                                            onValueChange = {
                                                keySensitivity = it
                                                preferences.edit { putFloat("key_sensitivity", it) }
                                            },
                                        )
                                        Text(
                                            if (keySensitivity <= 3f) uiResources.getString(R.string.ui_precise) else if (keySensitivity >= 8f) uiResources.getString(R.string.ui_broad) else uiResources.getString(R.string.ui_balanced),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                SettingsCardGroup(
                                    items = listOf(
                                        SettingsItemData(
                                            title = uiResources.getString(R.string.ui_typing_layout),
                                            subtitle = uiResources.getString(R.string.ui_s_host_s, characterLayout.displayName, characterLayout.hostLayoutName),
                                            onClick = { dialog = KeyboardDialog.TYPING_LAYOUT },
                                        ),
                                        SettingsItemData(
                                            title = uiResources.getString(R.string.mod_keys),
                                            subtitle = modifierChoices.getOrElse(modifiers) { modifierChoices.first() },
                                            onClick = { dialog = KeyboardDialog.MODIFIERS },
                                        ),
                                        SettingsItemData(
                                            uiResources.getString(R.string.space_shortcut),
                                            spaceChoices.getOrElse(shortcut) { spaceChoices.first() }, navigation = true,
                                            onClick = { dialog = KeyboardDialog.SPACE },
                                        ),
                                        SettingsItemData(
                                            uiResources.getString(R.string.ui_caps_lock),
                                            uiResources.getString(if (lockSyncMode == "host")
                                                R.string.ui_follow_host_indicators else R.string.ui_track_locally_on_this_phone),
                                            navigation = true, onClick = { dialog = KeyboardDialog.CAPS_LOCK },
                                        ),
                                    ),
                                )
                                SettingsCardGroup(
                                    title = uiResources.getString(R.string.ui_customization),
                                    items = listOf(
                                        compactChoice(stringResource(R.string.toolbar_action),
                                            listOf(stringResource(R.string.toolbar_tap), stringResource(R.string.toolbar_pick)),
                                            if (menus) 1 else 0, { index ->
                                                menus = index == 1
                                                preferences.edit { putBoolean(dev.arnv.bluke.ui.TOOLBAR_MENU, menus) }
                                            }),
                                        SettingsItemData(title = stringResource(R.string.keyboard_pad_key),
                                            subtitle = stringResource(R.string.keyboard_pad_key_detail),
                                            checked = touchpadKey, onCheckedChange = { value ->
                                                touchpadKey = value
                                                preferences.edit { putBoolean(dev.arnv.bluke.ui.TOUCHPAD_KEY, value) }
                                            }),
                                        SettingsItemData(
                                            title = uiResources.getString(R.string.ui_layouts),
                                            subtitle = uiResources.getString(R.string.ui_choose_a_layout_and_toolbar_cycle_choices),
                                            onClick = { startActivity(Intent(this@KeyboardSettingsActivity, KeyboardLayoutsActivity::class.java)) },
                                        ),
                                        SettingsItemData(
                                            title = uiResources.getString(R.string.ui_themes),
                                            subtitle = uiResources.getString(R.string.ui_keyboard_colors_case_and_toolbar_cycle_choices),
                                            onClick = { startActivity(Intent(this@KeyboardSettingsActivity, KeyboardThemesActivity::class.java)) },
                                        ),
                                        SettingsItemData(
                                            title = uiResources.getString(R.string.ui_key_sound_packs),
                                            subtitle = uiResources.getString(R.string.ui_choose_import_and_configure_toolbar_cycle_choices),
                                            onClick = { startActivity(Intent(this@KeyboardSettingsActivity, SoundPacksActivity::class.java)) },
                                        ),
                                    ),
                                )
                            } else {
                                SettingsCardGroup(
                                    items = listOf(
                                        SettingsItemData(
                                            title = uiResources.getString(R.string.ui_extra_keys),
                                            subtitle = uiResources.getString(R.string.ime_key_count, keyBarRows.sumOf { row -> row.count { it != ImeKeyBar.GAP } }, keyBarRows.size),
                                            onClick = { dialog = KeyboardDialog.EXTRA_KEYS },
                                        ),
                                        SettingsItemData(
                                            title = uiResources.getString(R.string.ui_host_keyboard_layout),
                                            subtitle = if (hostLayout.verified) hostLayout.displayName else uiResources.getString(R.string.ime_experimental, hostLayout.displayName),
                                            onClick = { dialog = KeyboardDialog.HOST_LAYOUT },
                                        ),
                                        SettingsItemData(
                                            title = uiResources.getString(R.string.ui_unicode_entry_fallback),
                                            subtitle = unicodeMode.displayName,
                                            onClick = { dialog = KeyboardDialog.UNICODE_ENTRY },
                                        ),
                                    ),
                                )
                                Text(stringResource(R.string.assist_live), Modifier.padding(horizontal = 24.dp),
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.assist_voice), Modifier.padding(horizontal = 24.dp),
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                            Spacer(Modifier.height(32.dp))
                        }
                    }

                    when (page) {
                        KeyboardDialog.TYPING_LAYOUT -> ChoiceScreen(
                            title = uiResources.getString(R.string.ui_typing_layout),
                            explanation = uiResources.getString(R.string.ui_select_the_matching_input_source_on_the_host_so_punctuation_and_symbols_),
                            choices = KeyboardCharacterLayout.entries.map {
                                it.displayName + " · " + uiResources.getString(R.string.ui_host_input_source_s, it.hostLayoutName)
                            },
                            selectedIndex = KeyboardCharacterLayout.entries.indexOf(characterLayout),
                            onSelect = { index ->
                                val previous = characterLayout
                                characterLayout = KeyboardCharacterLayout.entries[index]
                                preferences.edit {
                                    if (previous != characterLayout) putString(dev.arnv.bluke.ui.PREVIOUS_LAYOUT, previous.preferenceValue)
                                    putString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, characterLayout.preferenceValue)
                                }
                            },
                            onDismiss = ::closeEditor,
                        )
                        KeyboardDialog.MODIFIERS -> ChoiceScreen(
                            prompt = { dev.arnv.bluke.ui.KeyboardChord("Ctrl", "Alt", "mod_shift", "super") },
                            title = uiResources.getString(R.string.mod_keys),
                            explanation = uiResources.getString(R.string.mod_hint),
                            choices = modifierChoices,
                            selectedIndex = modifiers,
                            onSelect = { index ->
                                modifiers = index
                                preferences.edit { putInt("modifier_mode", index) }
                            },
                            onDismiss = ::closeEditor,
                        )
                        KeyboardDialog.SPACE -> ChoiceScreen(
                            prompt = { dev.arnv.bluke.ui.KeyboardChord("mod_shift", "space") },
                            title = uiResources.getString(R.string.space_shortcut),
                            explanation = uiResources.getString(R.string.space_hint),
                            choices = spaceChoices,
                            selectedIndex = shortcut,
                            onSelect = { index ->
                                chooseShortcut(index)
                            },
                            onDismiss = ::closeEditor,
                        )
                        KeyboardDialog.CAPS_LOCK -> ChoiceScreen(
                            prompt = { dev.arnv.bluke.ui.KeyboardChord(stringResource(R.string.ui_caps_lock)) },
                            title = uiResources.getString(R.string.ui_caps_lock),
                            explanation = uiResources.getString(R.string.ui_choose_where_lock_key_state_is_controlled),
                            choices = lockChoices,
                            selectedIndex = if (lockSyncMode == "host") 0 else 1,
                            onSelect = { index ->
                                chooseLock(index)
                            },
                            onDismiss = ::closeEditor,
                        )
                        KeyboardDialog.HOST_LAYOUT -> ChoiceScreen(
                            title = uiResources.getString(R.string.ui_host_keyboard_layout),
                            explanation = uiResources.getString(R.string.assist_layout),
                            choices = HostLayouts.ALL.map { if (it.verified) it.displayName else uiResources.getString(R.string.ime_experimental, it.displayName) },
                            selectedIndex = HostLayouts.ALL.indexOf(hostLayout),
                            onSelect = { index ->
                                hostLayout = HostLayouts.ALL[index]
                                preferences.edit { putString(HOST_LAYOUT_PREFERENCE, hostLayout.id) }
                            },
                            onDismiss = ::closeEditor,
                        )
                        KeyboardDialog.UNICODE_ENTRY -> ChoiceScreen(
                            title = uiResources.getString(R.string.ui_unicode_entry_fallback),
                            explanation = uiResources.getString(R.string.ime_unicode_hint),
                            choices = UnicodeEntry.UnicodeEntryMode.entries.map { "${it.displayName} · ${it.description}" },
                            selectedIndex = UnicodeEntry.UnicodeEntryMode.entries.indexOf(unicodeMode),
                            onSelect = { index ->
                                unicodeMode = UnicodeEntry.UnicodeEntryMode.entries[index]
                                preferences.edit { putString(UNICODE_ENTRY_MODE_PREFERENCE, unicodeMode.id) }
                            },
                            onDismiss = ::closeEditor,
                        )
                        KeyboardDialog.TOUCHPAD -> SettingsPage(stringResource(R.string.pad_settings), ::closeEditor) {
                            var accelerate by remember { mutableStateOf(preferences.getBoolean("touchpad_acceleration", false)) }
                            var speed by remember { mutableFloatStateOf(preferences.getFloat("touchpad_sensitivity", 1f)) }
                            var scroll by remember { mutableFloatStateOf(preferences.getFloat("touchpad_scroll_sensitivity", 1f)) }
                            var padMods by remember { mutableStateOf(dev.arnv.bluke.ui.PadModifiers.read(preferences).ordinal) }
                            var showTaps by remember { mutableStateOf(preferences.getBoolean("pad_highlight", true)) }
                            var mode by remember { mutableStateOf(preferences.clickLayout()) }
                            var haptic by remember { mutableStateOf(preferences.getBoolean("touchpad_vibration_enabled", true)) }
                            val edges = dev.arnv.bluke.ui.rememberScrollEdges()
                            val appearance = dev.arnv.bluke.ui.rememberEdgeAppearance()
                            val pointerManager = (application as BlukeApplication).bluetoothKeyboardManager
                            val connectedHost by pointerManager.connectedDevice.collectAsStateWithLifecycle()
                            connectedHost?.takeUnless { pointerManager.pairingHistory.apple }?.let { host ->
                                val compact by pointerManager.compactMouseState.collectAsStateWithLifecycle()
                                SettingsCardGroup(title = try { host.name } catch (_: SecurityException) { null }
                                    ?: stringResource(R.string.ui_host), items = listOf(compactMouseItem(compact) { enabled ->
                                        pointerManager.setCompactMouse(host.address, enabled)
                                    }))
                            }
                            val labels = touchpadSpeedSteps.map { "${it}×" }
                            SettingsCardGroup(items = listOf(
                                compactChoice(stringResource(R.string.ui_sensitivity), labels,
                                    touchpadSpeedSteps.indexOf(speed), { index ->
                                        speed = touchpadSpeedSteps[index]
                                        preferences.edit { putFloat("touchpad_sensitivity", speed) }
                                    }),
                                SettingsItemData(stringResource(R.string.pad_acceleration),
                                    subtitle = stringResource(R.string.pad_acceleration_hint),
                                    checked = accelerate, onCheckedChange = {
                                        accelerate = it
                                        preferences.edit { putBoolean("touchpad_acceleration", it) }
                                    }),
                                compactChoice(stringResource(R.string.ui_scroll_speed_title), labels,
                                    touchpadSpeedSteps.indexOf(scroll), { index ->
                                        scroll = touchpadSpeedSteps[index]
                                        preferences.edit { putFloat("touchpad_scroll_sensitivity", scroll) }
                                    }),
                            ))
                            EdgeSettings(edges, appearance, { edge ->
                                preferences.edit { putString(ScrollEdges.KEY, edge.name) }
                            }) { it.save(preferences) }
                            SettingsCardGroup(items = listOf(
                                SettingsItemData(stringResource(R.string.pad_keys), navigation = true,
                                    onClick = { dialog = KeyboardDialog.PAD_KEYS }),
                                compactChoice(stringResource(R.string.mod_keys),
                                    listOf(R.string.pad_hold, R.string.pad_once, R.string.mod_lock).map { stringResource(it) },
                                    padMods, { index ->
                                        padMods = index
                                        preferences.edit { putInt(dev.arnv.bluke.ui.PadModifiers.PREF, index) }
                                    }),
                                SettingsItemData(stringResource(R.string.pad_highlight), checked = showTaps,
                                    onCheckedChange = {
                                        showTaps = it
                                        preferences.edit { putBoolean("pad_highlight", it) }
                                    }),
                                compactChoice(stringResource(R.string.ui_button_mode),
                                    TrackpadButtonMode.entries.map { stringResource(it.displayName) }, mode.ordinal, { index ->
                                        mode = TrackpadButtonMode.entries[index]
                                        preferences.edit { putInt("touchpad_click_layout", index) }
                                    }, mark = { dev.arnv.bluke.ui.ButtonModeMark(TrackpadButtonMode.entries[it]) }),
                                SettingsItemData(stringResource(R.string.ui_haptics_label), checked = haptic,
                                    onCheckedChange = {
                                        haptic = it
                                        preferences.edit { putBoolean("touchpad_vibration_enabled", it) }
                                    }),
                            ))
                        }
                        KeyboardDialog.PAD_KEYS, KeyboardDialog.EXTRA_KEYS, null -> Unit
                    }
                }
            }
        }
    }
}

internal enum class KeyboardDialog { MODIFIERS, SPACE, TYPING_LAYOUT, CAPS_LOCK, HOST_LAYOUT, UNICODE_ENTRY, EXTRA_KEYS, TOUCHPAD, PAD_KEYS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChoiceScreen(
    title: String,
    explanation: String,
    choices: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    leading: (@Composable (Int) -> Unit)? = null,
    prompt: (@Composable () -> Unit)? = null,
) {
    SettingsPage(title, onDismiss) {
        if (prompt != null) androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 24.dp)) { prompt() }
        if (explanation.isNotEmpty()) Text(explanation, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsCardGroup(items = choices.mapIndexed { index, choice ->
            SettingsItemData(
                selected = index == selectedIndex,
                icon = leading?.let { draw -> { draw(index) } },
                title = choice.substringBefore(" · "),
                subtitle = choice.substringAfter(" · ", "").ifEmpty { null },
                action = { RadioButton(selected = index == selectedIndex, onClick = null) },
                onClick = { onSelect(index) },
            )
        })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPage(title: String, onDismiss: () -> Unit, body: @Composable () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(modifier = Modifier.nestedScroll(behavior.nestedScrollConnection), topBar = {
        androidx.compose.material3.LargeFlexibleTopAppBar(
            scrollBehavior = behavior,
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                }
            }
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            body()
        }
    }
}


@Composable
internal fun compactChoice(
    title: String,
    options: List<String>,
    selected: Int,
    choose: (Int) -> Unit,
    summary: String = options.getOrElse(selected) { options.first() },
    mark: (@Composable (Int) -> Unit)? = null,
): SettingsItemData {
    var expanded by remember { mutableStateOf(false) }
    return SettingsItemData(
        title = title,
        subtitle = summary,
        icon = mark?.let { draw -> { draw(selected) } },
        onClick = { expanded = !expanded },
        action = {
            androidx.compose.foundation.layout.Box {
                MenuChevron(expanded)
                dev.arnv.bluke.ui.ChoiceMenu(expanded, { expanded = false }, options, selected,
                    mark = mark, choose = choose)
            }
        },
    )
}


@Composable
internal fun compactMouseItem(checked: Boolean, change: (Boolean) -> Unit) =
    SettingsItemData(stringResource(R.string.mouse_compact),
        subtitle = stringResource(R.string.mouse_compact_detail), checked = checked, onCheckedChange = change)

@Composable
internal fun EdgeSettings(edges: ScrollEdges, appearance: dev.arnv.bluke.ui.EdgeAppearance,
    select: (ScrollEdges) -> Unit, save: (dev.arnv.bluke.ui.EdgeAppearance) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.edge_title), Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (edges != ScrollEdges.OFF) dev.arnv.bluke.ui.EdgePreview(edges, appearance)
        SettingsCardGroup(items = listOf(
            compactChoice(stringResource(R.string.edge_axes),
                ScrollEdges.entries.map { stringResource(it.label) },
                edges.ordinal, { index ->
                    select(ScrollEdges.entries[index])
                }),
            *listOfNotNull(
                if (edges.vertical) compactChoice(stringResource(R.string.edge_vertical),
                    listOf(stringResource(R.string.ui_left), stringResource(R.string.ui_right)),
                    if (appearance.right) 1 else 0, { appearance.copy(right = it == 1).let(save) }) else null,
                if (edges.horizontal) compactChoice(stringResource(R.string.edge_horizontal),
                    listOf(stringResource(R.string.edge_bottom), stringResource(R.string.edge_top)),
                    if (appearance.top) 1 else 0, { appearance.copy(top = it == 1).let(save) }) else null,
                if (edges != ScrollEdges.OFF) compactChoice(stringResource(R.string.edge_style),
                    EdgeStyle.entries.map { stringResource(it.label) }, appearance.style.ordinal,
                    { appearance.copy(style = EdgeStyle.entries[it]).let(save) }) else null,
            ).toTypedArray(),
        ))
        if (edges != ScrollEdges.OFF) dev.arnv.bluke.ui.RailLengths(edges, appearance, save)
    }
}
