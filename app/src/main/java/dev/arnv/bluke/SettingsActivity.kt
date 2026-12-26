package dev.arnv.bluke

import android.content.Intent
import androidx.core.content.edit
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.arnv.bluke.i18n.LanguagePreferences
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class SettingsActivity : BlukeActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyApplicationTheme {
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                var developer by remember { mutableStateOf(prefs.getBoolean("is_developer_mode", false)) }
                LifecycleResumeEffect(Unit) {
                    developer = prefs.getBoolean("is_developer_mode", false)
                    onPauseOrDispose {}
                }
                // Keep both pages in the same themed window. A stopped activity can
                // otherwise reveal its old surface during the system back animation.
                var appearance by rememberSaveable { mutableIntStateOf(0) }
                val pages = rememberSaveableStateHolder()
                val motion = MaterialTheme.motionScheme
                BackHandler(appearance != 0) { appearance = 0 }
                AnimatedContent(
                    targetState = appearance,
                    transitionSpec = {
                        fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                    },
                    label = "Settings page",
                ) { target ->
                    pages.SaveableStateProvider(target) {
                        if (target != 0) {
                            LookAndFeel(prefs, target) { appearance = 0 }
                        } else {
                            SettingsHome(developer, ::finish) { entry ->
                                if (entry.destination == null) {
                                    appearance = entry.title
                                } else {
                                    startActivity(Intent(this@SettingsActivity, entry.destination).apply {
                                        if (entry.phone) putExtra("phone_keyboard", true)
                                        entry.page?.let { putExtra("keyboard_page", it.name) }
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class SettingLink(
    val title: Int,
    val summary: Int,
    val icon: ImageVector,
    val destination: Class<out BlukeActivity>?,
    val phone: Boolean = false,
    val page: KeyboardDialog? = null,
)

private fun settingsSections(developer: Boolean) = listOf(
    R.string.ui_general to listOf(
        SettingLink(R.string.ui_language, R.string.ui_follow_system, Icons.Outlined.Language, LanguageActivity::class.java),
        SettingLink(R.string.ui_look_feel, R.string.ui_app_colors_dark_theme_haptics_and_key_sounds,
            Icons.Outlined.Palette, null),
    ),
    R.string.ui_controls_connection to listOf(
        SettingLink(R.string.ui_behavior, R.string.ui_bluetooth_discovery_reconnect_and_remote_controls,
            Icons.Outlined.Bluetooth, BehaviorActivity::class.java),
        SettingLink(R.string.ui_keyboard, R.string.ui_typing_behavior_layouts_themes_and_key_sounds,
            Icons.Outlined.Keyboard, KeyboardSettingsActivity::class.java),
        SettingLink(R.string.ui_touchpad, R.string.touchpad_summary,
            Icons.Outlined.Mouse, KeyboardSettingsActivity::class.java, page = KeyboardDialog.TOUCHPAD),
        SettingLink(R.string.ui_controller, R.string.ui_gamepad_behavior_and_compatibility,
            Icons.Outlined.SportsEsports, ControllerSettingsActivity::class.java),
        SettingLink(R.string.ui_input_mode_cycle, R.string.cycle_summary,
            Icons.Outlined.SwapHoriz, QuickCycleActivity::class.java),
    ),
    R.string.ui_support to buildList {
        add(SettingLink(R.string.ui_help_troubleshooting, R.string.ui_pairing_repair_controller_setup_browser_games_and_limitations,
            Icons.AutoMirrored.Outlined.HelpOutline, HelpActivity::class.java))
        add(SettingLink(R.string.ui_about, R.string.ui_version_contributors_licenses_and_support,
            Icons.Outlined.Info, AboutActivity::class.java))
        if (developer) add(SettingLink(R.string.ui_developer_options, R.string.ui_testing_and_debugging_controls,
            Icons.Outlined.Code, DeveloperOptionsActivity::class.java))
    },
)

private fun searchableChildren(developer: Boolean) = buildList {
    fun addTo(parent: Int, icon: ImageVector, screen: Class<out BlukeActivity>?, vararg titles: Int) {
        titles.forEach { add(SettingLink(it, parent, icon, screen)) }
    }
    addTo(R.string.ui_look_feel, Icons.Outlined.DarkMode, null, R.string.theme_mode_title)
    addTo(R.string.ui_look_feel, Icons.Outlined.Palette, null,
        R.string.ui_haptics_and_vibration, R.string.ui_enable_sounds)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        addTo(R.string.ui_look_feel, Icons.Outlined.Palette, null, R.string.ui_dynamic_colors)
    }
    addTo(R.string.ui_look_feel, Icons.Outlined.Palette, null, R.string.ui_palette_style)
    addTo(R.string.ui_behavior, Icons.Outlined.Bluetooth, BehaviorActivity::class.java,
        R.string.ui_reconnect_on_launch, R.string.ui_hide_unnamed_devices, R.string.ui_hide_unlikely_hosts,
        R.string.ui_show_mac_addresses, R.string.apple_profile, R.string.sustain_latency, R.string.ui_keep_audio_on_this_phone, R.string.ui_volume_buttons_control_host_volume)
    addTo(R.string.ui_keyboard, Icons.Outlined.Keyboard, KeyboardLayoutsActivity::class.java, R.string.ui_keyboard_layouts)
    addTo(R.string.ui_keyboard, Icons.Outlined.Palette, KeyboardThemesActivity::class.java, R.string.ui_keyboard_themes)
    addTo(R.string.ui_keyboard, Icons.Outlined.GraphicEq, SoundPacksActivity::class.java, R.string.ui_key_sound_packs)
    addTo(R.string.ui_keyboard, Icons.Outlined.TouchApp, KeyboardSettingsActivity::class.java, R.string.ui_key_touch_area,
        R.string.toolbar_action, R.string.keyboard_pad_key)
    add(SettingLink(R.string.pad_keys, R.string.ui_touchpad, Icons.Outlined.Keyboard,
        KeyboardSettingsActivity::class.java, page = KeyboardDialog.PAD_KEYS))
    addTo(R.string.ui_about, Icons.Outlined.Description, LicensesActivity::class.java, R.string.ui_licenses)
    if (developer) {
        addTo(R.string.ui_developer_options, Icons.Outlined.Code, DeveloperLogsActivity::class.java, R.string.ui_developer_logs)
        addTo(R.string.ui_developer_options, Icons.Outlined.Code, DeveloperOptionsActivity::class.java,
            R.string.ui_force_app_update_popup, R.string.ui_force_gamepad_guide,
            R.string.ui_force_troubleshooting_nudge, R.string.ui_home_screen_error_state)
    }
    add(SettingLink(R.string.ui_phone_keyboard, R.string.ui_keyboard, Icons.Outlined.PhoneAndroid,
        KeyboardSettingsActivity::class.java, phone = true))
    for (page in KeyboardDialog.entries) {
        val title = when (page) {
            KeyboardDialog.TOUCHPAD, KeyboardDialog.PAD_KEYS -> continue
            KeyboardDialog.MODIFIERS -> R.string.mod_keys
            KeyboardDialog.CAPS_LOCK -> R.string.ui_caps_lock
            KeyboardDialog.SPACE -> R.string.space_shortcut
            KeyboardDialog.TYPING_LAYOUT -> R.string.ui_typing_layout
            KeyboardDialog.EXTRA_KEYS -> R.string.ui_extra_keys
            KeyboardDialog.HOST_LAYOUT -> R.string.ui_host_keyboard_layout
            KeyboardDialog.UNICODE_ENTRY -> R.string.ui_unicode_entry_fallback
        }
        val phone = page in setOf(KeyboardDialog.EXTRA_KEYS, KeyboardDialog.HOST_LAYOUT, KeyboardDialog.UNICODE_ENTRY)
        add(SettingLink(title, if (phone) R.string.ui_phone_keyboard else R.string.ui_keyboard,
            if (phone) Icons.Outlined.PhoneAndroid else Icons.Outlined.Keyboard,
            KeyboardSettingsActivity::class.java, phone, page))
    }
}

private fun SettingLink.row(titleText: String, detail: String, open: (SettingLink) -> Unit) =
    SettingsItemData(title = titleText, subtitle = detail, navigation = true,
        icon = {
            if (page == KeyboardDialog.TOUCHPAD) Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_touchpad), null)
            else Icon(icon, null)
        }, onClick = { open(this) })

private val accentMarks = Regex("\\p{M}+")
private fun String.searchKey() = java.text.Normalizer.normalize(lowercase(), java.text.Normalizer.Form.NFD)
    .replace(accentMarks, "")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsHome(developer: Boolean, back: () -> Unit, open: (SettingLink) -> Unit) {
    val resources = LocalResources.current
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales.toLanguageTags()
    val language = LanguagePreferences.get().nativeName
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("app_prefs", 0) }
    var experiments by remember { mutableStateOf(prefs.experimentsEnabled()) }
    var confirm by remember { mutableStateOf(false) }
    fun changeExperiments(on: Boolean) {
        val app = context.applicationContext as BlukeApplication
        if (!on && app.wirelessRelay && !confirm) {
            confirm = true
            return
        }
        prefs.edit { putBoolean(EXPERIMENTS, on) }
        experiments = on
        if (!on && app.wirelessRelay) {
            app.selectRelay(false)
            context.stopService(Intent(context, BluetoothSessionService::class.java))
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
        confirm = false
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.experiments_title)) },
        text = { Text(stringResource(R.string.experiments_stop)) },
        confirmButton = { TextButton({ changeExperiments(false) }) { Text(stringResource(R.string.ui_continue)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.ui_cancel)) } })
    val labRow = SettingsItemData(stringResource(R.string.experiments_title),
        stringResource(R.string.experiments_info), checked = experiments, onCheckedChange = ::changeExperiments)
    val sections = remember(developer) { settingsSections(developer) }
    val groups = remember(sections, locale, language, resources, open) {
        sections.map { (section, links) ->
            resources.getString(section) to links.map { link ->
                val subtitle = if (link.title == R.string.ui_language && language != null) language
                    else resources.getString(link.summary)
                link.row(resources.getString(link.title), subtitle, open)
            }
        }
    }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val search = rememberSearchBarState()
    val field = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    val expanded = search.targetValue == SearchBarValue.Expanded
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val input = @Composable {
        SearchBarDefaults.InputField(
            textFieldState = field, searchBarState = search, onSearch = { keyboard?.hide() },
            modifier = Modifier.testTag("settings_query"),
            placeholder = { Text(stringResource(R.string.search_settings)) },
            leadingIcon = {
                if (expanded) IconButton(onClick = { scope.launch { search.animateToCollapsed() } }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                } else Icon(Icons.Outlined.Search, null)
            },
            trailingIcon = {
                if (field.text.isNotEmpty()) IconButton(onClick = { field.clearText() }) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.clear_settings_search))
                }
            },
        )
    }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.ui_settings)) },
                navigationIcon = {
                    IconButton(onClick = back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item {
                SearchBar(state = search, inputField = input,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            items(groups, key = { it.first }) { (title, rows) -> SettingsCardGroup(title, rows) }
            item { SettingsCardGroup(items = listOf(labRow)) }
        }
    }
    ExpandedFullScreenSearchBar(state = search, inputField = input) {
        val entries = remember(resources, locale, sections, developer, open) {
            (sections.flatMap { it.second } + searchableChildren(developer)).map { link ->
                val title = resources.getString(link.title)
                val subtitle = resources.getString(link.summary)
                val aliases = when (link.title) {
                    R.string.ui_help_troubleshooting -> "pair connect bluetooth missing discoverable " +
                        listOf(R.string.scan_empty, R.string.make_visible, R.string.ui_connect_a_new_host,
                            R.string.ui_scan, R.string.visible_steps).joinToString(" ") { resources.getString(it) }
                    R.string.ui_hide_unlikely_hosts -> "hidden filter missing " + resources.getString(R.string.scan_filtered)
                    R.string.ui_palette_style -> listOf(R.string.ui_tonal_spot, R.string.ui_vibrant,
                        R.string.ui_expressive, R.string.ui_rainbow, R.string.ui_fruit_salad, R.string.ui_fidelity,
                        R.string.ui_content, R.string.ui_neutral, R.string.ui_monochrome).joinToString(" ") { resources.getString(it) }
                    R.string.ui_key_sound_packs -> "Mechvibes ZIP " + resources.getString(R.string.ui_import_pack) +
                        " " + resources.getString(R.string.sound_preview, "") + " " +
                        dev.arnv.bluke.sound.SwitchType.entries.joinToString(" ") { it.displayName }
                    R.string.ui_keyboard_themes -> listOf(R.string.ui_edit_keyboard_theme, R.string.ui_hex_color,
                        R.string.ui_key_color, R.string.ui_key_text_color, R.string.ui_keyboard_background,
                        R.string.ui_live_preview).joinToString(" ") { resources.getString(it) }
                    R.string.ui_touchpad -> "trackpad mouse pointer speed " + listOf(R.string.pad_settings, R.string.rail_length, R.string.ui_numpad, R.string.ui_led_pad, R.string.ui_modifier_key_position, R.string.ui_scroll_speed_title,
                        R.string.ui_sensitivity, R.string.pad_acceleration, R.string.edge_title, R.string.edge_vertical, R.string.edge_horizontal, R.string.ui_button_mode, R.string.ui_clickpad, R.string.ui_haptics_label,
                        R.string.ui_left_mouse_button).joinToString(" ") { resources.getString(it) }
                    R.string.apple_profile -> "Apple iPhone iPad iOS iPadOS"
                    R.string.sustain_latency -> "latency input lag delay gaming " + resources.getString(R.string.sustain_hint)
                    R.string.mod_keys -> resources.getString(R.string.mod_hint)
                    R.string.ui_extra_keys -> resources.getString(R.string.keys_edit)
                    R.string.ui_phone_keyboard -> resources.getString(R.string.assist_voice)
                    R.string.ui_controller -> resources.getString(R.string.ui_controller_compatibility) +
                        " " + resources.getString(R.string.ui_layout) + " " +
                        dev.arnv.bluke.ui.CONSOLES.joinToString(" ") { it.name } +
                        " " + resources.getString(R.string.controller_bindings) + " " + resources.getString(R.string.help_mixed_gamepad)
                    R.string.theme_mode_title -> "OLED AMOLED " + listOf(R.string.ui_dark_theme,
                        R.string.ui_high_contrast_dark_mode, R.string.ui_system, R.string.theme_auto,
                        R.string.theme_light, R.string.theme_dark, R.string.ui_black,
                        R.string.ui_pitch_black_dark_theme_for_devices_with_oled_display)
                        .joinToString(" ") { resources.getString(it) }
                    else -> ""
                }
                link.row(title, subtitle) { target -> keyboard?.hide(); open(target) } to "$title $subtitle $aliases".searchKey()
            }
        }
        val query = field.text.toString()
        val matches = remember(entries, query, labRow) {
            val prefix = query.trim().searchKey()
            val words = prefix.split(Regex("\\s+"))
            (entries + (labRow to "${labRow.title} ${labRow.subtitle} beta lab relay ble passthrough".searchKey())).filter { (_, keywords) -> words.all { it in keywords } }
                .sortedByDescending { (row, _) -> row.title.searchKey().startsWith(prefix) }
                .map { it.first }
        }
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(query) { list.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxSize().imePadding(), state = list,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (matches.isEmpty()) item {
                Text(stringResource(R.string.no_settings_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.material3.TextButton(onClick = { field.clearText() }) {
                    Text(stringResource(R.string.clear_settings_search))
                }
            }
            items(matches.size, key = { matches[it].title + ":" + it }) { index ->
                dev.arnv.bluke.ui.SettingsSegment(matches[index], index, matches.size)
            }
        }
    }
}
