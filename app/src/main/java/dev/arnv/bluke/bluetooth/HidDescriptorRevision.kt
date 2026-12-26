package dev.arnv.bluke.bluetooth

import android.content.SharedPreferences
import androidx.core.content.edit

internal const val APPLE_PROFILE = "apple_keyboard_profile"
internal const val CURRENT_HID_DESCRIPTOR_REVISION = 6

// Legacy fallback only for installs without per-report snapshots. New pairings compare actual bytes.
internal enum class HidCapability(val changedAt: Int) {
    KEYBOARD(1), POINTER(6), CONTROLLER(6), CONSUMER(4);

    fun needsReview(observed: Int, dismissed: Int): Boolean =
        changedAt > 1 && observed < changedAt && dismissed < changedAt &&
            (observed > 0 || changedAt == CURRENT_HID_DESCRIPTOR_REVISION)
}

// A connection alone says nothing about the HID layout cached on the host.
internal class PairingHistory(
    private val prefs: SharedPreferences,
    private val standard: ReportLayout = standardReports,
    private val compatible: ReportLayout = appleReports,
) {
    private fun layout(profile: Boolean = apple) = if (profile) compatible else standard
    private fun snapshot(address: String) = key(address) + "_reports"
    private fun report(address: String, capability: HidCapability) = snapshot(address) + "_" + capability.name
    fun layoutChanged(address: String): Boolean {
        val previous = prefs.getString(snapshot(address), null)
        return if (previous != null) previous != layout().signature
        else observedRevision(address) in 1 until CURRENT_HID_DESCRIPTOR_REVISION || profileChanged(address)
    }
    private fun knownLink(address: String) = observedRevision(address) > 0 ||
        prefs.getBoolean(key(address) + "_linked", false) || address in fresh

    private val failures = mutableMapOf<String, Long>()

    // Only a subscribed, bonded BLE peer counts. Merely entering relay is not evidence.
    @Synchronized
    fun relayConnected(address: String) {
        rememberWorkingRoute(address, true)
        failures.remove(address)
        val prefix = key(address)
        prefs.edit {
            putBoolean(prefix + "_relay", true)
            if (!prefs.contains(prefix + "_ble_map")) putString(prefix + "_ble_map", standard.signature)
        }
    }

    private fun rememberWorkingRoute(address: String, ble: Boolean) {
        prefs.edit {
            putString("last_input_host", address)
            putBoolean("ble_transport", ble)
        }
    }

    fun usedRelay(address: String) = prefs.contains(key(address) + "_ble_map")
    fun usedClassic(address: String) = prefs.getBoolean(key(address) + "_linked", false)
    fun lastWasRelay(address: String) = prefs.getBoolean(key(address) + "_relay", false)
    fun lastInputHost() = prefs.getString("last_input_host", null)

    fun relayMapChanged(address: String) =
        prefs.getString(key(address) + "_ble_map", standard.signature) != standard.signature

    @Synchronized
    fun failedLink(address: String, reason: HidFailure, result: ConnectionResult,
        now: Long = android.os.SystemClock.elapsedRealtime(), bonded: Boolean = false): HidLifecycleState.Error {
        val recovery = when {
            result == ConnectionResult.DISCONNECT_TIMED_OUT -> LinkRecovery.PREVIOUS_HOST
            profileChanged(address) -> LinkRecovery.PROFILE_CHANGED
            prefs.getBoolean(key(address) + "_relay", false) -> {
                val last = failures.put(address, now)
                if (last != null && now - last in 1..120_000L) LinkRecovery.REPEATED
                else LinkRecovery.AFTER_RELAY
            }
            layoutChanged(address) -> LinkRecovery.REPORTS_CHANGED
            result == ConnectionResult.COMMAND_REJECTED -> LinkRecovery.COMMAND
            else -> {
                val last = failures.put(address, now)
                when {
                    last != null && now - last in 0..120_000L ->
                        LinkRecovery.REPEATED
                    bonded && !knownLink(address) -> LinkRecovery.EXISTING_PAIR
                    else -> null
                }
            }
        }
        return HidLifecycleState.Error(reason, address, recovery)
    }

    private val fresh = mutableMapOf<String, Boolean>()
    private val pairedAt = mutableMapOf<String, Long>()

    // A matching report layout cannot tell us when (or whether) the receiver saved the bond.
    @Synchronized
    fun recentlyPaired(address: String, now: Long = android.os.SystemClock.elapsedRealtime()): Boolean =
        pairedAt[address]?.let { now - it in 0L..120_000L } == true
    val apple get() = prefs.getBoolean(APPLE_PROFILE, false)
    private fun profileKey(address: String) = key(address) + "_apple"
    fun profileChanged(address: String) =
        observedRevision(address) > 0 && prefs.getBoolean(profileKey(address), false) != apple
    fun current(address: String) = !layoutChanged(address) && observedRevision(address) == CURRENT_HID_DESCRIPTOR_REVISION
    private fun profileDismiss(address: String) = key(address) + "_switch_" + apple

    private fun key(address: String) = "hid_pair_" + java.util.UUID.nameUUIDFromBytes(address.toByteArray())

    @Synchronized
    fun paired(address: String, registered: Boolean, active: Boolean, advertisedApple: Boolean = apple) {
        forgotten(address)
        if (registered) {
            pairedAt[address] = android.os.SystemClock.elapsedRealtime()
            fresh[address] = advertisedApple
            if (active) connected(address)
        }
    }

    @Synchronized
    fun forgotten(address: String) {
        fresh.remove(address)
        pairedAt.remove(address)
        failures.remove(address)
        val key = key(address)
        prefs.edit {
            if (lastInputHost() == address) remove("last_input_host")
            remove(profileKey(address))
            remove(key + "_relay")
            remove(key + "_ble_map")
            remove(key + "_linked")
            remove(snapshot(address))
            HidCapability.entries.forEach {
                remove(report(address, it))
                remove(report(address, it) + "_seen")
            }
            remove(key + "_switch_true")
            remove(key + "_switch_false")
            remove(key)
            remove(key + "_compact")
            remove(key + "_mouse")
            HidCapability.entries.forEach { remove(dismissKey(address, it)) }
        }
    }

    @Synchronized
    fun connected(address: String) {
        rememberWorkingRoute(address, false)
        failures.remove(address)
        if (!prefs.getBoolean(key(address) + "_linked", false)) prefs.edit { putBoolean(key(address) + "_linked", true) }
        if (prefs.contains(key(address) + "_relay")) prefs.edit { remove(key(address) + "_relay") }
        fresh.remove(address)?.let { advertised ->
            prefs.edit {
                putInt(key(address), CURRENT_HID_DESCRIPTOR_REVISION)
                putBoolean(profileKey(address), advertised)
                val sent = layout(advertised)
                putString(snapshot(address), sent.signature)
                sent.signatures.forEach { (capability, bytes) -> putString(report(address, capability), bytes) }
            }
        }
    }

    // Revision 5 is the layout with a four-byte pointer and fourteen-byte gamepad.
    // Unknown revisions and old app-wide acknowledgements do not prove a layout.
    fun compactMouse(address: String, hint: Boolean? = null) =
        prefs.getBoolean(key(address) + "_mouse", hint ?: (observedRevision(address) == 5))

    fun setCompactMouse(address: String, enabled: Boolean) {
        prefs.edit { putBoolean(key(address) + "_mouse", enabled) }
    }

    fun compactGamepad(address: String, hint: Boolean? = null) =
        prefs.getBoolean(key(address) + "_compact", hint ?: (observedRevision(address) == 5))

    fun setCompactGamepad(address: String, enabled: Boolean) {
        prefs.edit { putBoolean(key(address) + "_compact", enabled) }
    }

    fun promptKey(address: String) = key(address)
    fun dismissKey(address: String, capability: HidCapability) = key(address) + "_" + capability.name

    fun observedRevision(address: String) = prefs.getInt(key(address), 0).coerceAtLeast(0)

    fun shouldSuggest(address: String, capability: HidCapability): Boolean {
        if (apple && capability == HidCapability.CONTROLLER) return false
        if (profileChanged(address) || (apple && observedRevision(address) == 0))
            return !prefs.getBoolean(profileDismiss(address), false)
        val bytes = layout().signatures[capability] ?: return false
        if (prefs.getString(report(address, capability) + "_seen", null) == bytes) return false
        if (prefs.contains(snapshot(address))) return prefs.getString(report(address, capability), null) != bytes
        val saved = prefs.getInt(key(address), 0)
        // Early Lab builds stored a negative revision for a dismissed gamepad tip.
        val legacy = if (capability == HidCapability.CONTROLLER && saved < 0) -saved else 0
        return capability.needsReview(saved.coerceAtLeast(0), prefs.getInt(dismissKey(address, capability), legacy))
    }

    @Synchronized
    fun dismiss(address: String, capability: HidCapability) {
        if (profileChanged(address) || (apple && observedRevision(address) == 0))
            prefs.edit { putBoolean(profileDismiss(address), true) }
        else prefs.edit { putString(report(address, capability) + "_seen", layout().signatures[capability]) }
    }
}
