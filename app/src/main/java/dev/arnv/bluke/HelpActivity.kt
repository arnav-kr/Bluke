package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlin.time.Duration.Companion.milliseconds

class HelpActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isFirstRun = intent.getBooleanExtra("first_run", false)
        
        setContent {
            val resourceContext = androidx.compose.ui.platform.LocalContext.current
            MyApplicationTheme {
                var timer by remember { mutableIntStateOf(if (isFirstRun) 5 else 0) }
                LaunchedEffect(timer) {
                    if (timer > 0) {
                        delay(1000L.milliseconds)
                        timer -= 1
                    }
                }
                androidx.activity.compose.BackHandler(enabled = isFirstRun && timer > 0) {
                    // Do nothing until timer completes
                }
                
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        LargeTopAppBar(
                            title = { Text(stringResource(R.string.ui_help_guide)) },
                            navigationIcon = {
                                if (!isFirstRun || timer == 0) {
                                    IconButton(onClick = { finish() }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = resourceContext.getString(R.string.ui_back))
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.largeTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            scrollBehavior = scrollBehavior
                        )
                    },
                    bottomBar = {
                        if (isFirstRun) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 8.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { finish() },
                                    enabled = timer == 0,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    Text(if (timer > 0) resourceContext.getString(R.string.ui_i_understand_d, timer) else resourceContext.getString(R.string.ui_i_understand))
                                }
                            }
                        }
                    }
                ) { innerPadding ->

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(innerPadding)
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        
                        StepSection(
                            icon = Icons.Default.Bluetooth, 
                            title = resourceContext.getString(R.string.ui_connect_a_new_host),
                            steps = listOf(
                                resourceContext.getString(R.string.ui_make_the_computer_tv_tablet_or_phone_visible_in_its_bluetooth_settings),
                                resourceContext.getString(R.string.ui_scan_in_bluke_and_tap_the_host_name),
                                resourceContext.getString(R.string.ui_accept_the_matching_pairing_prompt_on_both_devices),
                                resourceContext.getString(R.string.ui_wait_for_bluke_s_status_dot_to_turn_green_before_sending_input)
                            )
                        )
                        
                        StepSection(
                            icon = Icons.Default.BluetoothConnected, 
                            title = resourceContext.getString(R.string.ui_repair_a_stale_pairing),
                            steps = listOf(
                                resourceContext.getString(R.string.ui_forget_the_host_in_this_phone_s_bluetooth_settings),
                                resourceContext.getString(R.string.ui_remove_bluke_or_this_phone_from_the_host_s_bluetooth_settings),
                                resourceContext.getString(R.string.ui_toggle_bluetooth_on_both_sides_then_pair_again_from_bluke),
                                resourceContext.getString(R.string.ui_reinstalling_bluke_alone_does_not_clear_the_host_s_cached_hid_layout)
                            )
                        )
                        
                        StepSection(
                            icon = Icons.Default.Warning, 
                            title = resourceContext.getString(R.string.ui_pairing_was_refused),
                            isWarning = true,
                            steps = listOf(
                                resourceContext.getString(R.string.ui_a_refusal_means_the_host_or_phone_rejected_the_request_it_does_not_prove),
                                resourceContext.getString(R.string.ui_retry_once_and_accept_every_prompt_on_both_devices),
                                resourceContext.getString(R.string.ui_if_it_repeats_use_the_full_repair_steps_above)
                            )
                        )

                        StepSection(
                            icon = Icons.Default.ErrorOutline, 
                            title = resourceContext.getString(R.string.ui_controller_and_browser_games),
                            isWarning = true,
                            steps = listOf(
                                resourceContext.getString(R.string.ui_choose_native_for_windows_linux_games_android_for_android_games_or_web_w),
                                resourceContext.getString(R.string.ui_tap_the_controller_mode_button_to_cycle_native_android_web_hold_it_to_op),
                                resourceContext.getString(R.string.ui_for_steam_enable_the_controller_in_steam_input_and_verify_it_in_steam_s_),
                                resourceContext.getString(R.string.ui_bluke_is_a_generic_hid_gamepad_not_an_xbox_xinput_device_some_newer_wind)
                            )
                        )

                        StepSection(
                            icon = Icons.Default.Warning,
                            title = resourceContext.getString(R.string.ui_platform_limitations),
                            steps = listOf(
                                resourceContext.getString(R.string.ui_support_depends_on_the_phone_firmware_exposing_android_s_bluetooth_hid_d),
                                resourceContext.getString(R.string.ui_apple_hosts_may_pair_but_can_restrict_composite_keyboard_pointer_or_game),
                                resourceContext.getString(R.string.ui_host_audio_routing_prevention_is_a_best_effort_workaround_for_linux_and_),
                                resourceContext.getString(R.string.ui_if_android_repeatedly_rejects_hid_registration_use_retry_once_the_incomp)
                            )
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun StepSection(icon: ImageVector, title: String, steps: List<String>, isWarning: Boolean = false) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (isWarning) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isWarning) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                steps.forEachIndexed { index, step ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (isWarning) MaterialTheme.colorScheme.error.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                }
            }
        }
    }
}
