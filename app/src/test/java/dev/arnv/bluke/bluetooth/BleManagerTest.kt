package dev.arnv.bluke.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class BleManagerTest {
    @Test fun explicitDisconnectBlocksLateDeliveryAndForegroundResume() {
        val app = RuntimeEnvironment.getApplication()
        val adapter = app.getSystemService(BluetoothManager::class.java).adapter
        val manager = BluetoothKeyboardManager(app, useBle = true)
        val publish = manager.javaClass.getDeclaredMethod("publishBle", BluetoothDevice::class.java,
            Set::class.java).apply { isAccessible = true }
        try {
            val host = adapter.getRemoteDevice("00:11:22:33:44:55")
            publish.invoke(manager, host, setOf(1, 2))
            val token = checkNotNull(manager.inputEpoch())
            manager.disconnectDevice()
            assertNull(manager.connectedDevice.value)
            assertNull(manager.inputEpoch())
            assertFalse(manager.sendQueuedKey(token, 4, true))
            val relay = checkNotNull(manager.relay)
            relay.suspendSession()
            relay.resume()
            assertTrue(relay.paused)
            assertFalse(relay.started)
        } finally { manager.close() }
    }

    @Test fun inputOwnershipAcrossSubscriptionsScreensAndDisconnects() {
        val app = RuntimeEnvironment.getApplication()
        val adapter = app.getSystemService(BluetoothManager::class.java).adapter
        val host = adapter.getRemoteDevice("00:11:22:33:44:55")
        val manager = BluetoothKeyboardManager(app, useBle = true)
        val publish = manager.javaClass.getDeclaredMethod("publishBle", BluetoothDevice::class.java,
            Set::class.java).apply { isAccessible = true }
        try {
            manager.setAppInForeground(true)
            manager.checkBluetoothCapabilities()
            assertNull(manager.inputEpoch())
            publish.invoke(manager, host, setOf(1))
            val first = checkNotNull(manager.inputEpochFor(host.address))
            assertTrue(manager.sendQueuedKey(first, 224, true))
            publish.invoke(manager, host, setOf(1, 2, 3, 4))
            assertEquals(first, manager.inputEpoch())
            manager.releaseAllInputs()
            val second = checkNotNull(manager.inputEpoch())
            assertNotEquals(first, second)
            assertFalse(manager.sendQueuedKey(first, 4, true))
            assertNull(manager.releaseForwardedInput(first))
            assertEquals(second, manager.inputEpoch())
            assertTrue(manager.forwardInput(second) { sendMouseReport(0, 1, 0, 0) })
            val resumed = checkNotNull(manager.releaseForwardedInput(second))
            assertNotEquals(second, resumed)
            assertEquals(resumed, manager.inputEpoch())
            publish.invoke(manager, host, setOf(1, 2))
            assertNull(manager.releaseForwardedInput(resumed))
            assertFalse(manager.forwardInput(second) { fail("Old source still active") })
            assertEquals(host, manager.connectedDevice.value)
            manager.relay!!.close()
            assertNull(manager.inputEpoch())
            assertNull(manager.connectedDevice.value)
            assertFalse(manager.isRegistered.value)
        } finally {
            manager.close()
        }
    }
}
