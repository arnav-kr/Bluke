package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.arnv.bluke.ui.InputMode
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.enabledInputModes
import dev.arnv.bluke.ui.normalizedCycleSelection
import dev.arnv.bluke.ui.toggledCycleSelection
import dev.arnv.bluke.ui.theme.MyApplicationTheme

class QuickCycleActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
                val modeIds = InputMode.entries.map { it.preferenceKey }
                var selectedModes by remember {
                    // Through enabledInputModes, so any pending upgrade of an old default is applied
                    // before the user edits the set, not afterwards on top of their choice.
                    val enabled = preferences.enabledInputModes().map { it.preferenceKey }
                    mutableStateOf(normalizedCycleSelection(enabled.toSet(), modeIds))
                }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        LargeTopAppBar(
                            title = { Text(stringResource(R.string.ui_input_mode_cycle)) },
                            navigationIcon = { IconButton(onClick = ::finish) { Icon(Icons.AutoMirrored.Filled.ArrowBack, uiResources.getString(R.string.ui_back)) } },
                            scrollBehavior = scrollBehavior,
                        )
                    },
                ) { padding ->
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            uiResources.getString(R.string.ui_toolbar_taps_only_visit_checked_input_modes_configure_layout_theme_and_s),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        )
                        SettingsCardGroup(
                            title = uiResources.getString(R.string.ui_input_modes),
                            items = InputMode.entries.map { mode ->
                                SettingsItemData(
                                    title = uiResources.getString(when (mode) {
                                        InputMode.KEYBOARD -> R.string.ui_keyboard
                                        InputMode.TOUCHPAD -> R.string.ui_touchpad
                                        InputMode.GAMEPAD -> R.string.ui_gamepad
                                        InputMode.MEDIA_PRESENTATION -> R.string.ui_multimedia
                                        InputMode.PHONE_KEYBOARD -> R.string.ui_phone_keyboard
                                    }),
                                    icon = {
                                        if (mode == InputMode.TOUCHPAD) {
                                            Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_touchpad), null,
                                                tint = MaterialTheme.colorScheme.primary)
                                        } else Icon(when (mode) {
                                            InputMode.KEYBOARD -> Icons.Default.Keyboard
                                            InputMode.PHONE_KEYBOARD -> Icons.Default.PhoneAndroid
                                            InputMode.MEDIA_PRESENTATION -> Icons.Default.PlayCircle
                                            else -> Icons.Default.SportsEsports
                                        }, null, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    action = {
                                        Checkbox(
                                            checked = mode.preferenceKey in selectedModes,
                                            enabled = mode.preferenceKey !in selectedModes || selectedModes.size > 1,
                                            onCheckedChange = {
                                                selectedModes = toggledCycleSelection(selectedModes, mode.preferenceKey)
                                                preferences.edit { putStringSet("cycle_connection_modes", selectedModes) }
                                            },
                                        )
                                    },
                                    onClick = {
                                        if (mode.preferenceKey !in selectedModes || selectedModes.size > 1) {
                                            selectedModes = toggledCycleSelection(selectedModes, mode.preferenceKey)
                                            preferences.edit { putStringSet("cycle_connection_modes", selectedModes) }
                                        }
                                    },
                                )
                            },
                        )
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}
