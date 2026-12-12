package dev.arnv.bluke.ui

/** Multiple touch targets can independently hold the same modifier. */
internal class HeldKeyInput(private val sendKey: (Int, Boolean) -> Unit) {
    private val holds = mutableMapOf<Int, Int>()

    fun update(keyCode: Int, pressed: Boolean) {
        val count = holds[keyCode] ?: 0
        if (pressed) {
            holds[keyCode] = count + 1
            if (count == 0) sendKey(keyCode, true)
        } else if (count > 0) {
            if (count == 1) {
                holds.remove(keyCode)
                sendKey(keyCode, false)
            } else {
                holds[keyCode] = count - 1
            }
        }
    }

    fun releaseAll() {
        val keys = holds.keys.toList().asReversed()
        holds.clear()
        keys.forEach { sendKey(it, false) }
    }
}
