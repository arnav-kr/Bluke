package dev.arnv.bluke.ui

/**
 * Key positions for the built-in PC keyboard's printed legends.
 *
 * Text typed on the phone's own keyboard does not go through here: it is translated for the
 * host's keyboard layout by [PhoneKeyboardBridge] and [HidCharMap], the same way Phone Keyboard
 * mode does it. This file only says where each legend sits on a US keyboard, which is the
 * starting point that [forHostLayout] then adapts to the layout chosen in settings.
 */

internal data class HidKeyStroke(
    val keyCode: Int,
    val shift: Boolean = false,
)

/**
 * US-layout HID key for a typed character, or null when a keyboard has no key for it
 * (emoji, accented or non-Latin letters). Those are skipped rather than sent as the wrong key.
 */
internal fun hidKeyStrokeFor(c: Char): HidKeyStroke? = when (c) {
    in 'a'..'z' -> HidKeyStroke(KeyboardLayouts.KEY_A + (c - 'a'))
    in 'A'..'Z' -> HidKeyStroke(KeyboardLayouts.KEY_A + (c - 'A'), shift = true)
    in '1'..'9' -> HidKeyStroke(KeyboardLayouts.KEY_1 + (c - '1'))
    '0' -> HidKeyStroke(KeyboardLayouts.KEY_0)
    ' ' -> HidKeyStroke(KeyboardLayouts.KEY_SPACE)
    '\n' -> HidKeyStroke(KeyboardLayouts.KEY_ENTER)
    '\t' -> HidKeyStroke(KeyboardLayouts.KEY_TAB)
    '-' -> HidKeyStroke(KeyboardLayouts.KEY_MINUS)
    '_' -> HidKeyStroke(KeyboardLayouts.KEY_MINUS, shift = true)
    '=' -> HidKeyStroke(KeyboardLayouts.KEY_EQUAL)
    '+' -> HidKeyStroke(KeyboardLayouts.KEY_EQUAL, shift = true)
    '[' -> HidKeyStroke(KeyboardLayouts.KEY_LBRACKET)
    '{' -> HidKeyStroke(KeyboardLayouts.KEY_LBRACKET, shift = true)
    ']' -> HidKeyStroke(KeyboardLayouts.KEY_RBRACKET)
    '}' -> HidKeyStroke(KeyboardLayouts.KEY_RBRACKET, shift = true)
    '\\' -> HidKeyStroke(KeyboardLayouts.KEY_BACKSLASH)
    '|' -> HidKeyStroke(KeyboardLayouts.KEY_BACKSLASH, shift = true)
    ';' -> HidKeyStroke(KeyboardLayouts.KEY_SEMICOLON)
    ':' -> HidKeyStroke(KeyboardLayouts.KEY_SEMICOLON, shift = true)
    '\'' -> HidKeyStroke(KeyboardLayouts.KEY_APOSTROPHE)
    '"' -> HidKeyStroke(KeyboardLayouts.KEY_APOSTROPHE, shift = true)
    '`' -> HidKeyStroke(KeyboardLayouts.KEY_GRAVE)
    '~' -> HidKeyStroke(KeyboardLayouts.KEY_GRAVE, shift = true)
    ',' -> HidKeyStroke(KeyboardLayouts.KEY_COMMA)
    '<' -> HidKeyStroke(KeyboardLayouts.KEY_COMMA, shift = true)
    '.' -> HidKeyStroke(KeyboardLayouts.KEY_PERIOD)
    '>' -> HidKeyStroke(KeyboardLayouts.KEY_PERIOD, shift = true)
    '/' -> HidKeyStroke(KeyboardLayouts.KEY_SLASH)
    '?' -> HidKeyStroke(KeyboardLayouts.KEY_SLASH, shift = true)
    '!' -> HidKeyStroke(KeyboardLayouts.KEY_1, shift = true)
    '@' -> HidKeyStroke(KeyboardLayouts.KEY_2, shift = true)
    '#' -> HidKeyStroke(KeyboardLayouts.KEY_3, shift = true)
    '$' -> HidKeyStroke(KeyboardLayouts.KEY_4, shift = true)
    '%' -> HidKeyStroke(KeyboardLayouts.KEY_5, shift = true)
    '^' -> HidKeyStroke(KeyboardLayouts.KEY_6, shift = true)
    '&' -> HidKeyStroke(KeyboardLayouts.KEY_7, shift = true)
    '*' -> HidKeyStroke(KeyboardLayouts.KEY_8, shift = true)
    '(' -> HidKeyStroke(KeyboardLayouts.KEY_9, shift = true)
    ')' -> HidKeyStroke(KeyboardLayouts.KEY_0, shift = true)
    else -> null
}
