package dev.arnv.bluke.ui

import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.ui.theme.formatOpaqueHexColor
import dev.arnv.bluke.ui.theme.parseOpaqueHexColor

@Composable
internal fun VisualColorPicker(
    label: String,
    color: Int,
    editorFocus: EditorFocus? = null,
    onValidityChange: (Boolean) -> Unit = {},
    onColorChange: (Int) -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    val currentChange by rememberUpdatedState(onColorChange)
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var brightness by remember { mutableFloatStateOf(hsv[2]) }
    var hexText by remember(color) { mutableStateOf(formatOpaqueHexColor(color)) }
    var showPreciseInput by remember { mutableStateOf(false) }
    // A drag can pass through gray or black. RGB cannot encode the hue there.
    // Only import a new HSV value for edits from outside the current gesture.
    androidx.compose.runtime.LaunchedEffect(color) {
        if (android.graphics.Color.HSVToColor(hsv) != color) {
            android.graphics.Color.colorToHSV(color, hsv)
            hue = hsv[0]
            saturation = hsv[1]
            brightness = hsv[2]
        }
    }

    fun publish() {
        hsv[0] = hue
        hsv[1] = saturation
        hsv[2] = brightness
        val next = android.graphics.Color.HSVToColor(hsv)
        hexText = formatOpaqueHexColor(next)
        onValidityChange(true)
        currentChange(next)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(color)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                formatOpaqueHexColor(color),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(MaterialTheme.shapes.medium)
            .testTag("color_plane_$label")
            .pointerInput(Unit) {
                trackColor { x, y ->
                    saturation = x
                    brightness = 1f - y
                    publish()
                }
            },
    ) {
        drawRect(Color.hsv(hue, 1f, 1f))
        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        drawMarker(Offset(saturation * size.width, (1f - brightness) * size.height))
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("color_hue_$label")
            .pointerInput(Unit) {
                trackColor { x, _ ->
                    hue = x * 360f
                    publish()
                }
            }
            .padding(vertical = 10.dp)
            .clip(CircleShape),
    ) {
        drawRect(
            Brush.horizontalGradient(
                listOf(
                    Color.Red,
                    Color.Yellow,
                    Color.Green,
                    Color.Cyan,
                    Color.Blue,
                    Color.Magenta,
                    Color.Red,
                ),
            ),
        )
        drawMarker(Offset((hue / 360f) * size.width, size.height / 2f))
    }

    TextButton(onClick = {
        showPreciseInput = !showPreciseInput
        hexText = formatOpaqueHexColor(color)
        onValidityChange(true)
    }) {
        Text(if (showPreciseInput) uiResources.getString(R.string.ui_hide_precise_value) else uiResources.getString(R.string.ui_enter_a_precise_hex_value))
    }
    androidx.compose.animation.AnimatedVisibility(showPreciseInput) {
        OutlinedTextField(
            value = hexText,
            onValueChange = { candidate ->
                val normalized = candidate.uppercase().filterIndexed { index, character ->
                    character.isDigit() || character in 'A'..'F' || (index == 0 && character == '#')
                }.let { filtered -> if (filtered.startsWith('#')) filtered.take(7) else filtered.take(6) }
                hexText = normalized
                val parsed = parseOpaqueHexColor(normalized)
                onValidityChange(parsed != null)
                parsed?.let(onColorChange)
            },
            label = { Text(stringResource(R.string.ui_hex_color)) },
            singleLine = true,
            isError = parseOpaqueHexColor(hexText) == null,
            supportingText = if (parseOpaqueHexColor(hexText) == null) ({ Text(stringResource(R.string.ui_use_rrggbb)) }) else null,
            trailingIcon = {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(color)),
                )
            },
            modifier = (editorFocus?.field ?: Modifier).fillMaxWidth(),
        )
    }
}

// Only the initiating pointer owns a drag. Lifting it cannot transfer the color
// to a second finger, and hover or a gesture that started elsewhere is ignored.
private suspend fun PointerInputScope.trackColor(update: (Float, Float) -> Unit) {
    awaitEachGesture {
        var point = awaitFirstDown()
        while (point.pressed && !point.isConsumed) {
            if (size.width > 0 && size.height > 0) {
                update((point.position.x / size.width).coerceIn(0f, 1f),
                    (point.position.y / size.height).coerceIn(0f, 1f))
            }
            point.consume()
            val owner = point.id
            point = awaitPointerEvent().changes.firstOrNull { it.id == owner } ?: break
        }
    }
}

private fun DrawScope.drawMarker(position: Offset) {
    val inset = minOf(11.dp.toPx(), size.minDimension / 2f)
    val center = Offset(position.x.coerceIn(inset, size.width - inset),
        position.y.coerceIn(inset, size.height - inset))
    val radius = 8.dp.toPx()
    drawCircle(Color.Black, radius, center, style = Stroke(width = 4.dp.toPx()))
    drawCircle(Color.White, radius, center, style = Stroke(width = 2.dp.toPx()))
}
