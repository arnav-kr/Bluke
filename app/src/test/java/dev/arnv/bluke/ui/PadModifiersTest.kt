package dev.arnv.bluke.ui

import org.junit.Test

class PadModifiersTest {
    @Test fun autoHoldWaitsForActionAndReleasesInReverse() {
        val reports = mutableListOf<Pair<Int, Boolean>>()
        val mods = PadModifiers(HeldKeyInput { code, down -> reports.add(code to down) }, ModifierMode.ONCE)
        for (code in listOf(224, 225)) {
            mods.change(code, true)
            mods.change(code, false)
        }
        mods.finish()
        check(reports.isEmpty() && mods.selected(224))
        repeat(12) { mods.begin() }
        mods.finish()
        check(reports.size == 4 && reports.take(2).all { it.second })
        check(reports.drop(2) == reports.take(2).reversed().map { it.first to false })
        check(!mods.selected(224) && !mods.selected(225))
    }

    @Test fun holdAndToggleReleaseOnPause() {
        for (mode in ModifierMode.entries) {
            val reports = mutableListOf<Boolean>()
            val mods = PadModifiers(HeldKeyInput { _, down -> reports.add(down) }, mode)
            mods.change(224, true)
            mods.begin()
            mods.clear()
            mods.change(224, false)
            check(reports == listOf(true, false) && !mods.selected(224))
        }
    }

    @Test fun togglePersistsBetweenClicksWithoutHoldingHostKeys() {
        val reports = mutableListOf<Boolean>()
        val mods = PadModifiers(HeldKeyInput { _, down -> reports.add(down) }, ModifierMode.TOGGLE)
        mods.change(225, true)
        mods.change(225, false)
        repeat(2) { mods.begin(); mods.finish() }
        mods.change(225, true)
        mods.begin()
        check(!mods.selected(225) && reports == listOf(true, false, true, false))
    }
}
