package dev.arnv.bluke.bluetooth

/** Only successful input sessions count. Discovery, bonding and ACL links are insufficient. */
internal data class KnownRoutes(val classic: Boolean, val le: Boolean, val lastLe: Boolean) {
    fun chooseLe(explicit: Boolean?, accessory: Boolean, available: Boolean): Boolean =
        explicit ?: (available && le && (lastLe || accessory || !classic))

    fun canFallBack(fromLe: Boolean, protectedAccessory: Boolean): Boolean =
        if (fromLe) classic && !protectedAccessory else le
}

internal fun PairingHistory.routes(address: String) =
    KnownRoutes(usedClassic(address), usedRelay(address), lastWasRelay(address))

/** Never guess among multiple legacy pairings or substitute another host for a forgotten one. */
internal fun savedReceiver(
    saved: String?, bonded: Set<String>, usedLe: (String) -> Boolean,
): String? = if (saved != null) saved.takeIf { it in bonded } else bonded.singleOrNull(usedLe)

internal class RecoveryBudget {
    private var switched = false
    private var restarted = false
    fun ready() { switched = false; restarted = false }
    fun restart(): Boolean {
        if (restarted) return false
        restarted = true
        return true
    }
    fun switch(): Boolean {
        if (switched) return false
        switched = true
        return true
    }
}

/** A low-level Bluetooth link is a hint only. Never treat it as an input or a receiver. */
internal data class AccessoryArrival(val address: String, val at: Long) {
    fun recentFor(receiver: String, now: Long) = address != receiver && now - at in 0L..15_000L
}

internal fun isHidAccessoryClass(deviceClass: Int): Boolean {
    // Bluetooth Class of Device, Peripheral major class, keyboard / pointing bits or game controls.
    return deviceClass and 0x1f00 == 0x0500 &&
        (deviceClass and 0xc0 != 0 || deviceClass and 0x3c in setOf(0x04, 0x08))
}

internal enum class AccessoryAction { KEEP, OFFER, HANDOFF }

internal fun accessoryAction(
    le: Boolean, occupied: Boolean, receiver: String?, arrival: AccessoryArrival?, now: Long,
    savedLe: Boolean, automatic: Boolean, relayEnabled: Boolean
): AccessoryAction = when {
    !relayEnabled || le || occupied || receiver == null -> AccessoryAction.KEEP
    savedLe && automatic && arrival?.recentFor(receiver, now) == true -> AccessoryAction.HANDOFF
    else -> AccessoryAction.OFFER
}
