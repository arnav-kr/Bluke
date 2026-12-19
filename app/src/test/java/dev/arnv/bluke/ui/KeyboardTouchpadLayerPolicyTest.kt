package dev.arnv.bluke.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTouchpadLayerPolicyTest {
    @Test
    fun summonGestureNeedsDistanceSpeedAndAtMostTwoFingers() {
        assertTrue(KeyboardTouchpadLayerPolicy.isSummonGesture(travelDp = 40f, durationMillis = 200, pointerCount = 1))
        assertTrue(KeyboardTouchpadLayerPolicy.isSummonGesture(travelDp = 55f, durationMillis = 450, pointerCount = 2))
        assertFalse(KeyboardTouchpadLayerPolicy.isSummonGesture(travelDp = 39.9f, durationMillis = 200, pointerCount = 1))
        assertFalse(KeyboardTouchpadLayerPolicy.isSummonGesture(travelDp = 60f, durationMillis = 451, pointerCount = 1))
        assertFalse(KeyboardTouchpadLayerPolicy.isSummonGesture(travelDp = 60f, durationMillis = 200, pointerCount = 3))
    }

    @Test
    fun tapSlopSeparatesTappingFromSliding() {
        assertFalse(KeyboardTouchpadLayerPolicy.isSlide(15.9f))
        assertTrue(KeyboardTouchpadLayerPolicy.isSlide(16f))
    }

    @Test
    fun keysCommitOnlyWhileTheFingerStaysStill() {
        assertTrue(KeyboardTouchpadLayerPolicy.shouldCommitKey(elapsedMillis = 60, travelDp = 4f))
        assertFalse(KeyboardTouchpadLayerPolicy.shouldCommitKey(elapsedMillis = 59, travelDp = 4f))
        assertFalse(KeyboardTouchpadLayerPolicy.shouldCommitKey(elapsedMillis = 200, travelDp = 20f))
    }

    @Test
    fun idleDismissHonoursTimeoutAndZeroDisablesIt() {
        assertFalse(KeyboardTouchpadLayerPolicy.shouldDismissOnIdle(5_999))
        assertTrue(KeyboardTouchpadLayerPolicy.shouldDismissOnIdle(6_000))
        assertFalse(KeyboardTouchpadLayerPolicy.shouldDismissOnIdle(60_000, timeoutMillis = 0))
    }
}
