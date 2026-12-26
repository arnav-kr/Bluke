package dev.arnv.bluke.ui

import org.junit.Test

class LaptopGeometryTest {
    @Test fun noKeyCrossesTheFoldAndAllUsagesRemainReachable() {
        for (geometry in KeyboardGeometry.entries) for (language in KeyboardCharacterLayout.entries) {
            val rows = KeyboardLayouts.getLayout(geometry, language)
            for (layout in listOf(rows, KeyboardLayouts.isoRows(rows, language))) {
                val keys = if (geometry == KeyboardGeometry.CLASSIC_75) laptopRows(layout).flatten() else layout.flatten()
                val span = keys.maxOf { it.x + it.widthRatio }
                val original = layout.flatten().map { it.keyCode }.toSet()
                for (left in listOf(6.5f, 8f, 9.5f)) {
                    val split = splitAtHinge(keys, span, left, 16f - left, 17f)
                    check(split.map { it.keyCode }.containsAll(original)) { "$geometry $language missing usage" }
                    check(split.all { it.widthRatio > 0f && it.heightRatio > 0f && it.x >= -.001f &&
                        it.x + it.widthRatio <= 17.001f && (it.x + it.widthRatio <= left + .001f ||
                        it.x >= left + .999f) }) { "$geometry $language $left" }
                }
            }
        }
    }

    @Test fun classicLaptopHasContiguousModifiersAndAlignedArrows() {
        val rows = laptopRows(KeyboardLayouts.getLayout(KeyboardGeometry.CLASSIC_75))
        val bottom = rows.last()
        check(bottom.zipWithNext().all { (a,b) -> a.x + a.widthRatio == b.x })
        check(bottom.any { it.keyCode == KeyboardLayouts.KEY_FN })
        val up = rows.flatten().single { it.keyCode == KeyboardLayouts.KEY_UP }
        val down = bottom.single { it.keyCode == KeyboardLayouts.KEY_DOWN }
        check(up.x == down.x && kotlin.math.abs(up.y + 1 - down.y) < .001f)
    }
}
