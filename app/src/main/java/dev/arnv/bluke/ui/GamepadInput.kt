package dev.arnv.bluke.ui

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

internal data class FaceButtonCenter(
    val mappingId: Int,
    val x: Float,
    val y: Float,
)

/**
 * Returns the single nearest face button under a pointer, or null when the
 * pointer is outside [maxDistance] of every button.
 *
 * Face-button caps are 48 dp and overlap slightly. Picking only the nearest
 * button keeps one thumb from emitting an unintended two-button combination.
 */
internal fun nearestFaceButton(
    x: Float,
    y: Float,
    centers: List<FaceButtonCenter>,
    maxDistance: Float,
): Int? {
    var nearest: FaceButtonCenter? = null
    var nearestDistance = Float.MAX_VALUE
    for (center in centers) {
        val dx = x - center.x
        val dy = y - center.y
        val distance = sqrt(dx * dx + dy * dy)
        if (distance < nearestDistance) {
            nearestDistance = distance
            nearest = center
        }
    }
    return nearest?.mappingId?.takeIf { nearestDistance <= maxDistance }
}

internal fun determineDpadBit(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
): Int {
    val minimumDimension = min(width, height)
    val dx = x - width / 2f
    val dy = y - height / 2f
    if (sqrt(dx * dx + dy * dy) < minimumDimension * 0.08f) return 0

    val cardinalHalfWidth = minimumDimension * 0.15f
    val horizontal = when {
        dx < -cardinalHalfWidth -> 4
        dx > cardinalHalfWidth -> 8
        else -> 0
    }
    val vertical = when {
        dy < -cardinalHalfWidth -> 1
        dy > cardinalHalfWidth -> 2
        else -> 0
    }

    if (horizontal != 0 && vertical != 0) return horizontal or vertical
    if (horizontal != 0) return horizontal
    if (vertical != 0) return vertical

    return if (abs(dx) > abs(dy)) {
        if (dx > 0) 8 else 4
    } else {
        if (dy > 0) 2 else 1
    }
}
