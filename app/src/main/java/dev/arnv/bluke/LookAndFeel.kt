@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.AccentColors
import dev.arnv.bluke.ui.theme.DefaultPaletteStyle
import dev.arnv.bluke.ui.theme.getCookieShape
import kotlinx.coroutines.launch

import androidx.core.content.edit

@Composable
private fun appearanceChoice(
    title: String,
    values: List<String>,
    selected: Int,
    initiallyOpen: Boolean,
    onSelect: (Int) -> Unit,
): SettingsItemData {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initiallyOpen) }
    return SettingsItemData(
        title = title,
        action = {
            Box {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(values[selected], color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                    dev.arnv.bluke.ui.MenuChevron(expanded)
                }
                dev.arnv.bluke.ui.ChoiceMenu(expanded, { expanded = false }, values, selected, choose = onSelect)
            }
        },
        onClick = { expanded = true },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LookAndFeel(sharedPrefs: android.content.SharedPreferences, target: Int, back: () -> Unit) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val isDynamicColorDefault = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var themeMode by remember {
        val mode = sharedPrefs.getInt("theme_mode", 0)
        val black = sharedPrefs.getBoolean("high_contrast_mode", false)
        mutableIntStateOf(if (mode == 2 && black) 3 else mode.coerceIn(0, 2))
    }
    var dynamicColor by remember { mutableStateOf(sharedPrefs.getBoolean("dynamic_color", isDynamicColorDefault)) }
    var accentColorIndex by remember { mutableIntStateOf(sharedPrefs.getInt("accent_color_index", 0)) }
    var paletteStyleState by remember { mutableStateOf(sharedPrefs.getString("palette_style", DefaultPaletteStyle) ?: DefaultPaletteStyle) }

    var hapticsEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("haptics_enabled", true)) }
    var keySoundEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("key_sound_enabled", true)) }

    val manual = !dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val styles = listOf("Tonal Spot" to R.string.ui_tonal_spot,
        "Vibrant" to R.string.ui_vibrant,
        "Expressive" to R.string.ui_expressive,
        "Rainbow" to R.string.ui_rainbow,
        "Fruit Salad" to R.string.ui_fruit_salad,
        "Fidelity" to R.string.ui_fidelity,
        "Content" to R.string.ui_content,
        "Neutral" to R.string.ui_neutral,
        "Monochrome" to R.string.ui_monochrome)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val pageScroll = rememberScrollState()
    val selectedStyle = styles.indexOfFirst { it.first == paletteStyleState }
        .takeIf { it >= 0 } ?: styles.indexOfFirst { it.first == DefaultPaletteStyle }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            androidx.compose.material3.LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.ui_look_feel)) },
                navigationIcon = {
                    IconButton(onClick = back) {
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
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            androidx.compose.animation.AnimatedVisibility(
            visible = manual && paletteStyleState != "Monochrome",
            enter = androidx.compose.animation.expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                androidx.compose.animation.fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
            exit = androidx.compose.animation.shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                androidx.compose.animation.fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
                val pageCount = (AccentColors.size + 3) / 4
                val pagerState = androidx.compose.foundation.pager.rememberPagerState(
                    initialPage = accentColorIndex.coerceIn(AccentColors.indices) / 4, pageCount = { pageCount })

                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        pageSpacing = 16.dp
                    ) { page ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            val startIndex = page * 4
                            for (i in 0 until 4) {
                                val index = startIndex + i
                                if (index < AccentColors.size) {
                                    val color = AccentColors[index]
                                    val isSelected = accentColorIndex == index
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .semantics {
                                                selected = isSelected
                                                contentDescription = uiResources.getString(R.string.ui_hex_color) + " " +
                                                    dev.arnv.bluke.ui.theme.formatOpaqueHexColor(color.toArgb())
                                            }
                                            .clip(CircleShape)
                                            .background(color)
                                            .clickable {
                                                accentColorIndex = index
                                                sharedPrefs.edit {
                                                    putInt("accent_color_index", index)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.padding(6.dp), tint = MaterialTheme.colorScheme.onSurface)
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.size(64.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val cookieShape7 = getCookieShape(7)
                    val pebbleShape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 35)
                    val archShapeRound = androidx.compose.foundation.shape.RoundedCornerShape(
                        topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp
                    )
                    val cookieShape5 = getCookieShape(5)

                    val paginationShapes = listOf(cookieShape7, pebbleShape, archShapeRound, cookieShape5)
                    val coroutineScope = rememberCoroutineScope()

                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        repeat(pageCount) { iteration ->
                            val isSelected = pagerState.currentPage == iteration
                            val color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            val shape = if (isSelected) {
                                paginationShapes.getOrElse(iteration) { cookieShape7 }
                            } else {
                                CircleShape
                            }
                            val size = if (isSelected) 14.dp else 10.dp
                            Box(
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(size)
                                    .clip(shape)
                                    .background(color)
                                    .clickable {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(iteration)
                                        }
                                    }
                            )
                        }
                    }
                }
            }

            SettingsCardGroup(
                title = uiResources.getString(R.string.ui_color_palette),
                items = listOf(
                    appearanceChoice(
                        stringResource(R.string.theme_mode_title),
                        listOf(R.string.theme_auto, R.string.theme_light, R.string.theme_dark, R.string.ui_black)
                            .map { stringResource(it) },
                        themeMode, target == R.string.theme_mode_title,
                    ) { mode ->
                        themeMode = mode
                        sharedPrefs.edit {
                            putInt("theme_mode", minOf(mode, 2))
                            putBoolean("high_contrast_mode", mode == 3)
                        }
                    },
                    SettingsItemData(
                        title = uiResources.getString(R.string.ui_dynamic_colors),
                        subtitle = uiResources.getString(R.string.ui_automatically_set_the_app_theme_according_to_the_device_wallpaper),
                        checked = dynamicColor,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        onCheckedChange = {
                            dynamicColor = it
                            sharedPrefs.edit { putBoolean("dynamic_color", it) }
                        }
                    ),
                    appearanceChoice(
                        stringResource(R.string.ui_palette_style), styles.map { stringResource(it.second) },
                        selectedStyle, target == R.string.ui_palette_style,
                    ) {
                        paletteStyleState = styles[it].first
                        sharedPrefs.edit { putString("palette_style", paletteStyleState) }
                    }
                )
            )

            SettingsCardGroup(
                title = uiResources.getString(R.string.ui_additional_settings),
                items = listOf(
                    SettingsItemData(
                        title = uiResources.getString(R.string.ui_haptics_and_vibration),
                        subtitle = uiResources.getString(R.string.ui_interactive_haptics_for_touch_feedback),
                        checked = hapticsEnabled,
                        onCheckedChange = {
                            hapticsEnabled = it
                            sharedPrefs.edit { putBoolean("haptics_enabled", it) }
                        }
                    ),
                    SettingsItemData(
                        title = uiResources.getString(R.string.ui_enable_sounds),
                        subtitle = uiResources.getString(R.string.ui_play_sound_effect_on_key_press),
                        checked = keySoundEnabled,
                        onCheckedChange = {
                            keySoundEnabled = it
                            sharedPrefs.edit {
                                putBoolean("key_sound_enabled", it)
                                putBoolean("sound_toggle", it)
                            }
                        }
                    )
                )
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}
