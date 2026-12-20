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
        connectionTargetAddress, pending, checkingLink)

internal fun diagnose(service: BluetoothState, session: SessionSnapshot, access: Boolean, system: HostSystem): Diagnosis {
    val (summary, fix) = when {
        service == BluetoothState.Unsupported -> R.string.ui_bluetooth_not_supported to Fix.RETURN
        !access || service == BluetoothState.PermissionRequired -> R.string.assist_permission to Fix.PERMISSION
        service == BluetoothState.BluetoothOff -> R.string.assist_off to Fix.RADIO
        session.phase == SessionPhase.BLOCKED -> R.string.assist_unavailable to Fix.CHECK
        session.phase == SessionPhase.RECOVER -> R.string.ui_service_title to Fix.RESTART
        session.inputEnabled -> R.string.assist_connected to Fix.RETURN
        session.phase == SessionPhase.STARTING -> R.string.assist_start to Fix.CHECK
        session.phase == SessionPhase.CHECKING_LINK -> R.string.ui_still_checking to Fix.RETURN
        session.busy -> R.string.assist_link to Fix.RETURN
        session.failure == HidFailure.LINK_DROPPED -> R.string.ui_connection_lost to Fix.RETURN
        session.phase == SessionPhase.FAILED -> R.string.ui_couldnt_connect to Fix.RETURN
        else -> R.string.assist_ready to Fix.RETURN
    }
    val steps = when {
        service == BluetoothState.Unsupported -> listOf(R.string.ui_support_depends_on_the_phone_firmware_exposing_android_s_bluetooth_hid_d)
        fix == Fix.RADIO -> listOf(R.string.ui_turn_on_bluetooth, R.string.assist_restore)
        fix == Fix.PERMISSION -> listOf(R.string.ui_to_act_as_a_keyboard_and_connect_to_your_devices_we_need_the_following_p)
        fix == Fix.RESTART -> listOf(R.string.ui_service_detail, R.string.assist_restore)
        session.phase == SessionPhase.STARTING -> listOf(R.string.ui_start_detail, R.string.assist_restore)
        fix == Fix.CHECK -> listOf(R.string.assist_restore)
        session.inputEnabled -> listOfNotNull(R.string.assist_focus,
            R.string.ui_apple_hosts_may_pair_but_can_restrict_composite_keyboard_pointer_or_game.takeIf {
                system == HostSystem.IOS || system == HostSystem.MAC
            }, R.string.assist_layout, R.string.assist_voice)
        session.phase == SessionPhase.CHECKING_LINK -> listOf(R.string.ui_check_detail, system.tip)
        session.busy -> listOf(R.string.ui_waiting_pair_detail, system.tip)
        session.failure == HidFailure.CONNECTION_REJECTED -> listOf(R.string.ui_retry_once_and_accept_every_prompt_on_both_devices,
            system.tip, R.string.assist_repair)
        else -> listOfNotNull(system.tip,
            R.string.ui_scan_in_bluke_and_tap_the_host_name,
            R.string.ui_accept_the_matching_pairing_prompt_on_both_devices,
            R.string.assist_repair.takeIf { session.phase == SessionPhase.FAILED })
    }
    return Diagnosis(summary, fix, steps.distinct() + R.string.assist_final)
}
