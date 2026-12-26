package dev.arnv.bluke.ui.theme

import androidx.core.graphics.drawable.toDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme

internal const val DefaultPaletteStyle = "Tonal Spot"

internal fun palette(seed: Color, style: String, dark: Boolean, black: Boolean): androidx.compose.material3.ColorScheme {
    val name = style.replace(" ", "")
    val variant = PaletteStyle.entries.firstOrNull { it.name == name } ?: PaletteStyle.TonalSpot
    val scheme = dynamicColorScheme(seedColor = seed, isDark = dark, style = variant)
    return if (dark && black) scheme.copy(surface = Color.Black, background = Color.Black) else scheme
}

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
      androidx.compose.runtime.mutableStateOf(sharedPrefs.getString("palette_style", DefaultPaletteStyle) ?: DefaultPaletteStyle)
  }
  
  // Listen for changes
  androidx.compose.runtime.DisposableEffect(context) {
      val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
          when (key) {
              "dynamic_color" -> dynamicColor = prefs.getBoolean("dynamic_color", isDynamicColorDefault)
              "accent_color_index" -> accentColorIndex = prefs.getInt("accent_color_index", 0)
              "theme_mode" -> themeMode = prefs.getInt("theme_mode", 0)
              "high_contrast_mode" -> highContrastMode = prefs.getBoolean("high_contrast_mode", false)
              "palette_style" -> paletteStyle = prefs.getString("palette_style", DefaultPaletteStyle) ?: DefaultPaletteStyle
          }
      }
      sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
      onDispose { sharedPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
  }

  val seed = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      androidx.compose.ui.res.colorResource(android.R.color.system_accent1_500)
  } else AccentColors.getOrElse(accentColorIndex) { AccentColors.first() }
  val useDarkTheme = forceDark || when (themeMode) {
      1 -> false // Off
      2 -> true  // On
      else -> darkTheme // System
  }

  val scheme = androidx.compose.runtime.remember(seed, paletteStyle, useDarkTheme, highContrastMode) {
      palette(seed, paletteStyle, useDarkTheme, highContrastMode)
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
