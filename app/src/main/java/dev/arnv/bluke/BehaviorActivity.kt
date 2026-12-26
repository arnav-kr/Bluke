package dev.arnv.bluke

import androidx.compose.ui.res.painterResource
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
import dev.arnv.bluke.bluetooth.DEFAULT_HID_DESCRIPTOR_VARIANT
import dev.arnv.bluke.bluetooth.HID_DESCRIPTOR_VARIANT_APPLE
import dev.arnv.bluke.bluetooth.HID_DESCRIPTOR_VARIANT_FULL
import dev.arnv.bluke.bluetooth.HID_DESCRIPTOR_VARIANT_PREFERENCE
import dev.arnv.bluke.ui.HARDWARE_VOLUME_REMOTE_PREFERENCE
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme

class BehaviorActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val btManager = (application as BlukeApplication).bluetoothKeyboardManager
        setContent {
            val resourceContext = androidx.compose.ui.platform.LocalContext.current
            MyApplicationTheme {
                var hideUnknown by remember { mutableStateOf(preferences.getBoolean("hide_unknown", false)) }
                var hideUnlikely by remember { mutableStateOf(preferences.getBoolean("hide_unsupported", true)) }
                var showMac by remember { mutableStateOf(preferences.getBoolean("show_mac", false)) }
                var reconnect by remember { mutableStateOf(preferences.getBoolean("auto_connect", true)) }
                var keepAudio by remember { mutableStateOf(preferences.getBoolean("disconnect_audio_profiles", false)) }
                var volumeControlsHost by remember { mutableStateOf(preferences.getBoolean(HARDWARE_VOLUME_REMOTE_PREFERENCE, false)) }
                var appleHostCompatible by remember {
                    mutableStateOf(
                        preferences.getString(HID_DESCRIPTOR_VARIANT_PREFERENCE, DEFAULT_HID_DESCRIPTOR_VARIANT) ==
                            HID_DESCRIPTOR_VARIANT_APPLE,
                    )
                }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        LargeTopAppBar(
                            title = { Text(stringResource(R.string.ui_controls_connection)) },
                            navigationIcon = { IconButton(onClick = ::finish) { Icon(Icons.AutoMirrored.Filled.ArrowBack, resourceContext.getString(R.string.ui_back)) } },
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
                            title = resourceContext.getString(R.string.ui_behaviour),
                            items = listOf(
                                SettingsItemData(resourceContext.getString(R.string.ui_reconnect_on_launch), resourceContext.getString(R.string.ui_try_the_most_recently_connected_host_when_bluetooth_is_ready), { Icon(Icons.Default.BluetoothConnected, null, tint = MaterialTheme.colorScheme.primary) }, { Switch(reconnect, { reconnect = it; preferences.edit { putBoolean("auto_connect", it) } }) }),
                                SettingsItemData(resourceContext.getString(R.string.ui_hide_unnamed_devices), resourceContext.getString(R.string.ui_do_not_show_scan_results_without_a_device_name), { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.primary) }, { Switch(hideUnknown, { hideUnknown = it; preferences.edit { putBoolean("hide_unknown", it) } }) }),
                                SettingsItemData(resourceContext.getString(R.string.ui_hide_unlikely_hosts), resourceContext.getString(R.string.ui_filter_devices_that_do_not_appear_able_to_accept_input), { Icon(Icons.Default.FilterAltOff, null, tint = MaterialTheme.colorScheme.primary) }, { Switch(hideUnlikely, { hideUnlikely = it; preferences.edit { putBoolean("hide_unsupported", it) } }) }),
                                SettingsItemData(resourceContext.getString(R.string.ui_show_mac_addresses), resourceContext.getString(R.string.ui_useful_when_similarly_named_bluetooth_devices_are_nearby), { Icon(Icons.Default.Fingerprint, null, tint = MaterialTheme.colorScheme.primary) }, { Switch(showMac, { showMac = it; preferences.edit { putBoolean("show_mac", it) } }) }),
                                SettingsItemData(resourceContext.getString(R.string.ui_keep_audio_on_this_phone), resourceContext.getString(R.string.ui_best_effort_workaround_when_a_host_takes_over_phone_audio), { Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary) }, { Switch(keepAudio, { keepAudio = it; preferences.edit { putBoolean("disconnect_audio_profiles", it) } }) }),
                                SettingsItemData(resourceContext.getString(R.string.ui_volume_buttons_control_host_volume), resourceContext.getString(R.string.ui_only_while_multimedia_is_open), { Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = MaterialTheme.colorScheme.primary) }, { Switch(volumeControlsHost, { volumeControlsHost = it; preferences.edit { putBoolean(HARDWARE_VOLUME_REMOTE_PREFERENCE, it) } }) }),
                                SettingsItemData(
                                    resourceContext.getString(R.string.ui_apple_host_compatibility),
                                    resourceContext.getString(R.string.ui_removes_the_gamepad_collection_so_ios_binds_the_keyboard_gamepad_is_unavailable_and_re_pairing_is_required),
                                    { Icon(painterResource(R.drawable.ic_apple_logo), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp)) },
                                    {
                                        Switch(appleHostCompatible, { enabled ->
                                            appleHostCompatible = enabled
                                            preferences.edit {
                                                putString(
                                                    HID_DESCRIPTOR_VARIANT_PREFERENCE,
                                                    if (enabled) HID_DESCRIPTOR_VARIANT_APPLE else HID_DESCRIPTOR_VARIANT_FULL,
                                                )
                                            }
                                            btManager.restartHidService()
                                            android.widget.Toast.makeText(
                                                resourceContext,
                                                R.string.ui_descriptor_changed_forget_the_host_and_pair_again,
                                                android.widget.Toast.LENGTH_LONG,
                                            ).show()
                                        })
                                    },
                                ),
                            ),
                        )
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}
