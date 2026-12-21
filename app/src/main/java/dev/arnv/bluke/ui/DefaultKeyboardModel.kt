package dev.arnv.bluke.ui

/**
 * Layout and modifier logic for the built-in portrait keyboard of the "Default" input mode.
 *
 * Everything here is free of Android and Compose types so it can be unit tested on the JVM.
 * The Compose side lives in DefaultKeyboard.kt and only draws these keys and forwards touches.
 *
 * The keyboard is a compact, roughly 75% PC layout on an 11 unit wide grid:
 *
 *   Esc F1 ... F12 Del                      (function row, 14 equal keys)
 *   Tab Caps Ctrl Alt Win Ins Home PgUp PgDn End PrtSc
 *   q w e r t y u i o p Bksp
 *    a s d f g h j k l Enter
 *   Shift z x c v b n m Up '
 *   ?123 , Space . Left Down Right
 *
 * "?123" swaps the four middle rows for digits and symbols, so the letter layer stays an
 * uncluttered QWERTY. Both layers have the same number of rows, so the keyboard never changes
 * height when switching. Up sits directly above Down, forming the inverted-T arrow cluster.
 */

/** Total width of every row, in key units. */
internal const val DEFAULT_KEYBOARD_ROW_UNITS = 11f

internal enum class DefaultKeyboardLayer { LETTERS, SYMBOLS }

internal enum class DefaultKeyKind {
    /** Types a character: letters, digits, punctuation and Space. */
    CHARACTER,

    /** A key without a character: Esc, F1, arrows, Home, Enter, Backspace and so on. */
    ACTION,

    /** Shift, Ctrl, Alt or Win. Latches instead of firing straight away. */
    MODIFIER,

    /** The ?123 / ABC key. */
    LAYER_TOGGLE,

    /** Empty gap used to stagger a row. Drawn as nothing. */
    SPACER,
}

/**
 * Which way an arrow key points. The four arrows are drawn as one icon rotated by [degrees]
 * instead of as the text characters ← ↑ ↓ →, so they always look identical: a font can render
 * those characters from different faces, which made the right arrow look unlike the others.
 */
internal enum class ArrowDirection(val degrees: Float) {
    UP(0f),
    RIGHT(90f),
    DOWN(180f),
    LEFT(270f),
}

internal enum class StickyModifier(val keyCode: Int) {
    CTRL(KeyboardLayouts.MOD_LCTRL),
    ALT(KeyboardLayouts.MOD_LALT),
    WIN(KeyboardLayouts.MOD_LWIN),
    SHIFT(KeyboardLayouts.MOD_LSHIFT),
}

internal enum class ModifierState {
    OFF,

    /** Applies to the next key only, then releases itself. */
    ONE_SHOT,

    /** Stays held until tapped again, for things like Alt+Tab+Tab or typing in capitals. */
    LOCKED,
}

internal data class DefaultKeyDef(
    /** Stable name, also used as the test tag. */
    val id: String,
    /** What is printed on the key. */
    val label: String,
    val kind: DefaultKeyKind,
    /** HID usage code. Unused for [DefaultKeyKind.SPACER] and [DefaultKeyKind.LAYER_TOGGLE]. */
    val keyCode: Int = 0,
    /** True for characters such as '!' that are a shifted symbol on a US keyboard. */
    val needsShift: Boolean = false,
    /** Set only on [DefaultKeyKind.MODIFIER] keys. */
    val modifier: StickyModifier? = null,
    val weight: Float = 1f,
    /** Spoken by screen readers. */
    val description: String = label,
    /** Lower-case a-z keys, whose legend follows Shift and Caps Lock. */
    val isLetter: Boolean = false,
    /** The character a [DefaultKeyKind.CHARACTER] key types, so it can follow the host layout. */
    val char: Char? = null,
    /** True when the host layout reaches this character through AltGr (Right Alt). */
    val needsAltGr: Boolean = false,
    /** Set only on the four arrow keys, which are drawn as an icon rather than as [label]. */
    val arrow: ArrowDirection? = null,
)

/** One HID key press or release. */
internal data class DefaultHidEvent(
    val keyCode: Int,
    val isPress: Boolean,
)

// ---------------------------------------------------------------------------------------------
// Key definitions
// ---------------------------------------------------------------------------------------------

private fun actionKey(
    id: String,
    label: String,
    keyCode: Int,
    weight: Float = 1f,
    description: String = label,
) = DefaultKeyDef(id, label, DefaultKeyKind.ACTION, keyCode, weight = weight, description = description)

private fun arrowKey(
    id: String,
    label: String,
    keyCode: Int,
    direction: ArrowDirection,
    description: String,
) = DefaultKeyDef(
    id = id,
    label = label,
    kind = DefaultKeyKind.ACTION,
    keyCode = keyCode,
    description = description,
    arrow = direction,
)

private fun modifierKey(
    modifier: StickyModifier,
    label: String,
    description: String,
    weight: Float = 1f,
) = DefaultKeyDef(
    id = "mod_${modifier.name.lowercase()}",
    label = label,
    kind = DefaultKeyKind.MODIFIER,
    keyCode = modifier.keyCode,
    modifier = modifier,
    weight = weight,
    description = description,
)

private fun charKey(c: Char): DefaultKeyDef {
    val stroke = requireNotNull(hidKeyStrokeFor(c)) { "No HID key for '$c'" }
    return DefaultKeyDef(
        id = "char_$c",
        label = c.toString(),
        kind = DefaultKeyKind.CHARACTER,
        keyCode = stroke.keyCode,
        needsShift = stroke.shift,
        isLetter = c in 'a'..'z',
        char = c,
    )
}

private fun charKeys(chars: String): List<DefaultKeyDef> = chars.map(::charKey)

private fun spaceKey(weight: Float): DefaultKeyDef {
    val stroke = requireNotNull(hidKeyStrokeFor(' '))
    return DefaultKeyDef(
        id = "space",
        label = "",
        kind = DefaultKeyKind.CHARACTER,
        keyCode = stroke.keyCode,
        weight = weight,
        description = "Space",
        char = ' ',
    )
}

private fun spacer(weight: Float) =
    DefaultKeyDef(id = "spacer", label = "", kind = DefaultKeyKind.SPACER, weight = weight)

private fun layerToggle(label: String, description: String) = DefaultKeyDef(
    id = "layer_toggle",
    label = label,
    kind = DefaultKeyKind.LAYER_TOGGLE,
    weight = 1.5f,
    description = description,
)

private fun upKey() =
    arrowKey("up", "\u2191", KeyboardLayouts.KEY_UP, ArrowDirection.UP, "Up arrow")

private fun backspaceKey() =
    actionKey("bksp", "Bksp", KeyboardLayouts.KEY_BACKSPACE, description = "Backspace")

private fun enterKey() = actionKey("enter", "Enter", KeyboardLayouts.KEY_ENTER, weight = 1.5f)

/** Esc, F1-F12 and Delete. Always visible, on both layers. */
private fun functionRow(): List<DefaultKeyDef> = buildList {
    add(actionKey("esc", "Esc", KeyboardLayouts.KEY_ESC, description = "Escape"))
    for (n in 1..12) {
        // The HID usages for F1..F12 are consecutive.
        add(actionKey("f$n", "F$n", KeyboardLayouts.KEY_F1 + (n - 1)))
    }
    add(actionKey("del", "Del", KeyboardLayouts.KEY_DELETE, description = "Delete"))
}

/** Space, comma, period and the left, down and right arrows. Always visible, on both layers. */
private fun bottomRow(toggleLabel: String, toggleDescription: String): List<DefaultKeyDef> = listOf(
    layerToggle(toggleLabel, toggleDescription),
    charKey(','),
    spaceKey(weight = 4.5f),
    charKey('.'),
    arrowKey("left", "\u2190", KeyboardLayouts.KEY_LEFT, ArrowDirection.LEFT, "Left arrow"),
    arrowKey("down", "\u2193", KeyboardLayouts.KEY_DOWN, ArrowDirection.DOWN, "Down arrow"),
    arrowKey("right", "\u2192", KeyboardLayouts.KEY_RIGHT, ArrowDirection.RIGHT, "Right arrow"),
)

private val lettersLayerRows: List<List<DefaultKeyDef>> = listOf(
    functionRow(),
    // Modifiers and navigation.
    listOf(
        actionKey("tab", "Tab", KeyboardLayouts.KEY_TAB),
        actionKey("caps", "Caps", KeyboardLayouts.KEY_CAPSLOCK, description = "Caps Lock"),
        modifierKey(StickyModifier.CTRL, "Ctrl", "Control"),
        modifierKey(StickyModifier.ALT, "Alt", "Alt"),
        modifierKey(StickyModifier.WIN, "Win", "Windows or Command"),
        actionKey("ins", "Ins", KeyboardLayouts.KEY_INSERT, description = "Insert"),
        actionKey("home", "Home", KeyboardLayouts.KEY_HOME),
        actionKey("pgup", "PgUp", KeyboardLayouts.KEY_PAGEUP, description = "Page Up"),
        actionKey("pgdn", "PgDn", KeyboardLayouts.KEY_PAGEDOWN, description = "Page Down"),
        actionKey("end", "End", KeyboardLayouts.KEY_END),
        actionKey("prtsc", "PrtSc", KeyboardLayouts.KEY_PRINTSCREEN, description = "Print Screen"),
    ),
    charKeys("qwertyuiop") + backspaceKey(),
    listOf(spacer(0.5f)) + charKeys("asdfghjkl") + enterKey(),
    listOf(modifierKey(StickyModifier.SHIFT, "Shift", "Shift", weight = 2f)) +
        charKeys("zxcvbnm") + upKey() + charKey('\''),
    bottomRow(toggleLabel = "?123", toggleDescription = "Numbers and symbols"),
)

private val symbolsLayerRows: List<List<DefaultKeyDef>> = listOf(
    functionRow(),
    charKeys("1234567890`"),
    charKeys("!@#$%^&*()") + backspaceKey(),
    listOf(spacer(0.5f)) + charKeys("-_=+[]{}\\") + enterKey(),
    charKeys(";:'\"<>/?|") + upKey() + charKey('~'),
    bottomRow(toggleLabel = "ABC", toggleDescription = "Letters"),
)

/** The rows of [layer], top to bottom. Row 0 is always the function row. */
internal fun defaultKeyboardRows(layer: DefaultKeyboardLayer): List<List<DefaultKeyDef>> =
    when (layer) {
        DefaultKeyboardLayer.LETTERS -> lettersLayerRows
        DefaultKeyboardLayer.SYMBOLS -> symbolsLayerRows
    }

/** What a key should print: letters follow Shift and Caps Lock, everything else is fixed. */
internal fun DefaultKeyDef.displayLabel(uppercase: Boolean): String =
    if (isLetter && uppercase) label.uppercase() else label

/**
 * The same key as it must be pressed on a host that uses [layout].
 *
 * The legends are fixed (this is a QWERTY keyboard), but HID sends key positions, so on an
 * AZERTY host the "a" legend has to press the position that host reads as "a". Keys the layout
 * has no direct key for, and all non-character keys, keep their US position. A dead key (such as
 * the grave accent on some layouts) behaves like the physical key does: it arms an accent that the
 * next key completes.
 */
internal fun DefaultKeyDef.forHostLayout(layout: HostLayouts.HostLayout): DefaultKeyDef {
    if (kind != DefaultKeyKind.CHARACTER) return this
    val typed = char ?: return this
    val stroke = layout.direct[typed] ?: return this
    return copy(keyCode = stroke.keyCode, needsShift = stroke.shift, needsAltGr = stroke.altGr)
}

// ---------------------------------------------------------------------------------------------
// Sticky modifiers
// ---------------------------------------------------------------------------------------------

/** Two taps on the same modifier within this time lock it. */
internal const val MODIFIER_DOUBLE_TAP_MILLIS = 350L

/**
 * State of the four on-screen modifiers. A latched modifier is really held down on the host
 * (so Alt+Tab+Tab and Ctrl+click work) and is released when it turns off.
 */
internal data class StickyModifiers(
    val ctrl: ModifierState = ModifierState.OFF,
    val alt: ModifierState = ModifierState.OFF,
    val win: ModifierState = ModifierState.OFF,
    val shift: ModifierState = ModifierState.OFF,
    val lastTapped: StickyModifier? = null,
    val lastTapAtMillis: Long = 0L,
) {
    fun stateOf(modifier: StickyModifier): ModifierState = when (modifier) {
        StickyModifier.CTRL -> ctrl
        StickyModifier.ALT -> alt
        StickyModifier.WIN -> win
        StickyModifier.SHIFT -> shift
    }

    fun withState(modifier: StickyModifier, state: ModifierState): StickyModifiers = when (modifier) {
        StickyModifier.CTRL -> copy(ctrl = state)
        StickyModifier.ALT -> copy(alt = state)
        StickyModifier.WIN -> copy(win = state)
        StickyModifier.SHIFT -> copy(shift = state)
    }

    /** Modifiers that are on, in a fixed display order. */
    fun active(): List<Pair<StickyModifier, ModifierState>> =
        StickyModifier.entries.mapNotNull { modifier ->
            stateOf(modifier).takeIf { it != ModifierState.OFF }?.let { modifier to it }
        }

    /** One-shot modifiers turn off once a key has used them. Locked ones stay. */
    fun consumeOneShots(): StickyModifiers {
        var next = copy(lastTapped = null)
        StickyModifier.entries.forEach { modifier ->
            if (stateOf(modifier) == ModifierState.ONE_SHOT) {
                next = next.withState(modifier, ModifierState.OFF)
            }
        }
        return next
    }
}

internal data class ModifierChange(
    val state: StickyModifiers,
    val events: List<DefaultHidEvent>,
)

/**
 * A tap on a modifier key: off -> one-shot, a quick second tap -> locked, any other tap -> off.
 * The host sees the modifier go down when it turns on and up when it turns off.
 */
internal fun StickyModifiers.onModifierTap(modifier: StickyModifier, nowMillis: Long): ModifierChange {
    val current = stateOf(modifier)
    val isDoubleTap =
        lastTapped == modifier && nowMillis - lastTapAtMillis <= MODIFIER_DOUBLE_TAP_MILLIS
    val next = when (current) {
        ModifierState.OFF -> ModifierState.ONE_SHOT
        ModifierState.ONE_SHOT -> if (isDoubleTap) ModifierState.LOCKED else ModifierState.OFF
        ModifierState.LOCKED -> ModifierState.OFF
    }
    return ModifierChange(
        state = withState(modifier, next).copy(lastTapped = modifier, lastTapAtMillis = nowMillis),
        events = modifierEvents(modifier, current, next),
    )
}

/** Turns [modifier] off, releasing it on the host if it was on. */
internal fun StickyModifiers.clear(modifier: StickyModifier): ModifierChange {
    val current = stateOf(modifier)
    return ModifierChange(
        state = withState(modifier, ModifierState.OFF),
        events = modifierEvents(modifier, current, ModifierState.OFF),
    )
}

private fun modifierEvents(
    modifier: StickyModifier,
    from: ModifierState,
    to: ModifierState,
): List<DefaultHidEvent> = when {
    from == ModifierState.OFF && to != ModifierState.OFF ->
        listOf(DefaultHidEvent(modifier.keyCode, isPress = true))
    from != ModifierState.OFF && to == ModifierState.OFF ->
        listOf(DefaultHidEvent(modifier.keyCode, isPress = false))
    else -> emptyList()
}

/** Releases every modifier on the host. Safe to send when nothing is held. */
internal fun releaseAllModifierEvents(): List<DefaultHidEvent> =
    StickyModifier.entries.map { DefaultHidEvent(it.keyCode, isPress = false) } +
        DefaultHidEvent(KeyboardLayouts.MOD_RALT, isPress = false)

// ---------------------------------------------------------------------------------------------
// Key presses
// ---------------------------------------------------------------------------------------------

internal data class KeyDownResult(
    val events: List<DefaultHidEvent>,
    /** True when a Shift press was added just for this key, and must be released with it. */
    val addedShift: Boolean,
    val state: StickyModifiers,
    /** True when an AltGr press was added just for this key, and must be released with it. */
    val addedAltGr: Boolean = false,
)

/**
 * A finger lands on a character or action key.
 *
 * Shifted symbols such as '!' bring their own Shift unless one is already held. One-shot
 * modifiers are released right after the key goes down, not when it comes back up, so a fast
 * "He" does not turn into "HE" when the second key lands before the first one lifts.
 */
internal fun keyDown(key: DefaultKeyDef, mods: StickyModifiers): KeyDownResult {
    val addShift = key.needsShift && mods.shift == ModifierState.OFF
    val events = mutableListOf<DefaultHidEvent>()
    if (addShift) events += DefaultHidEvent(KeyboardLayouts.MOD_LSHIFT, isPress = true)
    if (key.needsAltGr) events += DefaultHidEvent(KeyboardLayouts.MOD_RALT, isPress = true)
    events += DefaultHidEvent(key.keyCode, isPress = true)
    StickyModifier.entries.forEach { modifier ->
        if (mods.stateOf(modifier) == ModifierState.ONE_SHOT) {
            events += DefaultHidEvent(modifier.keyCode, isPress = false)
        }
    }
    return KeyDownResult(
        events = events,
        addedShift = addShift,
        state = mods.consumeOneShots(),
        addedAltGr = key.needsAltGr,
    )
}

/** The finger lifts. The host gets the key release, which also stops its auto-repeat. */
internal fun keyUp(
    key: DefaultKeyDef,
    addedShift: Boolean,
    addedAltGr: Boolean = false,
): List<DefaultHidEvent> {
    val events = mutableListOf<DefaultHidEvent>()
    events += DefaultHidEvent(key.keyCode, isPress = false)
    if (addedAltGr) events += DefaultHidEvent(KeyboardLayouts.MOD_RALT, isPress = false)
    if (addedShift) events += DefaultHidEvent(KeyboardLayouts.MOD_LSHIFT, isPress = false)
    return events
}

// ---------------------------------------------------------------------------------------------
// One-tap shortcuts (the buttons under the media row)
// ---------------------------------------------------------------------------------------------

/**
 * Pause between the steps of a one-tap shortcut. Long enough that the host registers each
 * modifier as held before the key lands (Alt+Tab in particular needs Alt seen first), short
 * enough that a shortcut still feels instant.
 */
internal const val SHORTCUT_STEP_MILLIS = 20L

/**
 * A shortcut tapped in one go: the [modifiers] go down in order, the key is pressed and released,
 * then the modifiers come back up in reverse order. Nothing is left held afterwards.
 */
internal fun shortcutEvents(modifiers: List<Int>, keyCode: Int): List<DefaultHidEvent> = buildList {
    modifiers.forEach { add(DefaultHidEvent(it, isPress = true)) }
    add(DefaultHidEvent(keyCode, isPress = true))
    add(DefaultHidEvent(keyCode, isPress = false))
    modifiers.asReversed().forEach { add(DefaultHidEvent(it, isPress = false)) }
}

/**
 * The HID key the host reads as the plain letter [c]. Windows reads shortcuts such as Win+L by
 * letter, not by position, so on an AZERTY or Dvorak host "L" lives on a different key than on a
 * US keyboard. Falls back to the US position when the layout has no plain key for the letter.
 */
internal fun hostLetterKeyCode(layout: HostLayouts.HostLayout, c: Char): Int {
    val plain = layout.direct[c]?.takeIf { !it.shift && !it.altGr }
    return plain?.keyCode
        ?: requireNotNull(hidKeyStrokeFor(c)) { "No HID key for '$c'" }.keyCode
}

/** Win+L: lock the computer. */
internal fun lockPcEvents(layout: HostLayouts.HostLayout): List<DefaultHidEvent> =
    shortcutEvents(listOf(KeyboardLayouts.MOD_LWIN), hostLetterKeyCode(layout, 'l'))

/** Alt+Tab: jump to the previously used window. Tapping again jumps back. */
internal fun altTabEvents(): List<DefaultHidEvent> =
    shortcutEvents(listOf(KeyboardLayouts.MOD_LALT), KeyboardLayouts.KEY_TAB)

/** Win+D: show the desktop, or bring the windows back if it is already showing. */
internal fun showDesktopEvents(layout: HostLayouts.HostLayout): List<DefaultHidEvent> =
    shortcutEvents(listOf(KeyboardLayouts.MOD_LWIN), hostLetterKeyCode(layout, 'd'))
