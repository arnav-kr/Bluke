package dev.arnv.bluke.ui

import android.content.SharedPreferences
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object PadSlots {
    const val preference = "pad_side_slots"
    const val visibility = "pad_side_visible"
    fun visible(prefs: SharedPreferences) = prefs.getBoolean(visibility,
        load(prefs).any { column -> column.any { it != ImeKeyBar.GAP } })
    const val count = 6
    val blank = List(count) { ImeKeyBar.GAP }
    val defaults = listOf(listOf("mod_ctrl", "mod_shift", "mod_alt", "mod_super", "~", "~"), blank)
    fun supports(def: ImeKeyBar.KeyDef) = when (def.action) {
        is ImeKeyBar.Action.Key, is ImeKeyBar.Action.Modifier, is ImeKeyBar.Action.Combo -> true
        else -> false
    }
    fun decode(raw: String): List<List<String>> {
        val sides = raw.split('|')
        return List(2) { side ->
            val slots = sides.getOrNull(side)?.split(',').orEmpty()
            val seen = mutableSetOf<String>()
            List(count) { index ->
                val id = slots.getOrNull(index)
                if (id != null && ImeKeyBar.byId(id)?.let(::supports) == true && seen.add(id)) id else ImeKeyBar.GAP
            }
        }
    }
    fun load(prefs: SharedPreferences): List<List<String>> {
        prefs.getString(preference, null)?.let { return decode(it) }
        return when (TouchpadModifierPosition.fromPreference(prefs.getString(TOUCHPAD_MODIFIER_POSITION_PREFERENCE, null))) {
            TouchpadModifierPosition.LEFT -> defaults
            TouchpadModifierPosition.RIGHT -> defaults.reversed()
            else -> listOf(blank, blank)
        }
    }
    fun codes(def: ImeKeyBar.KeyDef, right: Boolean) = when (val action = def.action) {
        is ImeKeyBar.Action.Key -> listOf(action.keyCode)
        is ImeKeyBar.Action.Modifier -> listOf(if (right && action.keyCode in 0xe0..0xe3) action.keyCode + 4 else action.keyCode)
        is ImeKeyBar.Action.Combo -> action.modifiers + action.keyCode
        else -> emptyList()
    }
}

@Composable
internal fun PadLegend(def: ImeKeyBar.KeyDef, color: Color) {
    val icon = shortcutIcon(def.id.removePrefix("mod_"))
    if (icon != null) Icon(icon, null, Modifier.size(19.dp), color)
    else Text(def.label, color = color, fontSize = if (def.label.length > 5) 9.sp else 11.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
}

internal data class PadRail(val width: Dp = 0.dp, val top: Dp = 0.dp, val bottom: Dp = 0.dp)

internal fun padRail(keys: List<String>, shown: Boolean, width: Dp, row: Dp): PadRail {
    if (!shown) return PadRail()
    val inset = width + PadInset
    // On very short pads the icon can overlap the next row. Reserve every slot it touches.
    val blocked = keys.indices.any { i ->
        keys[i] != ImeKeyBar.GAP && PadInset + (row + GroupGap) * i < 52.dp
    }
    return PadRail(inset, if (blocked) inset else 0.dp, if (keys.last() == ImeKeyBar.GAP) 0.dp else inset)
}

internal val PadFrameRadius = 22.dp
internal val PadInset = 6.dp
internal val PadSeam = 3.dp

// Share one rounded measurement for the entire last row, even at fractional densities.
internal fun padRowHeight(height: Dp) =
    ((height - PadInset * 2 - GroupGap * (PadSlots.count - 1)) / PadSlots.count)
        .coerceIn(0.dp, 52.dp)

@Composable
internal fun PadColumn(bottom: Dp, width: Dp = 54.dp, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, Modifier.width(width).fillMaxHeight()) { cells, constraints ->
        val height = constraints.maxHeight
        val width = constraints.maxWidth
        val last = height - bottom.roundToPx().coerceAtMost(height)
        val gap = GroupGap.roundToPx().coerceAtMost(last / (PadSlots.count - 1))
        // Round positions, never accumulate the rounding error of five individual rows.
        fun top(i: Int) = i * last / (PadSlots.count - 1)
        val children = cells.mapIndexed { i, cell ->
            val end = if (i == cells.lastIndex) height else top(i + 1) - gap
            cell.measure(androidx.compose.ui.unit.Constraints.fixed(width, end - top(i)))
        }
        layout(width, height) {
            children.forEachIndexed { i, child -> child.place(0, top(i)) }
        }
    }
}

@Composable
internal fun SideKeysIcon(visible: Boolean, label: String, tint: Color = Color.White) {
    Icon(Icons.AutoMirrored.Rounded.ViewSidebar, label, Modifier.size(ToolbarIconSize).drawWithContent {
        drawContent()
        if (!visible) {
            val u = size.width / 24f
            val start = androidx.compose.ui.geometry.Offset(2f * u, 2f * u)
            val end = androidx.compose.ui.geometry.Offset(22f * u, 22f * u)
            drawLine(Color(0xFF333333), start, end, 4.5f * u)
            drawLine(tint, start, end, 2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }, tint = tint)
}

internal fun padSlotShape(side: Int, index: Int, keys: List<String>, frame: Dp = PadFrameRadius): RoundedCornerShape {
    val outer = maxOf(PadSeam, frame - PadInset)
    val start = if (index > 0 && keys[index - 1] == ImeKeyBar.GAP) 8.dp else PadSeam
    val end = if (keys.getOrNull(index + 1) == ImeKeyBar.GAP) 8.dp else PadSeam
    return RoundedCornerShape(
        if (side == 0 && index == 0) outer else start,
        if (side == 1 && index == 0) outer else start,
        if (side == 1 && index == keys.lastIndex) outer else end,
        if (side == 0 && index == keys.lastIndex) outer else end)
}
internal val PadButtonFill = Color(0xFF38383A)
internal val PadButtonDown = Color(0xFFD6D8DF)

// Auto-hold stays local until a real action. Pointer travel alone must never spend a chord.
internal class PadModifiers(private val held: HeldKeyInput, val mode: ModifierMode) {
    private val armed = mutableStateMapOf<Int, Boolean>()
    private val applied = mutableSetOf<Int>()
    fun selected(code: Int) = code in armed

    fun change(code: Int, down: Boolean) {
        if (mode == ModifierMode.HOLD) held.update(code, down)
        else if (down) {
            if (armed.remove(code) != null) {
                if (applied.remove(code)) held.update(code, false)
            } else armed[code] = true
        }
    }
    fun begin() {
        for (code in armed.keys) if (applied.add(code)) held.update(code, true)
    }
    fun finish() {
        if (applied.isEmpty()) return
        for (code in applied.toList().asReversed()) {
            held.update(code, false)
            if (mode == ModifierMode.ONCE) armed.remove(code)
        }
        applied.clear()
    }
    fun clear() {
        finish()
        armed.clear()
        held.releaseAll()
    }
    companion object {
        const val PREF = "touchpad_modifier_mode"
        fun read(prefs: SharedPreferences) = ModifierMode.entries.getOrNull(prefs.getInt(PREF, 0)) ?: ModifierMode.HOLD
    }
}

@Composable
internal fun SideKeys(side: Int, keys: List<String>, bottom: Dp, held: HeldKeyInput, mods: PadModifiers, haptic: (Long) -> Unit,
    width: Dp = 54.dp, neutral: Boolean = true, frame: Dp = PadFrameRadius) {
    if (keys.none { it != ImeKeyBar.GAP }) return
    val currentHaptic by rememberUpdatedState(haptic)
    val resting = if (neutral) PadButtonFill else MaterialTheme.colorScheme.secondaryContainer
    val down = if (neutral) PadButtonDown else MaterialTheme.colorScheme.primary
    PadColumn(bottom, width) {
        keys.forEachIndexed { index, id ->
            val def = ImeKeyBar.byId(id)
            val cell = Modifier.fillMaxSize()
            if (def == null) Spacer(cell) else key(side, index, id) {
                val codes = remember { PadSlots.codes(def, side == 1) }
                var pressed by remember { mutableStateOf(false) }
                val label = def.pickerName()
                val modifier = def.action is ImeKeyBar.Action.Modifier
                val active = pressed || (modifier && mods.selected(codes.first()))
                fun press() {
                    pressed = true
                    if (modifier) mods.change(codes.first(), true) else {
                        mods.begin()
                        codes.forEach { held.update(it, true) }
                    }
                    currentHaptic(12)
                }
                fun release() {
                    if (!pressed) return
                    if (modifier) mods.change(codes.first(), false) else {
                        codes.asReversed().forEach { held.update(it, false) }
                        mods.finish()
                    }
                    pressed = false
                }
                val shape = padSlotShape(side, index, keys, frame)
                val fill by androidx.compose.animation.animateColorAsState(
                    if (active) down else resting, label = "Side key")
                Box(cell.fillMaxWidth().background(fill, shape)
                    .testTag("pad_side_${side}_$index")
                    .semantics(mergeDescendants = true) {
                        contentDescription = label
                        role = Role.Button
                        selected = active
                        onClick { if (pressed) false else { press(); release(); true } }
                    }
                    .pointerInput(held, mods) {
                        detectTapGestures(onPress = {
                            try { press(); tryAwaitRelease() } finally { release() }
                        })
                    }, contentAlignment = Alignment.Center) {
                    PadLegend(def, when {
                        neutral -> if (active) Color.Black else Color.White
                        active -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    })
                }
            }
        }
    }
}
