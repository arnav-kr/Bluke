package dev.arnv.bluke.ui

/**
 * Rules for the temporary "touchpad layer" over the key area (a phone-sized take on the unified
 * keyboard idea: slide on the keys to summon a touchpad, tap the strip below it to dismiss).
 *
 * Pure logic so timing and thresholds stay unit-testable; the UI layer only feeds measurements.
 */
object KeyboardTouchpadLayerPolicy {
    const val SWIPE_SUMMON_ENABLED_PREFERENCE = "keyboard_swipe_summon_enabled"

    /** Travel (dp) after which a finger counts as sliding instead of tapping a key. */
    const val SWIPE_SLOP_DP = 16f

    /** Total travel (dp) a slide needs before it summons the touchpad layer. */
    const val SWIPE_SUMMON_DISTANCE_DP = 40f

    /** A summon slide must finish inside this window; slower drags stay plain key input. */
    const val SWIPE_MAX_DURATION_MILLIS = 450L

    /** How long a key press waits for the slide decision before it is committed to the host. */
    const val SWIPE_KEY_COMMIT_DELAY_MILLIS = 60L

    /** Idle time after which the layer closes by itself; 0 keeps it open until dismissed. */
    const val IDLE_DISMISS_MILLIS = 6000L

    /** One or two fingers may summon the layer; more are treated as ordinary multi-key input. */
    const val MAX_SUMMON_POINTERS = 2

    fun isSummonGesture(travelDp: Float, durationMillis: Long, pointerCount: Int): Boolean =
        pointerCount in 1..MAX_SUMMON_POINTERS &&
            travelDp >= SWIPE_SUMMON_DISTANCE_DP &&
            durationMillis in 0..SWIPE_MAX_DURATION_MILLIS

    fun isSlide(travelDp: Float): Boolean = travelDp >= SWIPE_SLOP_DP

    fun shouldCommitKey(
        elapsedMillis: Long,
        travelDp: Float,
        delayMillis: Long = SWIPE_KEY_COMMIT_DELAY_MILLIS,
    ): Boolean = travelDp < SWIPE_SLOP_DP && elapsedMillis >= delayMillis

    fun shouldDismissOnIdle(
        idleMillis: Long,
        timeoutMillis: Long = IDLE_DISMISS_MILLIS,
    ): Boolean = timeoutMillis > 0L && idleMillis >= timeoutMillis
}
