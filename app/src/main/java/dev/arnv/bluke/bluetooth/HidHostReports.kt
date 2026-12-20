package dev.arnv.bluke.bluetooth

/** State of one HID virtual cable. Android carries the report ID separately. */
internal class HidHostReports(val boot: Boolean = false, var leds: Byte = 0) {
    private val inputs = arrayOf(
        byteArrayOf(), ByteArray(8), ByteArray(if (boot) 3 else 4),
        buildGamepadReport(0, 0, 0f, 0f, 0f, 0f), buildConsumerControlReport(null)
    )

    fun encode(id: Int, bytes: ByteArray): ByteArray? = when {
        id !in 1..4 || boot && id > 2 -> null
        boot && id == 2 -> bytes.copyOf(3)
        else -> bytes
    }

    @Synchronized fun accepted(id: Int, bytes: ByteArray) {
        if (id == 2) {
            // Only the held buttons persist. A read must never move the pointer twice.
            inputs[2][0] = bytes[0]
        } else {
            bytes.copyInto(inputs[id])
        }
    }

    @Synchronized fun read(id: Int): ByteArray? =
        if (id in 1..4 && (!boot || id <= 2)) inputs[id].copyOf() else null
}
