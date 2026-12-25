package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import dev.arnv.bluke.ui.ImeKeyBarEditorDialog
import dev.arnv.bluke.ui.KEYBOARD_CHARACTER_LAYOUT_PREFERENCE
import dev.arnv.bluke.ui.KeyboardCharacterLayout
import dev.arnv.bluke.ui.KeyboardTouchpadLayerPolicy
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
            val resourceContext = androidx.compose.ui.platform.LocalContext.current
            MyApplicationTheme {
                var keySensitivity by remember { mutableFloatStateOf(preferences.getFloat("key_sensitivity", 6f)) }
                var swipeSummon by remember {
                    mutableStateOf(
                        preferences.getBoolean(KeyboardTouchpadLayerPolicy.SWIPE_SUMMON_ENABLED_PREFERENCE, false),
                    )
                }
                var lockSyncMode by remember { mutableStateOf(preferences.getString("lock_sync_mode", "host") ?: "host") }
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
                var dialog by remember { mutableStateOf<KeyboardDialog?>(null) }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        LargeTopAppBar(
                            title = { Text(stringResource(R.string.ui_keyboard)) },
                            navigationIcon = {
                                IconButton(onClick = ::finish) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = resourceContext.getString(R.string.ui_back))
                                }
                            },
                            scrollBehavior = scrollBehavior,
                        )
                    },
                ) { padding ->
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Spacer(Modifier.height(8.dp))
                        SettingsGroup(title = resourceContext.getString(R.string.ui_behaviour)) {
                            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                                Text(stringResource(R.string.ui_key_touch_area), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    resourceContext.getString(R.string.ui_broader_values_make_keys_easier_to_hit_but_can_increase_adjacent_key_pre),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Slider(
                                    value = keySensitivity,
                                    onValueChange = {
                                        keySensitivity = it
                                        preferences.edit { putFloat("key_sensitivity", it) }
                                    },
                                    valueRange = 0f..10f,
                                    steps = 9,
                                )
                                Text(
                                    if (keySensitivity <= 3f) resourceContext.getString(R.string.ui_precise) else if (keySensitivity >= 8f) resourceContext.getString(R.string.ui_broad) else resourceContext.getString(R.string.ui_balanced),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        SettingsCardGroup(
                            items = listOf(
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_swipe_to_summon_touchpad),
                                    subtitle = resourceContext.getString(R.string.ui_slide_a_finger_across_the_keys_to_open_the_touchpad_layer_keys_wait_briefly_so_a_slide_leaves_no_stray_characters),
                                    icon = { Icon(Icons.Default.Swipe, null, tint = MaterialTheme.colorScheme.primary) },
                                    action = {
                                        Switch(
                                            swipeSummon,
                                            onCheckedChange = { checked ->
                                                swipeSummon = checked
                                                preferences.edit {
                                                    putBoolean(KeyboardTouchpadLayerPolicy.SWIPE_SUMMON_ENABLED_PREFERENCE, checked)
                                                }
                                            },
                                        )
                                    },
                                ),
                            ),
                        )
                        SettingsCardGroup(
                            items = listOf(
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_typing_layout),
                                    subtitle = resourceContext.getString(R.string.ui_s_host_s, characterLayout.displayName, characterLayout.hostLayoutName),
                                    icon = { Icon(Icons.Default.Keyboard, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { dialog = KeyboardDialog.TYPING_LAYOUT },
                                ),
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_caps_lock),
                                    subtitle = if (lockSyncMode == "host") resourceContext.getString(R.string.ui_follow_host_indicators) else resourceContext.getString(R.string.ui_track_locally_on_this_phone),
                                    icon = { Icon(Icons.Default.Settings, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { dialog = KeyboardDialog.CAPS_LOCK },
                                ),
                            ),
                        )
                        SettingsCardGroup(
                            title = resourceContext.getString(R.string.ui_customization),
                            items = listOf(
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_layouts),
                                    subtitle = resourceContext.getString(R.string.ui_choose_a_layout_and_toolbar_cycle_choices),
                                    icon = { Icon(Icons.Default.Keyboard, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { startActivity(Intent(this@KeyboardSettingsActivity, KeyboardLayoutsActivity::class.java)) },
                                ),
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_themes),
                                    subtitle = resourceContext.getString(R.string.ui_keyboard_colors_case_and_toolbar_cycle_choices),
                                    icon = { Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { startActivity(Intent(this@KeyboardSettingsActivity, KeyboardThemesActivity::class.java)) },
                                ),
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_key_sound_packs),
                                    subtitle = resourceContext.getString(R.string.ui_choose_import_and_configure_toolbar_cycle_choices),
                                    icon = { Icon(Icons.Default.GraphicEq, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { startActivity(Intent(this@KeyboardSettingsActivity, SoundPacksActivity::class.java)) },
                                ),
                            ),
                        )
                        SettingsCardGroup(
                            title = resourceContext.getString(R.string.ui_phone_keyboard),
                            items = listOf(
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_host_keyboard_layout),
                                    subtitle = "${hostLayout.displayName}" +
                                        if (hostLayout.verified) "" else " · unverified, please report wrong characters",
                                    icon = { Icon(Icons.Default.Language, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { dialog = KeyboardDialog.HOST_LAYOUT },
                                ),
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_unicode_entry_fallback),
                                    subtitle = "${unicodeMode.displayName} · ${unicodeMode.description}",
                                    icon = { Icon(Icons.Default.Translate, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { dialog = KeyboardDialog.UNICODE_ENTRY },
                                ),
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_extra_keys),
                                    subtitle = keyBarRows.let { rows ->
                                        val keys = rows.sumOf { it.size }
                                        "$keys ${if (keys == 1) "key" else "keys"} in ${rows.size} " +
                                            "${if (rows.size == 1) "row" else "rows"} · Ctrl, Esc, Home/End, F-keys and more"
                                    },
                                    icon = { Icon(Icons.Default.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { dialog = KeyboardDialog.EXTRA_KEYS },
                                ),
                            ),
                        )
                        Spacer(Modifier.height(32.dp))
                    }
                }

                when (dialog) {
                    KeyboardDialog.TYPING_LAYOUT -> ChoiceDialog(
                        title = resourceContext.getString(R.string.ui_typing_layout),
                        explanation = resourceContext.getString(R.string.ui_select_the_matching_input_source_on_the_host_so_punctuation_and_symbols_),
                        choices = KeyboardCharacterLayout.entries.map { it.displayName },
                        selectedIndex = KeyboardCharacterLayout.entries.indexOf(characterLayout),
                        onSelect = { index ->
                            characterLayout = KeyboardCharacterLayout.entries[index]
                            preferences.edit { putString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, characterLayout.preferenceValue) }
                            dialog = null
                        },
                        onDismiss = { dialog = null },
                    )
                    KeyboardDialog.CAPS_LOCK -> ChoiceDialog(
                        title = resourceContext.getString(R.string.ui_caps_lock),
                        explanation = resourceContext.getString(R.string.ui_choose_where_lock_key_state_is_controlled),
                        choices = listOf(resourceContext.getString(R.string.ui_host_controlled), resourceContext.getString(R.string.ui_local_on_this_phone)),
                        selectedIndex = if (lockSyncMode == "host") 0 else 1,
                        onSelect = { index ->
                            lockSyncMode = if (index == 0) "host" else "device"
                            preferences.edit { putString("lock_sync_mode", lockSyncMode) }
                            dialog = null
                        },
                        onDismiss = { dialog = null },
                    )
                    KeyboardDialog.HOST_LAYOUT -> ChoiceDialog(
                        title = resourceContext.getString(R.string.ui_host_keyboard_layout),
                        explanation = "Phone Keyboard sends key positions, not letters, and the computer decides " +
                            "what each position means. Pick the layout that computer is set to.",
                        choices = HostLayouts.ALL.map { if (it.verified) it.displayName else "${it.displayName} (unverified)" },
                        selectedIndex = HostLayouts.ALL.indexOf(hostLayout),
                        onSelect = { index ->
                            hostLayout = HostLayouts.ALL[index]
                            preferences.edit { putString(HOST_LAYOUT_PREFERENCE, hostLayout.id) }
                            dialog = null
                        },
                        onDismiss = { dialog = null },
                    )
                    KeyboardDialog.UNICODE_ENTRY -> ChoiceDialog(
                        title = resourceContext.getString(R.string.ui_unicode_entry_fallback),
                        explanation = "How to send characters the host layout has no key for, such as emoji. " +
                            "These rely on host OS features and do not work everywhere.",
                        choices = UnicodeEntry.UnicodeEntryMode.entries.map { "${it.displayName} · ${it.description}" },
                        selectedIndex = UnicodeEntry.UnicodeEntryMode.entries.indexOf(unicodeMode),
                        onSelect = { index ->
                            unicodeMode = UnicodeEntry.UnicodeEntryMode.entries[index]
                            preferences.edit { putString(UNICODE_ENTRY_MODE_PREFERENCE, unicodeMode.id) }
                            dialog = null
                        },
                        onDismiss = { dialog = null },
                    )
                    KeyboardDialog.EXTRA_KEYS -> ImeKeyBarEditorDialog(
                        initialRows = keyBarRows,
                        onDismiss = { dialog = null },
                        onSave = { rows ->
                            ImeKeyBar.save(preferences, rows)
                            keyBarRows = ImeKeyBar.load(preferences)
                            dialog = null
                        },
                    )
                    null -> Unit
                }
            }
        }
    }
}

private enum class KeyboardDialog { TYPING_LAYOUT, CAPS_LOCK, HOST_LAYOUT, UNICODE_ENTRY, EXTRA_KEYS }

@Composable
internal fun ChoiceDialog(
    title: String,
    explanation: String,
    choices: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val resourceContext = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                choices.forEachIndexed { index, choice ->
                    SettingsCardGroup(
                        items = listOf(
                            SettingsItemData(
                                title = choice,
                                action = { RadioButton(selected = index == selectedIndex, onClick = { onSelect(index) }) },
                                onClick = { onSelect(index) },
                            ),
                        ),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } },
    )
}
