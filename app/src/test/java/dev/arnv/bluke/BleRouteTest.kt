package dev.arnv.bluke

import dev.arnv.bluke.bluetooth.BleRoute
import dev.arnv.bluke.bluetooth.queueReleases
import dev.arnv.bluke.bluetooth.neutralReports
import org.junit.Assert.*
import org.junit.Test

class BleRouteTest {
    private fun reports(mask: Int) = (1..4).filterTo(mutableSetOf()) { mask and (1 shl (it - 1)) != 0 }

    @Test fun everySubscriptionTransitionAndSessionBoundary() {
        for (before in 0..15) for (after in 0..15) {
            val old = BleRoute("A", reports(before))
            val next = BleRoute("A", reports(after))
            assertEquals(before and after != before, next.invalidates(old))
            assertTrue(next.copy(host = "B").invalidates(old))
            assertEquals(after != 0, next.ready)
            for (id in 1..6) {
                assertEquals(after and (1 shl (id - 1)) != 0, next.accepts(id, 7, 7, false))
                assertFalse(next.accepts(id, 7, 8, false))
                assertFalse(next.accepts(id, 7, 7, true))
                assertFalse(next.copy(host = null).accepts(id, 7, 7, false))
            }
        }
    }

    @Test fun releaseClearsSaturatedQueueAndPrecedesNextSource() {
        for (mask in 0..15) {
            val enabled = reports(mask)
            val queue = ArrayDeque<Pair<Int, ByteArray>>()
            repeat(96) { queue.addLast(1 + it % 4 to byteArrayOf(127)) }
            repeat(3) { queueReleases(queue, enabled) }
            val neutral = neutralReports()
            assertEquals(enabled.size, queue.size)
            queue.addLast(1 to byteArrayOf(42))
            for (id in enabled) {
                val (actual, bytes) = queue.removeFirst()
                assertEquals(id, actual)
                assertArrayEquals(neutral.getValue(id), bytes)
            }
            assertEquals(42, queue.single().second.single().toInt())
        }
    }

    @Test fun outputAndMotionAloneCannotArmInput() {
        val route = BleRoute("A", setOf(5, 6))
        assertFalse(route.ready)
        assertFalse(route.accepts(6, 1, 1, false))
    }
}
