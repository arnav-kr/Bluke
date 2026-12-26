package dev.arnv.bluke.bluetooth

/** State of one HID virtual cable. Android carries the report ID separately. */
internal class HidHostReports(val boot: Boolean = false, var leds: Byte = 0, @Volatile var compactGamepad: Boolean = false,
    @Volatile var compactMouse: Boolean = false, val apple: Boolean = false) {
    private var mouseRequest = 0
    private var padRequest = 0

    // GET_REPORT is a read request, not descriptor negotiation. Require a matching
    // pair of sizes on this link. Hosts may include the one-byte report ID.
    fun observeInputRequest(id: Int, size: Int): Boolean? {
        if (apple || boot || size <= 0) return null
        when (id) {
            2 -> mouseRequest = size
            3 -> padRequest = size
            else -> return null
        }
        return when {
            mouseRequest == 4 && padRequest == 14 || mouseRequest == 5 && padRequest == 15 -> true
            mouseRequest == 5 && padRequest == 16 || mouseRequest == 6 && padRequest == 17 -> false
            else -> null
        }
    }

    private val inputs = arrayOf(
        byteArrayOf(), ByteArray(8), ByteArray(if (boot) 3 else 5),
        buildGamepadReport(0, 0, 0f, 0f, 0f, 0f), buildConsumerControlReport(null), byteArrayOf(), ByteArray(12)
    )

    fun encode(id: Int, bytes: ByteArray): ByteArray? = when {
        apple && id != 1 && id != 2 && id != 4 -> null
        (id !in 1..4 && id != 6) || boot && id > 2 -> null
        boot && id == 2 -> bytes.copyOf(3).also { it[0] = (it[0].toInt() and 7).toByte() }
        id == 2 && (apple || compactMouse) -> bytes.copyOf(4).also { it[0] = (it[0].toInt() and 7).toByte() }
        id == 3 && compactGamepad -> bytes.copyOf(14)
        else -> bytes
    }

    @Synchronized fun accepted(id: Int, bytes: ByteArray) {
        if (id == 2) {
            // Only the held buttons persist. A read must never move the pointer twice.
            inputs[2][0] = bytes[0]
        } else {
            if (id == 3 && bytes.size < inputs[id].size) inputs[id].fill(0)
            bytes.copyInto(inputs[id])
        }
    }

    @Synchronized fun read(id: Int): ByteArray? =
        if ((id in 1..4 || id == 6) && (!boot || id <= 2)) encode(id, inputs[id].copyOf()) else null
}
