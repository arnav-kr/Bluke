package dev.arnv.bluke

import dev.arnv.bluke.ui.PairingHint

import dev.arnv.bluke.ui.MenuChevron
import kotlinx.coroutines.launch

import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.content.Intent
import androidx.core.net.toUri
import android.provider.Settings
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.arnv.bluke.ui.*
import dev.arnv.bluke.bluetooth.*

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
        val manager = (application as BlukeApplication).bluetoothKeyboardManager
        setContent {
            val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(manager))
            val state by vm.uiState.collectAsStateWithLifecycle()
            var access by remember { mutableStateOf(hasBluetoothPermissions()) }
            LifecycleResumeEffect(Unit) {
                access = hasBluetoothPermissions()
                if (access && state.bluetoothState in listOf(BluetoothState.PermissionRequired, BluetoothState.BluetoothOff))
                    manager.checkBluetoothCapabilities()
                onPauseOrDispose {}
            }
            MyApplicationTheme {
                HelpContent(state, access, pairingHistory = manager.pairingHistory, onBack = { finish() }, origin = intent.getStringExtra("guide"),
                    checkLink = {
                        access = hasBluetoothPermissions()
                        manager.checkCurrentLink()
                    }) { action ->
                    when (action) {
                        Fix.RETURN -> finish()
                        Fix.CHECK -> manager.retryBluetoothCapabilities()
                        Fix.RESTART -> manager.restartHidService()
                        Fix.PERMISSION, Fix.RADIO -> {
                            val target = if (action == Fix.PERMISSION)
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
                            else Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                            try {
                                startActivity(target)
                            } catch (_: android.content.ActivityNotFoundException) {
                                startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        }
                    }
                }
            }
        }
    }
}

private val topics = listOf(
    R.string.ui_connect_a_new_host to listOf(
        R.string.ui_make_the_computer_tv_tablet_or_phone_visible_in_its_bluetooth_settings,
        R.string.ui_scan_in_bluke_and_tap_the_host_name,
        R.string.ui_accept_the_matching_pairing_prompt_on_both_devices,
        R.string.ui_wait_for_bluke_s_status_dot_to_turn_green_before_sending_input),
    R.string.ui_repair_a_stale_pairing to listOf(
        R.string.ui_forget_the_host_in_this_phone_s_bluetooth_settings,
        R.string.ui_remove_bluke_or_this_phone_from_the_host_s_bluetooth_settings,
        R.string.ui_toggle_bluetooth_on_both_sides_then_pair_again_from_bluke,
        R.string.ui_reinstalling_bluke_alone_does_not_clear_the_host_s_cached_hid_layout),
    R.string.ui_pairing_was_refused to listOf(
        R.string.ui_a_refusal_means_the_host_or_phone_rejected_the_request_it_does_not_prove,
        R.string.ui_retry_once_and_accept_every_prompt_on_both_devices,
        R.string.ui_if_it_repeats_use_the_full_repair_steps_above),
    R.string.ui_controller_and_browser_games to listOf(
        R.string.ui_choose_native_for_windows_linux_games_android_for_android_games_or_web_w,
        R.string.ui_tap_the_controller_mode_button_to_cycle_native_android_web_hold_it_to_op,
        R.string.help_gamepad_delay,
        R.string.pad_compact_help,
        R.string.help_mixed_gamepad,
        R.string.help_stick_click,
        R.string.ui_for_steam_enable_the_controller_in_steam_input_and_verify_it_in_steam_s_,
        R.string.ui_bluke_is_a_generic_hid_gamepad_not_an_xbox_xinput_device_some_newer_wind),
    R.string.ui_platform_limitations to listOf(
        R.string.ui_support_depends_on_the_phone_firmware_exposing_android_s_bluetooth_hid_d,
        R.string.ui_apple_hosts_may_pair_but_can_restrict_composite_keyboard_pointer_or_game,
        R.string.ui_host_audio_routing_prevention_is_a_best_effort_workaround_for_linux_and_,
        R.string.remote_busy),
    R.string.ui_phone_keyboard to listOf(R.string.assist_live, R.string.assist_voice, R.string.assist_key_mode, R.string.assist_layout)
)

@Composable
fun StepSection(icon: ImageVector, title: String, steps: List<String>, isWarning: Boolean = false) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (isWarning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer,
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
                                .background(if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isWarning) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimaryContainer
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun HelpContent(state: HomeUiState, access: Boolean, onBack: () -> Unit, origin: String? = null, checkLink: (suspend () -> LinkCheck)? = null, pairingHistory: dev.arnv.bluke.bluetooth.PairingHistory? = null, act: (Fix) -> Unit) {
    var host by rememberSaveable { mutableStateOf(HostSystem.OTHER) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val initialHint = PairingHint.entries.firstOrNull { it.name == origin }
    val helpContext = androidx.compose.ui.platform.LocalContext.current
    val searchHint by produceState(initialHint, initialHint, access) {
        if (access && initialHint == PairingHint.VISIBLE) {
            val adapter = helpContext.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter
            while (dev.arnv.bluke.ui.isPhoneVisible(adapter)) kotlinx.coroutines.delay(1000)
            value = PairingHint.EXPIRED
        }
    }
    val session = state.session()
    val receiver = session.target ?: session.failedHost
    val savedReceiver = receiver != null && !session.awaitingBond &&
        state.bondedDevices.any { it.address == receiver }
    val reconnect = savedReceiver && (session.busy || session.phase == SessionPhase.FAILED)
    val initialTopic = when {
        session.phase == SessionPhase.FAILED && session.recovery in
            listOf(LinkRecovery.REPEATED, LinkRecovery.REPORTS_CHANGED) -> R.string.ui_repair_a_stale_pairing
        reconnect -> R.string.ui_reconnect
        session.awaitingBond -> R.string.ui_connect_a_new_host
        session.phase == SessionPhase.RECOVER && origin == ConnectionGuide.SERVICE.name -> R.string.ui_platform_limitations
        else -> 0
    }
    var expanded by rememberSaveable(initialTopic, receiver) { mutableIntStateOf(initialTopic) }
    val address = session.host ?: session.target ?: session.failedHost
    val fresh = address != null && pairingHistory?.recentlyPaired(address) == true
    val plan = diagnose(state.bluetoothState, session, access, host, fresh, pairingHistory?.apple == true,
        address != null && pairingHistory?.profileChanged(address) == true, searchHint,
        address != null && pairingHistory?.layoutChanged(address) == true)
    val progress = rememberSaveable { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val key = "${session.awaitingBond}:${host.name}:${plan.message}:${session.failure}:${session.recovery}:${address?.hashCode()}:$fresh"
    val index = (progress.value[key] ?: 0).coerceIn(plan.steps.indices)
    fun advance(next: Int) { progress.value = HashMap(progress.value).apply { put(key, next.coerceIn(plan.steps.indices)) } }
    val connected = session.inputEnabled && access
    val radio = state.bluetoothState !in listOf(BluetoothState.BluetoothOff, BluetoothState.Unsupported)
    val permission = access && state.bluetoothState != BluetoothState.PermissionRequired
    if (picking) {
        ChoiceScreen(stringResource(R.string.assist_other), stringResource(R.string.assist_pick),
            HostSystem.entries.map { it.label.ifEmpty { stringResource(R.string.assist_other) } }, host.ordinal,
            { host = HostSystem.entries[it] }, { picking = false })
        return
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.ui_help_guide)) },
            navigationIcon = { IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
            } })
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val palette = MaterialTheme.colorScheme
            val motion = MaterialTheme.motionScheme
            val hasProblem = session.phase in listOf(SessionPhase.FAILED, SessionPhase.BLOCKED, SessionPhase.RECOVER)
            val accent = when {
                connected -> palette.tertiaryContainer
                hasProblem -> palette.errorContainer
                else -> palette.primaryContainer
            }
            val showAction = index == 0 && plan.action != Fix.RETURN
            Card(shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(
                containerColor = palette.surfaceContainer, contentColor = palette.onSurface)) {
                Column(Modifier.fillMaxWidth().animateContentSize(motion.defaultSpatialSpec()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = accent, modifier = Modifier.size(44.dp)) {
                            Icon(when {
                            connected -> Icons.Default.BluetoothConnected
                            state.bluetoothState == BluetoothState.BluetoothOff -> Icons.Default.BluetoothDisabled
                            !permission -> Icons.Default.Lock
                            hasProblem -> Icons.Default.ErrorOutline
                            else -> Icons.Default.Bluetooth
                        }, null, Modifier.padding(10.dp))
                        }
                        Text(stringResource(plan.message), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.titleLarge)
                    }
                    if (plan.action == Fix.RETURN && state.bluetoothState != BluetoothState.Unsupported) {
                        TextButton(onClick = { picking = true }) {
                            Icon(Icons.Default.Devices, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(host.label.ifEmpty { stringResource(R.string.assist_pick) })
                            MenuChevron(picking)
                        }
                    }
                    if (plan.steps[index] == R.string.apple_try) {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        TextButton(onClick = { context.startActivity(android.content.Intent(context, BehaviorActivity::class.java)) }) {
                            Text(stringResource(R.string.ui_behavior))
                        }
                    }
                    Text(stringResource(plan.steps[index]), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyLarge)
                    if (showAction) Button(onClick = {
                        if (plan.action == Fix.RESTART || plan.action == Fix.CHECK) advance(index + 1)
                        act(plan.action)
                    }) { Text(stringResource(when (plan.action) {
                        Fix.RESTART -> R.string.ui_restart_hid_service
                        Fix.CHECK -> R.string.assist_retry
                        Fix.RADIO -> R.string.ui_bt_settings
                        else -> R.string.ui_open_settings
                    })) }
                    val fraction by animateFloatAsState((index + 1f) / plan.steps.size, motion.defaultEffectsSpec(), label = "Help progress")
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(),
                        color = palette.primary, trackColor = palette.surfaceContainerHighest)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        itemVerticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (index > 0) IconButton(onClick = { advance(index - 1) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.assist_back))
                            }
                            Text(stringResource(R.string.assist_step, index + 1, plan.steps.size), style = MaterialTheme.typography.labelLarge)
                        }
                        val next = { advance((index + 1) % plan.steps.size) }
                        val nextLabel: @Composable RowScope.() -> Unit = {
                            Text(stringResource(if (index == plan.steps.lastIndex) R.string.assist_again else R.string.assist_next))
                            Spacer(Modifier.width(8.dp))
                            Icon(if (index == plan.steps.lastIndex) Icons.Default.Refresh else Icons.AutoMirrored.Filled.ArrowForward,
                                null, Modifier.size(18.dp))
                        }
                        if (showAction) TextButton(onClick = next, content = nextLabel)
                        else Button(onClick = next, content = nextLabel)
                    }
                }
            }
            var details by rememberSaveable { mutableStateOf(true) }
            HelpDisclosure(R.string.assist_checks, Icons.AutoMirrored.Filled.FactCheck, details, { details = !details }) {
                    listOf(R.string.assist_access to permission, R.string.ui_bluetooth to (permission && radio),
                        R.string.assist_service to (radio && permission && state.registered && session.phase != SessionPhase.RECOVER),
                        R.string.assist_host to connected).forEachIndexed { i, (name, ok) ->
                        val waiting = !ok && (i == 3 && session.phase != SessionPhase.FAILED ||
                            i == 2 && (!permission || !radio || session.phase == SessionPhase.STARTING) || i == 1 && !permission)
                        val label = if (ok) R.string.assist_pass else if (waiting) R.string.assist_wait else R.string.assist_needed
                        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(when { ok -> Icons.Default.CheckCircle; waiting -> Icons.Default.Schedule
                                else -> Icons.Default.ErrorOutline }, null, Modifier.size(18.dp))
                            if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(name), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                Text(stringResource(name), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (checkLink != null) androidx.compose.runtime.key(state.bluetoothState, state.connectedDevice, state.registered, session.phase, session.failure, receiver, session.awaitingBond, session.recovery, access) {
                        val scope = rememberCoroutineScope()
                        var running by remember { mutableStateOf(false) }
                        var result by remember { mutableStateOf<LinkCheck?>(null) }
                        TextButton(modifier = Modifier.testTag("help_check"), enabled = !running, onClick = {
                            running = true
                            result = null
                            scope.launch {
                                try {
                                    result = kotlinx.coroutines.withTimeoutOrNull(4000L) { checkLink() } ?: LinkCheck.UNKNOWN
                                } finally { running = false }
                            }
                        }) {
                            Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(if (running) R.string.ui_checking_link else R.string.assist_retry))
                        }
                        result?.let { status ->
                            val message = when (status) {
                                LinkCheck.ACCESS -> R.string.assist_permission
                                LinkCheck.OFF -> R.string.assist_off
                                LinkCheck.UNSUPPORTED -> R.string.assist_unavailable
                                LinkCheck.SERVICE -> if (plan.action == Fix.RESTART) plan.steps.first() else R.string.ui_start_detail
                                LinkCheck.PAIR -> if (receiver != null || session.recovery != null) plan.steps.first() else host.tip
                                LinkCheck.WAIT -> session.waitDetail
                                LinkCheck.DISCONNECTED -> R.string.ui_connection_lost
                                LinkCheck.READY -> R.string.assist_focus
                                LinkCheck.UNKNOWN -> R.string.ui_check_detail
                            }
                            Text(stringResource(message), modifier = Modifier.testTag("help_result").semantics { liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
            }
            Text(stringResource(R.string.assist_topics), style = MaterialTheme.typography.titleSmall,
                color = palette.primary, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val relevant = if (reconnect) listOf(R.string.ui_reconnect to listOfNotNull(
                    R.string.relay_reconnect.takeIf { session.recovery == LinkRecovery.AFTER_RELAY },
                    R.string.ble_phone_retry.takeIf { session.recovery == LinkRecovery.AFTER_RELAY },
                    R.string.assist_existing, R.string.ui_link_dropped, R.string.assist_restore.takeIf { session.phase == SessionPhase.FAILED },
                    R.string.assist_repair.takeIf { session.phase == SessionPhase.FAILED }
                )) + topics else topics
                relevant.sortedByDescending { it.first == initialTopic }.forEach { (title, steps) ->
                    val open = expanded == title
                    val icon = when (title) {
                        R.string.ui_reconnect -> Icons.Default.BluetoothConnected
                        R.string.ui_connect_a_new_host -> Icons.Default.AddLink
                        R.string.ui_repair_a_stale_pairing -> Icons.Default.Sync
                        R.string.ui_pairing_was_refused -> Icons.Default.LinkOff
                        R.string.ui_controller_and_browser_games -> Icons.Default.Gamepad
                        R.string.ui_phone_keyboard -> Icons.Default.Keyboard
                        else -> Icons.Default.Info
                    }
                    HelpDisclosure(title, icon, open, { expanded = if (open) 0 else title }) {
                        steps.forEachIndexed { i, step ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text((i + 1).toString(), color = palette.primary, style = MaterialTheme.typography.labelLarge)
                                if (step == R.string.help_mixed_gamepad || step == R.string.help_stick_click)
                                    dev.arnv.bluke.ui.GamepadHint(step)
                                else Text(stringResource(step), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HelpDisclosure(title: Int, icon: ImageVector, open: Boolean, toggle: () -> Unit,
    body: @Composable ColumnScope.() -> Unit) {
    val motion = MaterialTheme.motionScheme
    val angle by animateFloatAsState(if (open) 180f else 0f, motion.fastSpatialSpec(), label = "Disclosure")
    val state = stringResource(if (open) R.string.assist_expanded else R.string.assist_collapsed)
    Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().animateContentSize(motion.defaultSpatialSpec())) {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = toggle)
                .semantics { stateDescription = state }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(Icons.Default.ExpandMore, null, Modifier.rotate(angle))
            }
            if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = body)
        }
    }
}
