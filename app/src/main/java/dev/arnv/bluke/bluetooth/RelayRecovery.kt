package dev.arnv.bluke.bluetooth

// Count only peers that actually read this HID service while bonded. Other BLE
// clients (watches, audio and companion apps) also generate connection callbacks.
internal class RelayRecovery<T> {
    private val reading = mutableSetOf<T>()
    private val previousDrop = mutableMapOf<T, Long>()
    private var looping: T? = null

    fun read(peer: T) {
        reading.add(peer)
    }

    fun disconnected(peer: T, now: Long): Boolean {
        if (reading.remove(peer)) {
            val previous = previousDrop.put(peer, now)
            if (previous != null && now - previous in 1..120_000L) looping = peer
            else if (looping == peer) looping = null
        }
        return looping != null
    }

    fun forget(peer: T): Boolean {
        reading.remove(peer)
        previousDrop.remove(peer)
        if (looping == peer) looping = null
        return looping != null
    }

    fun reset() {
        reading.clear()
        previousDrop.clear()
        looping = null
    }
}

internal enum class RelayAdvice { WAIT, RETRY, RECEIVER, PHONE, FLAPPING }

internal fun relayAdvice(status: RelayStatus?, delayed: Boolean, retried: Boolean, looping: Boolean): RelayAdvice =
    when {
        status != RelayStatus.Advertising && status != RelayStatus.AwaitingInput -> RelayAdvice.WAIT
        looping -> RelayAdvice.FLAPPING
        !delayed -> RelayAdvice.WAIT
        !retried -> RelayAdvice.RETRY
        status == RelayStatus.AwaitingInput -> RelayAdvice.PHONE
        else -> RelayAdvice.RECEIVER
    }
