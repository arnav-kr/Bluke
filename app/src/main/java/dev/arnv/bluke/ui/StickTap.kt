package dev.arnv.bluke.ui

/** A drag back to the origin is still a drag. Use event time so frame delays cannot change the result. */
internal class StickTap(private val down: Long, private val slop: Float) {
    private var moved = false
    fun move(distance: Float) {
        if (distance >= slop) moved = true
    }
    fun isClick(up: Long) = !moved && up - down in 0L until 250L
}

/** A delayed release belongs to one tap, never to a new tap, hold or session. */
internal class StickPulses {
    private val pending = androidx.compose.runtime.mutableStateMapOf<Int, Any>()
    fun active(index: Int) = index in pending
    fun start(index: Int) = Any().also { pending[index] = it }
    fun cancel(index: Int) { pending.remove(index) }
    fun clear() = pending.clear()
    fun finish(index: Int, token: Any): Boolean {
        if (pending[index] !== token) return false
        cancel(index)
        return true
    }
}
