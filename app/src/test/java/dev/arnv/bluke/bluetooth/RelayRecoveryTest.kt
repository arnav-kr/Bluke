package dev.arnv.bluke.bluetooth

import org.junit.Assert.*
import org.junit.Test

class RelayRecoveryTest {
    @Test fun sameReaderMustDropTwiceWithinWindow() {
        val tracker = RelayRecovery<String>()
        repeat(5) { assertFalse(tracker.disconnected("watch", it.toLong())) }
        repeat(8) { tracker.read("host") }
        assertFalse(tracker.disconnected("host", 1_000))
        assertFalse(tracker.disconnected("host", 1_001))
        tracker.read("other")
        assertFalse(tracker.disconnected("other", 20_000))
        tracker.read("host")
        assertTrue(tracker.disconnected("host", 32_000))
        assertTrue(tracker.forget("other"))
        assertFalse(tracker.forget("host"))
        tracker.read("host")
        assertFalse(tracker.disconnected("host", 33_000))
        tracker.read("host")
        assertFalse(tracker.disconnected("host", 153_001))
        tracker.read("host")
        assertTrue(tracker.disconnected("host", 273_001))
        tracker.reset()
        tracker.read("host")
        assertFalse(tracker.disconnected("host", 274_000))
    }

    @Test fun adviceMatchesProgressAndNeverMasksRadioOrPermissionFailure() {
        for (state in RelayStatus.entries + null)
            for (delay in listOf(true, false)) for (retry in listOf(true, false))
                for (loop in listOf(true, false)) {
                    val result = relayAdvice(state, delay, retry, loop)
                    when {
                        state !in listOf(RelayStatus.Advertising, RelayStatus.AwaitingInput) ->
                            assertEquals(RelayAdvice.WAIT, result)
                        loop -> assertEquals(RelayAdvice.FLAPPING, result)
                        !delay -> assertEquals(RelayAdvice.WAIT, result)
                        !retry -> assertEquals(RelayAdvice.RETRY, result)
                        state == RelayStatus.Advertising -> assertEquals(RelayAdvice.RECEIVER, result)
                        else -> assertEquals(RelayAdvice.PHONE, result)
                    }
                }
    }
}
