package dev.arnv.bluke.ui

import android.content.SharedPreferences
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import kotlin.math.roundToInt

/**
 * Temporary touchpad layer drawn over the key area: a phone-sized take on the "unified keyboard"
 * idea where sliding on the keys summons a touchpad that shares the same surface.
 *
 * The gesture engine is the dedicated touchpad's [TouchGestureLayer], so cursor motion, taps,
 * two-finger scrolling and tap-and-drag behave exactly as in touchpad mode. As in Huawei's unified
 * keyboard, the close affordance sits exactly on the space bar: tapping the space-bar area closes
 * the layer. Its colours follow the active keyboard theme's keycap style so the legend stays
 * legible on light themes (dark text on light keys) and dark themes (light text on dark keys).
 */
@Composable
fun KeyboardTouchpadLayer(
    btManager: BluetoothKeyboardManager,
    sharedPrefs: SharedPreferences,
    theme: KeyboardThemeDefinition,
    spaceBarBounds: Rect?,
    plateBounds: Rect? = null,
    onActivity: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val sensitivity = remember(sharedPrefs) { sharedPrefs.getFloat("touchpad_sensitivity", 1.5f) }
    val scrollSensitivity = remember(sharedPrefs) { sharedPrefs.getFloat("touchpad_scroll_sensitivity", 1f) }
    val vibrationEnabled = remember(sharedPrefs) { sharedPrefs.getBoolean("touchpad_vibration_enabled", true) }
    var layerBounds by remember { mutableStateOf<Rect?>(null) }

    val triggerVibration: (Long) -> Unit = remember(context, vibrationEnabled) {
        { duration ->
            if (vibrationEnabled) {
                @Suppress("DEPRECATION")
                (context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? Vibrator)
                    ?.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    val closeBackground = Color(theme.alphaStyle.backgroundArgb)
    val closeLegend = if (closeBackground.luminance() > 0.45f) {
        val plate = Color(theme.plateArgb)
        if (plate.luminance() < 0.45f) plate else Color(0xFF1F1F22)
    } else {
        Color(theme.alphaStyle.legendArgb)
    }

    Box(
        modifier = modifier
            .testTag("keypad_touchpad_layer")
            .onGloballyPositioned { layerBounds = it.boundsInRoot() }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onActivity()
                    }
                }
            }
    ) {
        val plate = plateBounds
        val layer = layerBounds
        val panelShape = RoundedCornerShape(12.dp)
        val panelModifier = if (plate != null && layer != null) {
            Modifier
                .offset {
                    IntOffset(
                        (plate.left - layer.left).roundToInt(),
                        (plate.top - layer.top).roundToInt(),
                    )
                }
                .size(
                    width = with(density) { plate.width.toDp() },
                    height = with(density) { plate.height.toDp() },
                )
        } else {
            Modifier
                .fillMaxSize()
                .padding(8.dp)
        }
        Box(
            modifier = panelModifier
                .shadow(
                    elevation = 10.dp,
                    shape = panelShape,
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.45f),
                )
                .clip(panelShape)
                .background(closeBackground.copy(alpha = 0.14f))
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.30f),
                        0.42f to Color.White.copy(alpha = 0.06f),
                        1f to Color.White.copy(alpha = 0.16f),
                    )
                )
                .border(
                    BorderStroke(
                        1.dp,
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.62f),
                            0.5f to Color.White.copy(alpha = 0.16f),
                            1f to Color.White.copy(alpha = 0.34f),
                        ),
                    ),
                    panelShape,
                )
                .testTag("keypad_touchpad_surface")
        )

        TouchGestureLayer(
            btManager = btManager,
            sensitivity = sensitivity,
            scrollSensitivity = scrollSensitivity,
            buttonMode = TrackpadButtonMode.CLICKPAD,
            triggerVibration = triggerVibration,
            showNumpadLed = false,
        )

        val spaceBar = spaceBarBounds
        val closeBarModifier = if (spaceBar != null && layer != null) {
            val offsetX = (spaceBar.left - layer.left).roundToInt()
            val offsetY = (spaceBar.top - layer.top).roundToInt()
            Modifier
                .offset { IntOffset(offsetX, offsetY) }
                .size(
                    width = with(density) { spaceBar.width.toDp() },
                    height = with(density) { spaceBar.height.toDp() },
                )
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.55f)
                .padding(bottom = 14.dp)
                .height(34.dp)
        }
        Box(
            modifier = closeBarModifier
                .padding(1.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(closeBackground.copy(alpha = 0.92f))
                .border(1.dp, Color.Black.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                .clickable {
                    triggerVibration(25)
                    onClose()
                }
                .testTag("keypad_touchpad_close"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = context.getString(R.string.ui_keypad_touchpad_close),
                color = closeLegend,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
