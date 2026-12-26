package dev.arnv.bluke.ui

import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.*

internal enum class HostSystem(val label: String, val tip: Int) {
    OTHER("", R.string.assist_pair), WINDOWS("Windows", R.string.assist_windows),
    MAC("Mac", R.string.assist_mac), IOS("iPhone / iPad", R.string.assist_ios),
    ANDROID("Android / TV", R.string.assist_android), LINUX("Linux", R.string.assist_linux),
    CHROME("ChromeOS", R.string.assist_chrome)
}

internal enum class Fix { PERMISSION, RADIO, RESTART, CHECK, RETURN }
internal data class Diagnosis(val message: Int, val action: Fix, val steps: List<Int>)

internal fun HomeUiState.session(service: BluetoothState = bluetoothState) =
    sessionSnapshot(service, hidLifecycleState, registered, connectedDevice?.address,
        connectionTargetAddress, pending, checkingLink).let { snapshot ->
        val target = snapshot.target
        if (snapshot.phase == SessionPhase.BUSY && target != null && pairingTarget == target &&
            bondedDevices.none { it.address == target }) snapshot.copy(awaitingBond = true)
        else snapshot
    }

internal val SessionSnapshot.waitDetail get() = when {
    awaitingBond -> R.string.ui_waiting_pair_detail
    target != null -> R.string.assist_reconnecting
    else -> R.string.ui_check_detail
}

internal fun diagnose(service: BluetoothState, session: SessionSnapshot, access: Boolean, system: HostSystem, freshPairing: Boolean = false, apple: Boolean = false, profileChanged: Boolean = false, search: PairingHint? = null, reportsChanged: Boolean = false): Diagnosis {
    val recovery = connectionGuide(session, false)?.takeIf { session.phase == SessionPhase.FAILED && session.recovery != null }
    val (summary, fix) = when {
        service == BluetoothState.Unsupported -> R.string.ui_bluetooth_not_supported to Fix.RETURN
        !access || service == BluetoothState.PermissionRequired -> R.string.assist_permission to Fix.PERMISSION
        service == BluetoothState.BluetoothOff -> R.string.assist_off to Fix.RADIO
        session.phase == SessionPhase.BLOCKED -> R.string.assist_unavailable to Fix.CHECK
        session.phase == SessionPhase.RECOVER -> R.string.ui_service_title to Fix.RESTART
        session.inputEnabled -> R.string.assist_connected to Fix.RETURN
        session.phase == SessionPhase.STARTING -> R.string.assist_start to Fix.CHECK
        session.phase == SessionPhase.CHECKING_LINK -> R.string.ui_still_checking to Fix.RETURN
        session.busy -> (if (session.awaitingBond) R.string.assist_link else R.string.ui_connecting) to Fix.RETURN
        recovery != null -> recovery.title to Fix.RETURN
        search != null -> search.title to Fix.RETURN
        session.failure == HidFailure.LINK_DROPPED -> R.string.ui_connection_lost to Fix.RETURN
        session.phase == SessionPhase.FAILED -> R.string.ui_couldnt_connect to Fix.RETURN
        else -> R.string.assist_ready to Fix.RETURN
    }
    val steps = when {
        service == BluetoothState.Unsupported -> listOf(R.string.ui_support_depends_on_the_phone_firmware_exposing_android_s_bluetooth_hid_d)
        fix == Fix.RADIO -> listOf(R.string.ui_turn_on_bluetooth, R.string.assist_restore)
        fix == Fix.PERMISSION -> listOf(R.string.ui_to_act_as_a_keyboard_and_connect_to_your_devices_we_need_the_following_p)
        fix == Fix.RESTART -> listOfNotNull(serviceGuide(session.failure).detail,
            R.string.remote_busy.takeIf { session.failure == HidFailure.REGISTRATION_TIMEOUT }, R.string.assist_restore)
        session.phase == SessionPhase.STARTING -> listOf(R.string.ui_start_detail, R.string.assist_restore)
        fix == Fix.CHECK -> listOf(R.string.assist_restore)
        session.inputEnabled -> listOfNotNull(
            R.string.assist_mac_keys.takeIf { system == HostSystem.MAC },
            R.string.assist_mobile_keys.takeIf { system == HostSystem.IOS },
            R.string.assist_apple_limits.takeIf { apple },
            R.string.pairing_verified.takeIf { freshPairing }, R.string.assist_focus,
            R.string.ui_apple_hosts_may_pair_but_can_restrict_composite_keyboard_pointer_or_game.takeIf {
                system == HostSystem.IOS || system == HostSystem.MAC
            }, R.string.assist_layout, R.string.assist_voice)
        session.phase == SessionPhase.CHECKING_LINK -> listOf(R.string.ui_check_detail, system.tip)
        session.busy -> listOf(session.waitDetail)
        recovery != null -> when (session.recovery) {
            LinkRecovery.PREVIOUS_HOST -> listOf(recovery.detail, R.string.assist_restore)
            LinkRecovery.COMMAND -> listOf(recovery.detail, R.string.assist_restore, system.tip)
            LinkRecovery.PROFILE_CHANGED, LinkRecovery.REPORTS_CHANGED, LinkRecovery.REPEATED -> listOf(recovery.detail, system.tip)
            else -> listOf(recovery.detail, R.string.assist_restore, R.string.assist_repair, system.tip)
        }
        session.phase == SessionPhase.FAILED && session.failedHost != null -> listOf(
            R.string.ui_rejected_detail, R.string.assist_restore, R.string.assist_repair)
        search == PairingHint.VISIBLE -> listOf(R.string.visible_steps, system.tip, R.string.ui_waiting_pair_detail, R.string.pair_saved)
        search != null -> listOfNotNull(R.string.pair_filtered.takeIf { search == PairingHint.FILTERED },
            system.tip, R.string.ui_scan_in_bluke_and_tap_the_host_name, R.string.reverse_help, R.string.ui_waiting_pair_detail)
        session.failure == HidFailure.CONNECTION_REJECTED -> listOf(R.string.ui_retry_once_and_accept_every_prompt_on_both_devices,
            system.tip, if (freshPairing) R.string.pairing_verified else R.string.assist_repair)
        else -> listOfNotNull(system.tip,
            R.string.ui_scan_in_bluke_and_tap_the_host_name,
            R.string.ui_accept_the_matching_pairing_prompt_on_both_devices,
            R.string.reverse_help.takeIf { session.phase == SessionPhase.READY },
            (if (freshPairing) R.string.pairing_verified else R.string.assist_repair).takeIf { session.phase == SessionPhase.FAILED })
    }
    val profileSteps = when {
        fix != Fix.RETURN || service == BluetoothState.Unsupported || session.busy -> emptyList()
        recovery != null || search != null && !session.inputEnabled -> emptyList()
        profileChanged || reportsChanged -> listOf(R.string.assist_reports)
        session.inputEnabled -> emptyList()
        system == HostSystem.IOS && !apple -> listOf(R.string.apple_try)
        else -> emptyList()
    }
    val fallback = if (session.inputEnabled && system == HostSystem.IOS && !apple)
        listOf(R.string.apple_try) else emptyList()
    return Diagnosis(summary, fix, (profileSteps + steps + fallback).distinct() + R.string.assist_final)
}
