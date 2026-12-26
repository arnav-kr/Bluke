package dev.arnv.bluke

/** Debug counters only. No coordinates, keys or device identifiers. Called on the main thread. */
internal class PointerTiming(private val stage: String) {
    private var previous = 0L
    private var samples = 0
    private var gaps = 0
    private var longest = 0L
    private var slow = 0
    private var worst = 0L
    private var peak = 0

    fun record(start: Long, depth: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        val gap = now - previous
        previous = now
        if (gap in 0..500) {
            if (gap > 30) gaps++
            longest = maxOf(longest, gap)
        }
        val delay = now - start
        if (delay > 10) slow++
        worst = maxOf(worst, delay)
        peak = maxOf(peak, depth)
        if (++samples == 200) {
            android.util.Log.d("BlukeTiming", "$stage n=200 gapsOver30=$gaps maxGapMs=$longest over10=$slow maxDelayMs=$worst peakDepth=$peak")
            samples = 0
            gaps = 0
            longest = 0
            slow = 0
            worst = 0
            peak = 0
        }
    }
}
