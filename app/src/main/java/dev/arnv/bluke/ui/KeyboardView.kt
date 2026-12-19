package dev.arnv.bluke.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    touchpadLayerActive: Boolean = false,
    onSummonTouchpadLayer: (() -> Unit)? = null,
    onKeyPressChange: (Int, Boolean) -> Unit
) {
    // Keep the latest lambda without restarting the pointer loop on every recomposition.
    val currentOnSummon by rememberUpdatedState(onSummonTouchpadLayer)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val keyboardRows = KeyboardLayouts.getLayout(geometry, characterLayout)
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

        val context = androidx.compose.ui.platform.LocalContext.current
        val sharedPrefs = remember { context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE) }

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
                .pointerInput(baseUnitWidth, allKeys, onKeySelected, touchpadLayerActive) {
                    // While the touchpad layer covers the keys, gestures belong to that layer.
                    if (touchpadLayerActive) return@pointerInput
                    coroutineScope {
                        val pressedKeys = mutableSetOf<Int>()
                        val arbiter = KeyGestureArbiter(
                            commitDelayMillis = if (currentOnSummon != null) {
                                KeyboardTouchpadLayerPolicy.SWIPE_KEY_COMMIT_DELAY_MILLIS
                            } else {
                                // No summon gesture in use: keep press-on-touch latency untouched.
                                0L
                            }
                        )
                        arbiter.onKeyPress = { code ->
                            if (pressedKeys.add(code)) onKeyPressChange(code, true)
                        }
                        arbiter.onKeyRelease = { code ->
                            if (pressedKeys.remove(code)) onKeyPressChange(code, false)
                        }
                        arbiter.onSummon = {
                            pressedKeys.toList().forEach { code -> onKeyPressChange(code, false) }
                            pressedKeys.clear()
                            currentOnSummon?.invoke()
                        }

                        fun keysIntersecting(pos: Offset): List<Int> {
                            val touchRadius = keySensitivity.dp.toPx()
                            return allKeys.filter { key ->
                                val keyLeft = baseUnitWidth.toPx() * key.x
                                val keyRight = keyLeft + baseUnitWidth.toPx() * key.widthRatio
                                val keyTop = baseUnitWidth.toPx() * key.y
                                val keyBottom = keyTop + baseUnitWidth.toPx() * key.heightRatio

                                // Closest point on the rectangle to the touch center
                                val closestX = pos.x.coerceIn(keyLeft, keyRight)
                                val closestY = pos.y.coerceIn(keyTop, keyBottom)

                                val dx = pos.x - closestX
                                val dy = pos.y - closestY

                                (dx * dx + dy * dy) <= (touchRadius * touchRadius)
                            }.map { it.keyCode }
                        }

                        // Commits held keys once the slide-or-tap decision window has passed.
                        val ticker = if (currentOnSummon != null) {
                            launch {
                                while (isActive) {
                                    delay(8L)
                                    arbiter.tick(SystemClock.uptimeMillis())
                                }
                            }
                        } else {
                            null
                        }

                        try {
                            awaitPointerEventScope {
                                if (onKeySelected != null) {
                                    var pointerWasDown = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressedChange = event.changes.firstOrNull { it.pressed }
                                        if (pressedChange != null && !pointerWasDown) {
                                            val pos = pressedChange.position
                                            allKeys.lastOrNull { key ->
                                                val keyLeft = baseUnitWidth.toPx() * key.x
                                                val keyRight = keyLeft + baseUnitWidth.toPx() * key.widthRatio
                                                val keyTop = baseUnitWidth.toPx() * key.y
                                                val keyBottom = keyTop + baseUnitWidth.toPx() * key.heightRatio
                                                pos.x in keyLeft..keyRight && pos.y in keyTop..keyBottom
                                            }?.let(onKeySelected)
                                        }
                                        pointerWasDown = pressedChange != null
                                        event.changes.forEach { it.consume() }
                                    }
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { change ->
                                        val id = change.id.value
                                        val now = change.uptimeMillis
                                        if (change.pressed) {
                                            val keys = keysIntersecting(change.position)
                                            if (arbiter.isTracking(id)) {
                                                arbiter.move(id, change.position.x, change.position.y, keys, now)
                                            } else {
                                                arbiter.down(id, change.position.x, change.position.y, keys, now)
                                            }
                                            arbiter.tick(now)
                                            change.consume()
                                        } else {
                                            arbiter.up(id, now)
                                            arbiter.tick(now)
                                        }
                                    }
                                }
                            }
                        } finally {
                            ticker?.cancel()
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
                    val isAlphabetic = key.legend.length == 1 && key.legend[0].isLetter()
                    val baseDisplayLegend = if (isAlphabetic) {
                        if (isUppercase) key.legend.uppercase() else key.legend.lowercase()
                    } else {
                        key.legend
                    }
                    val fnLegend = if (isFnActive) fnLegendForKey(key.keyCode) else null
                    val displayLegend = fnLegend ?: baseDisplayLegend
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
                            ),
                        glowColor = finalGlowColor
                    )
                }
            }
        }
        }
    }
