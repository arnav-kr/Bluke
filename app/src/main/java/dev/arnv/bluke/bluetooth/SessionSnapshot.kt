package dev.arnv.bluke.bluetooth

enum class ScanProgress { IDLE, SEARCHING, COMPLETE, ERROR }

/** No Android calls or clocks. Both UI and the report gate use this decision. */
internal enum class SessionPhase { BLOCKED, STARTING, RECOVER, BUSY, CHECKING_LINK, READY, CONNECTED, FAILED }

internal data class SessionSnapshot(
    val phase: SessionPhase,
    val host: String? = null,
    val target: String? = null,
    val failure: HidFailure? = null,
    val failedHost: String? = null,
    val recovery: LinkRecovery? = null,
    val awaitingBond: Boolean = false,
) {
    val inputEnabled get() = phase == SessionPhase.CONNECTED
    val busy get() = phase == SessionPhase.BUSY || phase == SessionPhase.CHECKING_LINK
    val canOpenControls get() = inputEnabled || phase == SessionPhase.READY || phase == SessionPhase.FAILED
}

internal fun sessionSnapshot(
    service: BluetoothState,
    lifecycle: HidLifecycleState,
    registered: Boolean,
    device: String?,
    target: String?,
    pending: Boolean,
    reconciling: Boolean,
): SessionSnapshot {
    val error = lifecycle as? HidLifecycleState.Error
    val failure = error?.failure
    return when {
        service is BluetoothState.BluetoothOff || service is BluetoothState.PermissionRequired ||
            service is BluetoothState.Unsupported || service is BluetoothState.ProfileNotSupported ->
            SessionSnapshot(SessionPhase.BLOCKED)
        failure != null && failure != HidFailure.CONNECTION_REJECTED && failure != HidFailure.LINK_DROPPED ->
            SessionSnapshot(SessionPhase.RECOVER, failure = failure)
        service is BluetoothState.InitializingCapabilities || service is BluetoothState.CheckingCapabilities ||
            lifecycle is HidLifecycleState.BindingProxy || lifecycle is HidLifecycleState.Registering ->
            SessionSnapshot(SessionPhase.STARTING)
        pending || target != null || lifecycle is HidLifecycleState.Connecting ->
            SessionSnapshot(SessionPhase.BUSY, target = target ?: (lifecycle as? HidLifecycleState.Connecting)?.deviceAddress)
        !registered -> SessionSnapshot(SessionPhase.STARTING)
        reconciling -> SessionSnapshot(SessionPhase.CHECKING_LINK)
        failure != null -> SessionSnapshot(SessionPhase.FAILED, failure = failure,
            failedHost = error.failedHost, recovery = error.recovery)
        service is BluetoothState.Connected && lifecycle is HidLifecycleState.Connected &&
            device != null && device == lifecycle.deviceAddress -> SessionSnapshot(SessionPhase.CONNECTED, host = device)
        device != null || lifecycle is HidLifecycleState.Connected || service is BluetoothState.Connected ->
            SessionSnapshot(SessionPhase.CHECKING_LINK)
        else -> SessionSnapshot(SessionPhase.READY)
    }
}
