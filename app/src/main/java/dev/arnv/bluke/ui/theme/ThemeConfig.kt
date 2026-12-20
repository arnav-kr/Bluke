package dev.arnv.bluke.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable

val AccentColors = listOf(
    Color(0xFF335FA8), // Bluke Blue
    Color(0xFFB3261E), // Red
    Color(0xFFBA1A64), // Pink
    Color(0xFF9046A7), // Purple
    Color(0xFF6750A4), // Deep Purple
    Color(0xFF4F56A9), // Indigo
    Color(0xFF0061A4), // Blue
    Color(0xFF00779A), // Light Blue
    Color(0xFF006A6A), // Cyan
    Color(0xFF006B58), // Teal
    Color(0xFF386A20), // Green
    Color(0xFF536600), // Light Green
    Color(0xFF696000), // Lime
    Color(0xFFE9B500), // Yellow
    Color(0xFFC77D00), // Amber
    Color(0xFFB85B00), // Orange
    Color(0xFFB64E2E), // Deep Orange
    Color(0xFF855343), // Brown
    Color(0xFF62615F), // Grey
    Color(0xFF48616E)  // Blue Grey
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun getCookieShape(sides: Int): androidx.compose.ui.graphics.Shape {
    return if (sides <= 5) MaterialShapes.Pentagon.toShape() else MaterialShapes.Cookie7Sided.toShape()
}

