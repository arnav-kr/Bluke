package dev.arnv.bluke.ui

import kotlin.math.hypot

/**
 * Decides whether a touch on the key area is a key press, a quick tap, or the start of a slide
 * that summons the touchpad layer.
 *
 * Key presses are withheld for [commitDelayMillis] so a fast slide across the keys leaves no stray
 * characters behind: a tap commits press and release together, a hold commits once the delay
 * expires, and a slide never commits at all. A delay of 0 reproduces plain press-on-touch
 * behaviour, which keeps the existing keyboard latency untouched when no summon callback is used.
 */
internal class KeyGestureArbiter(
    private val commitDelayMillis: Long = KeyboardTouchpadLayerPolicy.SWIPE_KEY_COMMIT_DELAY_MILLIS,
    private val swipeSlopDp: Float = KeyboardTouchpadLayerPolicy.SWIPE_SLOP_DP,
    private val summonDistanceDp: Float = KeyboardTouchpadLayerPolicy.SWIPE_SUMMON_DISTANCE_DP,
    private val summonMaxDurationMillis: Long = KeyboardTouchpadLayerPolicy.SWIPE_MAX_DURATION_MILLIS,
) {
    var onKeyPress: (Int) -> Unit = {}
    var onKeyRelease: (Int) -> Unit = {}
    var onSummon: () -> Unit = {}

    private class Pointer(
        val startX: Float,
        val startY: Float,
        val downAt: Long,
        var keys: List<Int>,
        var travelDp: Float = 0f,
        var committed: Boolean = false,
        var cancelled: Boolean = false,
        var consumed: Boolean = false,
    )

    private val pointers = LinkedHashMap<Long, Pointer>()

    fun isTracking(id: Long): Boolean = pointers.containsKey(id)

    fun activePointerCount(): Int = pointers.size

    fun down(id: Long, x: Float, y: Float, keys: List<Int>, now: Long) {
        pointers[id] = Pointer(x, y, now, keys)
    }

    fun move(id: Long, x: Float, y: Float, keys: List<Int>, now: Long) {
        val pointer = pointers[id] ?: return
        if (pointer.consumed) return

        val travel = hypot((x - pointer.startX).toDouble(), (y - pointer.startY).toDouble()).toFloat()
        if (travel > pointer.travelDp) pointer.travelDp = travel

        if (!pointer.committed) {
            if (!pointer.cancelled && pointer.travelDp >= swipeSlopDp) {
                // The finger is sliding: drop the pending keys before the host ever sees them.
                pointer.cancelled = true
                pointer.keys = emptyList()
            }
            if (pointer.cancelled) {
                val elapsed = now - pointer.downAt
                if (pointer.travelDp >= summonDistanceDp && elapsed <= summonMaxDurationMillis &&
                    KeyboardTouchpadLayerPolicy.isSummonGesture(pointer.travelDp, elapsed, pointers.size)
                ) {
                    pointer.consumed = true
                    pointer.keys = emptyList()
                    pointers.values.forEach { it.keys = emptyList(); it.cancelled = true; it.consumed = true }
                    onSummon()
                    return
                }
                if (elapsed > summonMaxDurationMillis) {
                    // Slow drag: not a summon gesture, the keys under the finger count as typed.
                    commit(pointer, keys)
                    return
                }
            } else {
                // Still within tap slop: keys may roll under the finger, keep the pending set fresh.
                pointer.keys = keys
            }
            return
        }

        val released = pointer.keys - keys.toSet()
        val pressed = keys - pointer.keys.toSet()
        released.forEach { onKeyRelease(it) }
        pressed.forEach { onKeyPress(it) }
        pointer.keys = keys
    }

    /** Commits holds whose decision window has expired. Call often (every frame or so). */
    fun tick(now: Long) {
        pointers.values.forEach { pointer ->
            if (!pointer.committed && !pointer.cancelled && !pointer.consumed &&
                now - pointer.downAt >= commitDelayMillis
            ) {
                commit(pointer, pointer.keys)
            }
        }
    }

    fun up(id: Long, now: Long) {
        val pointer = pointers.remove(id) ?: return
        if (pointer.consumed) return
        if (!pointer.committed) {
            // Quick tap: press and release together so nothing stays held on the host.
            if (!pointer.cancelled) {
                pointer.keys.forEach { onKeyPress(it) }
                pointer.keys.forEach { onKeyRelease(it) }
            }
            return
        }
        pointer.keys.forEach { onKeyRelease(it) }
    }

    fun reset() {
        pointers.clear()
    }

    private fun commit(pointer: Pointer, keys: List<Int>) {
        pointer.cancelled = false
        pointer.committed = true
        pointer.keys = keys
        keys.forEach { onKeyPress(it) }
    }
}
