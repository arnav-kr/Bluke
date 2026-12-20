package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.content.edit
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay

class DeveloperOptionsActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
                val context = LocalContext.current
                val sharedPrefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                
                var isDevMode by remember { mutableStateOf(sharedPrefs.getBoolean("is_developer_mode", false)) }
                var mockUpdatePopup by remember { mutableStateOf(sharedPrefs.getBoolean("mock_update_popup", false)) }
                val errorKeys = listOf("mock_bt_disabled", "mock_device_unsupported", "mock_hid_unsupported")
                val errors = listOf(R.string.ui_none, R.string.ui_bluetooth_disabled, R.string.ui_device_unsupported,
                    R.string.ui_hid_unsupported).map { stringResource(it) }
                var errorIndex by remember {
                    mutableIntStateOf(errorKeys.indexOfFirst { sharedPrefs.getBoolean(it, false) } + 1)
                }
                var choosingError by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
                val pageScroll = rememberScrollState()
                if (choosingError) {
                    ChoiceScreen(stringResource(R.string.ui_home_screen_error_state),
                        stringResource(R.string.ui_force_ui_into_specific_error_state), errors, errorIndex,
                        onSelect = { selected ->
                            sharedPrefs.edit {
                                errorKeys.forEachIndexed { index, key -> putBoolean(key, index + 1 == selected) }
                            }
                            errorIndex = selected
                            choosingError = false
                        },
                        onDismiss = { choosingError = false })
                    return@MyApplicationTheme
                }
                var mockGamepadGuide by remember { mutableStateOf(sharedPrefs.getBoolean("mock_gamepad_guide", false)) }
                var mockTroubleshootingNudge by remember { mutableStateOf(sharedPrefs.getBoolean("mock_troubleshooting_nudge", false)) }

                // Easter egg states
                val catEmojis = listOf("🐱", "😹", "😼")
                var catIndex by remember { mutableIntStateOf(0) }
                var catClicked by remember { mutableStateOf(false) }

                LaunchedEffect(catClicked) {
                    if (catClicked) {
                        catIndex = (catIndex + 1) % catEmojis.size
                        if (catIndex == 2) {
                            // Hit smirk
                            delay(500)
                            context.startActivity(Intent(Intent.ACTION_VIEW, "https://www.youtube.com/watch?v=dQw4w9WgXcQ".toUri()))
                        }
                        catClicked = false
                    }
                }


                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        LargeTopAppBar(
                            title = { Text(stringResource(R.string.ui_developer_options_title)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiResources.getString(R.string.ui_back))
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            scrollBehavior = scrollBehavior
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .verticalScroll(pageScroll),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Spacer(Modifier.height(8.dp))
                        
                        SettingsCardGroup(items = listOf(SettingsItemData(
                            title = stringResource(R.string.ui_developer_mode),
                            subtitle = stringResource(R.string.ui_warning_these_settings_are_intended_for_development_use_only_they_may_ca),
                            action = {
                                Switch(checked = isDevMode, onCheckedChange = { enabled ->
                                    isDevMode = enabled
                                    sharedPrefs.edit {
                                        putBoolean("is_developer_mode", enabled)
                                        if (!enabled) {
                                            errorKeys.forEach { putBoolean(it, false) }
                                            putBoolean("mock_update_popup", false)
                                            putBoolean("mock_gamepad_guide", false)
                                            putBoolean("mock_troubleshooting_nudge", false)
                                        }
                                    }
                                    if (!enabled) finish()
                                })
                            }
                        )))

                        // Debug & Mocks
                        SettingsCardGroup(
                            items = listOf(
                                SettingsItemData(
                                    title = uiResources.getString(R.string.ui_developer_logs),
                                    subtitle = uiResources.getString(R.string.ui_live_bluetooth_packets_and_os_logs),
                                    icon = { Icon(Icons.AutoMirrored.Filled.ListAlt, null) },
                                    onClick = { 
                                        startActivity(Intent(this@DeveloperOptionsActivity, DeveloperLogsActivity::class.java))
                                    }
                                ),
                                SettingsItemData(
                                    title = uiResources.getString(R.string.ui_force_app_update_popup),
                                    action = {
                                        Switch(
                                            checked = mockUpdatePopup,
                                            onCheckedChange = {
                                                mockUpdatePopup = it
                                                sharedPrefs.edit { putBoolean("mock_update_popup", it) }
                                            }
                                        )
                                    }
                                ),
                                SettingsItemData(
                                    title = uiResources.getString(R.string.ui_force_gamepad_guide),
                                    action = {
                                        Switch(
                                            checked = mockGamepadGuide,
                                            onCheckedChange = {
                                                mockGamepadGuide = it
                                                sharedPrefs.edit { putBoolean("mock_gamepad_guide", it) }
                                            },
                                        )
                                    },
                                ),
                                SettingsItemData(
                                    title = uiResources.getString(R.string.ui_force_troubleshooting_nudge),
                                    action = {
                                        Switch(
                                            checked = mockTroubleshootingNudge,
                                            onCheckedChange = {
                                                mockTroubleshootingNudge = it
                                                sharedPrefs.edit { putBoolean("mock_troubleshooting_nudge", it) }
                                            },
                                        )
                                    },
                                ),
                                SettingsItemData(
                                    title = uiResources.getString(R.string.ui_home_screen_error_state),
                                    subtitle = errors[errorIndex],
                                    onClick = { choosingError = true }
                                )
                            )
                        )

                        // Easter Egg
                        Spacer(modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = catEmojis[catIndex],
                                style = MaterialTheme.typography.displayLarge,
                                modifier = Modifier.clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null
                                ) {
                                    catClicked = true
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}
