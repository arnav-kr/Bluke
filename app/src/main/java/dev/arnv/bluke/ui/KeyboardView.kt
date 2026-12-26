package dev.arnv.bluke.ui

import androidx.compose.foundation.gestures.detectTapGestures

import androidx.compose.ui.semantics.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection

private const val LOCAL_PAD = 0x101

internal fun withTouchpadKey(keys: List<KeyLayoutInfo>): List<KeyLayoutInfo> = keys.flatMap { key ->
    if (key.keyCode != KeyboardLayouts.KEY_SPACE || key.widthRatio < 3f) listOf(key)
    else {
        val remaining = key.widthRatio - 1.25f
        listOf(key.copy(widthRatio = remaining), KeyLayoutInfo(
            legend = "Touchpad", styleId = "local-touchpad", keyCode = LOCAL_PAD,
            category = key.category, x = key.x + remaining, y = key.y,
            heightRatio = key.heightRatio, widthRatio = 1.25f))
    }
}

@Suppress("UnusedBoxWithConstraintsScope")
@Composable
fun KeyboardView(
    geometry: KeyboardGeometry,
    theme: KeyboardThemeDefinition,
    characterLayout: KeyboardCharacterLayout = KeyboardCharacterLayout.US_QWERTY,
    activePressedKeys: List<Int>,
    isConnected: Boolean = false,
    isCapsLockActive: Boolean,
    isNumLockActive: Boolean,
    isScrollLockActive: Boolean,
    isFnActive: Boolean = false,
    keySensitivity: Float = 6f,
    selectedStyleId: String? = null,
    onKeySelected: ((KeyLayoutInfo) -> Unit)? = null,
    summon: (() -> Unit)? = null,
    onKeyPressChange: (Int, Boolean) -> Unit
) {
    val openPad by rememberUpdatedState(summon)
    val dispatch = androidx.compose.runtime.rememberUpdatedState(onKeyPressChange)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val sharedPrefs = remember(context) { context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE) }
            var iso by remember { mutableStateOf(sharedPrefs.getBoolean("keyboard_iso", false)) }
            androidx.lifecycle.compose.LifecycleResumeEffect(sharedPrefs) {
                iso = sharedPrefs.getBoolean("keyboard_iso", false)
                onPauseOrDispose {}
            }
            val laptop = LocalLaptop.current
            val keyboardRows = remember(geometry, characterLayout, iso, laptop) {
                val rows = KeyboardLayouts.getLayout(geometry, characterLayout)
                val physical = if (iso) KeyboardLayouts.isoRows(rows, characterLayout) else rows
                if (laptop && geometry == KeyboardGeometry.CLASSIC_75) laptopRows(physical) else physical
            }
            val original = remember(keyboardRows, summon != null) {
                val keys = keyboardRows.flatten()
                if (summon != null && !laptop) withTouchpadKey(keys) else keys
            }
            val book = LocalBook.current

        val totalLayoutWidthInUnits = original.maxOfOrNull { it.x + it.widthRatio } ?: 15.0f
        val totalLayoutHeightInUnits = original.maxOfOrNull { it.y + it.heightRatio } ?: 5.0f

        val platePadding = 6.dp
        val outerBoxPadding = if (laptop) 2.dp else 6.dp

        // Adjust constraints perfectly to take up absolutely maximum available space without dead zones
        val usableWidthDp = maxWidth - (outerBoxPadding * 2) - (platePadding * 2)
        val usableHeightDp = maxHeight - (outerBoxPadding * 2) - (platePadding * 2)

        val widthBasedUnit = usableWidthDp / totalLayoutWidthInUnits
        val heightBasedUnit = usableHeightDp / totalLayoutHeightInUnits
        val rowHeight = minOf(widthBasedUnit, heightBasedUnit).coerceAtLeast(1.dp)
        val baseUnitWidth = if (laptop) minOf(widthBasedUnit, rowHeight * 1.65f).coerceAtLeast(1.dp) else rowHeight

        val plateWidth = if (book == null) baseUnitWidth * totalLayoutWidthInUnits else usableWidthDp
        val allKeys = remember(original, book, plateWidth, baseUnitWidth) {
            if (book == null) original else {
                val inset = (book.width - plateWidth) / 2
                splitAtHinge(original, totalLayoutWidthInUnits, (book.left - inset) / baseUnitWidth,
                    (book.right - inset) / baseUnitWidth, plateWidth / baseUnitWidth)
            }
        }
        val plateHeight = rowHeight * totalLayoutHeightInUnits


        // Keyboard Case plate well holding absolutely-positioned keycaps (guarantees perfect grid alignments)
        Box(
            modifier = Modifier
                .width(plateWidth + (platePadding * 2))
                .height(plateHeight + (platePadding * 2))
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(10.dp),
                    spotColor = Color.Black.copy(alpha = 0.5f),
                    ambientColor = Color.Black
                )
                .background(Color(theme.plateArgb), RoundedCornerShape(10.dp))
                .border(1.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                .padding(platePadding)
                .pointerInput(baseUnitWidth, rowHeight, allKeys, keySensitivity, onKeySelected, summon != null) {
                    if (onKeySelected != null) {
                        // Only select on release. A drag belongs to the preview scroller.
                        detectTapGestures { pos ->
                            val unit = baseUnitWidth.toPx()
                            val pitch = rowHeight.toPx()
                            allKeys.lastOrNull { key ->
                                pos.x in key.leftAt(pos.y / pitch) * unit..(key.x + key.widthRatio) * unit &&
                                    pos.y in key.y * pitch..(key.y + key.heightRatio) * pitch
                            }?.let(onKeySelected)
                        }
                        return@pointerInput
                    }
                        awaitPointerEventScope {
                            // Compare the union of all fingers. Keep one key down until its last
                            // finger lifts, without allocating maps and lists for every motion event.
                            var previous = linkedSetOf<Int>()
                            var next = linkedSetOf<Int>()
                            val unit = baseUnitWidth.toPx()
                            val pitch = rowHeight.toPx()
                            val radius = keySensitivity.dp.toPx()
                            val pad = allKeys.firstOrNull { it.keyCode == LOCAL_PAD }
                            var padOwner: androidx.compose.ui.input.pointer.PointerId? = null
                            try {
                                while (true) {
                                    next.clear()
                                    val event = awaitPointerEvent()
                                    for (change in event.changes) {
                                        val pos = change.position
                                        val inside = pad != null && pos.x >= pad.x * unit &&
                                            pos.x < (pad.x + pad.widthRatio) * unit && pos.y >= pad.y * pitch &&
                                            pos.y < (pad.y + pad.heightRatio) * pitch
                                        if (change.id == padOwner) {
                                            if (!change.pressed) {
                                                padOwner = null
                                                if (inside && !change.isConsumed && event.changes.size == 1) openPad?.invoke()
                                            }
                                            change.consume()
                                            continue
                                        }
                                        if (!change.pressed) continue
                                        if (inside) {
                                            if (!change.previousPressed && previous.isEmpty() && event.changes.size == 1)
                                                padOwner = change.id
                                            change.consume()
                                            continue
                                        }
                                        var nearest: Int? = null
                                        var best = radius * radius
                                        for (key in allKeys) {
                                            if (key.keyCode == LOCAL_PAD) continue
                                            val left = unit * key.leftAt(pos.y / pitch)
                                            val top = pitch * key.y
                                            val dx = pos.x - pos.x.coerceIn(left, unit * (key.x + key.widthRatio))
                                            val dy = pos.y - pos.y.coerceIn(top, top + pitch * key.heightRatio)
                                            val tolerance = if (key.lowerInset > 0 || key.keyCode == 0x32) 0f else radius
                                            val distance = dx * dx + dy * dy
                                            if (distance > tolerance * tolerance) continue
                                            if (!laptop) next.add(key.keyCode)
                                            else if (distance <= best) {
                                                best = distance
                                                nearest = key.keyCode
                                                if (distance == 0f) break
                                            }
                                        }
                                        nearest?.let { next.add(it) }
                                        change.consume()
                                    }
                                    for (code in previous) if (code !in next) dispatch.value(code, false)
                                    for (code in next) if (code !in previous) dispatch.value(code, true)
                                    val spare = previous
                                    previous = next
                                    next = spare
                                }
                            } finally {
                                previous.forEach { dispatch.value(it, false) }
                            }
                        }
                    }
            ) {
                allKeys.forEach { key ->
                    val keyX = key.x
                    val keyY = key.y

                    val keyWidth = baseUnitWidth * key.widthRatio
                    val keyHeight = rowHeight * key.heightRatio

                    val styleKey = if (key.keyCode == LOCAL_PAD)
                        allKeys.firstOrNull { it.keyCode == KeyboardLayouts.KEY_SPACE } ?: key else key
                    val keyStyle = theme.styleFor(styleKey)
                    val keyColor = Color(keyStyle.backgroundArgb)
                    val legendColor = Color(keyStyle.legendArgb)

                    val isPressed = activePressedKeys.contains(key.keyCode)

                    val isShiftActive = activePressedKeys.contains(0xE1) || activePressedKeys.contains(0xE5)
                    val isUppercase = isCapsLockActive xor isShiftActive
                    val isAlphabetic = key.shiftedLegend.isEmpty() && key.legend.length == 1 && key.legend[0].isLetter()
                    val baseDisplayLegend = if (isAlphabetic) {
                        if (isUppercase) key.legend.uppercase() else key.legend.lowercase()
                    } else {
                        key.legend
                    }
                    val fnLegend = if (isFnActive) fnLegendForKey(key.keyCode) else null
                    val displayLegend = fnLegend ?: baseDisplayLegend
                    val actionLabel = if (isFnActive) consumerControlForFnKey(key.keyCode)?.actionLabel else null
                    val spokenLabel = when {
                        key.keyCode == LOCAL_PAD -> androidx.compose.ui.res.stringResource(dev.arnv.bluke.R.string.desk_show)
                        actionLabel == null -> displayLegend
                        else -> androidx.compose.ui.res.stringResource(actionLabel)
                    }
                    val displayShiftedLegend = if (fnLegend == null) key.shiftedLegend else ""

                    val isIndicatorActive = when (key.keyCode) {
                        0x39 -> isCapsLockActive
                        0x53 -> isNumLockActive
                        0x47 -> isScrollLockActive
                        else -> false
                    }

                    val finalGlowColor = if (isIndicatorActive) {
                        Color(theme.accentStyle.backgroundArgb).copy(alpha = 0.25f)
                    } else {
                        null
                    }

                    KeyCap(
                        legend = displayLegend,
                        shiftedLegend = displayShiftedLegend,
                        width = keyWidth,
                        lowerInset = baseUnitWidth * key.lowerInset,
                        height = keyHeight,
                        isPressed = isPressed,
                        keyBgColor = keyColor,
                        legendColor = legendColor,
                        legendScale = keyStyle.legendScale,
                        isSelected = selectedStyleId == key.styleId,
                        baseUnitWidth = rowHeight,
                        modifier = Modifier
                            .offset(
                                x = baseUnitWidth * keyX,
                                y = rowHeight * keyY
                            ).semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = spokenLabel.ifBlank { "Space" }
                                selected = isPressed || selectedStyleId == key.styleId
                                onClick {
                                    if (key.keyCode == LOCAL_PAD) openPad?.invoke()
                                    else if (onKeySelected != null) onKeySelected(key)
                                    else if (!isPressed || key.keyCode in 0xe0..0xe7) {
                                        onKeyPressChange(key.keyCode, true)
                                        onKeyPressChange(key.keyCode, false)
                                    }
                                    true
                                }
                            },
                        touchpad = key.keyCode == LOCAL_PAD,
                        glowColor = finalGlowColor
                    )
                }
            }
        }
        }
    }


/** Keep the selected language and physical codes while fitting the laptop function and modifier rows. */
internal fun laptopRows(rows: List<List<KeyLayoutInfo>>): List<List<KeyLayoutInfo>> {
    val bottom = rows.last()
    val space = bottom.single { it.keyCode == KeyboardLayouts.KEY_SPACE }
    val mod = bottom.first()
    fun modifier(label: String, code: Int, x: Float, width: Float) = mod.copy(
        legend = label, keyCode = code, physicalKeyCode = code, x = x, widthRatio = width,
        styleId = bottom.firstOrNull { it.keyCode == code }?.styleId ?: "deck-$code")
    val base = listOf(
        modifier("Ctrl", KeyboardLayouts.MOD_LCTRL, 0f, 1.25f),
        modifier("Fn", KeyboardLayouts.KEY_FN, 1.25f, 1f),
        modifier("Win", KeyboardLayouts.MOD_LWIN, 2.25f, 1f),
        modifier("Alt", KeyboardLayouts.MOD_LALT, 3.25f, 1f),
        space.copy(x = 4.25f, widthRatio = 6.25f),
        modifier("Alt", KeyboardLayouts.MOD_RALT, 10.5f, 1.25f),
        modifier("Ctrl", KeyboardLayouts.MOD_RCTRL, 11.75f, 1.25f),
    ) + bottom.filter { it.x >= 13f }
    return (rows.dropLast(1) + listOf(base)).mapIndexed { index, row ->
        row.map { if (index == 0) it.copy(heightRatio = .76f) else it.copy(y = it.y - .42f) }
    }
}


/** Use one touch owner across the fold, including both halves of Space. */
internal fun splitAtHinge(keys: List<KeyLayoutInfo>, span: Float, left: Float, right: Float, width: Float): List<KeyLayoutInfo> {
    // Split the letter rows between T/Y, G/H and B/N regardless of the printed language.
    val cut = keys.firstOrNull { it.physicalKeyCode == 0x1c }?.x?.plus(.36f) ?: (span * .43f)
    val halves = keys.flatMap { key ->
        val end = key.x + key.widthRatio
        if (key.keyCode == KeyboardLayouts.KEY_SPACE && key.x < cut && end > cut)
            listOf(key.copy(widthRatio = cut - key.x), key.copy(x = cut, widthRatio = end - cut))
        else listOf(key)
    }
    val (a, b) = halves.partition { it.x + it.widthRatio / 2 < cut }
    val leftScale = left / a.maxOf { it.x + it.widthRatio }
    val rightScale = right / (span - b.minOf { it.x })
    return a.map { it.copy(x = it.x * leftScale, widthRatio = it.widthRatio * leftScale) } +
        b.map { it.copy(x = width - (span - it.x) * rightScale, widthRatio = it.widthRatio * rightScale,
            lowerInset = it.lowerInset * rightScale) }
}
