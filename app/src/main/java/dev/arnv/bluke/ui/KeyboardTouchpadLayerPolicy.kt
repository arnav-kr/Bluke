package dev.arnv.bluke.ui

object KeyboardTouchpadLayerPolicy {
    const val SWIPE_SUMMON_ENABLED_PREFERENCE = "keyboard_swipe_summon_enabled"

    const val SWIPE_SLOP_DP = 16f

    const val SWIPE_SUMMON_DISTANCE_DP = 40f

    const val SWIPE_MAX_DURATION_MILLIS = 450L

    const val SWIPE_KEY_COMMIT_DELAY_MILLIS = 60L

    const val IDLE_DISMISS_MILLIS = 6000L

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
