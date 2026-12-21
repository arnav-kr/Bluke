@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.compose.runtime.saveable.rememberSaveable
import dev.arnv.bluke.ui.GamepadBindings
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
        val preferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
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
                        SettingsCardGroup(items = listOf(SettingsItemData(
                            title = stringResource(R.string.controller_bindings),
                            navigation = true,
                            onClick = { editing = true },
                        )))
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
                        Text(stringResource(R.string.help_mixed_gamepad), Modifier.padding(horizontal = 32.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
internal fun ControllerBindingsPage(preferences: android.content.SharedPreferences, back: () -> Unit) {
    val names = remember { listOf("A / ✕", "B / ○", "X / □", "Y / △", "LB / L1", "RB / R1",
        "LT / L2", "RT / R2", "View / Create", "Menu / Options", "L3", "R3") }
    var mappings by remember(preferences) { mutableStateOf(GamepadBindings.load(preferences)) }
    var source by rememberSaveable { mutableStateOf(-1) }
    var draft by rememberSaveable { mutableStateOf(0) }
    fun summary(mask: Int) = names.indices.filter { mask and (1 shl it) != 0 }
        .joinToString(" + ") { names[it].substringBefore(" /") }
    if (source < 0) {
        SettingsPage(stringResource(R.string.controller_bindings), back) {
            SettingsCardGroup(items = names.mapIndexed { i, name ->
                SettingsItemData(name, subtitle = if (mappings[i] == (1 shl i)) null else summary(mappings[i]),
                    navigation = true, onClick = { draft = mappings[i]; source = i })
            })
        }
    } else {
        val index = source
        SettingsPage(names[index], { source = -1 }) {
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
            SettingsCardGroup(title = stringResource(R.string.controller_chord), items = names.mapIndexed { i, name ->
                val bit = 1 shl i
                val checked = draft and bit != 0
                SettingsItemData(name, checked = checked,
                    action = { androidx.compose.material3.Checkbox(checked, onCheckedChange = null,
                        colors = dev.arnv.bluke.ui.cycleColors(checked)) },
                    onCheckedChange = { draft = if (it) draft or bit else draft and bit.inv() })
            })
        }
    }
}
