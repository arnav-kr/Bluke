package dev.arnv.bluke.ui

import dev.arnv.bluke.bluetooth.HidFailure
import dev.arnv.bluke.bluetooth.SessionPhase
import dev.arnv.bluke.bluetooth.SessionSnapshot
import org.junit.Assert.*
import org.junit.Test

class ConnectionHelpPolicyTest {
    @Test fun onlyAnActiveBondRequestForTheCurrentTargetMentionsCodes() {
        for (request in listOf(null, "old", "A")) {
            val state = HomeUiState(bluetoothState = dev.arnv.bluke.bluetooth.BluetoothState.ReadyDisconnected,
                registered = true, pending = true, connectionTargetAddress = "A", pairingTarget = request)
            val session = state.session()
            val detail = if (request == "A") dev.arnv.bluke.R.string.ui_waiting_pair_detail
                else dev.arnv.bluke.R.string.assist_reconnecting
            assertEquals(detail, session.waitDetail)
            assertEquals(detail, connectionGuide(session, true)!!.detail)
            for (system in HostSystem.entries)
                assertEquals(detail, diagnose(state.bluetoothState, session, true, system).steps.first())
        }
    }

    @Test fun relayHistoryOutranksOldSearchButNeverRadioOrPermissions() {
        val failed = SessionSnapshot(SessionPhase.FAILED, failedHost = "A",
            recovery = dev.arnv.bluke.bluetooth.LinkRecovery.AFTER_RELAY)
        for (system in HostSystem.entries) {
            val ready = dev.arnv.bluke.bluetooth.BluetoothState.ReadyDisconnected
            val plan = diagnose(ready, failed, true, system, search = PairingHint.VISIBLE)
            assertEquals(dev.arnv.bluke.R.string.relay_reconnect, plan.steps.first())
            assertEquals(Fix.PERMISSION, diagnose(ready, failed, false, system).action)
            assertEquals(Fix.RADIO, diagnose(dev.arnv.bluke.bluetooth.BluetoothState.BluetoothOff,
                failed, true, system).action)
        }
    }

    @Test fun recoveryTracksTheFailedReceiverAndLetsRadioOrAccessTakePriority() {
        val service = dev.arnv.bluke.bluetooth.BluetoothState.ReadyDisconnected
        for (cause in dev.arnv.bluke.bluetooth.LinkRecovery.entries) {
            val session = SessionSnapshot(SessionPhase.FAILED, failure = HidFailure.CONNECTION_REJECTED,
                failedHost = "A", recovery = cause)
            for (host in HostSystem.entries) {
                val plan = diagnose(service, session, true, host, search = PairingHint.FILTERED)
                assertEquals(connectionGuide(session, false)!!.detail, plan.steps.first())
                assertEquals(Fix.PERMISSION, diagnose(service, session, false, host).action)
                assertEquals(Fix.RADIO, diagnose(dev.arnv.bluke.bluetooth.BluetoothState.BluetoothOff,
                    session, true, host).action)
            }
        }
    }

    @Test fun appleStepsDependOnTheActualBondAndRadio() {
        val link = SessionSnapshot(SessionPhase.CONNECTED, host = "A")
        val connected = dev.arnv.bluke.bluetooth.BluetoothState.Connected("A")
        val repair = dev.arnv.bluke.R.string.apple_repair
        val suggest = dev.arnv.bluke.R.string.apple_try
        val mobile = diagnose(connected, link, true, HostSystem.IOS).steps
        assertEquals(dev.arnv.bluke.R.string.assist_mobile_keys, mobile.first())
        assertTrue(suggest in mobile)
        assertEquals(dev.arnv.bluke.R.string.assist_mac_keys, diagnose(connected, link, true, HostSystem.MAC).steps.first())
        assertFalse(suggest in diagnose(connected, link, true, HostSystem.MAC).steps)
        val compatible = diagnose(connected, link, true, HostSystem.IOS, apple = true).steps
        assertTrue(dev.arnv.bluke.R.string.assist_apple_limits in compatible)
        assertFalse(repair in compatible)
        assertFalse(repair in diagnose(connected, link, true, HostSystem.IOS, true, true).steps)
        assertTrue(dev.arnv.bluke.R.string.assist_reports in diagnose(connected, link, true, HostSystem.WINDOWS, profileChanged = true).steps)
        val off = diagnose(dev.arnv.bluke.bluetooth.BluetoothState.BluetoothOff,
            SessionSnapshot(SessionPhase.BLOCKED), true, HostSystem.IOS, apple = true, profileChanged = true)
        assertEquals(Fix.RADIO, off.action)
        assertFalse(repair in off.steps)
    }

    @Test fun freshPairingGuidanceDoesNotRepeatUnpairInstructionsOrOverrideRadioFailure() {
        val connected = SessionSnapshot(SessionPhase.CONNECTED, host = "A")
        for (system in HostSystem.entries) {
            val plan = diagnose(dev.arnv.bluke.bluetooth.BluetoothState.Connected("A"), connected, true, system, true)
            assertTrue(dev.arnv.bluke.R.string.pairing_verified in plan.steps)
            assertFalse(dev.arnv.bluke.R.string.assist_repair in plan.steps)
            val blocked = diagnose(dev.arnv.bluke.bluetooth.BluetoothState.BluetoothOff,
                SessionSnapshot(SessionPhase.BLOCKED), true, system, true)
            assertEquals(Fix.RADIO, blocked.action)
            assertFalse(dev.arnv.bluke.R.string.pairing_verified in blocked.steps)
        }
    }

    @Test fun registrationContentionUsesTheSameGuidanceEverywhere() {
        for (failure in HidFailure.entries) {
            val session = SessionSnapshot(SessionPhase.RECOVER, failure = failure)
            val guide = connectionGuide(session, false)!!
            val plan = diagnose(dev.arnv.bluke.bluetooth.BluetoothState.ReadyDisconnected, session, true, HostSystem.OTHER)
            assertEquals(guide.detail, plan.steps.first())
            assertEquals(failure == HidFailure.REGISTRATION_REJECTED,
                guide == ConnectionGuide.REMOTE)
            assertEquals(Fix.RESTART, plan.action)
        }
    }

    @Test fun onlySlowOperationsNeedDelayedHelp() {
        for (phase in listOf(SessionPhase.READY, SessionPhase.CONNECTED, SessionPhase.BLOCKED)) {
            assertNull(connectionGuide(SessionSnapshot(phase), true))
        }
        for ((state, guide) in listOf(
            SessionSnapshot(SessionPhase.STARTING) to ConnectionGuide.STARTING,
            SessionSnapshot(SessionPhase.BUSY, target = "A") to ConnectionGuide.RECONNECTING,
            SessionSnapshot(SessionPhase.BUSY, target = "A", awaitingBond = true) to ConnectionGuide.WAITING,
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
