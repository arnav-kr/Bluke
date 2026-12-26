package dev.arnv.bluke.ui

import android.content.SharedPreferences
import dev.arnv.bluke.experimentsEnabled
import dev.arnv.bluke.bluetooth.GAMEPAD_GUIDE_BUTTON_INDEX
import dev.arnv.bluke.bluetooth.GAMEPAD_SHARE_BUTTON_INDEX
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

// Persistent IDs are independent of display order and the receiver's report encoding.
internal const val DECKS = "gamepad.decks.v1"
internal const val ACTIVE_DECK = "gamepad.activeDeck"
internal const val COLS = 12
internal const val ROWS = 6
internal const val LEFT_AXIS = 20
internal const val RIGHT_AXIS = 21
internal const val HAT = 22
internal const val FACE = 23
internal val deckParts = listOf(FACE, LEFT_AXIS, RIGHT_AXIS, HAT) + (0..11) +
    listOf(GAMEPAD_GUIDE_BUTTON_INDEX, GAMEPAD_SHARE_BUTTON_INDEX)

internal fun ConsoleConfig.deckButton(code: Int) = when (code) {
    GAMEPAD_GUIDE_BUTTON_INDEX -> guideButton
    GAMEPAD_SHARE_BUTTON_INDEX -> shareButton
    else -> controls()[code]
}

internal data class DeckPart(val code: Int, val x: Int, val y: Int,
    val span: Int = if (code == FACE) 3 else if (code >= LEFT_AXIS) 2 else 1,
    val turn: Int = 0) {
    val minSpan get() = when (code) { FACE -> 3; LEFT_AXIS, RIGHT_AXIS, HAT -> 2; else -> 1 }
    fun intersects(other: DeckPart) = x < other.x + other.span && other.x < x + span &&
        y < other.y + other.span && other.y < y + span
    val sources get() = when (code) {
        FACE -> 15
        LEFT_AXIS -> 1 shl 10
        RIGHT_AXIS -> 1 shl 11
        HAT -> 1 shl HAT
        else -> 1 shl code
    }
}

internal data class ControllerDeck(val id: String, val name: String, val base: String, val parts: List<DeckPart>) {
    val console get() = CONSOLES.first { it.id == base }
    fun valid(): Boolean {
        if (id.isBlank() || id.length > 64 || name.isBlank() || name.length > 28 ||
            name.any { it.isISOControl() } || CONSOLES.none { it.id == base } || parts.size > 15) return false
        var seen = 0
        for ((i, part) in parts.withIndex()) {
            if (part.code !in deckParts || part.span !in part.minSpan..(part.minSpan + 1) ||
                part.turn !in 0..3 || part.x !in 0..(COLS - part.span) || part.y !in 0..(ROWS - part.span) ||
                seen and part.sources != 0 || (0 until i).any { parts[it].intersects(part) }) return false
            seen = seen or part.sources
        }
        return true
    }

    fun replace(old: Int?, next: DeckPart?): ControllerDeck? {
        val changed = parts.filterNot { it.code == old } + listOfNotNull(next)
        return copy(parts = changed).takeIf { it.valid() }
    }

    fun splitFace(): ControllerDeck {
        val part = parts.first { it.code == FACE }
        val codes = listOf(console.faceTop, console.faceRight, console.faceBottom, console.faceLeft)
        val end = part.span - 1
        val points = listOf(1 to 0, end to 1, 1 to end, 0 to 1)
        return copy(parts = parts.minus(part) + codes.mapIndexed { i, key ->
            val (dx, dy) = points[(i + part.turn) % 4]
            DeckPart(key.mappingId, part.x + dx, part.y + dy)
        })
    }

    fun encode() = JSONObject().put("id", id).put("name", name).put("base", base)
        .put("parts", JSONArray().apply {
            parts.forEach { put(JSONArray(listOf(it.code, it.x, it.y, it.span, it.turn))) }
        })

    companion object {
        fun new(base: String, name: String) = ControllerDeck(java.util.UUID.randomUUID().toString(), name, base,
            listOf(DeckPart(LEFT_AXIS, 0, 1), DeckPart(HAT, 2, 4), DeckPart(RIGHT_AXIS, 7, 4),
                DeckPart(FACE, 9, 1), DeckPart(4, 2, 0), DeckPart(5, 9, 0), DeckPart(6, 0, 0),
                DeckPart(7, 11, 0), DeckPart(8, 4, 1), DeckPart(9, 7, 1)))

        fun decode(json: JSONObject): ControllerDeck {
            val cells = json.getJSONArray("parts")
            require(cells.length() <= 15)
            return ControllerDeck(json.getString("id"), json.getString("name"), json.getString("base"),
                List(cells.length()) { i ->
                    val a = cells.getJSONArray(i)
                    DeckPart(a.getInt(0), a.getInt(1), a.getInt(2), a.getInt(3), a.getInt(4))
                }).also { require(it.valid()) }
        }
    }
}

internal fun SharedPreferences.decks(): List<ControllerDeck> {
    val data = runCatching { JSONArray(getString(DECKS, "[]")) }.getOrNull() ?: return emptyList()
    return (0 until minOf(data.length(), 8)).mapNotNull { i ->
        runCatching { ControllerDeck.decode(data.getJSONObject(i)) }.getOrNull()?.takeIf { it.parts.isNotEmpty() }
    }.distinctBy { it.id }
}

internal fun SharedPreferences.saveDeck(deck: ControllerDeck, remove: Boolean = false): Boolean {
    val saved = decks()
    val index = saved.indexOfFirst { it.id == deck.id }
    val next = saved.toMutableList()
    if (remove) {
        if (index < 0) return false
        next.removeAt(index)
    } else {
        if (!deck.valid() || deck.parts.isEmpty() || saved.any { it.id != deck.id && it.name.equals(deck.name, true) } ||
            CONSOLES.any { it.name.equals(deck.name, true) }) return false
        if (index < 0) next.add(deck) else next[index] = deck
        if (next.size > 8) return false
    }
    edit {
        putString(DECKS, JSONArray().apply { next.forEach { put(it.encode()) } }.toString())
        if (!remove) {
            putString(CONSOLE_PREF, deck.base)
            putString(ACTIVE_DECK, deck.id)
        } else if (getString(ACTIVE_DECK, null) == deck.id) this.remove(ACTIVE_DECK)
    }
    return true
}

internal data class PadLayout(val base: ConsoleConfig, val custom: ControllerDeck? = null) {
    val name get() = custom?.name ?: base.name
    fun select(prefs: SharedPreferences) = prefs.edit {
        putString(CONSOLE_PREF, base.id)
        putString(ACTIVE_DECK, custom?.id)
    }
}

internal fun SharedPreferences.layoutsForPad() = CONSOLES.map { PadLayout(it) } +
    if (experimentsEnabled()) decks().map { PadLayout(it.console, it) } else emptyList()
internal fun SharedPreferences.activePad(layouts: List<PadLayout>): PadLayout {
    val id = getString(ACTIVE_DECK, null)
    return layouts.firstOrNull { id != null && it.custom?.id == id && it.base == console() } ?: PadLayout(console())
}
