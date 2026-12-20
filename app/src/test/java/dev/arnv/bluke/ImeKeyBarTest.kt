package dev.arnv.bluke

import dev.arnv.bluke.ui.ImeKeyBar
import dev.arnv.bluke.ui.HeldShortcuts
import dev.arnv.bluke.ui.holdCodes
import dev.arnv.bluke.ui.HostLayouts
import dev.arnv.bluke.ui.KeyboardLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The key bar is user data persisted as a flat string, so the risks are silent loss (a bar that
 * comes back shorter than it went in) and unusable keys reaching the renderer.
 */
class ImeKeyBarTest {
    @Test fun sharedHoldsReleaseOnlyTheLastOwnerAndNeverCrossSessions() {
        val holds = HeldShortcuts()
        val events = mutableListOf<Triple<Long, Int, Boolean>>()
        fun send(epoch: Long, code: Int, down: Boolean): Boolean {
            events.add(Triple(epoch, code, down))
            return code != 99
        }
        val ctrl = checkNotNull(holds.press(1, listOf(224), ::send))
        val chord = checkNotNull(holds.press(1, listOf(224, 227), ::send))
        ctrl()
        assertEquals(listOf(224, 227), holds.keys)
        holds.clear()
        assertEquals(listOf(224, 227, 227, 224), events.map { it.second })
        assertEquals(listOf(true, true, false, false), events.map { it.third })
        val newer = checkNotNull(holds.press(2, listOf(224), ::send))
        chord()
        assertEquals(listOf(224), holds.keys)
        newer()
        assertNull(holds.press(2, listOf(225, 99), ::send))
        assertTrue(holds.keys.isEmpty())
        assertEquals(Triple(2L, 225, false), events.last())
        ImeKeyBar.CATALOG.filterNot { it.action is ImeKeyBar.Action.Special }.forEach {
            assertTrue(it.id, it.action.holdCodes(HostLayouts.DEFAULT).isNotEmpty())
        }
    }

    @Test fun spansAndGapsSurviveRepeatedSavesAndRemainBounded() {
        val original = listOf("esc", "~", "tab", "mod_ctrl")
        val grownLeft = ImeKeyBar.resize(original, 2, 1)
        val restored = ImeKeyBar.deserialize(ImeKeyBar.serialize(listOf(grownLeft))).single()
        assertEquals(original, ImeKeyBar.resize(restored, 1, -1))
        assertEquals(original, ImeKeyBar.resize(original, 3, 1))
        assertEquals(listOf(original, listOf("enter", "~", "~", "~")),
            ImeKeyBar.grid(listOf(original, listOf("enter"))))
        var row = listOf("esc", "~", "~", "tab", "~", "mod_ctrl")
        val random = kotlin.random.Random(490)
        repeat(1024) {
            val index = random.nextInt(row.size)
            row = ImeKeyBar.resize(row, index, if (random.nextBoolean()) 1 else -1)
            val stored = ImeKeyBar.serialize(listOf(row))
            assertEquals(listOf(row), ImeKeyBar.deserialize(stored))
            val resolved = ImeKeyBar.resolve(listOf(row)).single()
            assertEquals(listOf("esc", "tab", "mod_ctrl"), resolved.filter { it.action != ImeKeyBar.Action.Empty }.map { it.id })
            assertEquals(6, resolved.sumOf { it.span })
        }
        assertEquals(listOf(listOf("tab:9", "esc")), ImeKeyBar.deserialize("tab:9,esc:8,enter"))
        assertEquals(listOf(listOf("tab", "esc")), ImeKeyBar.deserialize("tab:-1,tab:2,esc:9999999999999"))
        assertEquals(ImeKeyBar.DEFAULT_ROWS, ImeKeyBar.deserialize("~,~,~"))
    }

    @Test fun legacyArrowEditsAreOrdinarySlotsWithoutLosingFullRows() {
        assertEquals(listOf(7, 7), ImeKeyBar.migrate(null, null).map { it.size })
        val rows = ImeKeyBar.migrate("tab|enter", "home,f2,end,left,down,right")
        assertEquals(listOf("tab", "home", "f2", "end"), rows.first())
        assertEquals(listOf("enter", "left", "down", "right"), rows.last())
        val full = List(6) { (1..10).map { "f$it" } }
        val migrated = ImeKeyBar.migrate(ImeKeyBar.serialize(full), null)
        assertEquals(8, migrated.size)
        assertEquals(migrated, ImeKeyBar.deserialize(ImeKeyBar.serialize(migrated)))
    }

    @Test fun seededLayoutRoundTrips() {
        val random = kotlin.random.Random(7103)
        val ids = ImeKeyBar.CATALOG.map { it.id }
        repeat(1024) { trial ->
            val rows = List(random.nextInt(1, ImeKeyBar.MAX_ROWS + 1)) {
                ids.shuffled(random).take(random.nextInt(1, ImeKeyBar.MAX_KEYS_PER_ROW + 1))
            }
            assertEquals("trial $trial", rows, ImeKeyBar.deserialize(ImeKeyBar.serialize(rows)))
        }
    }

    @Test fun appleCommandsEmitGuiAndReleaseInReverseOrder() {
        val rows = ImeKeyBar.DEFAULT_ROWS + listOf(ImeKeyBar.APPLE_ROW)
        assertEquals(rows, ImeKeyBar.deserialize(ImeKeyBar.serialize(rows)))
        val sent = mutableListOf<Pair<Int, Boolean>>()
        val bridge = dev.arnv.bluke.ui.PhoneKeyboardBridge(
            { dev.arnv.bluke.ui.HostLayouts.DEFAULT },
            { dev.arnv.bluke.ui.UnicodeEntry.UnicodeEntryMode.OFF },
            dev.arnv.bluke.ui.ModifierLatch(), { sent += it },
        )
        for ((id, usage) in mapOf("all" to 4, "copy" to 6, "paste" to 25, "cut" to 27,
            "undo" to 29, "redo" to 29, "save" to 22, "find" to 9, "tab" to 43, "spotlight" to 44)) {
            val action = ImeKeyBar.byId("cmd_$id")!!.action as ImeKeyBar.Action.Combo
            bridge.tapKey(action.keyCode, action.modifiers)
            val chord = if (id == "redo") listOf(227, 225, usage) else listOf(227, usage)
            assertEquals(id, chord.map { it to true } + chord.reversed().map { it to false }, sent)
            sent.clear()
        }
        assertEquals(listOf(224), (ImeKeyBar.byId("paste")!!.action as ImeKeyBar.Action.Combo).modifiers)
    }


    @Test
    fun `round trip preserves row and key order`() {
        val rows = listOf(
            listOf("tab", "esc", "pipe"),
            listOf("home", "end"),
            listOf("f1", "f12", "super")
        )
        assertEquals(rows, ImeKeyBar.deserialize(ImeKeyBar.serialize(rows)))
    }

    @Test
    fun `default rows survive a round trip`() {
        assertEquals(
            ImeKeyBar.DEFAULT_ROWS,
            ImeKeyBar.deserialize(ImeKeyBar.serialize(ImeKeyBar.DEFAULT_ROWS))
        )
    }

    @Test
    fun `every default row key exists in the catalog`() {
        ImeKeyBar.DEFAULT_ROWS.flatten().forEach { id ->
            assertNotNull("default key '$id' is not in the catalog", ImeKeyBar.byId(id))
        }
    }

    @Test
    fun `catalog ids are unique`() {
        val ids = ImeKeyBar.CATALOG.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `catalog labels are non-empty`() {
        assertTrue(ImeKeyBar.CATALOG.all { it.label.isNotBlank() })
    }

    @Test
    fun `unknown ids are dropped but known ones survive`() {
        // A bar written by a newer build must degrade, not reset.
        val parsed = ImeKeyBar.deserialize("tab,not_a_real_key,esc")
        assertEquals(listOf(listOf("tab", "esc")), parsed)
    }

    @Test
    fun `blank and null storage fall back to defaults`() {
        assertEquals(ImeKeyBar.DEFAULT_ROWS, ImeKeyBar.deserialize(null))
        assertEquals(ImeKeyBar.DEFAULT_ROWS, ImeKeyBar.deserialize(""))
        assertEquals(ImeKeyBar.DEFAULT_ROWS, ImeKeyBar.deserialize("   "))
    }

    @Test
    fun `entirely unknown storage falls back to defaults rather than an empty bar`() {
        assertEquals(ImeKeyBar.DEFAULT_ROWS, ImeKeyBar.deserialize("nope,also_nope"))
    }

    @Test
    fun `empty rows are dropped rather than rendering as gaps`() {
        assertEquals(listOf(listOf("tab")), ImeKeyBar.deserialize("tab||"))
        assertEquals(emptyList<List<String>>(), ImeKeyBar.resolve(listOf(emptyList())))
    }

    @Test
    fun `duplicate keys within a row are collapsed`() {
        assertEquals(listOf(listOf("tab", "esc")), ImeKeyBar.deserialize("tab,tab,esc"))
    }

    @Test
    fun `the same key may appear in different rows`() {
        val rows = listOf(listOf("pipe"), listOf("pipe"))
        assertEquals(rows, ImeKeyBar.deserialize(ImeKeyBar.serialize(rows)))
    }

    @Test
    fun `row and key limits are enforced on load`() {
        val tooManyRows = (1..ImeKeyBar.MAX_ROWS + 3).map { listOf("tab") }
        assertEquals(ImeKeyBar.MAX_ROWS, ImeKeyBar.deserialize(ImeKeyBar.serialize(tooManyRows)).size)

        val longRow = listOf(ImeKeyBar.CATALOG.take(ImeKeyBar.MAX_KEYS_PER_ROW + 5).map { it.id })
        assertEquals(
            ImeKeyBar.MAX_KEYS_PER_ROW,
            ImeKeyBar.deserialize(ImeKeyBar.serialize(longRow)).first().size
        )
    }

    @Test
    fun `serialize skips empty rows`() {
        assertEquals("tab,esc", ImeKeyBar.serialize(listOf(listOf("tab", "esc"), emptyList())))
    }

    @Test
    fun `no catalog id contains a delimiter`() {
        // Ids are packed into one string, so a delimiter inside an id would corrupt every bar
        // containing it.
        assertTrue(ImeKeyBar.CATALOG.none { it.id.contains(",") || it.id.contains("|") })
    }

    @Test
    fun `resolve maps ids to definitions in order`() {
        val resolved = ImeKeyBar.resolve(listOf(listOf("esc", "tab")))
        assertEquals(listOf("Esc", "Tab"), resolved.single().map { it.label })
    }

    @Test
    fun `resolve skips ids this build does not know`() {
        val resolved = ImeKeyBar.resolve(listOf(listOf("tab", "from_the_future")))
        assertEquals(listOf("Tab"), resolved.single().map { it.label })
    }

    @Test
    fun `symbol keys are character actions so they follow the host layout`() {
        // A fixed scancode for pipe would be wrong on any non-US layout.
        val pipe = ImeKeyBar.byId("pipe")
        assertTrue(pipe?.action is ImeKeyBar.Action.Char)
        assertEquals('|', (pipe?.action as ImeKeyBar.Action.Char).char)
    }

    @Test
    fun `host navigation keys are the expected combos`() {
        val back = ImeKeyBar.byId("nav_back")?.action as ImeKeyBar.Action.Combo
        assertEquals(listOf(KeyboardLayouts.MOD_LALT), back.modifiers)
        assertEquals(KeyboardLayouts.KEY_LEFT, back.keyCode)
    }

    @Test
    fun `function keys map to distinct scancodes`() {
        val codes = (1..12).mapNotNull { n ->
            (ImeKeyBar.byId("f$n")?.action as? ImeKeyBar.Action.Key)?.keyCode
        }
        assertEquals(12, codes.size)
        assertEquals(12, codes.toSet().size)
        assertEquals(KeyboardLayouts.KEY_F1, codes.first())
        assertEquals(KeyboardLayouts.KEY_F12, codes.last())
    }

    @Test
    fun `unknown id lookup returns null instead of a placeholder`() {
        assertNull(ImeKeyBar.byId("definitely_not_a_key"))
    }

    @Test
    fun `every catalog entry belongs to a listed category`() {
        assertTrue(ImeKeyBar.CATALOG.all { it.category in ImeKeyBar.CATEGORIES })
    }
}
