@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.arnv.bluke.ui.SideVolume
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme

class BehaviorActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
                var hideUnknown by remember { mutableStateOf(preferences.getBoolean("hide_unknown", false)) }
                var hideUnlikely by remember { mutableStateOf(preferences.getBoolean("hide_unsupported", true)) }
                var showMac by remember { mutableStateOf(preferences.getBoolean("show_mac", false)) }
                var reconnect by remember { mutableStateOf(preferences.getBoolean("auto_connect", true)) }
                var keepAudio by remember { mutableStateOf(preferences.getBoolean("disconnect_audio_profiles", false)) }
                var volumeScope by remember { mutableStateOf(SideVolume.read(preferences)) }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        androidx.compose.material3.LargeFlexibleTopAppBar(
                            title = { Text(stringResource(R.string.ui_behavior)) },
                            navigationIcon = { IconButton(onClick = ::finish) { Icon(Icons.AutoMirrored.Filled.ArrowBack, uiResources.getString(R.string.ui_back)) } },
                            scrollBehavior = scrollBehavior,
                        )
                    },
                ) { padding ->
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Spacer(Modifier.height(8.dp))
                        SettingsCardGroup(
                            items = listOf(
                                SettingsItemData(uiResources.getString(R.string.ui_reconnect_on_launch), uiResources.getString(R.string.ui_try_the_most_recently_connected_host_when_bluetooth_is_ready), checked = reconnect, onCheckedChange = { reconnect = it; preferences.edit { putBoolean("auto_connect", it) } }),
                                SettingsItemData(uiResources.getString(R.string.ui_hide_unnamed_devices), null, checked = hideUnknown, onCheckedChange = { hideUnknown = it; preferences.edit { putBoolean("hide_unknown", it) } }),
                                SettingsItemData(uiResources.getString(R.string.ui_hide_unlikely_hosts), uiResources.getString(R.string.ui_filter_devices_that_do_not_appear_able_to_accept_input), checked = hideUnlikely, onCheckedChange = { hideUnlikely = it; preferences.edit { putBoolean("hide_unsupported", it) } }),
                                SettingsItemData(uiResources.getString(R.string.ui_show_mac_addresses), uiResources.getString(R.string.ui_useful_when_similarly_named_bluetooth_devices_are_nearby), checked = showMac, onCheckedChange = { showMac = it; preferences.edit { putBoolean("show_mac", it) } }),
                                SettingsItemData(uiResources.getString(R.string.ui_keep_audio_on_this_phone), uiResources.getString(R.string.ui_best_effort_workaround_when_a_host_takes_over_phone_audio), checked = keepAudio, onCheckedChange = { keepAudio = it; preferences.edit { putBoolean("disconnect_audio_profiles", it) } }),
                                compactChoice(stringResource(R.string.ui_volume_buttons_control_host_volume),
                                    SideVolume.entries.map { stringResource(it.title) }, volumeScope.ordinal, { index ->
                                        volumeScope = SideVolume.entries[index]
                                        preferences.edit { putString(SideVolume.KEY, volumeScope.name) }
                                    }),
                            ),
                        )
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}
