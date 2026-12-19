package dev.arnv.bluke.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Covers the key-area gesture rules behind the touchpad layer: quick taps still type, holds
 * commit after the decision window, and a fast slide summons the touchpad without leaving a
 * stray character behind.
 */
class KeyGestureArbiterTest {
    private val events = mutableListOf<String>()
    private var summons = 0
    private lateinit var arbiter: KeyGestureArbiter

    private val keyA = 0x04
    private val keyB = 0x05

    @Before
    fun setUp() {
        arbiter = KeyGestureArbiter(commitDelayMillis = 60L)
        arbiter.onKeyPress = { events += "press:$it" }
        arbiter.onKeyRelease = { events += "release:$it" }
        arbiter.onSummon = { summons++ }
    }

    @Test
    fun quickTapTypesTheKeyOnRelease() {
        arbiter.down(1, 10f, 10f, listOf(keyA), now = 1_000)
        arbiter.tick(1_000)
        assertEquals(emptyList<String>(), events)
        assertTrue(arbiter.isTracking(1))

        arbiter.up(1, now = 1_040)
        assertEquals(listOf("press:$keyA", "release:$keyA"), events)
        assertEquals(0, summons)
    }

    @Test
    fun holdCommitsAfterTheDecisionWindow() {
        arbiter.down(1, 10f, 10f, listOf(keyA), now = 1_000)
        arbiter.tick(1_059)
        assertEquals(emptyList<String>(), events)

        arbiter.tick(1_060)
        assertEquals(listOf("press:$keyA"), events)

        arbiter.up(1, now = 1_400)
        assertEquals(listOf("press:$keyA", "release:$keyA"), events)
    }

    @Test
    fun zeroDelayKeepsPressOnTouchBehaviour() {
        val immediate = KeyGestureArbiter(commitDelayMillis = 0L)
        immediate.onKeyPress = { events += "press:$it" }
        immediate.onKeyRelease = { events += "release:$it" }

        immediate.down(1, 0f, 0f, listOf(keyA), now = 100)
        immediate.tick(100)
        assertEquals(listOf("press:$keyA"), events)

        immediate.up(1, now = 180)
        assertEquals(listOf("press:$keyA", "release:$keyA"), events)
    }

    @Test
    fun fastSlideSummonsTheLayerWithoutTyping() {
        arbiter.down(1, 0f, 0f, listOf(keyA), now = 1_000)
        arbiter.move(1, 0f, 30f, listOf(keyB), now = 1_020)
        assertEquals(emptyList<String>(), events)

        arbiter.move(1, 0f, 60f, emptyList(), now = 1_040)
        assertEquals(1, summons)
        assertEquals(emptyList<String>(), events)

        arbiter.up(1, now = 1_100)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun slowDragPastTheWindowTypesTheKeysUnderTheFinger() {
        arbiter.down(1, 0f, 0f, listOf(keyA), now = 1_000)
        arbiter.move(1, 0f, 20f, listOf(keyA), now = 1_050)
        assertEquals(emptyList<String>(), events)

        arbiter.move(1, 0f, 50f, listOf(keyB), now = 1_500)
        assertEquals(0, summons)
        assertEquals(listOf("press:$keyB"), events)

        arbiter.up(1, now = 1_560)
        assertEquals(listOf("press:$keyB", "release:$keyB"), events)
    }

    @Test
    fun rollingAcrossKeysWithinSlopReplacesThePendingKey() {
        arbiter.down(1, 10f, 10f, listOf(keyA), now = 1_000)
        arbiter.move(1, 15f, 10f, listOf(keyB), now = 1_020)
        arbiter.up(1, now = 1_050)

        assertEquals(listOf("press:$keyB", "release:$keyB"), events)
    }

    @Test
    fun heldKeyRollsReleasesTheOldKeyAndPressesTheNewOne() {
        arbiter.down(1, 0f, 0f, listOf(keyA), now = 1_000)
        arbiter.tick(1_060)
        arbiter.move(1, 40f, 0f, listOf(keyB), now = 1_100)

        assertEquals(listOf("press:$keyA", "release:$keyA", "press:$keyB"), events)
        arbiter.up(1, now = 1_200)
        assertEquals(listOf("press:$keyA", "release:$keyA", "press:$keyB", "release:$keyB"), events)
    }

    @Test
    fun twoFingerSlideAlsoSummons() {
        arbiter.down(1, 0f, 0f, listOf(keyA), now = 1_000)
        arbiter.down(2, 100f, 0f, listOf(keyB), now = 1_010)
        arbiter.move(1, 0f, 45f, emptyList(), now = 1_050)
        arbiter.move(2, 100f, 45f, emptyList(), now = 1_060)

        assertEquals(1, summons)
        assertEquals(emptyList<String>(), events)
    }
}
