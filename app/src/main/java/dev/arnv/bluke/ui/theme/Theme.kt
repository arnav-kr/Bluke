package dev.arnv.bluke.ui.theme

import androidx.core.graphics.drawable.toDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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

  val seed = AccentColors.getOrElse(accentColorIndex) { AccentColors.first() }
  val baseColor = if (paletteStyle == "Monochrome") Color(0xFF555555) else seed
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
          background = if (highContrastMode) Color.Black else DarkColorScheme.background,
          surface = if (highContrastMode) Color.Black else DarkColorScheme.surface,
          surfaceVariant = if (highContrastMode) Color(0xFF1C1C1E) else DarkColorScheme.surfaceVariant
      )
      else -> LightColorScheme.copy(
          primary = accessibleAccent(baseColor),
          primaryContainer = lerp(Color.White, baseColor, 0.15f),
          onPrimaryContainer = lerp(baseColor, Color.Black, 0.60f)
      )
    }

  val scheme = androidx.compose.runtime.remember(colorScheme, paletteStyle, baseColor, useDarkTheme, dynamicColor) {
      if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) colorScheme
      else colorScheme.withAccents(baseColor, paletteStyle, useDarkTheme)
  }

  val activity = androidx.activity.compose.LocalActivity.current
  val view = androidx.compose.ui.platform.LocalView.current
  androidx.compose.runtime.DisposableEffect(activity, scheme.surface, forceDark) {
      val window = activity?.window
      val previous = window?.decorView?.background
      window?.setBackgroundDrawable(scheme.surface.toArgb().toDrawable())
      onDispose {
          if (forceDark) window?.setBackgroundDrawable(previous)
      }
  }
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
      colorScheme = scheme,
      motionScheme = androidx.compose.material3.MotionScheme.expressive(),
      typography = Typography,
      content = content
  )
}

// Keep the chosen primary and neutral surfaces stable. The palette changes the
// supporting accents as pairs so a container never inherits a mismatched foreground.
internal fun androidx.compose.material3.ColorScheme.withAccents(seed: Color, style: String, dark: Boolean): androidx.compose.material3.ColorScheme {
    if (style == "Tonal Spot") return this
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seed.toArgb(), hsv)
    fun hue(offset: Float, saturation: Float) = Color.hsv((hsv[0] + offset + 360f) % 360f, saturation, 0.78f)
    val (second, third) = when (style) {
        "Vibrant" -> hue(15f, .78f) to hue(35f, .92f)
        "Expressive" -> hue(45f, .56f) to hue(120f, .65f)
        "Rainbow" -> hue(120f, .72f) to hue(240f, .78f)
        "Fruit Salad" -> hue(-50f, .65f) to hue(30f, .70f)
        "Fidelity" -> seed to hue(180f, hsv[1])
        "Content" -> hue(0f, hsv[1] * .45f) to hue(30f, hsv[1] * .65f)
        "Neutral" -> hue(0f, .08f) to hue(30f, .12f)
        "Monochrome" -> Color.Gray to Color.Gray
        else -> return this
    }
    fun accent(color: Color) = if (dark) lerp(color, Color.White, .68f) else accessibleAccent(color)
    fun container(color: Color) = lerp(surface, color, if (dark) .28f else .16f)
    val ink = if (dark) Color.Black else Color.White
    return copy(
        secondary = accent(second), onSecondary = ink,
        secondaryContainer = container(second), onSecondaryContainer = onSurface,
        tertiary = accent(third), onTertiary = ink,
        tertiaryContainer = container(third), onTertiaryContainer = onSurface,
    )
}
