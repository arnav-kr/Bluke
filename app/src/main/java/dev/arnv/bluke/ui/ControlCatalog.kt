package dev.arnv.bluke.ui

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.unit.em
import android.content.SharedPreferences
import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.*

// ── Console configuration ──

internal data class ButtonDef(
    val label: String,
    val mappingId: Int,
    val color: Color = Color(0xFF3A3D42)
)

internal data class ConsoleConfig(
    val id: String,
    val name: String,
    val faceTop: ButtonDef,
    val faceRight: ButtonDef,
    val faceBottom: ButtonDef,
    val faceLeft: ButtonDef,
    val leftBumper: ButtonDef,
    val rightBumper: ButtonDef,
    val leftTrigger: ButtonDef,
    val rightTrigger: ButtonDef,
    val selectButton: ButtonDef,
    val startButton: ButtonDef,
    val guideButton: ButtonDef,
    val shareButton: ButtonDef = ButtonDef("SHARE", GAMEPAD_SHARE_BUTTON_INDEX),
    val leftStickAboveDpad: Boolean = true,
    val hasTouchpad: Boolean = false,
    val touchpadMappingId: Int = -1
)



internal val CONSOLES = listOf(
    ConsoleConfig(
        id = "xbox_series",
        name = "Xbox Series",
        faceTop = ButtonDef("Y", 3, Color(0xFFFFCA28)),
        faceRight = ButtonDef("B", 1, Color(0xFFEF5350)),
        faceBottom = ButtonDef("A", 0, Color(0xFF66BB6A)),
        faceLeft = ButtonDef("X", 2, Color(0xFF42A5F5)),
        leftBumper = ButtonDef("LB", 4),
        rightBumper = ButtonDef("RB", 5),
        leftTrigger = ButtonDef("LT", 6),
        rightTrigger = ButtonDef("RT", 7),
        selectButton = ButtonDef("VIEW", 8),
        startButton = ButtonDef("MENU", 9),
        guideButton = ButtonDef("XBOX", GAMEPAD_GUIDE_BUTTON_INDEX, Color(0xFF2E7D32)),
        shareButton = ButtonDef("SHARE", GAMEPAD_SHARE_BUTTON_INDEX),
        leftStickAboveDpad = true
    ),
    ConsoleConfig(
        id = "playstation_5",
        name = "PlayStation 5",
        faceTop = ButtonDef("△", 3, Color(0xFF4DB6AC)),
        faceRight = ButtonDef("◯", 1, Color(0xFFEF5350)),
        faceBottom = ButtonDef("✕", 0, Color(0xFF9FA8FF)),
        faceLeft = ButtonDef("☐", 2, Color(0xFFEC407A)),
        leftBumper = ButtonDef("L1", 4),
        rightBumper = ButtonDef("R1", 5),
        leftTrigger = ButtonDef("L2", 6),
        rightTrigger = ButtonDef("R2", 7),
        selectButton = ButtonDef("CREATE", 8),
        startButton = ButtonDef("OPTIONS", 9),
        guideButton = ButtonDef("PS", GAMEPAD_GUIDE_BUTTON_INDEX, Color(0xFF1565C0)),
        shareButton = ButtonDef("SHARE", GAMEPAD_SHARE_BUTTON_INDEX),
        leftStickAboveDpad = false,
        hasTouchpad = true,
        touchpadMappingId = GAMEPAD_TOUCHPAD_BUTTON_INDEX
    ),
    ConsoleConfig(
        id = "nintendo_switch_pro",
        name = "Nintendo Switch Pro",
        faceTop = ButtonDef("X", 2, Color(0xFF42A5F5)),
        faceRight = ButtonDef("A", 0, Color(0xFF66BB6A)),
        faceBottom = ButtonDef("B", 1, Color(0xFFEF5350)),
        faceLeft = ButtonDef("Y", 3, Color(0xFFFFCA28)),
        leftBumper = ButtonDef("L", 4),
        rightBumper = ButtonDef("R", 5),
        leftTrigger = ButtonDef("ZL", 6),
        rightTrigger = ButtonDef("ZR", 7),
        selectButton = ButtonDef("−", 8),
        startButton = ButtonDef("+", 9),
        guideButton = ButtonDef("HOME", GAMEPAD_GUIDE_BUTTON_INDEX),
        shareButton = ButtonDef("CAPTURE", GAMEPAD_SHARE_BUTTON_INDEX),
        leftStickAboveDpad = true
    )
)

internal fun shortcutIcon(id: String) = when (id) {
    "home" -> Icons.Default.FirstPage
    "end" -> Icons.AutoMirrored.Filled.LastPage
    "pgup" -> Icons.Default.KeyboardDoubleArrowUp
    "pgdn" -> Icons.Default.KeyboardDoubleArrowDown
    "alt_tab" -> Icons.Default.FlipToFront
    "undo" -> Icons.AutoMirrored.Filled.Undo
    "redo" -> Icons.AutoMirrored.Filled.Redo
    "copy" -> Icons.Default.ContentCopy
    "paste" -> Icons.Default.ContentPaste
    "send_clipboard" -> Icons.Default.ContentPasteGo
    "cut" -> Icons.Default.ContentCut
    "save" -> Icons.Default.Save
    "select_all" -> Icons.Default.SelectAll
    "find" -> Icons.Default.Search
    "nav_back" -> Icons.AutoMirrored.Filled.ArrowBack
    "nav_fwd" -> Icons.AutoMirrored.Filled.ArrowForward
    "super" -> Icons.Default.Window
    "space" -> Icons.Default.SpaceBar
    "printscreen" -> Icons.Default.ScreenshotMonitor
    "up" -> Icons.Default.KeyboardArrowUp
    "down" -> Icons.Default.KeyboardArrowDown
    "left" -> Icons.AutoMirrored.Filled.KeyboardArrowLeft
    "right" -> Icons.AutoMirrored.Filled.KeyboardArrowRight
    "enter" -> Icons.AutoMirrored.Filled.KeyboardReturn
    "backspace", "del" -> Icons.AutoMirrored.Filled.Backspace
    "mod_shift" -> Icons.Default.KeyboardCapslock
    "tab" -> Icons.AutoMirrored.Filled.KeyboardTab
    else -> null
}



internal const val CONSOLE_PREF = "gamepad.console"

internal fun SharedPreferences.console(): ConsoleConfig {
    val id = getString(CONSOLE_PREF, null)
    return CONSOLES.firstOrNull { it.id == id } ?: CONSOLES.first()
}

// Always index by HID source, never screen position. Nintendo swaps physical positions.
internal fun ConsoleConfig.controls(): List<ButtonDef> = listOf(
    faceTop, faceBottom, faceRight, faceLeft, leftBumper, rightBumper, leftTrigger, rightTrigger,
    selectButton, startButton, ButtonDef("L3", 10), ButtonDef("R3", 11)
).sortedBy { it.mappingId }

internal fun ButtonDef.name(resources: Resources): String = when (label) {
    "△" -> resources.getString(R.string.control_triangle)
    "◯" -> resources.getString(R.string.control_circle)
    "✕" -> resources.getString(R.string.control_cross)
    "☐" -> resources.getString(R.string.control_square)
    "−" -> resources.getString(R.string.control_minus)
    "+" -> resources.getString(R.string.control_plus)
    else -> if (label.length > 3) label.lowercase().replaceFirstChar { it.uppercase() } else label
}

internal fun ConsoleConfig.description(button: ButtonDef, positions: Array<String>, resources: Resources): String {
    val position = when (button) {
        faceBottom -> 0
        faceRight -> 1
        faceLeft -> 2
        faceTop -> 3
        selectButton, startButton -> return button.name(resources)
        else -> if (button.mappingId >= 10) button.mappingId - 2 else button.mappingId
    }
    return positions[position]
}

private fun ButtonDef.symbol(): ImageVector? = when (label) {
    "△" -> Icons.Default.ChangeHistory
    "◯" -> Icons.Default.RadioButtonUnchecked
    "✕" -> Icons.Default.Close
    "☐" -> Icons.Default.CropSquare
    "VIEW", "CREATE" -> Icons.Default.FilterNone
    "MENU", "OPTIONS" -> Icons.Default.Menu
    "−" -> Icons.Default.Remove
    "+" -> Icons.Default.Add
    "SHARE" -> Icons.Default.IosShare
    "CAPTURE" -> Icons.Default.CameraAlt
    else -> null
}

@Composable
internal fun PadMark(button: ButtonDef, tint: Color, large: Boolean = false) {
    val icon = button.symbol()
    if (icon != null) Icon(icon, null, Modifier.size(if (large) 21.dp else 18.dp), tint)
    else Text(button.label, color = tint, maxLines = 1, fontWeight = FontWeight.Black,
        fontSize = if (large) 18.sp else 12.sp, lineHeight = if (large) 20.sp else 16.sp)
}

@Composable
internal fun PadBadge(button: ButtonDef, announce: Boolean = false) {
    val name = button.name(LocalResources.current)
    val scheme = MaterialTheme.colorScheme
    val shape = when (button.mappingId) {
        in 4..7 -> RoundedCornerShape(7.dp)
        8, 9 -> RoundedCornerShape(12.dp)
        else -> CircleShape
    }
    Box(Modifier.clearAndSetSemantics { if (announce) contentDescription = name }.background(scheme.secondaryContainer, shape)
        .defaultMinSize(30.dp, 30.dp).padding(4.dp), contentAlignment = Alignment.Center) {
        PadMark(button, scheme.onSecondaryContainer)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PadChord(buttons: List<ButtonDef>, mask: Int, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val keys = buttons.filter { mask and (1 shl it.mappingId) != 0 }
    val spoken = keys.joinToString(" + ") { it.name(resources) }
    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        FlowRow(modifier.clearAndSetSemantics { contentDescription = spoken },
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            keys.forEachIndexed { i, key ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (i != 0) Icon(Icons.Default.Add, null, Modifier.padding(end = 4.dp).size(14.dp))
                    PadBadge(key)
                }
            }
        }
    }
}

@Composable
internal fun KeyboardChord(vararg keys: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics {}) {
        keys.forEachIndexed { i, key ->
            if (i > 0) Icon(Icons.Default.Add, null, Modifier.size(14.dp))
            val colors = MaterialTheme.colorScheme
            Box(Modifier.background(colors.secondaryContainer, RoundedCornerShape(7.dp))
                .defaultMinSize(if (key == "space") 54.dp else 32.dp, 30.dp).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center) {
                val image = shortcutIcon(key)
                if (image != null) Icon(image, null, Modifier.size(20.dp), colors.onSecondaryContainer)
                else Text(key, style = MaterialTheme.typography.labelLarge, color = colors.onSecondaryContainer)
            }
        }
    }
}

// The same physical order is used for RTL. Buttons are never mirrored.
internal enum class MouseButton(val mask: Int, val description: Int) {
    LEFT(1, R.string.ui_left_mouse_button),
    MIDDLE(4, R.string.ui_middle_mouse_button),
    RIGHT(2, R.string.ui_right_mouse_button);

    val icon by lazy {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f) {
                moveTo(4f, 10f)
                curveTo(4f, -1f, 20f, -1f, 20f, 10f)
                verticalLineTo(15f)
                curveTo(20f, 25f, 4f, 25f, 4f, 15f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(4f, 10f); horizontalLineTo(20f); verticalLineTo(12f); horizontalLineTo(4f); close()
                when (mask) {
                    1 -> { moveTo(4f, 10f); curveTo(4f, 5f, 6f, 2f, 11f, 2f); verticalLineTo(10f) }
                    2 -> { moveTo(20f, 10f); curveTo(20f, 5f, 18f, 2f, 13f, 2f); verticalLineTo(10f) }
                    else -> { moveTo(10f, 10f); verticalLineTo(4f); curveTo(10f, 1f, 14f, 1f, 14f, 4f); verticalLineTo(10f) }
                }
                close()
            }
        }.build()
    }
}

@Composable
internal fun ButtonModeMark(mode: TrackpadButtonMode) {
    val ink = MaterialTheme.colorScheme.primary
    androidx.compose.foundation.Canvas(Modifier.size(28.dp, 22.dp)) {
        val gap = 1.5.dp.toPx()
        val n = when (mode) {
            TrackpadButtonMode.CLICKPAD -> 0
            TrackpadButtonMode.TWO_BUTTONS -> 2
            TrackpadButtonMode.THREE_BUTTONS -> 3
        }
        val radius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
        drawRoundRect(ink.copy(alpha = .32f), size = size.copy(height = if (n == 0) size.height else size.height * .65f), cornerRadius = radius)
        if (n == 0) drawCircle(ink, 3.dp.toPx())
        else {
            val w = (size.width - (n - 1) * gap) / n
            repeat(n) { i ->
                drawRoundRect(ink, androidx.compose.ui.geometry.Offset(i * (w + gap), size.height * .65f + gap),
                    androidx.compose.ui.geometry.Size(w, size.height * .35f - gap), radius)
            }
        }
    }
}

/** Only interpret control tokens in dedicated gamepad hints, never arbitrary user text. */
private val controlToken = Regex("(?<![A-Za-z0-9])(L3|R3|Y)(?![A-Za-z0-9])")

@Composable
internal fun GamepadHint(message: Int, modifier: Modifier = Modifier) {
    val text = stringResource(message)
    val context = androidx.compose.ui.platform.LocalContext.current
    val buttons = remember(context) {
        context.getSharedPreferences("app_prefs", 0).console().controls()
    }
    val resources = LocalResources.current
    val matches = controlToken.findAll(text).toList()
    val inline = mutableMapOf<String, androidx.compose.foundation.text.InlineTextContent>()
    val annotated = androidx.compose.ui.text.buildAnnotatedString {
        var cursor = 0
        for (match in matches) {
            append(text.substring(cursor, match.range.first))
            val button = buttons[when (match.value) { "L3" -> 10; "R3" -> 11; else -> 3 }]
            val spoken = button.name(resources)
            appendInlineContent(match.value, spoken)
            inline[match.value] = androidx.compose.foundation.text.InlineTextContent(
                androidx.compose.ui.text.Placeholder(1.9.em, 1.55.em, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter)
            ) {
                val colors = MaterialTheme.colorScheme
                Box(Modifier.fillMaxSize().clearAndSetSemantics {}.background(colors.secondaryContainer, CircleShape),
                    contentAlignment = Alignment.Center) { PadMark(button, colors.onSecondaryContainer) }
            }
            cursor = match.range.last + 1
        }
        append(text.substring(cursor))
    }
    Text(annotated, modifier, inlineContent = inline, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
