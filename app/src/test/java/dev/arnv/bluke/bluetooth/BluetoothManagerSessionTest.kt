package dev.arnv.bluke.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import dev.arnv.bluke.ui.*
import dev.arnv.bluke.utils.DeveloperLogManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** Exercise the production manager with fake Android HID calls, including missing callbacks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], shadows = [BluetoothManagerSessionTest.HidShadow::class])
class BluetoothManagerSessionTest {
    @Implements(BluetoothHidDevice::class)
    class HidShadow {
        companion object {
            val rejectKeyboard = java.util.concurrent.atomic.AtomicBoolean()
            val events = java.util.concurrent.CopyOnWriteArrayList<String>()
            val states = ConcurrentHashMap<BluetoothDevice, Int>()
            val unregisterCalls = AtomicInteger()
            val registerCalls = AtomicInteger()
            val disconnectCalls = AtomicInteger()
            val connectCalls = AtomicInteger()
            var disconnectAccepted = true
            var unregisterAccepted = true
            var deliverUnregisterCallback = true
            var callback: BluetoothHidDevice.Callback? = null
            var executor: Executor = Executor { it.run() }
        }
        var wasClosed = false
        @Implementation fun close() { wasClosed = true }
        @Implementation fun getConnectionState(device: BluetoothDevice): Int = states[device] ?: 0
        @Implementation fun getConnectedDevices(): List<BluetoothDevice> = states.filterValues { it == 2 }.keys.toList()
        @Implementation fun getDevicesMatchingConnectionStates(wanted: IntArray): List<BluetoothDevice> =
            states.filterValues { it in wanted }.keys.toList()
        @Implementation fun disconnect(device: BluetoothDevice): Boolean {
            events.add("disconnect")
            disconnectCalls.incrementAndGet()
            if (!disconnectAccepted) return false
            states[device] = 0 // Intentionally omit DISCONNECTED callback.
            return true
        }
        @Implementation fun connect(device: BluetoothDevice): Boolean {
            connectCalls.incrementAndGet()
            states[device] = BluetoothProfile.STATE_CONNECTED
            return true
        }
        @Implementation fun replyReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray): Boolean {
            events.add("reply:$type:$id=" + data.joinToString())
            return true
        }
        @Implementation fun reportError(device: BluetoothDevice, error: Byte): Boolean {
            events.add("status:$error")
            return true
        }
        @Implementation fun sendReport(device: BluetoothDevice, id: Int, bytes: ByteArray): Boolean {
            events.add("$id=" + bytes.joinToString())
            return id != 1 || !rejectKeyboard.getAndSet(false)
        }
        @Implementation fun unregisterApp(): Boolean {
            unregisterCalls.incrementAndGet()
            val oldCallback = callback
            if (unregisterAccepted && deliverUnregisterCallback) executor.execute { oldCallback?.onAppStatusChanged(null, false) }
            return unregisterAccepted
        }
        @Implementation fun registerApp(sdp: BluetoothHidDeviceAppSdpSettings,
            input: BluetoothHidDeviceAppQosSettings?, output: BluetoothHidDeviceAppQosSettings?,
            executor: Executor, callback: BluetoothHidDevice.Callback): Boolean {
            registerCalls.incrementAndGet()
            Companion.executor = executor
            Companion.callback = callback
            executor.execute { callback.onAppStatusChanged(null, true) }
            return true
        }
    }

    private lateinit var manager: BluetoothKeyboardManager
    private lateinit var adapter: BluetoothAdapter
    private lateinit var device: BluetoothDevice

    private val clock = kotlinx.coroutines.test.TestCoroutineScheduler()

    @Before fun setUp() {
        HidShadow.rejectKeyboard.set(false)
        HidShadow.events.clear()
        HidShadow.states.clear()
        HidShadow.unregisterCalls.set(0)
        HidShadow.registerCalls.set(0)
        HidShadow.disconnectCalls.set(0)
        HidShadow.connectCalls.set(0)
        HidShadow.disconnectAccepted = true
        HidShadow.unregisterAccepted = true
        HidShadow.deliverUnregisterCallback = true
        HidShadow.executor = Executor { it.run() }
        HidShadow.callback = null
        val app = RuntimeEnvironment.getApplication()
        adapter = app.getSystemService(BluetoothManager::class.java).adapter
        shadowOf(adapter).setState(BluetoothAdapter.STATE_ON)
        DeveloperLogManager.init(app)
        manager = BluetoothKeyboardManager(app, kotlinx.coroutines.test.StandardTestDispatcher(clock))
        device = adapter.getRemoteDevice("00:11:22:33:44:55")
        shadowOf(device).setBondState(BluetoothDevice.BOND_BONDED)
        ReflectionHelpers.setField(manager, "hidDeviceProfile", Shadow.newInstanceOf(BluetoothHidDevice::class.java))
        ReflectionHelpers.setField(manager, "appInForeground", true)
        ReflectionHelpers.setField(manager, "registeredGamepadMode", GamepadDpadOutputMode.NATIVE_HAT)
        ReflectionHelpers.getField<MutableStateFlow<Boolean>>(manager, "appRegistrationState").value = true
        val attempt = HidRegistrationAttempt(GamepadDpadOutputMode.NATIVE_HAT)
        attempt.commandCompleted(true)
        attempt.statusChanged(true)
        ReflectionHelpers.setField(manager, "activeRegistrationAttempt", attempt)
        HidShadow.callback = ReflectionHelpers.callInstanceMethod(manager, "createHidCallback",
            ClassParameter.from(HidRegistrationAttempt::class.java, attempt))
        HidShadow.states[device] = BluetoothProfile.STATE_CONNECTED
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_CONNECTED)
    }

    private fun closeAndDrain() {
        manager.close()
        val reports = ReflectionHelpers.getField<java.util.concurrent.ExecutorService>(manager, "reportExecutor")
        check(reports.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS))
    }

    @After fun tearDown() = closeAndDrain()

    @Test fun radioOffWinsOverProfileLossAndRegistrationLoss() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(*dev.arnv.bluke.requiredBluetoothPermissions())
        val listener = ReflectionHelpers.getField<BluetoothProfile.ServiceListener>(manager, "profileListener")
        val callback = checkNotNull(HidShadow.callback)
        shadowOf(adapter).setState(BluetoothAdapter.STATE_TURNING_OFF)
        listener.onServiceDisconnected(BluetoothProfile.HID_DEVICE)
        assertEquals(BluetoothState.BluetoothOff, manager.serviceState.value)
        callback.onAppStatusChanged(null, false)
        manager.restartHidService()
        shadowOf(adapter).setState(BluetoothAdapter.STATE_OFF)
        manager.checkBluetoothCapabilities()
        callback.onConnectionStateChanged(device, BluetoothProfile.STATE_CONNECTED)
        listener.onServiceDisconnected(BluetoothProfile.HID_DEVICE)
        clock.advanceUntilIdle()
        assertEquals(BluetoothState.BluetoothOff, manager.serviceState.value)
        assertEquals(HidLifecycleState.Idle, manager.lifecycleState.value)
        assertEquals(null, manager.inputEpoch())
        assertEquals(false, manager.isScanning.value)
        shadowOf(adapter).setState(BluetoothAdapter.STATE_ON)
        manager.checkBluetoothCapabilities()
        listener.onServiceDisconnected(BluetoothProfile.HID_DEVICE)
        check(manager.serviceState.value != BluetoothState.BluetoothOff)
        check(manager.lifecycleState.value !is HidLifecycleState.Error)
    }

    @Test fun registrationLossBeforeBroadcastStopsInputImmediately() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(*dev.arnv.bluke.requiredBluetoothPermissions())
        val listener = ReflectionHelpers.getField<BluetoothProfile.ServiceListener>(manager, "profileListener")
        shadowOf(adapter).setState(BluetoothAdapter.STATE_OFF)
        HidShadow.callback!!.onAppStatusChanged(null, false)
        assertEquals(BluetoothState.BluetoothOff, manager.serviceState.value)
        assertEquals(null, manager.inputEpoch())
        listener.onServiceDisconnected(BluetoothProfile.HID_DEVICE)
        manager.connectDevice(device)
        clock.advanceUntilIdle()
        assertEquals(false, manager.hasPendingConnection.value)
        assertEquals(HidLifecycleState.Idle, manager.lifecycleState.value)
    }

    @Test fun adapterBroadcastRetiresProxyBeforeLateDisconnectEvenWithCachedRadioState() {
        val listener = ReflectionHelpers.getField<BluetoothProfile.ServiceListener>(manager, "profileListener")
        val receiver = ReflectionHelpers.getField<android.content.BroadcastReceiver>(manager, "bondStateReceiver")
        receiver.onReceive(RuntimeEnvironment.getApplication(),
            android.content.Intent(BluetoothAdapter.ACTION_STATE_CHANGED)
                .putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_TURNING_OFF))
        listener.onServiceDisconnected(BluetoothProfile.HID_DEVICE)
        HidShadow.callback!!.onAppStatusChanged(null, false)
        manager.retryBluetoothCapabilities()
        assertEquals(BluetoothState.BluetoothOff, manager.serviceState.value)
        assertEquals(HidLifecycleState.Idle, manager.lifecycleState.value)
        assertEquals(null, manager.inputEpoch())
    }

    @Test fun closeSendsNeutralReportsBeforeUnregistrationAndIsIdempotent() {
        HidShadow.events.clear()
        closeAndDrain()
        closeAndDrain()
        assertEquals(listOf("1", "2", "3", "4"), HidShadow.events.map { it.substringBefore("=") })
        assertEquals(1, HidShadow.unregisterCalls.get())
    }

    @Test fun rejectedKeyboardReleaseRetriesExactlyOnceBeforeTeardown() {
        HidShadow.rejectKeyboard.set(true)
        manager.disconnectDevice()
        awaitIdle()
        assertEquals(2, HidShadow.events.count { it == "1=0, 0, 0, 0, 0, 0, 0, 0" })
        assertEquals("disconnect", HidShadow.events.last())
    }

    @Test fun lostUnregisterCallbackRetiresTheUncertainProxyBeforeRetry() {
        HidShadow.deliverUnregisterCallback = false
        ReflectionHelpers.setField(manager, "teardownTimeoutMillis", 40L)
        val stale = HidShadow.callback!!
        val oldListener = ReflectionHelpers.getField<BluetoothProfile.ServiceListener>(manager, "profileListener")
        manager.restartHidService()
        awaitIdle()
        assertNull(ReflectionHelpers.getField<Any?>(manager, "hidDeviceProfile"))
        assertNull(ReflectionHelpers.getField<Any?>(manager, "activeRegistrationAttempt"))
        assertEquals(0, HidShadow.registerCalls.get())
        val listener = ReflectionHelpers.getField<BluetoothProfile.ServiceListener>(manager, "profileListener")
        assertNotSame(oldListener, listener)
        val fresh = Shadow.newInstanceOf(BluetoothHidDevice::class.java)
        listener.onServiceConnected(BluetoothProfile.HID_DEVICE, fresh)
        oldListener.onServiceDisconnected(BluetoothProfile.HID_DEVICE)
        stale.onAppStatusChanged(device, true)
        assertNull(manager.connectedDevice.value)
        assertSame(fresh, ReflectionHelpers.getField<Any>(manager, "hidDeviceProfile"))
        HidShadow.deliverUnregisterCallback = true
        manager.restartHidService()
        awaitIdle()
        assertEquals(1, HidShadow.registerCalls.get())
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun staleDisconnectQuarantinesInputWithoutExtendingDeadlineOnDuplicates() {
        val old = checkNotNull(manager.inputEpoch())
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        clock.advanceTimeBy(1999)
        assertNull(manager.inputEpoch())
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        clock.advanceTimeBy(1)
        clock.runCurrent()
        assertNotNull(manager.inputEpoch())
        assertFalse(manager.sendQueuedKey(old, 4, true))
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun lateProxyDisconnectAfterFirstPollClearsHost() {
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        assertNull(manager.inputEpoch())
        clock.advanceTimeBy(499)
        assertEquals(device, manager.connectedDevice.value)
        HidShadow.states[device] = BluetoothProfile.STATE_DISCONNECTED
        clock.advanceTimeBy(1)
        clock.runCurrent()
        assertNull(manager.connectedDevice.value)
        assertNull(manager.inputEpoch())
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun transitionalProxyAtDeadlineCannotReopenInput() {
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        HidShadow.states[device] = BluetoothProfile.STATE_DISCONNECTING
        clock.advanceTimeBy(2000)
        clock.runCurrent()
        assertNull(manager.inputEpoch())
        assertNull(manager.connectedDevice.value)
    }

    @Test fun otherHostCannotChangeLedStateOrInheritPreviousHostLocks() {
        val other = adapter.getRemoteDevice("00:11:22:33:44:66")
        val callback = checkNotNull(HidShadow.callback)
        callback.onInterruptData(device, 1, byteArrayOf(6))
        callback.onInterruptData(other, 1, byteArrayOf(1))
        assertTrue(manager.capsLockState.value)
        assertTrue(manager.scrollLockState.value)
        assertFalse(manager.numLockState.value)
        HidShadow.states[device] = BluetoothProfile.STATE_DISCONNECTED
        callback.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        HidShadow.states[other] = BluetoothProfile.STATE_CONNECTED
        callback.onConnectionStateChanged(other, BluetoothProfile.STATE_CONNECTED)
        assertEquals(other, manager.connectedDevice.value)
        assertNull(manager.inputEpochFor(device.address))
        assertNotNull(manager.inputEpochFor(other.address))
        callback.onInterruptData(device, 1, byteArrayOf(6))
        assertFalse(manager.capsLockState.value)
        assertFalse(manager.scrollLockState.value)
        assertTrue(manager.numLockState.value)
    }

    @Test fun duplicateProxyBeforeRegistrationCannotReplaceFirstBinding() {
        val hid = ReflectionHelpers.getField<Any>(manager, "hidDeviceProfile")
        ReflectionHelpers.setField(manager, "activeRegistrationAttempt", null)
        val listener = ReflectionHelpers.getField<BluetoothProfile.ServiceListener>(manager, "profileListener")
        val duplicate = Shadow.newInstanceOf(BluetoothHidDevice::class.java)
        listener.onServiceConnected(BluetoothProfile.HID_DEVICE, duplicate)
        assertTrue(Shadow.extract<HidShadow>(duplicate).wasClosed)
        assertFalse(Shadow.extract<HidShadow>(hid).wasClosed)
        assertSame(hid, ReflectionHelpers.getField<Any>(manager, "hidDeviceProfile"))
    }

    @Test fun heldInputsReleaseBeforePhysicalDisconnect() {
        manager.sendKey(4, true)
        manager.sendMouseReport(1, 1, 0, 0)
        manager.disconnectDevice()
        awaitIdle()
        val events = HidShadow.events.toList()
        assertEquals("disconnect", events.last())
        assertTrue(events.contains("1=0, 0, 0, 0, 0, 0, 0, 0"))
        assertTrue(events.contains("2=0, 0, 0, 0"))
        assertTrue(events.any { it.startsWith("3=") })
        assertTrue(events.any { it.startsWith("4=") })
    }

    private fun drainReports() {
        ReflectionHelpers.getField<java.util.concurrent.ExecutorService>(manager, "reportExecutor")
            .submit {}.get(5, java.util.concurrent.TimeUnit.SECONDS)
    }

    @Test fun reportReadsReflectCurrentHostAndNeverRepeatMouseMovement() {
        val cb = checkNotNull(HidShadow.callback)
        val input = BluetoothHidDevice.REPORT_TYPE_INPUT
        val output = BluetoothHidDevice.REPORT_TYPE_OUTPUT
        manager.sendKey(4, true)
        manager.sendMouseReport(1, 55, 22, 7)
        drainReports()
        HidShadow.events.clear()
        cb.onGetReport(device, input, 1, 0)
        cb.onGetReport(device, input, 2, 4)
        cb.onGetReport(device, input, 3, 0)
        cb.onGetReport(device, input, 4, 0)
        cb.onSetReport(device, output, 1, byteArrayOf(1, 31))
        cb.onGetReport(device, output, 1, 1)
        assertEquals(listOf(
            "reply:1:1=0, 0, 4, 0, 0, 0, 0, 0", "reply:1:2=1, 0, 0, 0",
            "reply:1:3=" + buildGamepadReport(0, 0, 0f, 0f, 0f, 0f).joinToString(),
            "reply:1:4=0, 0", "status:0", "reply:2:1=31"), HidShadow.events.toList())
        HidShadow.events.clear()
        cb.onSetReport(device, output, 1, byteArrayOf())
        cb.onGetReport(device, input, 99, 8)
        cb.onGetReport(device, BluetoothHidDevice.REPORT_TYPE_FEATURE, 1, 0)
        cb.onGetReport(adapter.getRemoteDevice("00:11:22:33:44:66"), input, 1, 0)
        assertEquals(listOf("status:4", "status:2", "status:3"), HidShadow.events.toList())
    }

    @Test fun bootProtocolOnlyEmitsKeyboardAndThreeByteMouseUntilReportModeReturns() {
        val cb = checkNotNull(HidShadow.callback)
        val epoch = checkNotNull(manager.inputEpoch())
        HidShadow.events.clear()
        cb.onSetProtocol(device, BluetoothHidDevice.PROTOCOL_BOOT_MODE)
        cb.onSetProtocol(device, BluetoothHidDevice.PROTOCOL_BOOT_MODE)
        manager.sendMouseReport(1, 2, 3, 4)
        drainReports()
        assertFalse(manager.sendQueuedKey(epoch, 4, true))
        assertEquals(listOf("1=0, 0, 0, 0, 0, 0, 0, 0", "2=0, 0, 0", "2=1, 2, 3"), HidShadow.events.toList())
        cb.onGetReport(device, BluetoothHidDevice.REPORT_TYPE_INPUT, 3, 0)
        assertEquals("status:2", HidShadow.events.last())
        cb.onSetProtocol(device, BluetoothHidDevice.PROTOCOL_REPORT_MODE)
        manager.sendMouseReport(1, 2, 3, 4)
        drainReports()
        assertEquals("2=1, 2, 3, 4", HidShadow.events.last())
    }

    @Test fun virtualCableRemovalRetiresInputBeforeAndroidDisconnects() {
        val cb = checkNotNull(HidShadow.callback)
        val epoch = checkNotNull(manager.inputEpoch())
        cb.onVirtualCableUnplug(adapter.getRemoteDevice("00:11:22:33:44:66"))
        assertEquals(epoch, manager.inputEpoch())
        cb.onVirtualCableUnplug(device)
        assertNull(manager.inputEpoch())
        assertNull(manager.getReconnectTarget())
        assertFalse(manager.sendQueuedKey(epoch, 4, true))
        assertNull(manager.connectedDevice.value)
        assertEquals(0, HidShadow.connectCalls.get())
    }

    @Test fun powerLossWithoutCallbackAndRejectedReportRetireTheHost() {
        val before = checkNotNull(manager.inputEpoch())
        HidShadow.states[device] = BluetoothProfile.STATE_DISCONNECTED
        HidShadow.rejectKeyboard.set(true)
        manager.sendKey(4, true)
        drainReports()
        assertNull(manager.inputEpoch())
        assertNull(manager.connectedDevice.value)
        assertEquals(HidLifecycleState.Error(HidFailure.LINK_DROPPED), manager.lifecycleState.value)
        assertFalse(manager.sendQueuedKey(before, 5, true))
    }

    @Test fun restorationWithMultipleHostsRequiresAnUnambiguousDestination() {
        val other = adapter.getRemoteDevice("00:11:22:33:44:66")
        HidShadow.states[other] = BluetoothProfile.STATE_CONNECTED
        fun restore() = ReflectionHelpers.callInstanceMethod<Unit>(manager, "publishRegisteredUiState",
            ClassParameter.from(Boolean::class.javaPrimitiveType!!, false))
        restore()
        assertEquals(device, manager.connectedDevice.value)
        ReflectionHelpers.getField<MutableStateFlow<BluetoothDevice?>>(manager, "_connectedDevice").value = null
        restore()
        assertNull(manager.inputEpoch())
        assertNull(manager.connectedDevice.value)
    }

    @Test fun hostMouseAndPhoneInterleaveWithoutWarpingOrReplayingRelativeMotion() {
        // A host mouse is independent of HID Device. Model its displacement between each
        // pair of phone reports, with no host-side pointer acceleration.
        for (insertion in 0..3) {
            HidShadow.events.clear()
            var x = 0
            var y = 0
            val phone = listOf(Triple(1, 7, -4), Triple(1, -3, 5), Triple(0, 0, 0))
            for (index in 0..3) {
                if (index == insertion) { x += 20; y -= 10 }
                if (index == 3) break
                val (buttons, dx, dy) = phone[index]
                manager.sendMouseReport(buttons.toByte(), dx.toByte(), dy.toByte(), 0)
                drainReports()
                val report = HidShadow.events.single().removePrefix("2=").split(", ").map { it.toInt() }
                assertEquals(listOf(buttons, dx, dy, 0), report)
                x += report[1]
                y += report[2]
                HidShadow.events.clear()
            }
            assertEquals(24, x)
            assertEquals(-9, y)
        }
    }

    @Test fun hostDisconnectWhileDraggingAndHoldingModifierRejectsLaterMotion() {
        HidShadow.events.clear()
        manager.sendKey(224, true)
        manager.sendMouseReport(1, 5, -4, 0)
        drainReports()
        assertEquals("2=1, 5, -4, 0", HidShadow.events.last())
        HidShadow.states[device] = BluetoothProfile.STATE_DISCONNECTED
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        val count = HidShadow.events.size
        manager.sendMouseReport(1, 12, 3, 1)
        manager.sendKey(4, true)
        drainReports()
        assertEquals(count, HidShadow.events.size)
        HidShadow.states[device] = BluetoothProfile.STATE_CONNECTED
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_CONNECTED)
        manager.sendKey(4, true)
        drainReports()
        assertEquals("1=0, 0, 4, 0, 0, 0, 0, 0", HidShadow.events.last())
    }

    @Test fun imeCommitReachesHidAsPressAndReleaseAndDiscardRetiresConnection() {
        HidShadow.events.clear()
        val bridge = PhoneKeyboardBridge(
            hostLayout = { HostLayouts.DEFAULT },
            unicodeMode = { UnicodeEntry.UnicodeEntryMode.OFF },
            modifiers = ModifierLatch(),
            emit = { strokes ->
                val epoch = checkNotNull(manager.inputEpoch())
                strokes.forEach { (code, down) -> assertTrue(manager.sendQueuedKey(epoch, code, down)) }
            },
        )
        val view = HidInputView(RuntimeEnvironment.getApplication(), bridge, {}, {}, {})
        val input = view.onCreateInputConnection(android.view.inputmethod.EditorInfo())
        assertTrue(input.commitText("a", 1))
        view.discardComposition()
        input.commitText("b", 1)
        ReflectionHelpers.getField<java.util.concurrent.ExecutorService>(manager, "reportExecutor")
            .submit {}.get(5, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals(listOf("1=0, 0, 4, 0, 0, 0, 0, 0", "1=0, 0, 0, 0, 0, 0, 0, 0"),
            HidShadow.events.toList())
    }

    @Test fun delayedImeStrokeCannotCrossHostOrSessionBoundary() {
        val first = checkNotNull(manager.inputEpoch())
        assertTrue(manager.sendQueuedKey(first, 4, true))
        manager.releaseAllInputs()
        assertFalse(manager.sendQueuedKey(first, 5, true))
        val second = checkNotNull(manager.inputEpoch())
        manager.disconnectDevice()
        awaitIdle()
        assertNull(manager.inputEpoch())
        for (host in listOf(device, adapter.getRemoteDevice("00:11:22:33:44:66"))) {
            HidShadow.states[host] = BluetoothProfile.STATE_CONNECTED
            HidShadow.callback!!.onConnectionStateChanged(host, BluetoothProfile.STATE_CONNECTED)
            assertEquals(host, manager.connectedDevice.value)
            assertFalse(manager.sendQueuedKey(second, 6, true))
            assertTrue(manager.sendQueuedKey(checkNotNull(manager.inputEpoch()), 6, false))
            manager.disconnectDevice()
            awaitIdle()
        }
    }

    private fun awaitIdle() = runBlocking {
        withTimeout(5_000) { while (ReflectionHelpers.getField<Any?>(manager, "sessionOperationJob") != null) delay(10) }
        synchronized(ReflectionHelpers.getField<Any>(manager, "connectionSelectionLock")) { Unit }
    }

    @Test fun disconnectClearsStaleUiWithoutUnregisteringEvenIfCallbackIsMissing() {
        assertEquals(device, manager.connectedDevice.value)
        manager.disconnectDevice()
        awaitIdle()
        assertNull(manager.connectedDevice.value)
        assertTrue(manager.serviceState.value is BluetoothState.PairingMode)
        assertEquals(1, HidShadow.disconnectCalls.get())
        assertEquals(0, HidShadow.unregisterCalls.get())
        assertEquals(0, HidShadow.registerCalls.get())
        assertFalse(manager.hasPendingConnection.value)
    }

    @Test fun settingsConnectionAfterDisconnectIsAdopted() {
        manager.disconnectDevice()
        awaitIdle()
        val other = adapter.getRemoteDevice("00:11:22:33:44:66")
        HidShadow.states[other] = BluetoothProfile.STATE_CONNECTED
        HidShadow.callback!!.onConnectionStateChanged(other, BluetoothProfile.STATE_CONNECTED)
        assertEquals(other, manager.connectedDevice.value)
        assertTrue(manager.serviceState.value is BluetoothState.Connected)
    }

    @Test fun failedSettingsHandshakeExposesHelpWithoutIssuingConnectionCommands() {
        manager.disconnectDevice()
        awaitIdle()
        val other = adapter.getRemoteDevice("00:11:22:33:44:66")
        HidShadow.states[other] = BluetoothProfile.STATE_CONNECTING
        HidShadow.callback!!.onConnectionStateChanged(other, BluetoothProfile.STATE_CONNECTING)
        assertEquals(HidLifecycleState.Connecting(other.address), manager.lifecycleState.value)
        // An unrelated old host's disconnect must not fail this handshake.
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        assertEquals(HidLifecycleState.Connecting(other.address), manager.lifecycleState.value)
        HidShadow.states[other] = BluetoothProfile.STATE_DISCONNECTED
        HidShadow.callback!!.onConnectionStateChanged(other, BluetoothProfile.STATE_DISCONNECTED)
        assertEquals(HidLifecycleState.Error(HidFailure.CONNECTION_REJECTED), manager.lifecycleState.value)
        assertEquals(0, HidShadow.connectCalls.get())
        assertEquals(1, HidShadow.disconnectCalls.get()) // Only the explicit setup disconnect.
        assertEquals(0, HidShadow.unregisterCalls.get())
    }

    @Test fun connectTapAdoptsExistingSettingsLinkWithoutRestartOrDuplicateConnect() = runBlocking {
        manager.connectDevice(device)
        withTimeout(5_000) { while (manager.hasPendingConnection.value) delay(10) }
        assertEquals(device, manager.connectedDevice.value)
        assertEquals(0, HidShadow.connectCalls.get())
        assertEquals(0, HidShadow.disconnectCalls.get())
        assertEquals(0, HidShadow.unregisterCalls.get())
    }

    @Test fun failedDisconnectKeepsActualStateAndCanBeRetried() {
        HidShadow.disconnectAccepted = false
        manager.disconnectDevice()
        awaitIdle()
        assertEquals(device, manager.connectedDevice.value)
        assertFalse(manager.hasPendingConnection.value)
        HidShadow.disconnectAccepted = true
        manager.disconnectDevice()
        awaitIdle()
        assertNull(manager.connectedDevice.value)
        assertEquals(0, HidShadow.unregisterCalls.get())
    }

    @Test fun staleDisconnectAndOldHostCannotReplaceCurrentLink() {
        val other = adapter.getRemoteDevice("00:11:22:33:44:66")
        HidShadow.states[other] = BluetoothProfile.STATE_CONNECTED
        HidShadow.callback!!.onConnectionStateChanged(other, BluetoothProfile.STATE_CONNECTED)
        assertEquals(device, manager.connectedDevice.value)
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        assertEquals(device, manager.connectedDevice.value)
        HidShadow.states[device] = BluetoothProfile.STATE_DISCONNECTED
        HidShadow.states.clear()
        HidShadow.callback!!.onConnectionStateChanged(device, BluetoothProfile.STATE_DISCONNECTED)
        assertNull(manager.connectedDevice.value)
    }

    @Test fun rejectedCleanupRemainsRecoverableInsteadOfClaimingReady() {
        HidShadow.unregisterAccepted = false
        manager.restartHidService()
        awaitIdle()
        assertEquals(0, HidShadow.registerCalls.get())
        assertTrue(manager.lifecycleState.value is HidLifecycleState.Error)
        assertTrue(manager.serviceState.value is BluetoothState.ReadyDisconnected)
        assertFalse(manager.hasPendingConnection.value)
        HidShadow.unregisterAccepted = true
        manager.restartHidService()
        awaitIdle()
        assertEquals(1, HidShadow.registerCalls.get())
    }

    @Test fun repeatedRestartWaitsForOldCallbackAndRegistersOnlyOnce() = runBlocking {
        HidShadow.deliverUnregisterCallback = false
        val oldCallback = HidShadow.callback!!
        manager.restartHidService()
        withTimeout(5_000) { while (HidShadow.unregisterCalls.get() == 0) delay(10) }
        repeat(10) { manager.restartHidService() }
        assertEquals(1, HidShadow.unregisterCalls.get())
        assertEquals(0, HidShadow.registerCalls.get())
        oldCallback.onAppStatusChanged(null, false)
        awaitIdle()
        assertEquals(1, HidShadow.registerCalls.get())
        assertTrue(manager.serviceState.value is BluetoothState.PairingMode)
        assertNull(manager.connectedDevice.value)
        assertFalse(manager.hasPendingConnection.value)
    }

    @Test fun unexpectedRegistrationLossClearsConnectedUiAndExposesRecovery() {
        HidShadow.callback!!.onAppStatusChanged(null, false)
        assertNull(manager.connectedDevice.value)
        assertTrue(manager.serviceState.value is BluetoothState.ReadyDisconnected)
        assertEquals(HidLifecycleState.Error(HidFailure.REGISTRATION_TIMEOUT), manager.lifecycleState.value)
        assertFalse(manager.hasPendingConnection.value)
    }
}
