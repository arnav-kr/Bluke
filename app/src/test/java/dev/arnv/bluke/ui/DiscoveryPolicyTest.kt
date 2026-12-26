package dev.arnv.bluke.ui

import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.*
import org.junit.Assert.*
import org.junit.Test

class DiscoveryPolicyTest {
    @Test fun filterNeverDuplicatesDevicesOrHidesTheActiveRowInACount() {
        for (mask in 0..31) for (reveal in listOf(false, true)) for (active in -1..4) {
            val hosts = visibleHosts(listOf(0, 1, 1), listOf(1, 2, 3, 4, 2), active.toString(),
                reveal, { it.toString() }, { mask and (1 shl it) != 0 })
            val shown = hosts.paired + hosts.nearby
            val filtered = (0..4).count { it != active && mask and (1 shl it) == 0 }
            assertEquals(if (reveal) filtered else 0, hosts.revealed)
            assertEquals((0..4).filter { it != active && (reveal || mask and (1 shl it) != 0) }, shown)
            assertEquals(if (active == -1) 5 else 4, shown.size + hosts.hidden)
        }
    }

    @Test fun discoveryIsSubordinateToSessionAndAccess() {
        val devices = HostList(emptyList<Int>(), emptyList(), 0)
        for (phase in SessionPhase.entries) for (scan in ScanProgress.entries) {
            val hint = pairingHint(phase, scan, devices)
            if (phase !in listOf(SessionPhase.READY, SessionPhase.FAILED)) assertNull(hint)
            else if (scan == ScanProgress.COMPLETE) assertEquals(PairingHint.EMPTY, hint)
            else if (scan == ScanProgress.ERROR) assertEquals(PairingHint.ERROR, hint)
            for (search in PairingHint.entries) {
                val session = SessionSnapshot(phase)
                assertEquals(Fix.PERMISSION, diagnose(BluetoothState.ReadyDisconnected, session, false, HostSystem.OTHER, search = search).action)
                assertEquals(Fix.RADIO, diagnose(BluetoothState.BluetoothOff, session, true, HostSystem.OTHER, search = search).action)
            }
        }
    }

    @Test fun newAndReturningUsersGetDifferentSteps() {
        val empty = HostList(emptyList<Int>(), emptyList(), 0)
        assertEquals(PairingHint.FIRST, pairingHint(SessionPhase.READY, ScanProgress.IDLE, empty))
        assertNull(pairingHint(SessionPhase.READY, ScanProgress.IDLE, empty.copy(paired = listOf(1))))
        assertEquals(PairingHint.FILTERED, pairingHint(SessionPhase.READY, ScanProgress.COMPLETE, empty.copy(hidden = 2)))
        assertEquals(PairingHint.FOUND, pairingHint(SessionPhase.READY, ScanProgress.COMPLETE, empty.copy(nearby = listOf(1))))
        for (system in HostSystem.entries) {
            val plan = diagnose(BluetoothState.ReadyDisconnected, SessionSnapshot(SessionPhase.READY), true, system, search = PairingHint.FILTERED)
            assertEquals(R.string.pair_filtered, plan.steps.first())
            assertTrue(system.tip in plan.steps)
            assertFalse(R.string.apple_repair in plan.steps)
        }
    }

    @Test fun aPreviousResultCannotMaskANewFailure() {
        val found = HostList(emptyList<Int>(), listOf(1), 0)
        assertNull(pairingHint(SessionPhase.FAILED, ScanProgress.IDLE, found))
        assertEquals(PairingHint.SEARCH, pairingHint(SessionPhase.FAILED, ScanProgress.SEARCHING, found, PairingHint.VISIBLE))
        assertEquals(PairingHint.FOUND, pairingHint(SessionPhase.READY, ScanProgress.COMPLETE, found, PairingHint.VISIBLE))
        assertEquals(PairingHint.VISIBLE, pairingHint(SessionPhase.READY, ScanProgress.COMPLETE, found.copy(nearby = emptyList()), PairingHint.VISIBLE))
    }

    @Test fun actualVisibilityOutlastsTheEstimateUntilAndroidStopsIt() {
        for (now in listOf(0L, 119999L, 120000L, 199000L)) {
            assertTrue(visibilityRemaining(120000, now) >= 0)
            assertEquals(PairingHint.VISIBLE, visibilityHint(true, false))
            assertEquals(PairingHint.EXPIRED, visibilityHint(false, false))
            for (visible in listOf(false, true)) assertEquals(PairingHint.BONDED, visibilityHint(visible, true))
        }
    }

    @Test fun countdownUsesElapsedTimeAndNeverGoesNegative() {
        assertEquals(120, visibilityRemaining(120000, 0))
        assertEquals(1, visibilityRemaining(120000, 119999))
        assertEquals(0, visibilityRemaining(120000, 120000))
        assertEquals(0, visibilityRemaining(120000, 220000))
    }
}
