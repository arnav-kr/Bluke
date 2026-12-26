package dev.arnv.bluke.ui

const val KEYBOARD_CHARACTER_LAYOUT_PREFERENCE = "keyboard_character_layout"

enum class KeyboardCharacterLayout(
    val preferenceValue: String,
    val displayName: String,
    val hostLayoutName: String,
) {
    US_QWERTY("us_qwerty", "QWERTY", "English (US)"),
    FRENCH_AZERTY("fr_azerty", "AZERTY", "French"),
    GERMAN_QWERTZ("de_qwertz", "QWERTZ", "German"),
    DVORAK("dvorak", "Dvorak", "Dvorak"),
    COLEMAK("colemak", "Colemak", "Colemak"),
    RUSSIAN_JCUKEN("ru_jcuken", "ЙЦУКЕН", "Russian"),
    UK("uk", "UK", "English (UK)"),
    ITALIAN("it", "Italiano", "Italian"),
    SPANISH("es", "Español", "Spanish (Spain)"),
    SWEDISH("se", "SV / FI", "Swedish / Finnish"),
    NORWEGIAN("no", "Norsk", "Norwegian"),
    DANISH("dk", "Dansk", "Danish"),
    HUNGARIAN("hu", "Magyar", "Hungarian"),
    PORTUGUESE("pt", "PT", "Portuguese (Portugal)"),
    JAPANESE("jp", "日本語", "Japanese (JIS, Romaji)"),
    INSCRIPT("hi", "हिन्दी", "Devanagari InScript");

    companion object {
        fun fromPreference(value: String?): KeyboardCharacterLayout =
            entries.firstOrNull { it.preferenceValue == value } ?: US_QWERTY
    }

    fun next(): KeyboardCharacterLayout = entries[(ordinal + 1) % entries.size]
}

private data class KeyLegend(
    val normal: String,
    val shifted: String = "",
)

internal fun List<List<KeyLayoutInfo>>.withCharacterLayout(
    characterLayout: KeyboardCharacterLayout,
): List<List<KeyLayoutInfo>> {
    val overrides = characterLayout.legendOverrides()
    if (overrides.isEmpty()) return this

    return map { row ->
        row.map { key ->
            overrides[key.physicalKeyCode]?.let { legend ->
                key.copy(
                    legend = legend.normal,
                    shiftedLegend = legend.shifted,
                    keyCode = key.physicalKeyCode,
                )
            } ?: key
        }
    }
}

private fun KeyboardCharacterLayout.legendOverrides(): Map<Int, KeyLegend> = when (this) {
    KeyboardCharacterLayout.US_QWERTY -> emptyMap()
    KeyboardCharacterLayout.UK, KeyboardCharacterLayout.ITALIAN, KeyboardCharacterLayout.SPANISH,
    KeyboardCharacterLayout.SWEDISH, KeyboardCharacterLayout.NORWEGIAN,
    KeyboardCharacterLayout.DANISH, KeyboardCharacterLayout.HUNGARIAN -> hostLegends(preferenceValue)
    KeyboardCharacterLayout.PORTUGUESE -> rowLegends(
        "1 2 3 4 5 6 7 8 9 0 - = [ ] BS ; ' GR , . /",
        "1 2 3 4 5 6 7 8 9 0 ' « + ´ ~ Ç º \\ , . -",
        "! \" # $ % & / ( ) = ? » * ` ^ · ª | ; : _",
    )
    // Shared keys only. Dedicated conversion keys require a separate JIS geometry.
    KeyboardCharacterLayout.JAPANESE -> rowLegends(
        "2 6 7 8 9 0 - = [ ] BS ; ' GR",
        "2 6 7 8 9 0 - ^ @ [ ] ; : 半角",
        "\" & ' ( ) · = ~ ` { } + * 全角",
    )
    KeyboardCharacterLayout.INSCRIPT -> rowLegends(
        "1 2 3 4 5 6 7 8 9 0 - = Q W E R T Y U I O P [ ] BS A S D F G H J K L ; ' GR Z X C V B N M , . /",
        "1 2 3 4 5 6 7 8 9 0 - ृ ौ ै ा ी ू ब ह ग द ज ड ़ ॉ ो े ् ि ु प र क त च ट ॊ ॆ ं म न व ल स , . य",
        "ऍ ॅ ्र र् ज्ञ त्र क्ष श्र ( ) ः ऋ औ ऐ आ ई ऊ भ ङ घ ध झ ढ ञ ऑ ओ ए अ इ उ फ ऱ ख थ छ ठ ऒ ऎ ँ ण ऩ ऴ ळ श ष । य़",
    )
    KeyboardCharacterLayout.GERMAN_QWERTZ -> hostLegends("de") + mapOf(
        KeyboardLayouts.KEY_GRAVE to KeyLegend("^", "°"),
        KeyboardLayouts.KEY_EQUAL to KeyLegend("´", "`"),
    )
    KeyboardCharacterLayout.FRENCH_AZERTY -> hostLegends("fr") + mapOf(
        KeyboardLayouts.KEY_LBRACKET to KeyLegend("^", "¨"),
    )
    KeyboardCharacterLayout.DVORAK -> legendMap(
        KeyboardLayouts.KEY_MINUS to "[", KeyboardLayouts.KEY_EQUAL to "]",
        KeyboardLayouts.KEY_Q to "'", KeyboardLayouts.KEY_W to ",",
        KeyboardLayouts.KEY_E to ".", KeyboardLayouts.KEY_R to "P",
        KeyboardLayouts.KEY_T to "Y", KeyboardLayouts.KEY_Y to "F",
        KeyboardLayouts.KEY_U to "G", KeyboardLayouts.KEY_I to "C",
        KeyboardLayouts.KEY_O to "R", KeyboardLayouts.KEY_P to "L",
        KeyboardLayouts.KEY_LBRACKET to "/", KeyboardLayouts.KEY_RBRACKET to "=",
        KeyboardLayouts.KEY_A to "A", KeyboardLayouts.KEY_S to "O",
        KeyboardLayouts.KEY_D to "E", KeyboardLayouts.KEY_F to "U",
        KeyboardLayouts.KEY_G to "I", KeyboardLayouts.KEY_H to "D",
        KeyboardLayouts.KEY_J to "H", KeyboardLayouts.KEY_K to "T",
        KeyboardLayouts.KEY_L to "N", KeyboardLayouts.KEY_SEMICOLON to "S",
        KeyboardLayouts.KEY_APOSTROPHE to "-", KeyboardLayouts.KEY_Z to ";",
        KeyboardLayouts.KEY_X to "Q", KeyboardLayouts.KEY_C to "J",
        KeyboardLayouts.KEY_V to "K", KeyboardLayouts.KEY_B to "X",
        KeyboardLayouts.KEY_N to "B", KeyboardLayouts.KEY_M to "M",
        KeyboardLayouts.KEY_COMMA to "W", KeyboardLayouts.KEY_PERIOD to "V",
        KeyboardLayouts.KEY_SLASH to "Z",
    )
    KeyboardCharacterLayout.COLEMAK -> legendMap(
        KeyboardLayouts.KEY_E to "F", KeyboardLayouts.KEY_R to "P",
        KeyboardLayouts.KEY_T to "G", KeyboardLayouts.KEY_Y to "J",
        KeyboardLayouts.KEY_U to "L", KeyboardLayouts.KEY_I to "U",
        KeyboardLayouts.KEY_O to "Y", KeyboardLayouts.KEY_P to ";",
        KeyboardLayouts.KEY_S to "R", KeyboardLayouts.KEY_D to "S",
        KeyboardLayouts.KEY_F to "T", KeyboardLayouts.KEY_G to "D",
        KeyboardLayouts.KEY_J to "N", KeyboardLayouts.KEY_K to "E",
        KeyboardLayouts.KEY_L to "I", KeyboardLayouts.KEY_SEMICOLON to "O",
        KeyboardLayouts.KEY_N to "K",
    )
    KeyboardCharacterLayout.RUSSIAN_JCUKEN -> mapOf(
        physicalLegend(KeyboardLayouts.KEY_GRAVE, "Ё"),
        physicalLegend(KeyboardLayouts.KEY_1, "1", "!"),
        physicalLegend(KeyboardLayouts.KEY_2, "2", "\""),
        physicalLegend(KeyboardLayouts.KEY_3, "3", "№"),
        physicalLegend(KeyboardLayouts.KEY_4, "4", ";"),
        physicalLegend(KeyboardLayouts.KEY_5, "5", "%"),
        physicalLegend(KeyboardLayouts.KEY_6, "6", ":"),
        physicalLegend(KeyboardLayouts.KEY_7, "7", "?"),
        physicalLegend(KeyboardLayouts.KEY_8, "8", "*"),
        physicalLegend(KeyboardLayouts.KEY_9, "9", "("),
        physicalLegend(KeyboardLayouts.KEY_0, "0", ")"),
        physicalLegend(KeyboardLayouts.KEY_MINUS, "-", "_"),
        physicalLegend(KeyboardLayouts.KEY_EQUAL, "=", "+"),
        physicalLegend(KeyboardLayouts.KEY_Q, "Й"),
        physicalLegend(KeyboardLayouts.KEY_W, "Ц"),
        physicalLegend(KeyboardLayouts.KEY_E, "У"),
        physicalLegend(KeyboardLayouts.KEY_R, "К"),
        physicalLegend(KeyboardLayouts.KEY_T, "Е"),
        physicalLegend(KeyboardLayouts.KEY_Y, "Н"),
        physicalLegend(KeyboardLayouts.KEY_U, "Г"),
        physicalLegend(KeyboardLayouts.KEY_I, "Ш"),
        physicalLegend(KeyboardLayouts.KEY_O, "Щ"),
        physicalLegend(KeyboardLayouts.KEY_P, "З"),
        physicalLegend(KeyboardLayouts.KEY_LBRACKET, "Х"),
        physicalLegend(KeyboardLayouts.KEY_RBRACKET, "Ъ"),
        physicalLegend(KeyboardLayouts.KEY_A, "Ф"),
        physicalLegend(KeyboardLayouts.KEY_S, "Ы"),
        physicalLegend(KeyboardLayouts.KEY_D, "В"),
        physicalLegend(KeyboardLayouts.KEY_F, "А"),
        physicalLegend(KeyboardLayouts.KEY_G, "П"),
        physicalLegend(KeyboardLayouts.KEY_H, "Р"),
        physicalLegend(KeyboardLayouts.KEY_J, "О"),
        physicalLegend(KeyboardLayouts.KEY_K, "Л"),
        physicalLegend(KeyboardLayouts.KEY_L, "Д"),
        physicalLegend(KeyboardLayouts.KEY_SEMICOLON, "Ж"),
        physicalLegend(KeyboardLayouts.KEY_APOSTROPHE, "Э"),
        physicalLegend(KeyboardLayouts.KEY_Z, "Я"),
        physicalLegend(KeyboardLayouts.KEY_X, "Ч"),
        physicalLegend(KeyboardLayouts.KEY_C, "С"),
        physicalLegend(KeyboardLayouts.KEY_V, "М"),
        physicalLegend(KeyboardLayouts.KEY_B, "И"),
        physicalLegend(KeyboardLayouts.KEY_N, "Т"),
        physicalLegend(KeyboardLayouts.KEY_M, "Ь"),
        physicalLegend(KeyboardLayouts.KEY_COMMA, "Б"),
        physicalLegend(KeyboardLayouts.KEY_PERIOD, "Ю"),
        physicalLegend(KeyboardLayouts.KEY_SLASH, ".", ","),
    )
}

private fun physicalLegend(
    keyCode: Int,
    normal: String,
    shifted: String = "",
): Pair<Int, KeyLegend> = keyCode to KeyLegend(normal, shifted)

private fun legendMap(vararg entries: Pair<Int, String>): Map<Int, KeyLegend> =
    entries.associate { (keyCode, legend) ->
        val shifted = when (legend) {
            "'" -> "\""
            "," -> "<"
            "." -> ">"
            ";" -> ":"
            "/" -> "?"
            "=" -> "+"
            "-" -> "_"
            "[" -> "{"
            "]" -> "}"
            else -> ""
        }
        keyCode to KeyLegend(legend, shifted)
    }

// The host applies its layout to HID positions. Do not translate the legend back
// to a US usage or the receiving keyboard will remap the character a second time.
private fun hostLegends(id: String): Map<Int, KeyLegend> {
    val direct = HostLayouts.byId(id).direct.entries
        .filter { (letter, stroke) -> !stroke.altGr && !letter.isWhitespace() && !letter.isISOControl() }
        .associate { (letter, stroke) -> stroke to letter }
    return buildMap {
        for ((stroke, normal) in direct) {
            if (stroke.shift) continue
            val shifted = direct[stroke.copy(shift = true)]
            val alphabetic = normal.isLetter() && shifted == normal.uppercaseChar()
            put(stroke.keyCode, if (alphabetic) KeyLegend(normal.uppercase())
                else KeyLegend(normal.toString(), shifted?.toString().orEmpty()))
        }
    }
}

// US reference positions map to USB usages independently of the displayed script.
private fun rowLegends(positions: String, normal: String, shifted: String): Map<Int, KeyLegend> {
    val keys = positions.split(" ")
    val base = normal.split(" ")
    val upper = shifted.split(" ")
    require(keys.size == base.size && base.size == upper.size)
    val punctuation = listOf("-", "=", "[", "]", "BS", "ISO", ";", "'", "GR", ",", ".", "/")
    return keys.indices.associate { index ->
        val position = keys[index]
        val usage = when (position) {
            "BS", "GR" -> KeyboardLayouts.KEY_MINUS + punctuation.indexOf(position)
            else -> when (val c = position.single()) {
                in 'A'..'Z' -> KeyboardLayouts.KEY_A + (c - 'A')
                in '1'..'9' -> KeyboardLayouts.KEY_1 + (c - '1')
                '0' -> KeyboardLayouts.KEY_0
                else -> KeyboardLayouts.KEY_MINUS + punctuation.indexOf(position).also { require(it >= 0) }
            }
        }
        usage to KeyLegend(base[index], upper[index].removePrefix("·"))
    }
}
