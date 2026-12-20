package dev.arnv.bluke.ui

import dev.arnv.bluke.bluetooth.HidFailure
import dev.arnv.bluke.bluetooth.SessionPhase
import dev.arnv.bluke.bluetooth.SessionSnapshot
import org.junit.Assert.*
import org.junit.Test

class ConnectionHelpPolicyTest {
    @Test fun onlySlowOperationsNeedDelayedHelp() {
        for (phase in listOf(SessionPhase.READY, SessionPhase.CONNECTED, SessionPhase.BLOCKED)) {
            assertNull(connectionGuide(SessionSnapshot(phase), true))
        }
        for ((state, guide) in listOf(
            SessionSnapshot(SessionPhase.STARTING) to ConnectionGuide.STARTING,
            SessionSnapshot(SessionPhase.BUSY, target = "A") to ConnectionGuide.WAITING,
            SessionSnapshot(SessionPhase.BUSY) to ConnectionGuide.CHECK,
            SessionSnapshot(SessionPhase.CHECKING_LINK) to ConnectionGuide.CHECK,
        )) {
            assertNull(connectionGuide(state, false))
            assertEquals(guide, connectionGuide(state, true))
        }
    }

    @Test fun failuresGetImmediateSpecificGuidance() {
        fun failed(reason: HidFailure) = connectionGuide(SessionSnapshot(SessionPhase.FAILED, failure = reason), false)
        assertEquals(ConnectionGuide.REJECTED, failed(HidFailure.CONNECTION_REJECTED))
        assertEquals(ConnectionGuide.DROPPED, failed(HidFailure.LINK_DROPPED))
        assertEquals(ConnectionGuide.SERVICE, connectionGuide(SessionSnapshot(SessionPhase.RECOVER), false))
    }
}
