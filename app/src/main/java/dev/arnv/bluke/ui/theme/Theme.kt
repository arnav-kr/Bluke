package dev.arnv.bluke.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = Color(0xFFADC6FF),
    onPrimary = Color(0xFF002E69),
    primaryContainer = Color(0xFF08265a),
    onPrimaryContainer = Color(0xFFd4e3ff),
    secondary = Color(0xFFCCC2DC),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFEFB8C8),
    onTertiary = Color(0xFF492532),
    tertiaryContainer = Color(0xFF633B48),
    onTertiaryContainer = Color(0xFFFFD8E4),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E0E9),
    surfaceVariant = Color(0xFF2B2930), // subtle card color
    onSurfaceVariant = Color(0xFFCBC4D0),
    outline = Color(0xFF938F99)
  )

// Keep the selected hue, darkening accents for both button labels and primary text on tonal surfaces.
internal fun accessibleAccent(color: Color): Color {
    if (color.luminance() <= 0.14f) return color
    var low = 0f
    var high = 1f
    repeat(10) {
        val mid = (low + high) / 2
        if (lerp(color, Color.Black, mid).luminance() > 0.14f) low = mid else high = mid
    }
    return lerp(color, Color.Black, high)
}

private val LightColorScheme =
  lightColorScheme(
    primary = Color(0xFF0A3D91),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFd4e3ff),
    onPrimaryContainer = Color(0xFF001c3b),
    secondary = PurpleGrey40,
    tertiary = Pink40,

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
  )

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  forceDark: Boolean = false,
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val sharedPrefs = context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
  
  val isDynamicColorDefault = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  var dynamicColor by androidx.compose.runtime.remember { 
      androidx.compose.runtime.mutableStateOf(sharedPrefs.getBoolean("dynamic_color", isDynamicColorDefault)) 
  }
  var accentColorIndex by androidx.compose.runtime.remember {
      androidx.compose.runtime.mutableIntStateOf(sharedPrefs.getInt("accent_color_index", 0))
  }
  var themeMode by androidx.compose.runtime.remember {
      androidx.compose.runtime.mutableIntStateOf(sharedPrefs.getInt("theme_mode", 0))
  }
  var highContrastMode by androidx.compose.runtime.remember {
      androidx.compose.runtime.mutableStateOf(sharedPrefs.getBoolean("high_contrast_mode", false))
  }
  var paletteStyle by androidx.compose.runtime.remember {
      androidx.compose.runtime.mutableStateOf(sharedPrefs.getString("palette_style", "Tonal Spot") ?: "Tonal Spot")
  }
  
  // Listen for changes
  androidx.compose.runtime.DisposableEffect(context) {
      val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
          when (key) {
              "dynamic_color" -> dynamicColor = prefs.getBoolean("dynamic_color", isDynamicColorDefault)
              "accent_color_index" -> accentColorIndex = prefs.getInt("accent_color_index", 0)
              "theme_mode" -> themeMode = prefs.getInt("theme_mode", 0)
              "high_contrast_mode" -> highContrastMode = prefs.getBoolean("high_contrast_mode", false)
              "palette_style" -> paletteStyle = prefs.getString("palette_style", "Tonal Spot") ?: "Tonal Spot"
          }
      }
      sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
      onDispose { sharedPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
  }

  val isMonochrome = paletteStyle == "Monochrome"
  val isVibrant = paletteStyle == "Vibrant"

  val baseColor = if (isMonochrome) {
      if (themeMode == 2 || (themeMode == 0 && darkTheme)) Color(0xFF6E6E6E) else Color(0xFF424242)
  } else {
      AccentColors.getOrElse(accentColorIndex) { AccentColors.first() }
  }

  val useDarkTheme = forceDark || when (themeMode) {
      1 -> false // Off
      2 -> true  // On
      else -> darkTheme // System
  }

  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val baseScheme = if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (useDarkTheme && highContrastMode) {
            baseScheme.copy(background = Color.Black, surface = Color.Black, surfaceVariant = Color(0xFF1C1C1E))
        } else baseScheme
      }
      useDarkTheme -> DarkColorScheme.copy(
          primary = androidx.compose.ui.graphics.lerp(baseColor, Color.White, 0.68f),
          primaryContainer = lerp(Color(0xFF141218), baseColor, 0.25f),
          onPrimaryContainer = Color.White,
          secondary = if (isVibrant) Color(0xFFE8DEF8) else if (isMonochrome) Color.LightGray else DarkColorScheme.secondary,
          background = if (highContrastMode) Color.Black else DarkColorScheme.background,
          surface = if (highContrastMode) Color.Black else DarkColorScheme.surface,
          surfaceVariant = if (highContrastMode) Color(0xFF1C1C1E) else DarkColorScheme.surfaceVariant
      )
      else -> LightColorScheme.copy(
          primary = accessibleAccent(baseColor),
          primaryContainer = lerp(Color.White, baseColor, 0.15f),
          onPrimaryContainer = lerp(baseColor, Color.Black, 0.60f),
          secondary = if (isVibrant) Color(0xFF625B71) else if (isMonochrome) Color.DarkGray else LightColorScheme.secondary
      )
    }

  val activity = androidx.activity.compose.LocalActivity.current
  val view = androidx.compose.ui.platform.LocalView.current
  androidx.compose.runtime.DisposableEffect(activity, view, useDarkTheme) {
      val controller = activity?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
      val previousStatus = controller?.isAppearanceLightStatusBars
      val previousNavigation = controller?.isAppearanceLightNavigationBars
      controller?.isAppearanceLightStatusBars = !useDarkTheme
      controller?.isAppearanceLightNavigationBars = !useDarkTheme
      onDispose {
          if (previousStatus != null) controller.isAppearanceLightStatusBars = previousStatus
          if (previousNavigation != null) controller.isAppearanceLightNavigationBars = previousNavigation
      }
  }

  androidx.compose.material3.MaterialExpressiveTheme(
      colorScheme = colorScheme,
      motionScheme = androidx.compose.material3.MotionScheme.expressive(),
      typography = Typography,
      content = content
  )
}
