package dev.arnv.bluke.ui

/** How far the pointer should glide, in finger pixels, since the previous [TouchpadEdgeMotion.step]. */
internal data class EdgeDelta(val dx: Float, val dy: Float)

/**
 * "Edge motion", as on laptop touchpads: push a finger into the edge of the pad and keep it there,
 * and the pointer keeps gliding that way. One stroke can then cross a screen far bigger than the
 * pad, and a drag can carry a window across it without letting go.
 *
 * This class only decides *when* and *which way* to glide, from finger positions and timestamps.
 * It does no timing of its own: the caller feeds it every finger sample ([onPointer]) and, while
 * [isArmed], calls [step] on a timer, because a finger resting still sends no touch events.
 *
 * To avoid gliding when it is not wanted, each axis only arms when the finger has actually
 * *pushed toward* the edge by [armTravelPx] while inside the edge strip. A finger that merely
 * rests in the strip (the click area at the bottom of the pad, say) never arms it, and pulling
 * back from the edge by the same distance disarms it. Even once armed, nothing moves until the
 * finger has stayed [startDelayMillis] longer, so a quick flick into the edge does not run away.
 */
internal class TouchpadEdgeMotion(
    private val zonePx: Float,
    private val armTravelPx: Float,
    private val speedPxPerSecond: Float,
    private val startDelayMillis: Long = START_DELAY_MILLIS,
) {
    companion object {
        /** Width of the strip along each edge in which pushing toward the edge arms the glide. */
        const val ZONE_DP = 24f

        /** How far the finger must push toward the edge, inside the strip, to arm the glide. */
        const val ARM_TRAVEL_DP = 4f

        /** Glide speed, as if the finger were sliding at this speed toward the edge. */
        const val SPEED_DP_PER_SECOND = 320f

        /** How long an armed finger must stay before the pointer starts to glide. */
        const val START_DELAY_MILLIS = 150L

        /** Pause between glide steps (about 60 per second). */
        const val TICK_MILLIS = 16L

        private const val NOT_ARMED = -1L
    }

    /** One axis. Edge is -1 near the low side (left / top), +1 near the high side, 0 between. */
    private class Axis {
        var edge = 0
        var push = 0f
        var armedAtMillis = NOT_ARMED

        val isArmed get() = armedAtMillis != NOT_ARMED

        fun clear() {
            edge = 0
            push = 0f
            armedAtMillis = NOT_ARMED
        }
    }

    private val horizontal = Axis()
    private val vertical = Axis()
    private var hasLast = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastStepMillis = 0L

    /** True while the pointer is, or is about to be, gliding on at least one axis. */
    val isArmed: Boolean get() = horizontal.isArmed || vertical.isArmed

    /**
     * Forget everything. Call when the finger lifts, a second finger lands, or the gesture is
     * cancelled. The next [onPointer] only records where the finger is, so a position left over
     * from before cannot look like a push toward the edge.
     */
    fun reset() {
        horizontal.clear()
        vertical.clear()
        hasLast = false
    }

    /** Feed one sample of the single finger on a pad of [width] x [height] pixels. */
    fun onPointer(x: Float, y: Float, width: Float, height: Float, timeMillis: Long) {
        if (!hasLast) {
            hasLast = true
            lastX = x
            lastY = y
            lastStepMillis = timeMillis
            return
        }
        horizontal.update(x, lastX, width, timeMillis)
        vertical.update(y, lastY, height, timeMillis)
        lastX = x
        lastY = y
    }

    /** How far to glide since the previous step. Zero on any axis that is not gliding yet. */
    fun step(nowMillis: Long): EdgeDelta {
        val from = lastStepMillis
        lastStepMillis = nowMillis
        return EdgeDelta(horizontal.drift(from, nowMillis), vertical.drift(from, nowMillis))
    }

    private fun Axis.drift(fromMillis: Long, nowMillis: Long): Float {
        if (!isArmed) return 0f
        val glideFrom = maxOf(fromMillis, armedAtMillis + startDelayMillis)
        val elapsed = nowMillis - glideFrom
        return if (elapsed > 0) edge * speedPxPerSecond * elapsed / 1000f else 0f
    }

    private fun Axis.update(position: Float, previous: Float, size: Float, timeMillis: Long) {
        // The strip can never take up more than a third of the pad from each side. Positions
        // outside the pad (a finger dragged past its border) count as inside the strip.
        val zone = minOf(zonePx, size / 3f)
        val nowEdge = when {
            position < zone -> -1
            position > size - zone -> 1
            else -> 0
        }
        if (nowEdge != edge) {
            // Entered a strip, left it, or crossed to the other side: start over.
            clear()
            edge = nowEdge
        }
        if (edge == 0) return

        push = (push + (position - previous) * edge).coerceIn(0f, armTravelPx)
        if (push >= armTravelPx) {
            if (!isArmed) armedAtMillis = timeMillis
        } else if (push <= 0f) {
            armedAtMillis = NOT_ARMED
        }
    }
}
