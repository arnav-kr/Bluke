package dev.arnv.bluke

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import dev.arnv.bluke.ui.theme.getCookieShape

class OnboardingActivity : BlukeActivity() {

    companion object { const val REVISIT = "revisit_intro" }

    private var permissionResult by mutableIntStateOf(0)
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        permissionResult++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val revisit = intent.getBooleanExtra(REVISIT, false)

        setContent {
            MyApplicationTheme {
                OnboardingScreen(
                    revisit = revisit,
                    onComplete = complete@{
                        if (revisit) {
                            finish()
                            return@complete
                        }
                        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                        prefs.edit {
                            putBoolean("has_seen_onboarding", true)
                            putBoolean("has_seen_help", true)
                            putInt("last_run_version_code", dev.arnv.bluke.BuildConfig.VERSION_CODE)
                        }
                        startActivity(Intent(this@OnboardingActivity, MainActivity::class.java).setAction(intent.action))
                        finish()
                    },
                    permissionResult = permissionResult,
                    requestPermissions = { launchPermissions() },
                    checkPermissions = { hasRequiredPermissions() },
                    openSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        intent.data = Uri.fromParts("package", packageName, null)
                        startActivity(intent)
                    }
                )
            }
        }
    }

    private fun launchPermissions() {
        permissionLauncher.launch(requiredBluetoothPermissions())
    }

    private fun hasRequiredPermissions() = hasBluetoothPermissions()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun OnboardingScreen(
    onComplete: () -> Unit,
    requestPermissions: () -> Unit,
    checkPermissions: () -> Boolean,
    openSettings: () -> Unit,
    permissionResult: Int = 0,
    revisit: Boolean = false,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var feature by rememberSaveable { mutableIntStateOf(-1) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var granted by remember { mutableStateOf(checkPermissions()) }
    var finishing by remember { mutableStateOf(false) }
    LifecycleResumeEffect(permissionResult) {
        granted = checkPermissions()
        if (!granted && page == 2) page = 1
        onPauseOrDispose {}
    }
    BackHandler(page > 0) { page = (page - 1).coerceAtLeast(0) }
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val size = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize
    val wide = size.width >= 600.dp && size.width > size.height
    val contentWidth = if (wide) 880.dp else 560.dp
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.widthIn(max = contentWidth).fillMaxWidth().height(if (wide) 48.dp else 56.dp), contentAlignment = Alignment.Center) {
                if (page > 0) IconButton({ page = (page - 1).coerceAtLeast(0) }, Modifier.align(Alignment.CenterStart).padding(start = 8.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                }
                val label = stringResource(R.string.ui_page_number, page + 1, 3)
                Row(Modifier.semantics { contentDescription = label },
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i ->
                        val width by androidx.compose.animation.core.animateDpAsState(
                            if (page == i) 32.dp else 8.dp, motion.fastSpatialSpec(), label = "Current step")
                        val color by animateColorAsState(if (page == i) colors.primary else colors.outlineVariant,
                            motion.fastEffectsSpec(), label = "Step color")
                        Box(Modifier.size(width, 8.dp).clip(CircleShape).background(color))
                    }
                }
            }
            AnimatedContent(page, modifier = Modifier.weight(1f).widthIn(max = contentWidth).fillMaxWidth(),
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    (fadeIn(motion.defaultEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) {
                        direction * it / 6
                    }) togetherWith fadeOut(motion.fastEffectsSpec())
                }, label = "Setup step") { step ->
                val header: @Composable () -> Unit = {
                    if (step == 0) WelcomeOrbit(feature) { feature = if (feature == it) -1 else it }
                    else SetupIllustration(step, granted)
                    Spacer(Modifier.height(if (wide) 12.dp else 24.dp))
                    val title = when (step) {
                        0 -> R.string.app_name
                        1 -> if (granted) R.string.ui_all_permissions_granted else R.string.assist_permission
                        else -> R.string.ui_how_to_connect
                    }
                    if (step != 0 || !wide) Text(stringResource(title), Modifier.padding(horizontal = 24.dp).semantics { heading() },
                        style = if (step == 0) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center)
                }
                val body: @Composable () -> Unit = {
                    when (step) {
                        0 -> {
                            if (wide) Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall,
                                modifier = Modifier.semantics { heading() }.padding(bottom = 16.dp))
                            AnimatedContent(feature, modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                                transitionSpec = {
                                    (fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 6 }) togetherWith
                                        fadeOut(motion.fastEffectsSpec())
                                }, label = "Feature description") { index ->
                                val item = features.getOrNull(index)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (item != null) Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium,
                                        color = colors.primary, modifier = Modifier.padding(bottom = 8.dp))
                                    SetupDescription(item?.detail ?: R.string.ui_turn_your_android_device_into_a_completely_wireless_bluetooth_keyboard_f)
                                }
                            }
                        }
                        1 -> {
                            if (!granted) SetupDescription(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                                R.string.ui_to_act_as_a_keyboard_and_connect_to_your_devices_we_need_the_following_p
                                else R.string.ui_required_by_android_to_scan_for_bluetooth_devices)
                            Spacer(Modifier.height(16.dp))
                            val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            SettingsCardGroup(items = listOf(SettingsItemData(
                                stringResource(if (modern) R.string.assist_access else R.string.ui_location),
                                icon = { Icon(if (modern) Icons.Default.Bluetooth else Icons.Default.LocationOn, null) },
                                action = { AnimatedVisibility(granted) { Icon(Icons.Default.Check, null, tint = colors.primary) } }
                            )))
                            if (requested && !granted) TextButton(openSettings) { Text(stringResource(R.string.ui_open_settings)) }
                        }
                        else -> {
                            SettingsCardGroup(items = listOf(R.string.assist_pair, R.string.ui_scan_in_bluke_and_tap_the_host_name,
                                R.string.ui_accept_the_matching_pairing_prompt_on_both_devices).mapIndexed { i, text ->
                                SettingsItemData(stringResource(text), icon = {
                                    Icon(when (i) {
                                        0 -> Icons.Default.Settings
                                        1 -> Icons.Default.Search
                                        else -> Icons.Default.BluetoothConnected
                                    }, null, tint = colors.primary)
                                })
                            })
                            Spacer(Modifier.height(if (wide) 8.dp else 16.dp))
                            SetupDescription(R.string.ui_locate_your_device_under_paired_devices)
                        }
                    }
                }
                val scrollable = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                if (wide) {
                    Row(scrollable.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(2f), horizontalAlignment = Alignment.CenterHorizontally) { header() }
                        Column(Modifier.weight(3f), horizontalAlignment = Alignment.CenterHorizontally) { body() }
                    }
                } else {
                    Column(scrollable.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        header()
                        Spacer(Modifier.height(16.dp))
                        body()
                    }
                }
            }
            val action = when (page) {
                0 -> R.string.ui_let_s_start
                1 -> if (granted) R.string.ui_continue else R.string.ui_grant_permissions
                else -> if (revisit) R.string.ui_done else R.string.ui_let_s_go
            }
            Button(onClick = {
                if (page == 0) page = 1
                else if (!checkPermissions()) {
                    page = 1
                    granted = false
                    requested = true
                    requestPermissions()
                } else if (page == 1) page = 2
                else if (!finishing) { finishing = true; onComplete() }
            }, enabled = !finishing, modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = if (wide) 8.dp else 16.dp).heightIn(min = if (wide) 48.dp else 56.dp)) {
                Text(stringResource(action), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, false))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
            }
        }
    }
}

@Composable
private fun SetupDescription(text: Int) {
    Text(stringResource(text), Modifier.padding(horizontal = 32.dp), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SetupIllustration(step: Int, granted: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = getCookieShape(7), color = colors.primaryContainer) {
        Crossfade(if (step == 2) Icons.Default.Devices else if (granted) Icons.Default.Check else Icons.Default.Bluetooth,
            label = "Setup icon") { icon ->
            Icon(icon, null, Modifier.size(104.dp).padding(26.dp))
        }
    }
}

private data class Feature(val title: Int, val detail: Int, val icon: ImageVector)

private val features = listOf(
    Feature(R.string.ui_keyboard, R.string.intro_keyboard, Icons.Default.Keyboard),
    Feature(R.string.ui_keyboard_themes, R.string.intro_colors, Icons.Default.Palette),
    Feature(R.string.ui_touchpad, R.string.intro_mouse, Icons.Default.Mouse),
    Feature(R.string.ui_extra_keys, R.string.intro_extra, Icons.Default.Tune),
    Feature(R.string.ui_gamepad, R.string.intro_games, Icons.Default.SportsEsports),
    Feature(R.string.ui_key_sounds, R.string.intro_sound, Icons.AutoMirrored.Filled.VolumeUp),
    Feature(R.string.ui_multimedia, R.string.intro_media, Icons.Default.OndemandVideo),
    Feature(R.string.ui_phone_keyboard, R.string.intro_phone, Icons.Default.PhoneAndroid),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WelcomeOrbit(selected: Int, choose: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize
    val diameter = (window.height - 128.dp).coerceIn(208.dp, 344.dp)
    BoxWithConstraints(Modifier.widthIn(max = diameter).fillMaxWidth().aspectRatio(1f),
        contentAlignment = Alignment.Center) {
        val radius = maxWidth * .375f
        val angle by animateFloatAsState(if (selected < 0) 0f else if (selected % 2 == 0) 9f else -9f,
            motion.defaultSpatialSpec(), label = "Logo tilt")
        Surface(shape = getCookieShape(7), color = colors.primary,
            modifier = Modifier.size(maxWidth * .46f).graphicsLayer { rotationZ = angle }) {
            Icon(painterResource(R.drawable.ic_launcher_foreground), null,
                Modifier.fillMaxSize().graphicsLayer { rotationZ = -angle; scaleX = 1.36f; scaleY = 1.36f })
        }
        features.forEachIndexed { i, item ->
            val active = selected == i
            val large = i % 2 == 0
            val radians = i * Math.PI / 4
            val scale by animateFloatAsState(if (!entered) .72f else if (active) 1.1f else 1f,
                motion.defaultSpatialSpec(), label = "Feature size")
            val fill by animateColorAsState(when {
                active -> colors.primary
                large -> colors.secondaryContainer
                else -> colors.tertiaryContainer
            }, motion.fastEffectsSpec(), label = "Feature fill")
            val ink by animateColorAsState(when {
                active -> colors.onPrimary
                large -> colors.onSecondaryContainer
                else -> colors.onTertiaryContainer
            }, motion.fastEffectsSpec(), label = "Feature icon")
            val size = if (large) (maxWidth * .205f).coerceIn(48.dp, 72.dp) else 48.dp
            Box(Modifier.offset(radius * kotlin.math.sin(radians).toFloat(), -radius * kotlin.math.cos(radians).toFloat())
                .size(size).graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape).background(fill).toggleable(value = active, role = Role.Button) { choose(i) },
                contentAlignment = Alignment.Center) {
                Icon(item.icon, stringResource(item.title), Modifier.size(if (large) 30.dp else 22.dp), tint = ink)
            }
        }
    }
}
