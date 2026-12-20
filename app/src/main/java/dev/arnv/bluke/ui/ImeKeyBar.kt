package dev.arnv.bluke.ui

import androidx.core.content.edit
import android.content.SharedPreferences

/**
 * The user-arranged rows of extra keys shown above the phone's own keyboard in Phone Keyboard mode.
 *
 * Phone IMEs can reach most of these characters, but only behind a symbol page or a long-press, and
 * they offer nothing at all for Home/End/F-keys/host shortcuts. Rather than guess one fixed set,
 * users assemble their own rows from [CATALOG] - the same idea as a terminal app's configurable key
 * bar.
 *
 * Keys are referenced by stable string id. Ids are the persisted format, so renaming one is a
 * breaking change; unknown ids are dropped on load so that a downgrade cannot corrupt a bar.
 */
object ImeKeyBar {

    /** What pressing a catalog entry does. */
    sealed interface Action {
        data object Empty : Action

        /** Tap a single HID scancode. */
        data class Key(val keyCode: Int) : Action

        /** Hold [modifiers], tap [keyCode], release. */
        data class Combo(val modifiers: List<Int>, val keyCode: Int) : Action

        /**
         * Type a character through the host layout mapping.
         *
         * Symbols sit behind different shift/AltGr combinations per layout, so they cannot be a
         * fixed scancode.
         */
        data class Char(val char: kotlin.Char) : Action

        /**
         * A latching modifier: applies to the next keystroke, or every keystroke once locked.
         * See [ModifierLatch].
         */
        data class Modifier(val keyCode: Int) : Action

        /** Built-in behaviours that are not keystrokes. */
        enum class Builtin { SEND_CLIPBOARD }

        data class Special(val builtin: Builtin) : Action
    }

    data class KeyDef(
        val id: String,
        val label: String,
        val category: String,
        val action: Action,
        val span: Int = 1,
    )

    private const val CAT_SYMBOLS = "Symbols"
    private const val CAT_NAVIGATION = "Navigation"
    private const val CAT_EDITING = "Editing"
    private const val CAT_FUNCTION = "Function"
    private const val CAT_MODIFIERS = "Modifiers"
    private const val CAT_SHORTCUTS = "Shortcuts"
    private const val CAT_ACTIONS = "Actions"

    private fun char(id: String, label: String, c: Char) =
        KeyDef(id, label, CAT_SYMBOLS, Action.Char(c))

    private fun key(id: String, label: String, category: String, code: Int) =
        KeyDef(id, label, category, Action.Key(code))

    private fun combo(id: String, label: String, mods: List<Int>, code: Int) =
        KeyDef(id, label, CAT_SHORTCUTS, Action.Combo(mods, code))

    private val CTRL = listOf(KeyboardLayouts.MOD_LCTRL)
    private val ALT = listOf(KeyboardLayouts.MOD_LALT)
    private val CTRL_SHIFT = listOf(KeyboardLayouts.MOD_LCTRL, KeyboardLayouts.MOD_LSHIFT)

    private fun modifier(id: String, label: String, code: Int) =
        KeyDef(id, label, CAT_MODIFIERS, Action.Modifier(code))

    // HID Left GUI is Command on Apple hosts. Keep explicit Ctrl and terminal keys intact.
    private fun command(id: String, label: String, key: Int, shift: Boolean = false) =
        KeyDef("cmd_$id", label, "Apple", Action.Combo(
            if (shift) listOf(KeyboardLayouts.MOD_LWIN, KeyboardLayouts.MOD_LSHIFT)
            else listOf(KeyboardLayouts.MOD_LWIN), key))

    val APPLE_ROW = listOf("mod_cmd", "cmd_all", "cmd_copy", "cmd_paste", "cmd_undo")

    /** Every key a bar can contain, in the order the picker presents them. */
    val CATALOG: List<KeyDef> = listOf(
        // Modifiers - a phone IME has none, so these latch onto the next keystroke.
        modifier("mod_ctrl", "Ctrl", KeyboardLayouts.MOD_LCTRL),
        modifier("mod_alt", "Alt", KeyboardLayouts.MOD_LALT),
        modifier("mod_shift", "Shift", KeyboardLayouts.MOD_LSHIFT),
        modifier("mod_super", "Super", KeyboardLayouts.MOD_LWIN),

        // Symbols - reachable on a phone IME, but never in one tap.
        char("pipe", "|", '|'),
        char("backslash", "\\", '\\'),
        char("slash", "/", '/'),
        char("tilde", "~", '~'),
        char("backtick", "`", '`'),
        char("underscore", "_", '_'),
        char("minus", "-", '-'),
        char("equals", "=", '='),
        char("plus", "+", '+'),
        char("brace_open", "{", '{'),
        char("brace_close", "}", '}'),
        char("bracket_open", "[", '['),
        char("bracket_close", "]", ']'),
        char("paren_open", "(", '('),
        char("paren_close", ")", ')'),
        char("lt", "<", '<'),
        char("gt", ">", '>'),
        char("amp", "&", '&'),
        char("pct", "%", '%'),
        char("dollar", "$", '$'),
        char("hash", "#", '#'),
        char("at", "@", '@'),
        char("star", "*", '*'),
        char("caret", "^", '^'),
        char("bang", "!", '!'),
        char("question", "?", '?'),
        char("colon", ":", ':'),
        char("semicolon", ";", ';'),
        char("quote", "'", '\''),
        char("dquote", "\"", '"'),

        // Navigation.
        key("tab", "Tab", CAT_NAVIGATION, KeyboardLayouts.KEY_TAB),
        key("enter", "Enter", CAT_NAVIGATION, KeyboardLayouts.KEY_ENTER),
        key("esc", "Esc", CAT_NAVIGATION, KeyboardLayouts.KEY_ESC),
        key("home", "Home", CAT_NAVIGATION, KeyboardLayouts.KEY_HOME),
        key("end", "End", CAT_NAVIGATION, KeyboardLayouts.KEY_END),
        key("pgup", "PgUp", CAT_NAVIGATION, KeyboardLayouts.KEY_PAGEUP),
        key("pgdn", "PgDn", CAT_NAVIGATION, KeyboardLayouts.KEY_PAGEDOWN),
        key("left", "←", CAT_NAVIGATION, KeyboardLayouts.KEY_LEFT),
        key("up", "↑", CAT_NAVIGATION, KeyboardLayouts.KEY_UP),
        key("down", "↓", CAT_NAVIGATION, KeyboardLayouts.KEY_DOWN),
        key("right", "→", CAT_NAVIGATION, KeyboardLayouts.KEY_RIGHT),

        // Editing.
        key("del", "Del", CAT_EDITING, KeyboardLayouts.KEY_DELETE),
        key("backspace", "Bksp", CAT_EDITING, KeyboardLayouts.KEY_BACKSPACE),
        key("insert", "Ins", CAT_EDITING, KeyboardLayouts.KEY_INSERT),
        key("capslock", "Caps", CAT_EDITING, KeyboardLayouts.KEY_CAPSLOCK),
        key("printscreen", "PrtSc", CAT_EDITING, KeyboardLayouts.KEY_PRINTSCREEN),
        key("space", "Space", CAT_EDITING, KeyboardLayouts.KEY_SPACE),

        // Function keys.
        key("f1", "F1", CAT_FUNCTION, KeyboardLayouts.KEY_F1),
        key("f2", "F2", CAT_FUNCTION, KeyboardLayouts.KEY_F2),
        key("f3", "F3", CAT_FUNCTION, KeyboardLayouts.KEY_F3),
        key("f4", "F4", CAT_FUNCTION, KeyboardLayouts.KEY_F4),
        key("f5", "F5", CAT_FUNCTION, KeyboardLayouts.KEY_F5),
        key("f6", "F6", CAT_FUNCTION, KeyboardLayouts.KEY_F6),
        key("f7", "F7", CAT_FUNCTION, KeyboardLayouts.KEY_F7),
        key("f8", "F8", CAT_FUNCTION, KeyboardLayouts.KEY_F8),
        key("f9", "F9", CAT_FUNCTION, KeyboardLayouts.KEY_F9),
        key("f10", "F10", CAT_FUNCTION, KeyboardLayouts.KEY_F10),
        key("f11", "F11", CAT_FUNCTION, KeyboardLayouts.KEY_F11),
        key("f12", "F12", CAT_FUNCTION, KeyboardLayouts.KEY_F12),

        // Host shortcuts. Sent to the computer, not to this phone.
        // A bare Super tap opens the launcher on most desktops; the latching Super is in Modifiers.
        KeyDef("super", "Super", CAT_SHORTCUTS, Action.Key(KeyboardLayouts.MOD_LWIN)),
        combo("nav_back", "Back", ALT, KeyboardLayouts.KEY_LEFT),
        combo("nav_fwd", "Fwd", ALT, KeyboardLayouts.KEY_RIGHT),
        combo("alt_tab", "Alt+Tab", ALT, KeyboardLayouts.KEY_TAB),
        combo("copy", "Copy", CTRL, KeyboardLayouts.KEY_C),
        combo("paste", "Paste", CTRL, KeyboardLayouts.KEY_V),
        combo("cut", "Cut", CTRL, KeyboardLayouts.KEY_X),
        combo("undo", "Undo", CTRL, KeyboardLayouts.KEY_Z),
        combo("redo", "Redo", CTRL_SHIFT, KeyboardLayouts.KEY_Z),
        combo("select_all", "Sel All", CTRL, KeyboardLayouts.KEY_A),
        combo("save", "Save", CTRL, KeyboardLayouts.KEY_S),
        combo("find", "Find", CTRL, KeyboardLayouts.KEY_F),
        combo("close_tab", "Ctrl+W", CTRL, KeyboardLayouts.KEY_W),
        combo("ctrl_c", "Ctrl+C", CTRL, KeyboardLayouts.KEY_C),
        combo("ctrl_d", "Ctrl+D", CTRL, KeyboardLayouts.KEY_D),
        combo("ctrl_l", "Ctrl+L", CTRL, KeyboardLayouts.KEY_L),
        combo("ctrl_r", "Ctrl+R", CTRL, KeyboardLayouts.KEY_R),

        modifier("mod_cmd", "Cmd", KeyboardLayouts.MOD_LWIN),
        command("all", "Cmd+A", KeyboardLayouts.KEY_A),
        command("copy", "Cmd+C", KeyboardLayouts.KEY_C),
        command("paste", "Cmd+V", KeyboardLayouts.KEY_V),
        command("cut", "Cmd+X", KeyboardLayouts.KEY_X),
        command("undo", "Cmd+Z", KeyboardLayouts.KEY_Z),
        command("redo", "Redo", KeyboardLayouts.KEY_Z, shift = true),
        command("find", "Cmd+F", KeyboardLayouts.KEY_F),
        command("save", "Cmd+S", KeyboardLayouts.KEY_S),
        command("tab", "Cmd+Tab", KeyboardLayouts.KEY_TAB),
        command("spotlight", "Search", KeyboardLayouts.KEY_SPACE),

        // App actions.
        KeyDef(
            "send_clipboard", "Clipboard", CAT_ACTIONS,
            Action.Special(Action.Builtin.SEND_CLIPBOARD)
        )
    )

    private val BY_ID: Map<String, KeyDef> = CATALOG.associateBy { it.id }

    fun byId(id: String): KeyDef? = BY_ID[id]

    /** Categories in catalog order, for grouping the picker. */
    val CATEGORIES: List<String> = CATALOG.map { it.category }.distinct()

    // Arrows are ordinary slots. Keeping both rows equal gives an inverted T by default.
    val DEFAULT_ROWS = listOf(
        listOf("esc", "tab", "mod_ctrl", "mod_alt", "home", "up", "end"),
        listOf("super", "mod_shift", "backspace", "enter", "left", "down", "right"),
    )
    const val MAX_ROWS = 8
    const val MAX_KEYS_PER_ROW = 10
    // Old rows contain bare ids. Only a wide key needs a suffix. A gap is one
    // editable slot, never a key that can emit host input.
    const val GAP = "~"
    fun id(token: String) = token.substringBefore(':')
    fun span(token: String) = token.substringAfter(':', "").substringBefore(':').toIntOrNull()
        ?.takeIf { it in 2..MAX_KEYS_PER_ROW } ?: 1

    // Leftward growth moves the leading edge. Remember how many slots to
    // restore there when narrowing, including across editor recreation.
    private fun leftSpan(token: String) = if (token.count { it == ':' } == 2)
        token.substringAfterLast(':').toIntOrNull()?.coerceIn(0, span(token) - 1) ?: 0 else 0

    private fun token(id: String, width: Int, left: Int = 0) = when {
        width <= 1 || id == GAP -> id
        left == 0 -> "$id:$width"
        else -> "$id:$width:$left"
    }

    fun assign(value: String, position: String) = token(id(value), span(position), leftSpan(position))
    fun columns(row: List<String>) = row.sumOf(::span)

    /** Older layouts could have different row lengths. Pad without moving existing assignments. */
    fun grid(rows: List<List<String>>): List<List<String>> {
        val width = rows.maxOf(::columns)
        return rows.map { it + List(width - columns(it)) { GAP } }
    }

    fun resize(row: List<String>, slot: Int, delta: Int): List<String> {
        val key = row.getOrNull(slot) ?: return row
        if (key == GAP || (delta != -1 && delta != 1)) return row
        val width = span(key) + delta
        if (width !in 1..MAX_KEYS_PER_ROW) return row
        val left = leftSpan(key)
        val next = row.toMutableList()
        if (delta < 0) {
            next[slot] = token(id(key), width, (left - 1).coerceAtLeast(0))
            next.add(if (left > 0) slot else slot + 1, GAP)
        } else if (row.getOrNull(slot + 1) == GAP) {
            next[slot] = token(id(key), width, left)
            next.removeAt(slot + 1)
        } else if (row.getOrNull(slot - 1) == GAP) {
            next[slot] = token(id(key), width, left + 1)
            next.removeAt(slot - 1)
        }
        return next
    }

    private const val LEGACY_BLOCK = "ime_navigation_keys"
    private val legacyNavigation = listOf("home", "up", "end", "left", "down", "right")
    internal const val PREF_KEY = "ime_key_bar_layout"

    // Rows are ordered, so a StringSet will not do. Neither delimiter can occur in a key id.
    private const val ROW_SEPARATOR = "|"
    private const val KEY_SEPARATOR = ","

    fun serialize(rows: List<List<String>>): String =
        rows.filter { it.isNotEmpty() }.joinToString(ROW_SEPARATOR) { row ->
            row.joinToString(KEY_SEPARATOR)
        }

    /**
     * Parses stored rows, discarding anything unrecognised.
     *
     * Ids absent from the catalog are dropped rather than rejected wholesale, so a bar written by a
     * newer version degrades to the keys this version understands instead of resetting.
     */
    fun deserialize(stored: String?): List<List<String>> {
        if (stored.isNullOrBlank()) return DEFAULT_ROWS
        val rows = stored.split(ROW_SEPARATOR)
            .map { row ->
                val used = mutableSetOf<String>()
                var left = MAX_KEYS_PER_ROW
                buildList {
                    for (raw in row.split(KEY_SEPARATOR)) {
                        if (left == 0) break
                        val value = raw.trim()
                        val key = id(value)
                        if (key != GAP && (key !in BY_ID || !used.add(key))) continue
                        val width = if (key == GAP) 1 else span(value).coerceAtMost(left)
                        add(token(key, width, leftSpan(value).coerceAtMost(width - 1)))
                        left -= width
                    }
                }
            }
            .filter { row -> row.any { it != GAP } }
            .take(MAX_ROWS)
        // An empty result means the stored value was entirely unusable; fall back rather than
        // leaving the user with no keys and no obvious way to get them back.
        return rows.ifEmpty { DEFAULT_ROWS }
    }

    fun load(prefs: SharedPreferences): List<List<String>> {
        prefs.getString(PREF_KEY, null)?.let { return deserialize(it) }
        return migrate(prefs.getString("ime_key_bar_rows", null), prefs.getString(LEGACY_BLOCK, null))
    }

    internal fun migrate(oldRows: String?, oldBlock: String?): List<List<String>> {
        if (oldRows == null && oldBlock == null) return DEFAULT_ROWS
        val navigation = oldBlock?.split(",")?.takeIf { it.size == 6 && it.all(BY_ID::containsKey) }
            ?: legacyNavigation
        val rows = if (oldRows.isNullOrBlank()) DEFAULT_ROWS.map { it.dropLast(3) } else deserialize(oldRows)
        val tail = rows.takeLast(2)
        val pairs = navigation.chunked(3)
        val joined = pairs.mapIndexed { index, arrows -> (tail.getOrNull(index).orEmpty() + arrows).distinct() }
        // Retain full legacy rows, even if the navigation keys need their own rows.
        return if (joined.all { it.size <= MAX_KEYS_PER_ROW }) rows.dropLast(2) + joined
            else rows + pairs
    }

    fun save(prefs: SharedPreferences, rows: List<List<String>>) {
        prefs.edit { putString(PREF_KEY, serialize(rows)) }
    }

    /** Resolves stored ids to definitions, skipping ids this build does not know. */
    fun resolve(rows: List<List<String>>): List<List<KeyDef>> =
        rows.map { row ->
            row.mapNotNull { value ->
                if (value == GAP) KeyDef(GAP, "", "", Action.Empty)
                else BY_ID[id(value)]?.copy(span = span(value))
            }
        }.filter { it.isNotEmpty() }
}
