package dev.arnv.bluke.ui

import android.content.SharedPreferences
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager

/**
 * Temporary touchpad layer drawn over the key area: a phone-sized take on the "unified keyboard"
 * idea where sliding on the keys summons a touchpad that shares the same surface.
 *
 * The gesture engine is the dedicated touchpad's [TouchGestureLayer], so cursor motion, taps,
 * two-finger scrolling and tap-and-drag behave exactly as in touchpad mode. The strip at the
 * bottom closes the layer (the space bar position under the touchpad) and every pointer event
 * resets the idle timer owned by the caller.
 */
@Composable
fun KeyboardTouchpadLayer(
    btManager: BluetoothKeyboardManager,
    sharedPrefs: SharedPreferences,
    onActivity: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sensitivity = remember(sharedPrefs) { sharedPrefs.getFloat("touchpad_sensitivity", 1.5f) }
    val scrollSensitivity = remember(sharedPrefs) { sharedPrefs.getFloat("touchpad_scroll_sensitivity", 1f) }
    val vibrationEnabled = remember(sharedPrefs) { sharedPrefs.getBoolean("touchpad_vibration_enabled", true) }

    val triggerVibration: (Long) -> Unit = remember(context, vibrationEnabled) {
        { duration ->
            if (vibrationEnabled) {
                @Suppress("DEPRECATION")
                (context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? Vibrator)
                    ?.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    Box(
        modifier = modifier
            .testTag("keypad_touchpad_layer")
            // Observe (without consuming) every pointer so the caller can reset its idle timer.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onActivity()
                    }
                }
            }
    ) {
        TouchGestureLayer(
            btManager = btManager,
            sensitivity = sensitivity,
            scrollSensitivity = scrollSensitivity,
            buttonMode = TrackpadButtonMode.CLICKPAD,
            triggerVibration = triggerVibration,
            showNumpadLed = false,
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = context.getString(R.string.ui_keypad_touchpad_hint),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                    .clickable {
                        triggerVibration(25)
                        onClose()
                    }
                    .testTag("keypad_touchpad_close"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = context.getString(R.string.ui_keypad_touchpad_close),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
