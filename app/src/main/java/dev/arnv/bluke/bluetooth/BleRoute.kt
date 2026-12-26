package dev.arnv.bluke.bluetooth

/** A host is usable only after it enables an input report. Expanding its
 * capabilities preserves held keys. Losing any capability retires queued work. */
internal data class BleRoute<T>(val host: T? = null, val reports: Set<Int> = emptySet()) {
    val ready = host != null && reports.any { it in 1..4 }
    fun invalidates(previous: BleRoute<T>) =
        previous.host != host || !reports.containsAll(previous.reports)

    fun accepts(id: Int, ticket: Long, current: Long, closed: Boolean) =
        !closed && ready && ticket == current && id in 1..4 && id in reports
}
