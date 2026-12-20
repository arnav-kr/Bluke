package dev.arnv.bluke.ui

import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.*
import org.junit.Test

class RecoveryMatrixTest {
    @Test fun diagnosticsRespectBlockersAndPendingTransitions() {
        val services = listOf(BluetoothState.InitializingCapabilities, BluetoothState.CheckingCapabilities,
            BluetoothState.Unsupported, BluetoothState.PermissionRequired, BluetoothState.BluetoothOff,
            BluetoothState.ProfileNotSupported, BluetoothState.ReadyDisconnected, BluetoothState.PairingMode("A"),
            BluetoothState.Connected("A"))
        val phases = listOf(HidLifecycleState.Idle, HidLifecycleState.BindingProxy(1),
            HidLifecycleState.Registering(1), HidLifecycleState.Registered,
            HidLifecycleState.Connecting("A"), HidLifecycleState.Connected("A")) +
            HidFailure.entries.map { HidLifecycleState.Error(it) }
        for (service in services) for (phase in phases) for (flags in 0..63) for (system in HostSystem.entries) {
            fun bit(n: Int) = (flags and (1 shl n)) != 0
            val session = sessionSnapshot(service, phase, bit(0), "A".takeIf { bit(1) },
                "B".takeIf { bit(2) }, bit(3), bit(4))
            val plan = diagnose(service, session, bit(5), system)
            check(plan.steps.isNotEmpty() && plan.steps.last() == R.string.assist_final)
            when {
                service == BluetoothState.Unsupported -> check(plan.action == Fix.RETURN)
                !bit(5) || service == BluetoothState.PermissionRequired -> check(plan.action == Fix.PERMISSION)
                service == BluetoothState.BluetoothOff -> check(plan.action == Fix.RADIO)
                session.phase == SessionPhase.RECOVER -> check(plan.action == Fix.RESTART)
                session.inputEnabled -> check(plan.message == R.string.assist_connected)
                else -> check(plan.message != R.string.assist_connected && plan.action != Fix.RESTART)
            }
        }
    }

    @Test fun allModifierCombinationsAndReleaseOrders() {
        for (mask in 0..255) for (mode in ModifierMode.entries) {
            val held = (0xe0..0xe7).filter { mask and (1 shl (it - 0xe0)) != 0 }
            val active = mutableSetOf<Int>()
            fun key(code: Int, down: Boolean) {
                when (mode.transition(code, down, active)) {
                    true -> active.add(code)
                    false -> active.remove(code)
                    null -> Unit
                }
            }
            for (code in held) {
                key(code, true)
                if (mode != ModifierMode.HOLD) key(code, false)
            }
            check(active.toList() == held)
            check(cycleLayout(true, active) == (mask == 2 || mask == 32 || mask == 34))
            check(!cycleLayout(false, active))
            key(0x4f, true)
            key(0x50, true)
            key(0x4f, false)
            check(mode.consumed(active).isEmpty())
            key(0x50, false)
            active.removeAll(mode.consumed(active))
            if (mode == ModifierMode.ONCE) check(active.isEmpty()) else {
                check(active.toList() == held)
                held.reversed().forEach { key(it, mode == ModifierMode.TOGGLE) }
                check(active.isEmpty())
            }
        }
    }
}
