package dev.arnv.bluke.bluetooth

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HidDescriptorRevisionTest {
    @Test fun relayReadsAreNotSubscriptionsAndDisconnectsArePerReceiver() {
        val handshake = RelayHandshake<String>()
        assertEquals(RelayStatus.Advertising, handshake.waiting())
        handshake.read("A")
        handshake.read("A")
        handshake.read("B")
        handshake.disconnect("A")
        assertEquals(RelayStatus.AwaitingInput, handshake.waiting())
        handshake.disconnect("B")
        assertEquals(RelayStatus.Advertising, handshake.waiting())
    }

    @Test fun relayAndClassicHaveIndependentSnapshots() {
        val old = PairingHistory(prefs, ReportLayout(mapOf(HidCapability.KEYBOARD to byteArrayOf(1))))
        history.paired("A", true, true)
        old.relayConnected("A")
        assertTrue(history.relayMapChanged("A"))
        assertFalse(history.relayMapChanged("B"))
        history.connected("A")
        assertTrue(history.current("A"))
        assertTrue(history.relayMapChanged("A"))
        history.forgotten("A")
        assertFalse(history.relayMapChanged("A"))
    }

    @Test fun actualReportBytesDriveUpgradeHintsEvenWithoutAVersionChange() {
        val all = HidCapability.entries
        fun build(change: HidCapability? = null, omit: HidCapability? = null) =
            PairingHistory(prefs, ReportLayout(all.filterNot { it == omit }.associateWith {
                byteArrayOf(it.ordinal.toByte(), if (it == change) 2 else 1)
            }))
        for (changed in all) {
            val initial = build()
            initial.paired("A", true, true)
            assertTrue(build().current("A"))
            val upgraded = build(changed)
            assertFalse(upgraded.current("A"))
            assertTrue(upgraded.layoutChanged("A"))
            for (type in all) assertEquals(type == changed, upgraded.shouldSuggest("A", type))
            upgraded.dismiss("A", changed)
            assertFalse(build(changed).shouldSuggest("A", changed))
            assertFalse(upgraded.current("A"))
            assertEquals(LinkRecovery.REPORTS_CHANGED, upgraded.failedLink("A",
                HidFailure.CONNECTION_REJECTED, ConnectionResult.TIMED_OUT).recovery)
            upgraded.paired("A", true, true)
            assertTrue(upgraded.current("A"))
            assertTrue(initial.shouldSuggest("A", changed))
            build(omit = changed).paired("A", true, true)
            assertTrue(initial.shouldSuggest("A", changed))
        }
    }

    @Test fun existingPairAndMatchingReportsCannotRuleOutAStaleBond() {
        fun fail(time: Long) = history.failedLink("A", HidFailure.CONNECTION_REJECTED,
            ConnectionResult.TIMED_OUT, time, bonded = true).recovery
        prefs.edit().putInt("hid_descriptor_revision", 5).apply()
        assertEquals(LinkRecovery.EXISTING_PAIR, fail(1))
        assertEquals(LinkRecovery.REPEATED, fail(2))
        history.connected("A")
        assertNull(fail(3))
        history.paired("A", true, true)
        assertNull(fail(4))
        assertTrue(history.current("A"))
        assertTrue(history.recentlyPaired("A"))
        assertFalse(history.recentlyPaired("A", android.os.SystemClock.elapsedRealtime() + 120001))
        assertFalse(PairingHistory(prefs).recentlyPaired("A"))
        assertEquals(LinkRecovery.REPEATED, fail(5))
        history.forgotten("A")
        assertFalse(history.recentlyPaired("A"))
        assertEquals(LinkRecovery.EXISTING_PAIR, fail(6))
    }

    @Test fun relayDropsOnlyTheDisabledReportAndNeverReplaysIt() {
        for (mask in 0..15) for (id in 1..4) {
            val active = (1..4).filter { mask and (1 shl (it - 1)) != 0 }.toMutableSet()
            val pending = ArrayDeque((active.toList() + active.toList()).map { it to byteArrayOf(1) })
            val expected = active - id
            val last = active == setOf(id)
            assertEquals(last, unsubscribeReport(id, active, pending))
            assertEquals(expected, active)
            assertFalse(unsubscribeReport(id, active, pending))
            active.add(id)
            assertEquals(expected.toList() + expected.toList(), pending.map { it.first })
        }
    }

    @Test fun relayPrerequisitesTakePriorityOverTransportFailures() {
        for (reason in RelayIssue.entries) {
            assertEquals(RelayIssue.ACCESS, relayIssue(false, false, reason))
            assertEquals(RelayIssue.ACCESS, relayIssue(false, true, reason))
            assertEquals(RelayIssue.RADIO, relayIssue(true, false, reason))
            assertEquals(reason, relayIssue(true, true, reason))
        }
    }

    @Test fun onlyInputReadinessRecordsRoutesAndForgettingInvalidatesBoth() {
        val a = PairingHistory(prefs)
        a.paired("X", true, false)
        assertFalse(a.usedClassic("X"))
        a.connected("X")
        a.relayConnected("X")
        val restored = PairingHistory(prefs)
        assertEquals("X", restored.lastInputHost())
        assertEquals(KnownRoutes(true, true, true), restored.routes("X"))
        restored.connected("X")
        assertEquals(KnownRoutes(true, true, false), restored.routes("X"))
        restored.forgotten("X")
        assertNull(restored.lastInputHost())
        assertEquals(KnownRoutes(false, false, false), restored.routes("X"))
    }

    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("pair-test", 0)
    private val history = PairingHistory(prefs)

    @Test fun repeatedClassicFailureAfterRelayEscalatesAndResets() {
        fun failAt(time: Long) = history.failedLink("A", HidFailure.CONNECTION_REJECTED,
            ConnectionResult.TIMED_OUT, time, true).recovery
        history.relayConnected("A")
        assertEquals(LinkRecovery.AFTER_RELAY, failAt(1))
        assertEquals(LinkRecovery.REPEATED, failAt(31_001))
        assertEquals(LinkRecovery.AFTER_RELAY, failAt(151_002))
        history.relayConnected("A")
        assertEquals(LinkRecovery.AFTER_RELAY, failAt(151_003))
    }

    @Test fun relayRecoveryOnlyFollowsTheMatchingHostUntilSuccessOrRemoval() {
        fun failed(id: String, now: Long = 0L, result: ConnectionResult = ConnectionResult.TIMED_OUT) =
            PairingHistory(prefs).failedLink(id, HidFailure.CONNECTION_REJECTED, result, now)
        history.relayConnected("A")
        assertEquals(LinkRecovery.AFTER_RELAY, failed("A").recovery)
        assertNull(failed("B").recovery)
        assertEquals(LinkRecovery.PREVIOUS_HOST, failed("A", result = ConnectionResult.DISCONNECT_TIMED_OUT).recovery)
        history.connected("A")
        assertNull(failed("A").recovery)
        history.relayConnected("A")
        history.forgotten("A")
        assertNull(failed("A").recovery)
    }

    @Test fun repeatedFailuresExpireAndNeverBecomePendingTargets() {
        fun attempt(time: Long) = history.failedLink("A", HidFailure.CONNECTION_REJECTED, ConnectionResult.TIMED_OUT, time)
        assertNull(attempt(0).recovery)
        assertNull(attempt(120001).recovery)
        val error = attempt(125000)
        val state = sessionSnapshot(BluetoothState.ReadyDisconnected, error, true, null, null, false, false)
        assertEquals(LinkRecovery.REPEATED, state.recovery)
        assertEquals("A", state.failedHost)
        assertNull(state.target)
        assertFalse(state.busy)
        history.connected("A")
        assertNull(attempt(130000).recovery)
    }

    @Test fun appleDescriptorMatchesTheTestedProfileAndReportGate() {
        for (mode in GamepadDpadOutputMode.entries) {
            val descriptor = hidDescriptorForMode(mode, true)
            assertEquals(156, descriptor.size)
            val hash = java.security.MessageDigest.getInstance("SHA-256").digest(descriptor)
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            assertEquals("d89eedb1a65b62acbbe5bc81de03bc2eae87862c17f7a55e20a91f19b82430c6", hash)
            descriptor.fill(0)
            assertArrayEquals(SHARED_HID_DESCRIPTOR, hidDescriptorForMode(mode))
        }
        val reports = HidHostReports(apple = true)
        assertEquals(8, reports.read(1)!!.size)
        assertArrayEquals(byteArrayOf(7, 1, -1, 3), reports.encode(2, byteArrayOf(31, 1, -1, 3, 2)))
        assertEquals(4, reports.read(2)!!.size)
        assertEquals(2, reports.read(4)!!.size)
        for (id in listOf(3, 5, 6)) {
            assertNull(reports.read(id))
            assertNull(reports.encode(id, ByteArray(16)))
        }
        assertNull(reports.observeInputRequest(2, 4))
        assertNull(reports.observeInputRequest(3, 14))
    }

    @Test fun forgettingUnknownHostClearsTipsAcrossProfiles() {
        prefs.edit().putBoolean(APPLE_PROFILE, true).apply()
        history.dismiss("A", HidCapability.KEYBOARD)
        assertFalse(history.shouldSuggest("A", HidCapability.KEYBOARD))
        prefs.edit().putBoolean(APPLE_PROFILE, false).apply()
        history.forgotten("A")
        prefs.edit().putBoolean(APPLE_PROFILE, true).apply()
        assertTrue(history.shouldSuggest("A", HidCapability.KEYBOARD))
    }

    @Test fun switchingProfilePreservesHostAndBondTimeEvidence() {
        history.paired("A", true, false)
        history.paired("B", true, true)
        prefs.edit().putBoolean(APPLE_PROFILE, true).apply()
        history.connected("A")
        assertTrue(history.profileChanged("A"))
        assertFalse(history.current("A"))
        assertTrue(history.shouldSuggest("A", HidCapability.KEYBOARD))
        history.dismiss("A", HidCapability.KEYBOARD)
        assertFalse(history.shouldSuggest("A", HidCapability.POINTER))
        assertTrue(history.shouldSuggest("B", HidCapability.KEYBOARD))
        history.paired("A", true, true)
        assertTrue(history.current("A"))
        prefs.edit().putBoolean(APPLE_PROFILE, false).apply()
        assertTrue(history.profileChanged("A"))
        assertTrue(history.shouldSuggest("A", HidCapability.CONTROLLER))
        assertTrue(history.current("B"))
        history.forgotten("A")
        assertFalse(history.current("A"))
    }

    @Test fun reconnectOrGlobalAcknowledgementIsNotANewPairing() {
        prefs.edit().putInt("hid_descriptor_revision", CURRENT_HID_DESCRIPTOR_REVISION).apply()
        history.connected("A")
        assertTrue(history.shouldSuggest("A", HidCapability.CONTROLLER))
        history.dismiss("A", HidCapability.CONTROLLER)
        assertFalse(PairingHistory(prefs).shouldSuggest("A", HidCapability.CONTROLLER))
        assertTrue(history.shouldSuggest("B", HidCapability.CONTROLLER))
        assertEquals(0, history.observedRevision("A"))
        assertTrue(history.shouldSuggest("A", HidCapability.POINTER))
    }

    @Test fun bothCallbackOrdersAndUnpair() {
        history.paired("A", registered = true, active = false)
        assertTrue(history.shouldSuggest("A", HidCapability.CONTROLLER))
        history.connected("A")
        history.paired("B", registered = true, active = true)
        for (host in listOf("A", "B")) {
            assertFalse(PairingHistory(prefs).shouldSuggest(host, HidCapability.CONTROLLER))
            history.dismiss(host, HidCapability.CONTROLLER)
            assertEquals(CURRENT_HID_DESCRIPTOR_REVISION, prefs.getInt(history.promptKey(host), 0))
            history.forgotten(host)
            history.connected(host)
            assertTrue(history.shouldSuggest(host, HidCapability.CONTROLLER))
        }
    }

    @Test fun forgottenBeforeConnectionInactiveRegistrationAndRevisionChange() {
        history.paired("A", true, false)
        history.forgotten("A")
        history.connected("A")
        assertTrue(history.shouldSuggest("A", HidCapability.CONTROLLER))
        history.paired("B", false, true)
        assertTrue(history.shouldSuggest("B", HidCapability.CONTROLLER))
        for (sign in listOf(1, -1)) {
            prefs.edit().putInt(history.promptKey("B"), sign * (CURRENT_HID_DESCRIPTOR_REVISION - 1)).apply()
            assertTrue(history.shouldSuggest("B", HidCapability.CONTROLLER))
        }
    }

    @Test fun pairedRevisionAndExplicitChoicesAreIndependent() {
        prefs.edit().putInt(history.promptKey("old"), 5).apply()
        assertTrue(history.compactMouse("old"))
        assertTrue(history.compactGamepad("old"))
        assertFalse(history.compactMouse("unknown"))
        history.setCompactMouse("old", false)
        assertFalse(history.compactMouse("old", true))
        assertTrue(history.compactGamepad("old", true))
        assertFalse(history.compactGamepad("old", false))
    }

    @Test fun sizeHintsRequireBothReportsOnOneLink() {
        for (offset in 0..1) {
            val reports = HidHostReports()
            assertNull(reports.observeInputRequest(3, 14 + offset))
            assertEquals(true, reports.observeInputRequest(2, 4 + offset))
            assertNull(reports.observeInputRequest(3, 0))
            assertNull(reports.observeInputRequest(2, 5 + offset))
            assertEquals(false, reports.observeInputRequest(3, 16 + offset))
        }
        val boot = HidHostReports(boot = true)
        assertNull(boot.observeInputRequest(2, 4))
        assertNull(boot.observeInputRequest(3, 14))
        assertNull(HidHostReports().observeInputRequest(3, 14))
    }

    @Test fun compactMouseTrimsPanAndSideButtonsOnlyForSelectedHost() {
        history.setCompactMouse("A", true)
        assertFalse(history.compactMouse("B"))
        assertFalse(history.compactGamepad("A"))
        val reports = HidHostReports(compactMouse = history.compactMouse("A"))
        val full = byteArrayOf(31, -100, 100, -1, 4)
        val compact = reports.encode(2, full)!!
        assertArrayEquals(byteArrayOf(7, -100, 100, -1), compact)
        reports.accepted(2, compact)
        assertArrayEquals(byteArrayOf(7, 0, 0, 0), reports.read(2))
        assertEquals(3, HidHostReports(boot = true, compactMouse = true).encode(2, full)!!.size)
        reports.compactMouse = false
        assertArrayEquals(full, reports.encode(2, full))
        history.forgotten("A")
        assertFalse(history.compactMouse("A"))
    }

    @Test fun compactReportFollowsHostUntilForgotten() {
        history.setCompactGamepad("A", true)
        assertTrue(PairingHistory(prefs).compactGamepad("A"))
        assertFalse(history.compactGamepad("B"))
        val reports = HidHostReports(compactGamepad = true)
        val full = buildGamepadReport(3, 0, 0.8f, -0.2f, 0f, 0f, leftTrigger = 0.4f, rightTrigger = 0.8f)
        val compact = reports.encode(3, full)!!
        assertArrayEquals(full.copyOf(14), compact)
        reports.accepted(3, compact)
        assertArrayEquals(compact, reports.read(3))
        assertEquals(5, reports.read(2)!!.size)
        reports.compactGamepad = false
        assertArrayEquals(full, reports.encode(3, full))
        assertEquals(0, reports.read(3)!![15].toInt())
        history.forgotten("A")
        assertFalse(history.compactGamepad("A"))
    }

    @Test fun olderHostsOnlyNeedReviewForChangedReports() {
        for (revision in 1..CURRENT_HID_DESCRIPTOR_REVISION) {
            prefs.edit().putInt(history.promptKey("A"), revision).apply()
            for (capability in HidCapability.entries) {
                assertEquals(revision < capability.changedAt, history.shouldSuggest("A", capability))
            }
        }
        prefs.edit().putInt(history.promptKey("B"), -6).apply()
        assertFalse(history.shouldSuggest("B", HidCapability.CONTROLLER))
        assertTrue(history.shouldSuggest("B", HidCapability.POINTER))
        assertFalse(history.shouldSuggest("B", HidCapability.CONSUMER))
        history.forgotten("B")
        assertTrue(history.shouldSuggest("B", HidCapability.CONTROLLER))
    }
}
