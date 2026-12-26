package dev.arnv.bluke.bluetooth

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidLifecycleTest {
    @Test fun temporaryRefusalsRecoverWithoutEnablingInputOrBlockingThePhone() {
        for (failure in listOf(HidFailure.BINDING_REJECTED, HidFailure.BINDING_TIMEOUT,
            HidFailure.REGISTRATION_REJECTED, HidFailure.REGISTRATION_TIMEOUT)) {
            val error = HidLifecycleState.Error(failure)
            fun phase(state: BluetoothState) = sessionSnapshot(state, error, false, null, null, false, false)
            val recovery = phase(BluetoothState.ReadyDisconnected)
            assertEquals(SessionPhase.RECOVER, recovery.phase)
            assertFalse(recovery.inputEnabled)
            assertEquals(SessionPhase.BLOCKED, phase(BluetoothState.BluetoothOff).phase)
            assertEquals(SessionPhase.BLOCKED, phase(BluetoothState.PermissionRequired).phase)
        }
    }

    @Test
    fun positiveRegistrationCallbackRequiresAcceptedCommand() {
        assertFalse(isRegistrationCallbackActionable(registered = true, registrationCommandAccepted = false))
        assertTrue(isRegistrationCallbackActionable(registered = true, registrationCommandAccepted = true))
        assertTrue(isRegistrationCallbackActionable(registered = false, registrationCommandAccepted = false))
    }

    @Test fun activeCapabilityChecksBlockOnlyPrematureOperationalStates() {
        assertTrue(shouldBlockServiceStatePublication(true, true, true))
        assertFalse(shouldBlockServiceStatePublication(true, true, false))
        assertFalse(shouldBlockServiceStatePublication(false, true, true))
    }

    @Test
    fun retryPolicy_appliesExponentialBackoffAndBoundedJitter() {
        val policy = RetryPolicy(initialDelayMillis = 400, maxDelayMillis = 1_600, jitterRatio = 0.25)

        assertEquals(300, policy.delayMillis(attempt = 1, jitter = -1.0))
        assertEquals(1_000, policy.delayMillis(attempt = 2, jitter = 1.0))
        assertEquals(1_600, policy.delayMillis(attempt = 4, jitter = 0.0))
    }

    @Test
    fun capability_reportsRejectedRegistrationCommand() = runTest {
        val repository = BluetoothCapabilityRepository(
            registrationState = MutableStateFlow(false),
            requestRegistration = { false },
        )

        assertEquals(
            listOf(BluetoothCapability.Checking, BluetoothCapability.RegistrationRejected),
            repository.capability().toList(),
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun capability_timeoutIsInconclusiveNotUnsupported() = runTest {
        val repository = BluetoothCapabilityRepository(
            registrationState = MutableStateFlow(false),
            requestRegistration = { true },
            callbackTimeoutMillis = 8_000,
        )

        val result = repository.capability().toList()
        advanceTimeBy(8_000)

        assertEquals(BluetoothCapability.Checking, result.first())
        assertEquals(BluetoothCapability.Inconclusive(8_000), result.last())
    }
}
