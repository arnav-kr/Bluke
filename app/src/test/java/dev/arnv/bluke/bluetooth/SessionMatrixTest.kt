package dev.arnv.bluke.bluetooth

import dev.arnv.bluke.ui.ConnectionGuide
import dev.arnv.bluke.ui.connectionGuide
import org.junit.Test

/** Fast cross-product of the actual decisions used by Compose and the HID input gate. */
class SessionMatrixTest {
    @Test fun everyObservationCombinationFailsClosedUntilBothSidesAgree() {
        val services = listOf(BluetoothState.InitializingCapabilities, BluetoothState.CheckingCapabilities,
            BluetoothState.Unsupported, BluetoothState.PermissionRequired, BluetoothState.BluetoothOff,
            BluetoothState.ProfileNotSupported, BluetoothState.ReadyDisconnected,
            BluetoothState.PairingMode("Bluke"), BluetoothState.Connected("Laptop"))
        val states = listOf(HidLifecycleState.Idle, HidLifecycleState.BindingProxy(1),
            HidLifecycleState.Registering(1), HidLifecycleState.Registered, HidLifecycleState.Connecting("B"),
            HidLifecycleState.Connected("A"), HidLifecycleState.Connected("B")) +
            HidFailure.entries.map { HidLifecycleState.Error(it) }
        var count = 0
        for (service in services) for (state in states)
            for (device in listOf(null, "A", "B")) for (target in listOf(null, "A", "B"))
                for (flags in 0..15) {
                    val registered = flags and 1 != 0
                    val pending = flags and 2 != 0
                    val checking = flags and 4 != 0
                    val stalled = flags and 8 != 0
                    fun reduce() = sessionSnapshot(service, state, registered, device, target, pending, checking)
                    val snapshot = reduce()
                    val guide = connectionGuide(snapshot, stalled)
                    check(snapshot == reduce())
                    val expected = service is BluetoothState.Connected && state is HidLifecycleState.Connected &&
                        state.deviceAddress == device && registered && target == null && !pending && !checking
                    check(snapshot.inputEnabled == expected) { "$service $state $flags $device $target $snapshot" }
                    check(!snapshot.busy || !snapshot.canOpenControls)
                    if (expected || snapshot.phase == SessionPhase.BLOCKED) check(guide == null)
                    if (guide == ConnectionGuide.DROPPED) check(snapshot.failure == HidFailure.LINK_DROPPED)
                    if (guide == ConnectionGuide.WAITING) check(stalled && snapshot.target != null)
                    count++
                }
        check(count == 16848)
    }
}
