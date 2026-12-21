package dev.arnv.bluke.ui

/** Physical sources stay independent until the report is built, even for overlapping chords. */
internal class GamepadBindings(read: (Int) -> Int) {
    private val outputs = IntArray(COUNT) { source ->
        read(source).takeIf { it in 1..MASK } ?: (1 shl source)
    }

    operator fun get(source: Int) = outputs[source]

    fun report(held: Int): Int {
        var remaining = held and MASK
        var result = held and MASK.inv()
        while (remaining != 0) {
            result = result or outputs[remaining.countTrailingZeroBits()]
            remaining = remaining and (remaining - 1)
        }
        return result
    }

    companion object {
        const val PREFIX = "controller.output."
        const val COUNT = 12
        private const val MASK = (1 shl COUNT) - 1
        fun load(prefs: android.content.SharedPreferences) =
            GamepadBindings { prefs.getInt(PREFIX + it, 0) }
    }
}
