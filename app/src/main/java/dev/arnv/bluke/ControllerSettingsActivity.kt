@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arnv.bluke.ui.ControllerDeck
import dev.arnv.bluke.ui.DeckEditor
import dev.arnv.bluke.ui.activePad
import dev.arnv.bluke.ui.layoutsForPad
import dev.arnv.bluke.ui.GamepadBindings
import dev.arnv.bluke.ui.console
import dev.arnv.bluke.ui.controls
import dev.arnv.bluke.ui.description
import dev.arnv.bluke.ui.name
import dev.arnv.bluke.ui.PadBadge
import dev.arnv.bluke.ui.PadChord
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.arnv.bluke.bluetooth.GAMEPAD_DPAD_MODE_PREFERENCE
import dev.arnv.bluke.bluetooth.GamepadDpadOutputMode
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme

class ControllerSettingsActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = (application as BlukeApplication).bluetoothKeyboardManager
        val preferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
                var editor by rememberSaveable { mutableStateOf<String?>(null) }
                editor?.takeIf { preferences.experimentsEnabled() }?.let { draft ->
                    DeckEditor(preferences, remember(draft) { ControllerDeck.decode(org.json.JSONObject(draft)) }) { editor = null }
                    return@MyApplicationTheme
                }
                var editing by rememberSaveable { mutableStateOf(false) }
                if (editing) {
                    ControllerBindingsPage(preferences) { editing = false }
                    return@MyApplicationTheme
                }
                var dpadMode by remember {
                    mutableStateOf(GamepadDpadOutputMode.fromPreference(preferences.getString(GAMEPAD_DPAD_MODE_PREFERENCE, null)))
                }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        androidx.compose.material3.LargeFlexibleTopAppBar(
                            title = { Text(stringResource(R.string.ui_controller)) },
                            navigationIcon = {
                                IconButton(onClick = ::finish) { Icon(Icons.AutoMirrored.Filled.ArrowBack, uiResources.getString(R.string.ui_back)) }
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
                        ControllerCustomization(preferences, { editor = it.encode().toString() }) { editing = true }
                        val device by manager.connectedDevice.collectAsStateWithLifecycle()
                        device?.let { host ->
                            val compact by manager.compactPadState.collectAsStateWithLifecycle()
                            SettingsCardGroup(title = try { host.name } catch (_: SecurityException) { null } ?: stringResource(R.string.ui_host),
                                items = listOf(SettingsItemData(
                                    title = stringResource(R.string.pad_compact),
                                    subtitle = stringResource(R.string.pad_compact_detail),
                                    checked = compact,
                                    action = { androidx.compose.material3.Switch(checked = compact, onCheckedChange = null) },
                                    onCheckedChange = { enabled ->
                                        manager.setCompactGamepad(host.address, enabled)
                                    }
                                )))
                        }
                        SettingsCardGroup(
                            title = stringResource(R.string.ui_controller_compatibility),
                            items = GamepadDpadOutputMode.entries.map { mode ->
                                SettingsItemData(
                                    title = stringResource(mode.labelResource),
                                    selected = mode == dpadMode,
                                    subtitle = stringResource(mode.descriptionResource),
                                    action = { androidx.compose.material3.RadioButton(selected = mode == dpadMode, onClick = null) },
                                    onClick = {
                                        dpadMode = mode
                                        preferences.edit { putString(GAMEPAD_DPAD_MODE_PREFERENCE, mode.preferenceValue) }
                                    },
                                )
                            },
                        )
                        dev.arnv.bluke.ui.GamepadHint(R.string.help_mixed_gamepad, Modifier.padding(horizontal = 32.dp))
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
internal fun ControllerCustomization(preferences: android.content.SharedPreferences,
    open: (ControllerDeck) -> Unit = {}, edit: () -> Unit) {
    val layouts = remember(preferences) { preferences.layoutsForPad() }
    var layout by remember(preferences) { mutableStateOf(preferences.activePad(layouts)) }
    val prefix = stringResource(R.string.ui_layout)
    val newName = prefix + " " +
        (1..9).first { n -> layouts.none { it.name == prefix + " " + n } }
    SettingsCardGroup(items = listOfNotNull(
        compactChoice(stringResource(R.string.ui_layout), layouts.map { it.name }, layouts.indexOf(layout),
            choose = { index ->
                layout = layouts[index]
                layout.select(preferences)
            },
            mark = { PadBadge(layouts[it].base.faceBottom) }),
        layout.custom?.let { custom ->
            SettingsItemData(stringResource(R.string.ui_edit_layout), subtitle = custom.name, navigation = true,
                onClick = { open(custom) })
        },
        if (preferences.experimentsEnabled() && layouts.count { it.custom != null } < 8) SettingsItemData(stringResource(R.string.deck_new),
            subtitle = stringResource(R.string.ui_create_from_s, layout.base.name), navigation = true,
            onClick = { open(ControllerDeck.new(layout.base.id, newName)) }) else null,
        SettingsItemData(
            title = stringResource(R.string.controller_bindings),
            subtitle = stringResource(R.string.mapping_scope),
            icon = { Icon(Icons.Default.Gamepad, null) },
            navigation = true,
            onClick = edit,
        ),
    ))
}

@androidx.compose.runtime.Composable
internal fun ControllerBindingsPage(preferences: android.content.SharedPreferences, back: () -> Unit) {
    val config = remember(preferences) { preferences.console() }
    val buttons = remember(config) { config.controls() }
    val resources = androidx.compose.ui.platform.LocalResources.current
    val names = buttons.map { it.name(resources) }
    val positions = androidx.compose.ui.res.stringArrayResource(R.array.pad_positions)
    val descriptions = buttons.map { config.description(it, positions, resources) }
    var mappings by remember(preferences) { mutableStateOf(GamepadBindings.load(preferences)) }
    var source by rememberSaveable { mutableIntStateOf(-1) }
    var draft by rememberSaveable { mutableIntStateOf(0) }
    fun summary(mask: Int) = names.indices.filter { mask and (1 shl it) != 0 }
        .joinToString(" + ") { names[it] }
    if (source < 0) {
        SettingsPage(stringResource(R.string.controller_bindings), back) {
            SettingsCardGroup(title = config.name, items = descriptions.mapIndexed { i, name ->
                SettingsItemData(name, icon = { PadBadge(buttons[i], announce = names[i] != name) }, subtitle = if (mappings[i] == (1 shl i)) null else summary(mappings[i]),
                    navigation = true, onClick = { draft = mappings[i]; source = i })
            })
        }
    } else {
        val index = source
        SettingsPage(names[index], { source = -1 }) {
            if (draft != 0) PadChord(buttons, draft, Modifier.padding(horizontal = 24.dp))
            androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.TextButton(onClick = { draft = 1 shl index }) {
                    Text(stringResource(R.string.ui_reset_keys))
                }
                androidx.compose.material3.Button(enabled = draft != 0, onClick = {
                    preferences.edit { putInt(GamepadBindings.PREFIX + index, draft) }
                    mappings = GamepadBindings.load(preferences)
                    source = -1
                }) { Text(stringResource(R.string.ui_save)) }
            }
            SettingsCardGroup(title = stringResource(R.string.controller_chord), items = descriptions.mapIndexed { i, name ->
                val bit = 1 shl i
                val checked = draft and bit != 0
                SettingsItemData(name, icon = { PadBadge(buttons[i], announce = names[i] != name) }, checked = checked,
                    action = { androidx.compose.material3.Checkbox(checked, onCheckedChange = null,
                        colors = dev.arnv.bluke.ui.cycleColors(checked)) },
                    onCheckedChange = { draft = if (it) draft or bit else draft and bit.inv() })
            })
        }
    }
}
