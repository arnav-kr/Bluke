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
    onKeyPressChange: (Int, Boolean) -> Unit
) {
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
            val keyboardRows = remember(geometry, characterLayout, iso) {
                val rows = KeyboardLayouts.getLayout(geometry, characterLayout)
                if (iso) KeyboardLayouts.isoRows(rows, characterLayout) else rows
            }
            val allKeys = keyboardRows.flatten()

        val totalLayoutWidthInUnits = allKeys.maxOfOrNull { it.x + it.widthRatio } ?: 15.0f
        val totalLayoutHeightInUnits = allKeys.maxOfOrNull { it.y + it.heightRatio } ?: 5.0f

        val platePadding = 6.dp
        val outerBoxPadding = 6.dp

        // Adjust constraints perfectly to take up absolutely maximum available space without dead zones
        val usableWidthDp = maxWidth - (outerBoxPadding * 2) - (platePadding * 2)
        val usableHeightDp = maxHeight - (outerBoxPadding * 2) - (platePadding * 2)

        val widthBasedUnit = usableWidthDp / totalLayoutWidthInUnits
        val heightBasedUnit = usableHeightDp / totalLayoutHeightInUnits
        val baseUnitWidth = minOf(widthBasedUnit, heightBasedUnit)

        val plateWidth = baseUnitWidth * totalLayoutWidthInUnits
        val plateHeight = baseUnitWidth * totalLayoutHeightInUnits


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
                .pointerInput(baseUnitWidth, allKeys, keySensitivity, onKeySelected) {
                    if (onKeySelected != null) {
                        // Only select on release. A drag belongs to the preview scroller.
                        detectTapGestures { pos ->
                            val unit = baseUnitWidth.toPx()
                            allKeys.lastOrNull { key ->
                                pos.x in key.x * unit..(key.x + key.widthRatio) * unit &&
                                    pos.y in key.y * unit..(key.y + key.heightRatio) * unit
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
                            val radius = keySensitivity.dp.toPx()
                            try {
                                while (true) {
                                    next.clear()
                                    for (change in awaitPointerEvent().changes) {
                                        if (!change.pressed) continue
                                        val pos = change.position
                                        for (key in allKeys) {
                                            val left = unit * key.x
                                            val top = unit * key.y
                                            val dx = pos.x - pos.x.coerceIn(left, left + unit * key.widthRatio)
                                            val dy = pos.y - pos.y.coerceIn(top, top + unit * key.heightRatio)
                                            if (dx * dx + dy * dy <= radius * radius) next.add(key.keyCode)
                                        }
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
                    val keyHeight = baseUnitWidth * key.heightRatio

                    val keyStyle = theme.styleFor(key)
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
                    val spokenLabel = if (actionLabel == null) displayLegend else androidx.compose.ui.res.stringResource(actionLabel)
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
                        height = keyHeight,
                        isPressed = isPressed,
                        keyBgColor = keyColor,
                        legendColor = legendColor,
                        legendScale = keyStyle.legendScale,
                        isSelected = selectedStyleId == key.styleId,
                        baseUnitWidth = baseUnitWidth,
                        modifier = Modifier
                            .offset(
                                x = baseUnitWidth * keyX,
                                y = baseUnitWidth * keyY
                            ).semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = spokenLabel.ifBlank { "Space" }
                                selected = isPressed || selectedStyleId == key.styleId
                                onClick {
                                    if (onKeySelected != null) onKeySelected(key)
                                    else if (!isPressed || key.keyCode in 0xe0..0xe7) {
                                        onKeyPressChange(key.keyCode, true)
                                        onKeyPressChange(key.keyCode, false)
                                    }
                                    true
                                }
                            },
                        glowColor = finalGlowColor
                    )
                }
            }
        }
        }
    }
