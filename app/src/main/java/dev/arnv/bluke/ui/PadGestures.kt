package dev.arnv.bluke.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.R
import kotlinx.coroutines.*
import kotlin.math.abs

/** A key is provisional until lift or long press. Movement gives the pad ownership. */
internal class PadKeyGesture(
    private val scope: CoroutineScope,
    private val timeout: Long,
    private val send: (Int, Boolean) -> Unit,
    private val feedback: (String?) -> Unit,
) {
    private var start = Offset.Zero
    private var keys = emptyList<Int>()
    private var task: Job? = null
    private var held = false
    val pending get() = keys.isNotEmpty()

    private var key = ""

    fun begin(point: Offset, label: String, stroke: List<Int>) {
        cancel()
        key = label
        start = point
        keys = stroke
        if (pending) task = scope.launch { delay(timeout); press() }
    }

    private fun press() {
        if (!pending || held) return
        held = true
        keys.forEach { send(it, true) }
        feedback(key)
    }

    fun moved(point: Offset, slop: Float) = (point - start).getDistanceSquared() > slop * slop

    fun commit() {
        press()
        cancel()
    }

    fun cancel() {
        task?.cancel()
        if (held) {
            keys.asReversed().forEach { send(it, false) }
            feedback(null)
        }
        keys = emptyList()
        held = false
    }
}

/** Choose a single axis or zoom for the lifetime of a two-contact gesture. */
internal class PadPairGesture(private val density: Float) {
    data class Result(val scroll: Int = 0, val pan: Int = 0, val zoom: Int = 0)
    private enum class Axis { Scroll, Pan, Zoom }
    private var axis: Axis? = null
    private var origin = Offset.Zero
    private var span = 0f
    private var started = false
    private var emitted = 0
    val claimed get() = axis != null
    fun reset() {
        started = false
        emitted = 0
        axis = null
    }

    fun update(a: Offset, b: Offset, sensitivity: Float): Result {
        val center = (a + b) / 2f
        val distance = (a - b).getDistance()
        if (!started) {
            origin = center
            span = distance
            started = true
            return Result()
        }
        val delta = center - origin
        val spread = distance - span
        if (!claimed) axis = when {
            abs(spread) >= 12 * density && abs(spread) > 2.2f * delta.getDistance() -> Axis.Zoom
            delta.getDistance() < 6 * density -> return Result()
            abs(delta.x) > abs(delta.y) * 1.4f -> Axis.Pan
            else -> Axis.Scroll
        }
        val total = when (axis) {
            Axis.Zoom -> {
                // Keep the first notch at 12 dp. On reversal, cross 3 dp back
                // beyond the last threshold before undoing a wheel notch.
                val ticks = spread / (12 * density)
                when {
                    emitted > 0 && ticks in 0f..emitted.toFloat() -> minOf(emitted.toFloat(), ticks + .25f)
                    emitted < 0 && ticks in emitted.toFloat()..0f -> maxOf(emitted.toFloat(), ticks - .25f)
                    else -> ticks
                }
            }
            Axis.Pan -> delta.x * .06f * sensitivity
            else -> delta.y * .06f * sensitivity
        }.toInt()
        val step = (total - emitted).coerceIn(-127, 127)
        emitted += step
        return when (axis) {
            Axis.Zoom -> Result(zoom = step)
            Axis.Pan -> Result(pan = step)
            else -> Result(scroll = step)
        }
    }
}

@Composable
internal fun ControlPadToggle(active: Boolean, neutral: Boolean, modifier: Modifier, toggle: () -> Unit) {
    val label = stringResource(R.string.ui_numpad)
    val tint = if (neutral) Color.White else MaterialTheme.colorScheme.onSurface
    Box(modifier) {
        ControlHint(label) {
            IconToggleButton(active, { toggle() }, Modifier.testTag("led_numpad_toggle")) {
                PadNumberIcon(active, label, Modifier.size(22.dp), tint)
            }
        }
    }
}

@Composable
internal fun PadNumberIcon(active: Boolean, label: String, modifier: Modifier, tint: Color) {
    if (active) Icon(Icons.Default.Dialpad, label, modifier, tint)
    else Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_dialpad_off), label, modifier, tint)
}

private val rows = listOf(
    listOf("7","8","9","/","Num"), listOf("4","5","6","*","⌫"),
    listOf("1","2","3","-","Enter"), listOf("0",".","%","+","="),
)

@Composable
internal fun PadNumbers(
    cells: MutableMap<String, LayoutCoordinates>, layout: HostLayouts.HostLayout, edges: ScrollEdges,
    appearance: EdgeAppearance, buttons: Boolean, neutral: Boolean, embedded: Boolean = true,
    leftKeys: Boolean = false, rightKeys: Boolean = false, returnButton: Boolean = false,
    buttonSpace: androidx.compose.ui.unit.Dp = if (buttons) 64.dp else 0.dp,
    hasSettings: Boolean = true, lit: String? = null, feedback: (String?) -> Unit = {},
    send: (Int, Boolean) -> Unit,
) {
    val ink = if (neutral) Color.White else MaterialTheme.colorScheme.onSurface
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val area = maxHeight - buttonSpace
        val rails = maxWidth >= 180.dp && area >= 80.dp
        val vertical = edges.vertical && rails
        val horizontal = edges.horizontal && rails
        val short = embedded && maxWidth >= 300.dp
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        val leftInset = if (short && (!rtl || hasSettings)) 52.dp else if (leftKeys) GroupGap else PadInset
        val rightInset = if (short && (rtl || hasSettings)) 52.dp else if (rightKeys) GroupGap else PadInset
        val top = when {
            returnButton -> 48.dp + if (horizontal && appearance.top) 34.dp else 4.dp
            short || !embedded -> if (horizontal && appearance.top) 34.dp else 6.dp
            else -> minOf(52.dp, area * .31f)
        }
        val bottom = if (horizontal && !appearance.top) 34.dp else 6.dp
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Column(Modifier.fillMaxWidth().height(area.coerceAtLeast(0.dp)).absolutePadding(
                left = if (vertical && !appearance.right) maxOf(leftInset, 34.dp) else leftInset,
                right = if (vertical && appearance.right) maxOf(rightInset, 34.dp) else rightInset,
                top = top, bottom = bottom)
                .drawBehind {
                    // Keep the pad continuous. The separators use the same bounds as the hit cells.
                    val line = ink.copy(alpha = .19f)
                    val width = .75.dp.toPx().coerceAtLeast(1f)
                    val dx = size.width / rows.first().size
                    val dy = size.height / rows.size
                    val inset = minOf(6.dp.toPx(), dx * .15f, dy * .15f)
                    for (i in 1 until rows.first().size) {
                        drawLine(line, Offset(i * dx, inset), Offset(i * dx, size.height - inset), width)
                    }
                    for (i in 1 until rows.size) {
                        drawLine(line, Offset(inset, i * dy), Offset(size.width - inset, i * dy), width)
                    }
                }) {
                for (row in rows) Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (key in row) {
                        val stroke = remember(key, layout) { NumpadInput.keysFor(key, layout) }
                        Box(Modifier.weight(1f).fillMaxHeight().testTag("pad_key_$key")
                            .drawBehind {
                                if (lit == key) {
                                    val inset = 2.dp.toPx()
                                    drawRoundRect(ink.copy(alpha = .14f), Offset(inset, inset),
                                        androidx.compose.ui.geometry.Size((size.width - 2 * inset).coerceAtLeast(0f),
                                            (size.height - 2 * inset).coerceAtLeast(0f)),
                                        androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
                                }
                            }
                            .onGloballyPositioned { cells[key] = it }
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                onClick {
                                    if (stroke.isNotEmpty()) feedback(key)
                                    stroke.forEach { send(it, true) }
                                    stroke.asReversed().forEach { send(it, false) }
                                    if (stroke.isNotEmpty()) feedback(null)
                                    stroke.isNotEmpty()
                                }
                            }, contentAlignment = Alignment.Center) {
                            val icon = when (key) {
                                "⌫" -> Icons.AutoMirrored.Filled.Backspace
                                "Enter" -> Icons.AutoMirrored.Filled.KeyboardReturn
                                "Num" -> Icons.Default.Pin
                                else -> null
                            }
                            if (icon != null) Icon(icon, key, Modifier.size(18.dp), ink.copy(alpha = .82f))
                            else Text(key, color = ink.copy(alpha = .82f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
