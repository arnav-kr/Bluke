package dev.arnv.bluke.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun readableLegend(foreground: Color, surface: Color): Color {
    val bg = surface.luminance() + 0.05f
    val fg = foreground.compositeOver(surface).luminance() + 0.05f
    if (maxOf(bg, fg) / minOf(bg, fg) >= 4.5f) return foreground
    return if (bg / 0.05f >= 4.5f) Color.Black else Color.White
}

@Composable
fun KeyCap(
    legend: String,
    shiftedLegend: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    isPressed: Boolean,
    keyBgColor: Color,
    legendColor: Color,
    baseUnitWidth: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    legendScale: Float = 1f,
    isSelected: Boolean = false,
    lowerInset: androidx.compose.ui.unit.Dp = 0.dp,
    touchpad: Boolean = false,
    glowColor: Color? = null
) {
    val keyBorderColor = keyBgColor.darker()
    val ink = readableLegend(legendColor, if (isPressed) keyBorderColor else keyBgColor)
    
    // Proportional radii mapped directly from KBSim's 5px/3px on a 54px keysize
    val outerRadius = baseUnitWidth * 0.092f
    val innerRadius = baseUnitWidth * 0.055f
    fun capShape(radius: androidx.compose.ui.unit.Dp, shift: androidx.compose.ui.unit.Dp): androidx.compose.ui.graphics.Shape {
        if (lowerInset == 0.dp) return RoundedCornerShape(radius)
        return androidx.compose.foundation.shape.GenericShape { size, _ ->
            val w = size.width
            val h = size.height
            val x = w * (lowerInset / width)
            val y = h * ((baseUnitWidth - shift) / height)
            val r = minOf(w * (radius / width), x / 2)
            moveTo(r, 0f)
            lineTo(w - r, 0f)
            quadraticTo(w, 0f, w, r)
            lineTo(w, h - r)
            quadraticTo(w, h, w - r, h)
            lineTo(x + r, h)
            quadraticTo(x, h, x, h - r)
            lineTo(x, y + r)
            quadraticTo(x, y, x - r, y)
            lineTo(r, y)
            quadraticTo(0f, y, 0f, y - r)
            lineTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            close()
        }
    }
    val outerShape = remember(outerRadius, lowerInset, width, height) { capShape(outerRadius, 0.dp) }
    val innerShape = remember(innerRadius, lowerInset, width, height) { capShape(innerRadius, baseUnitWidth / 18f) }
    
    // Inset padding mapped directly from KBSim's keysize/9 and keysize/18
    val insetX = baseUnitWidth / 9f
    val insetTop = baseUnitWidth / 18f
    val insetBottom = baseUnitWidth / 6f // keysize * 3 / 18

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .testTag("key_$legend")
            .padding(1.dp)
            .then(
                if (isSelected) {
                    // Keep the editing marker distinct from both the plate and the custom key.
                    val stroke = (baseUnitWidth * 0.065f).coerceIn(1.5.dp, 2.5.dp)
                    val shape = outerShape
                    Modifier.border(stroke, MaterialTheme.colorScheme.primary, shape)
                        .border(stroke * 1.5f, MaterialTheme.colorScheme.onPrimary, shape)
                } else Modifier
            )
    ) {
        // Underglow if active
        if (glowColor != null && glowColor != Color.Transparent) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .background(glowColor.copy(alpha = glowColor.alpha * 0.45f), outerShape)
                    .shadow(elevation = 3.dp, shape = outerShape, spotColor = glowColor)
            )
        }

        // 1. Key Border Base Bezel (KBSim .keyborder)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(keyBorderColor, outerShape)
                .border(1.dp, Color.Black.copy(alpha = 0.85f), outerShape)
        )

        // 2. Key Top Bevel (KBSim .keytop, inset and styled)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = insetX,
                    end = insetX,
                    top = insetTop,
                    bottom = insetBottom
                )
                .background(
                    color = if (isPressed) keyBorderColor else keyBgColor,
                    shape = innerShape
                )
                .border(1.dp, Color.Black.copy(alpha = 0.15f), innerShape)
                .padding(start = lowerInset),
            contentAlignment = Alignment.Center
        ) {
            val keyWidthRatio = (width.value / baseUnitWidth.value).coerceAtLeast(1f)
            val normalizedLegendLength = legend.length / keyWidthRatio
            val legendLengthScale = when {
                normalizedLegendLength >= 8f -> 0.62f
                normalizedLegendLength >= 6f -> 0.74f
                normalizedLegendLength >= 4.5f -> 0.88f
                else -> 1f
            }
            val shiftedLengthScale = when {
                shiftedLegend.length >= 4 -> 0.72f
                else -> 1f
            }
            val mainFontSize = (
                (baseUnitWidth.value * 0.24f).coerceIn(3f, 13f) *
                    legendScale * legendLengthScale
                ).sp
            val shiftFontSize = (
                (baseUnitWidth.value * 0.17f).coerceIn(2.5f, 9f) *
                    legendScale * shiftedLengthScale
                ).sp

            if (touchpad) {
                androidx.compose.material3.Icon(
                    androidx.compose.ui.res.painterResource(dev.arnv.bluke.R.drawable.ic_touchpad),
                    null, Modifier.size(baseUnitWidth * .46f), tint = ink)
            } else if (shiftedLegend.isNotEmpty()) {
                // Stack legends inside a column so the secondary text sits exactly slightly above the primary with perfect alignment
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset(y = (baseUnitWidth.value * 0.055f).coerceAtMost(3f).dp)
                        .padding(
                            start = (baseUnitWidth.value * 0.08f).dp,
                            end = (baseUnitWidth.value * 0.08f).dp,
                            top = 0.dp,
                            bottom = 0.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(
                        (baseUnitWidth.value * 0.03f).coerceAtMost(2f).dp,
                    ),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = shiftedLegend,
                        fontSize = shiftFontSize,
                        lineHeight = shiftFontSize,
                        color = ink,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        style = androidx.compose.ui.text.TextStyle(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                        )
                    )
                    Text(
                        text = legend,
                        fontSize = mainFontSize,
                        lineHeight = mainFontSize,
                        color = ink,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        style = androidx.compose.ui.text.TextStyle(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                        )
                    )
                }
            } else {
                // Alphabetical or single legend, centered
                Text(
                    text = legend,
                    fontSize = mainFontSize,
                    lineHeight = mainFontSize,
                    color = ink,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.padding(
                        (baseUnitWidth.value * 0.04f).coerceIn(0.5f, 2f).dp,
                    ),
                )
            }
        }
    }
}



// Extension function to darken mechanical key highlights on pressing

fun Color.darker(): Color {
    return Color(
        red = (this.red * 0.82f).coerceIn(0f, 1f),
        green = (this.green * 0.82f).coerceIn(0f, 1f),
        blue = (this.blue * 0.82f).coerceIn(0f, 1f),
        alpha = this.alpha
    )
}


