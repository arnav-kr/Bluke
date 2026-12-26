package dev.arnv.bluke.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.BluetoothGattCharacteristic as C
import android.bluetooth.BluetoothGattDescriptor as D
import android.bluetooth.le.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.compose.runtime.*
import java.util.UUID

internal enum class RelayIssue { ACCESS, RADIO, UNSUPPORTED, DROPPED, STALLED, SETUP }

internal fun relayIssue(access: Boolean, radio: Boolean, failure: RelayIssue): RelayIssue = when {
    !access -> RelayIssue.ACCESS
    !radio -> RelayIssue.RADIO
    else -> failure
}

// Return true only when the receiver disabled its last active report.
internal fun unsubscribeReport(id: Int, subscriptions: MutableSet<Int>,
    pending: ArrayDeque<Pair<Int, ByteArray>>): Boolean {
    if (!subscriptions.remove(id)) return false
    // A quick re-subscription must never replay an old press or motion.
    pending.removeAll { it.first == id }
    return subscriptions.isEmpty()
}

internal enum class RelayStatus { Starting, Advertising, AwaitingInput, Ready, Failed }

// A BLE link alone (including a connection for another service) is not proof of HID support.
internal class RelayHandshake<T> {
    private val readers = mutableSetOf<T>()
    fun read(peer: T) { readers.add(peer) }
    fun disconnect(peer: T) { readers.remove(peer) }
    fun waiting() = if (readers.isEmpty()) RelayStatus.Advertising else RelayStatus.AwaitingInput
}

internal fun neutralReports() = mapOf(1 to ByteArray(8), 2 to ByteArray(5),
    3 to buildGamepadReport(0, 0, 0f, 0f, 0f, 0f), 4 to ByteArray(2))

// Only fold queued, same-direction movement. Preserve neutral barriers, buttons, scroll and reversals.
internal fun mergePointerMotion(a: ByteArray, b: ByteArray): Boolean {
    if (a.size != 5 || b.size != 5 || a[0] != b[0]) return false
    for (i in 3..4) if (a[i].toInt() != 0 || b[i].toInt() != 0) return false
    if ((a[1].toInt() == 0 && a[2].toInt() == 0) || (b[1].toInt() == 0 && b[2].toInt() == 0)) return false
    for (i in 1..2) {
        if (a[i] * b[i] < 0 || a[i] + b[i] !in -127..127) return false
    }
    for (i in 1..2) a[i] = (a[i] + b[i]).toByte()
    return true
}

internal fun queueReleases(queue: ArrayDeque<Pair<Int, ByteArray>>, subscribed: Set<Int>) {
    queue.clear()
    neutralReports().forEach { (id, bytes) -> if (id in subscribed) queue.addLast(id to bytes) }
}

internal class RelayKeys {
    private val held = linkedSetOf<Int>()
    fun update(usage: Int, down: Boolean): ByteArray {
        if (down) held.add(usage) else held.remove(usage)
        val report = ByteArray(8)
        var slot = 2
        for (key in held) {
            if (key in 224..231) report[0] = (report[0].toInt() or (1 shl (key - 224))).toByte()
            else if (key in 1..223 && slot < report.size) report[slot++] = key.toByte()
        }
        return report
    }
}

private fun uuid(id: Int) = UUID.fromString("0000${id.toString(16)}-0000-1000-8000-00805f9b34fb")

// Each advertising attempt owns one server, one bonded subscriber and one serialized notification queue.
@SuppressLint("MissingPermission")
internal class BleRelay(
    private val context: Context,
    private val publish: (BluetoothDevice?, Set<Int>) -> Unit,
    private val leds: (Int) -> Unit,
    private var target: String? = null,
) {
    private val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
    private val history = PairingHistory(prefs)
    private val main = Handler.createAsync(Looper.getMainLooper())
    private var session: Link? = null
    private var manualTarget = false
    var paused by mutableStateOf(false)
        private set

    fun select(address: String) {
        target = address
        manualTarget = true
        start()
    }

    fun disconnect() {
        manualTarget = false
        target = null
        paused = true
        close()
    }
    val started get() = session != null
    var suspended = false
        private set
    fun resume() {
        if (paused) return
        if ((status == RelayStatus.Starting && !started) || suspended) start() else radioChanged()
    }
    fun suspendSession() {
        if (paused) return
        if (started || status == RelayStatus.Failed) {
            close()
            suspended = true
        }
    }
    private val recovery = RelayRecovery<BluetoothDevice>()
    var looping by mutableStateOf(false)
        private set
    var status by mutableStateOf(RelayStatus.Starting)
        private set
    var name by mutableStateOf<String?>(null)
        private set
    private var generation by mutableLongStateOf(0L)
    val attempt get() = generation
    var requestedHost by mutableStateOf<String?>(null)
        private set
    private val recoveryBudget = RecoveryBudget()
    var advertisedName by mutableStateOf<String?>(null)
        private set
    fun epoch() = generation.takeIf { status == RelayStatus.Ready && session?.subscriptions?.any { it in 1..4 } == true }
    fun supports(ids: Set<Int>) = session?.subscriptions?.containsAll(ids) == true
    var mapChanged by mutableStateOf(false)
        private set
    var issue by mutableStateOf(RelayIssue.SETUP)
        private set
    private fun available(fallback: RelayIssue): RelayIssue {
        val access = Build.VERSION.SDK_INT < 31 || listOf(android.Manifest.permission.BLUETOOTH_CONNECT,
            android.Manifest.permission.BLUETOOTH_ADVERTISE).all {
            context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (!access) return RelayIssue.ACCESS
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return RelayIssue.UNSUPPORTED
        return runCatching {
            when {
                !adapter.isEnabled -> RelayIssue.RADIO
                adapter.bluetoothLeAdvertiser == null -> RelayIssue.UNSUPPORTED
                else -> fallback
            }
        }.getOrDefault(RelayIssue.ACCESS)
    }

    private fun fail(reason: RelayIssue) {
        issue = available(reason)
        close()
    }

    fun forget(device: BluetoothDevice) {
        if (target == device.address) {
            target = null
            manualTarget = false
        }
        looping = recovery.forget(device)
        session?.forgetReader(device)
        if (session?.isPeer(device) == true) fail(RelayIssue.DROPPED)
    }
    fun radioChanged() {
        if (paused) return
        val cause = available(RelayIssue.SETUP)
        if (cause != RelayIssue.SETUP) fail(cause)
        else if (status == RelayStatus.Failed && (issue == RelayIssue.RADIO || issue == RelayIssue.ACCESS)) start()
    }

    fun start() {
        paused = false
        close()
        issue = available(RelayIssue.SETUP)
        if (issue != RelayIssue.SETUP) return
        status = RelayStatus.Starting
        runCatching { Link().also { session = it }.open() }.onFailure { fail(RelayIssue.SETUP) }
    }
    fun close() {
        suspended = false
        recovery.reset()
        looping = false
        val old = session
        session = null
        generation++
        publish(null, emptySet())
        name = null
        advertisedName = null
        requestedHost = null
        mapChanged = false
        status = RelayStatus.Failed
        old?.shutdown()
    }
    fun send(epoch: Long, id: Int, data: ByteArray) {
        if (epoch == epoch()) session?.enqueue(id, data)
    }
    fun release() {
        session?.neutralize()
    }

    private inner class Link : BluetoothGattServerCallback() {
        private val bluetooth = context.getSystemService(BluetoothManager::class.java)
        private val advertiser = checkNotNull(bluetooth.adapter.bluetoothLeAdvertiser)
        private lateinit var server: BluetoothGattServer
        private val service = BluetoothGattService(uuid(0x1812), BluetoothGattService.SERVICE_TYPE_PRIMARY)
        private val inputs = mutableMapOf<Int, C>()
        private val values = mutableMapOf<C, ByteArray>()
        private val refs = mutableMapOf<D, ByteArray>()
        val subscriptions = mutableStateSetOf<Int>()
        private var peer: BluetoothDevice? = null
        fun isPeer(device: BluetoothDevice) = peer == device
        private val handshake = RelayHandshake<BluetoothDevice>()
        fun forgetReader(device: BluetoothDevice) {
            if (requestedHost == device.address) {
                requestedHost = null
                reconnecting?.let { runCatching { server.cancelConnection(it) } }
                reconnecting = null
            }
            handshake.disconnect(device)
            if (status == RelayStatus.AwaitingInput) waitingState()
        }
        private fun waitingState() {
            if (peer == null) status = handshake.waiting()
        }
        private val retired = mutableSetOf<Int>()
        private val pending = ArrayDeque<Pair<Int, ByteArray>>()
        private var busy = false
        private var pointerSentAt = 0L
        private val completions = dev.arnv.bluke.PointerTiming("GATT completion")
        private val timeout = Runnable { if (session === this && busy) fail(RelayIssue.STALLED) }
        private fun dispatch(block: () -> Unit) {
            main.post { if (session === this) runCatching(block).onFailure { fail(if (peer == null) RelayIssue.SETUP else RelayIssue.DROPPED) } }
        }
        private var reconnecting: BluetoothDevice? = null
        private val links = mutableSetOf<BluetoothDevice>()
        private fun reconnectSaved() {
            if (peer != null || status != RelayStatus.Advertising || (!manualTarget && !prefs.getBoolean("auto_connect", true))) return
            val bonded = bluetooth.adapter.bondedDevices.associateBy { it.address }
            val address = savedReceiver(target ?: history.lastInputHost(), bonded.keys, history::lastWasRelay) ?: return
            val device = bonded[address]?.takeIf { manualTarget || history.usedRelay(address) } ?: return
            requestedHost = address
            // Ask Android to reconnect a known GATT client. A queued request is not proof of input.
            val queued = runCatching { server.connect(device, true) }.getOrDefault(false)
            if (queued) reconnecting = device
            android.util.Log.d("BlukeTransport", "Saved LE reconnect queued=$queued")
            main.postDelayed({
                if (session !== this || peer != null || device in links || status != RelayStatus.Advertising ||
                    requestedHost != address || (!manualTarget && !prefs.getBoolean("auto_connect", true))) return@postDelayed
                // Some dual-role stacks never initiate the passive connection. Try once directly.
                if (runCatching { device.bondState }.getOrNull() != BluetoothDevice.BOND_BONDED) return@postDelayed
                if (runCatching { server.connect(device, false) }.getOrDefault(false)) reconnecting = device
            }, 6000)
        }

        private var advertisingRequested = false
        private fun stopAdvertising() {
            if (!advertisingRequested) return
            advertiser.stopAdvertising(advertising)
            advertisingRequested = false
        }
        private val advertising = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) = dispatch {
                if (!advertisingRequested || peer != null) return@dispatch
                waitingState()
                runCatching { reconnectSaved() }
            }
            override fun onStartFailure(errorCode: Int) = dispatch {
                advertisingRequested = false
                if (peer == null) fail(if (errorCode == AdvertiseCallback.ADVERTISE_FAILED_FEATURE_UNSUPPORTED)
                    RelayIssue.UNSUPPORTED else RelayIssue.SETUP)
            }
        }
        private fun add(id: Int, bytes: ByteArray, props: Int = C.PROPERTY_READ, perms: Int = C.PERMISSION_READ_ENCRYPTED): C {
            val c = C(uuid(id), props, perms)
            values[c] = bytes
            check(service.addCharacteristic(c))
            return c
        }
        fun open() {
            server = checkNotNull(bluetooth.openGattServer(context, this))
            add(0x2a4a, byteArrayOf(0x11, 1, 0, 2))
            add(0x2a4b, SHARED_HID_DESCRIPTOR)
            add(0x2a4c, byteArrayOf(), C.PROPERTY_WRITE_NO_RESPONSE, C.PERMISSION_WRITE_ENCRYPTED)
            for ((id, bytes) in neutralReports() + (6 to ByteArray(12))) {
                val c = add(0x2a4d, bytes, C.PROPERTY_READ or C.PROPERTY_NOTIFY)
                inputs[id] = c
                check(c.addDescriptor(D(uuid(0x2902), D.PERMISSION_READ_ENCRYPTED or D.PERMISSION_WRITE_ENCRYPTED)))
                reference(c, id, 1)
            }
            for ((id, size) in listOf(1 to 1, 5 to 3)) {
                val c = add(0x2a4d, ByteArray(size), C.PROPERTY_READ or C.PROPERTY_WRITE or C.PROPERTY_WRITE_NO_RESPONSE,
                    C.PERMISSION_READ_ENCRYPTED or C.PERMISSION_WRITE_ENCRYPTED)
                reference(c, id, 2)
            }
            check(server.addService(service))
            main.postDelayed({ if (session === this && status == RelayStatus.Starting) fail(RelayIssue.SETUP) }, 10000)
        }
        private fun reference(c: C, id: Int, type: Int) {
            val d = D(uuid(0x2908), D.PERMISSION_READ_ENCRYPTED)
            refs[d] = byteArrayOf(id.toByte(), type.toByte())
            check(c.addDescriptor(d))
        }
        override fun onServiceAdded(result: Int, added: BluetoothGattService) = dispatch {
            check(result == BluetoothGatt.GATT_SUCCESS)
            if (peer != null || advertisingRequested) return@dispatch
            advertisedName = bluetooth.adapter.name?.takeIf { it.toByteArray().size in 1..29 }
            advertiser.startAdvertising(AdvertiseSettings.Builder().setConnectable(true)
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY).build(),
                AdvertiseData.Builder().addServiceUuid(ParcelUuid(service.uuid)).build(),
                AdvertiseData.Builder().setIncludeDeviceName(
                    advertisedName != null).build(), advertising)
            advertisingRequested = true
        }
        fun shutdown() {
            main.removeCallbacks(timeout)
            runCatching { stopAdvertising() }
            if (::server.isInitialized) {
                runCatching { peer?.let { server.cancelConnection(it) } }
                if (peer == null) runCatching { reconnecting?.let { server.cancelConnection(it) } }
                runCatching { server.close() }
            }
        }
        override fun onConnectionStateChange(device: BluetoothDevice, result: Int, state: Int) = dispatch {
            if (state == BluetoothProfile.STATE_CONNECTED && result == BluetoothGatt.GATT_SUCCESS) links.add(device)
            if (state == BluetoothProfile.STATE_DISCONNECTED) {
                links.remove(device)
                if (peer == null) looping = recovery.disconnected(device, android.os.SystemClock.elapsedRealtime())
                handshake.disconnect(device)
                if (device == peer) {
                    fail(RelayIssue.DROPPED)
                    val ticket = generation
                    if (prefs.getBoolean("auto_connect", true) && recoveryBudget.restart()) {
                        main.postDelayed({
                            if (ticket == generation && !suspended && issue == RelayIssue.DROPPED &&
                                prefs.getBoolean("auto_connect", true)) start()
                        }, 1200)
                    }
                }
                else if (status == RelayStatus.AwaitingInput) waitingState()
            }
        }
        private fun respond(device: BluetoothDevice, request: Int, offset: Int, bytes: ByteArray?) {
            val allowed = bytes != null && offset in 0..bytes.size && (peer == null || peer == device)
            if (allowed && peer == null && device.bondState == BluetoothDevice.BOND_BONDED) {
                recovery.read(device)
                handshake.read(device)
                waitingState()
            }
            server.sendResponse(device, request, if (allowed) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE,
                offset, if (allowed) bytes!!.copyOfRange(offset, bytes.size) else null)
        }
        override fun onCharacteristicReadRequest(d: BluetoothDevice, r: Int, o: Int, c: C) =
            dispatch { respond(d, r, o, values[c]) }
        override fun onDescriptorReadRequest(d: BluetoothDevice, r: Int, o: Int, descriptor: D) = dispatch {
            val id = inputs.entries.firstOrNull { it.value === descriptor.characteristic }?.key
            respond(d, r, o, refs[descriptor] ?: if (id in subscriptions) D.ENABLE_NOTIFICATION_VALUE else D.DISABLE_NOTIFICATION_VALUE)
        }
        override fun onCharacteristicWriteRequest(d: BluetoothDevice, r: Int, c: C, prepared: Boolean,
            response: Boolean, offset: Int, value: ByteArray) = dispatch {
            val ok = !prepared && offset == 0 && (peer == null || peer == d) &&
                ((c.uuid == uuid(0x2a4c) && value.size == 1) ||
                    (c !in inputs.values && c.uuid == uuid(0x2a4d) && values[c]?.size == value.size))
            if (ok && d == peer && refs[c.getDescriptor(uuid(0x2908))]?.firstOrNull()?.toInt() == 1 &&
                value.size == 1) leds(value[0].toInt())
            if (response) respond(d, r, 0, if (ok) byteArrayOf() else null)
        }
        override fun onDescriptorWriteRequest(d: BluetoothDevice, r: Int, descriptor: D, prepared: Boolean,
            response: Boolean, offset: Int, value: ByteArray) = dispatch {
            val id = inputs.entries.firstOrNull { it.value === descriptor.characteristic }?.key
            val enable = value.contentEquals(D.ENABLE_NOTIFICATION_VALUE)
            val ok = descriptor.uuid == uuid(0x2902) && id != null && (peer == null || peer == d) &&
                (target == null || target == d.address) &&
                d.bondState == BluetoothDevice.BOND_BONDED && !prepared && offset == 0 &&
                (enable || value.contentEquals(D.DISABLE_NOTIFICATION_VALUE))
            if (response) respond(d, r, 0, if (ok) byteArrayOf() else null)
            if (ok && enable) {
                if (peer == null) {
                    mapChanged = history.relayMapChanged(d.address)
                    reconnecting = null
                }
                peer = d
                name = d.name?.takeIf { it.isNotBlank() } ?: d.address
                stopAdvertising()
                if (subscriptions.add(checkNotNull(id))) {
                    updateSubscriptions(d)
                    if (retired.remove(id)) neutralReports()[id]?.let { enqueue(id, it) }
                }
            } else if (ok && id in subscriptions) {
                retired.add(id)
                if (unsubscribeReport(id, subscriptions, pending)) fail(RelayIssue.DROPPED)
                else updateSubscriptions(d)
            }
        }
        private fun updateSubscriptions(host: BluetoothDevice) {
            val usable = subscriptions.filterTo(mutableSetOf()) { it in 1..4 }
            if (usable.isNotEmpty()) {
                if (status != RelayStatus.Ready) {
                    history.relayConnected(host.address)
                    main.postDelayed({
                        if (session === this && peer == host && status == RelayStatus.Ready) recoveryBudget.ready()
                    }, 10_000)
                }
                target = null
                manualTarget = false
                recovery.reset()
                looping = false
            }
            status = if (usable.isEmpty()) RelayStatus.AwaitingInput else RelayStatus.Ready
            publish(host.takeIf { usable.isNotEmpty() }, usable)
        }
        fun neutralize() {
            // Leave the outstanding notification alone. Replace queued motion and presses
            // with a release barrier before the next input source can transmit.
            queueReleases(pending, subscriptions)
            runCatching { drain() }.onFailure { fail(RelayIssue.DROPPED) }
        }
        fun enqueue(id: Int, data: ByteArray) {
            if (id !in subscriptions) return
            val previous = pending.lastOrNull()
            if (id == 2 && previous?.first == 2 && mergePointerMotion(previous.second, data)) return
            if (id == 3 && previous?.first == 3 && replaceablePose(previous.second, data)) {
                data.copyInto(previous.second)
                return
            }
            if (pending.size >= 96) { fail(RelayIssue.STALLED); return }
            pending.addLast(id to data)
            runCatching { drain() }.onFailure { fail(RelayIssue.DROPPED) }
        }
        @Suppress("DEPRECATION")
        private fun drain() {
            if (busy) return
            while (pending.isNotEmpty() && pending.first().first !in subscriptions) pending.removeFirst()
            if (pending.isEmpty()) return
            val (id, bytes) = pending.removeFirst()
            val c = inputs.getValue(id)
            val host = checkNotNull(peer)
            busy = true
            if (dev.arnv.bluke.BuildConfig.DEBUG && id == 2) {
                pointerSentAt = android.os.SystemClock.uptimeMillis()
            }
            if (Build.VERSION.SDK_INT >= 33) check(server.notifyCharacteristicChanged(host, c, false, bytes) == BluetoothStatusCodes.SUCCESS)
            else {
                c.value = bytes
                check(server.notifyCharacteristicChanged(host, c, false))
            }
            main.postDelayed(timeout, 2000)
        }
        override fun onNotificationSent(device: BluetoothDevice, result: Int) = dispatch {
            if (peer != device || !busy) return@dispatch
            check(result == BluetoothGatt.GATT_SUCCESS)
            if (dev.arnv.bluke.BuildConfig.DEBUG && pointerSentAt != 0L) {
                completions.record(pointerSentAt, pending.size)
                pointerSentAt = 0L
            }
            main.removeCallbacks(timeout)
            busy = false
            drain()
        }
    }
}
