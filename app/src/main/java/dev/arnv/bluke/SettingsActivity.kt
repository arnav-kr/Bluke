package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import dev.arnv.bluke.i18n.AppLanguage
import dev.arnv.bluke.i18n.LanguagePreferences
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme

class SettingsActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContent {
            val resourceContext = androidx.compose.ui.platform.LocalContext.current
            MyApplicationTheme {
                val sharedPrefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val lifecycleOwner = LocalLifecycleOwner.current
                var isDevMode by remember { mutableStateOf(sharedPrefs.getBoolean("is_developer_mode", false)) }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            isDevMode = sharedPrefs.getBoolean("is_developer_mode", false)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        LargeTopAppBar(
                            title = { Text(stringResource(R.string.ui_settings)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = resourceContext.getString(R.string.ui_back))
                                }
                            },
                            colors = TopAppBarDefaults.largeTopAppBarColors(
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
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        Spacer(Modifier.height(8.dp))
                        SettingsCardGroup(
                            title = resourceContext.getString(R.string.ui_general),
                            items = listOf(
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_language),
                                    subtitle = when (LanguagePreferences.get()) {
                                        AppLanguage.SYSTEM -> resourceContext.getString(R.string.ui_follow_system)
                                        AppLanguage.ENGLISH -> "English"
                                        AppLanguage.SIMPLIFIED_CHINESE -> resourceContext.getString(R.string.ui_language_simplified_chinese)
                                        AppLanguage.TRADITIONAL_CHINESE -> resourceContext.getString(R.string.ui_language_traditional_chinese)
                                    },
                                    icon = { Icon(Icons.Default.Language, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        startActivity(Intent(this@SettingsActivity, LanguageActivity::class.java))
                                    }
                                ),
                            )
                        )
                        SettingsCardGroup(
                            title = resourceContext.getString(R.string.ui_personalization),
                            items = listOf(
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_look_feel),
                                    subtitle = resourceContext.getString(R.string.ui_app_colors_dark_theme_haptics_and_key_sounds),
                                    icon = { Icon(Icons.Default.ColorLens, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { 
                                        startActivity(Intent(this@SettingsActivity, LookAndFeelActivity::class.java))
                                    }
                                ),
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_keyboard),
                                    subtitle = resourceContext.getString(R.string.ui_typing_behavior_layouts_themes_and_key_sounds),
                                    icon = { Icon(Icons.Default.Keyboard, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        startActivity(Intent(this@SettingsActivity, KeyboardSettingsActivity::class.java))
                                    }
                                ),
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_controller),
                                    subtitle = resourceContext.getString(R.string.ui_gamepad_behavior_and_compatibility),
                                    icon = { Icon(Icons.Default.Gamepad, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        startActivity(Intent(this@SettingsActivity, ControllerSettingsActivity::class.java))
                                    }
                                ),
                            )
                        )
                        SettingsCardGroup(
                            title = resourceContext.getString(R.string.ui_controls_connection),
                            items = listOf(
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_behavior),
                                    subtitle = resourceContext.getString(R.string.ui_bluetooth_discovery_reconnect_and_remote_controls),
                                    icon = { Icon(Icons.Default.Settings, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { 
                                        startActivity(Intent(this@SettingsActivity, BehaviorActivity::class.java))
                                    }
                                ),
                            )
                        )
                        SettingsCardGroup(
                            title = resourceContext.getString(R.string.ui_support),
                            items = listOf(
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_help_troubleshooting),
                                    subtitle = resourceContext.getString(R.string.ui_pairing_repair_controller_setup_browser_games_and_limitations),
                                    icon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        startActivity(Intent(this@SettingsActivity, HelpActivity::class.java))
                                    }
                                ),
                                SettingsItemData(
                                    title = resourceContext.getString(R.string.ui_about),
                                    subtitle = resourceContext.getString(R.string.ui_version_contributors_licenses_and_support),
                                    icon = { Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { 
                                        startActivity(Intent(this@SettingsActivity, AboutActivity::class.java))
                                    }
                                )
                            ).let { baseList ->
                                if (isDevMode) {
                                    baseList + SettingsItemData(
                                        title = resourceContext.getString(R.string.ui_developer_options),
                                        subtitle = resourceContext.getString(R.string.ui_testing_and_debugging_controls),
                                        icon = { Icon(Icons.Default.Code, null, tint = MaterialTheme.colorScheme.primary) },
                                        onClick = { 
                                            startActivity(Intent(this@SettingsActivity, DeveloperOptionsActivity::class.java))
                                        }
                                    )
                                } else {
                                    baseList
                                }
                            }
                        )
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}
