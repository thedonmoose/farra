package com.thedonmoose.farra.shizuku

import com.thedonmoose.farra.uhid.HidDescriptors

enum class BackendMode(val label: String) {
    AUTO("Auto"),
    DIRECT_UINPUT("Direct"),
    SHIZUKU("Shizuku"),
}

enum class ActiveBackend(val displayName: String) {
    DIRECT_UINPUT("Direct (/dev/uinput)"),
    SHIZUKU("Shizuku (/dev/uhid)"),
}

data class UhidUiState(
    val uhidReady: Boolean = false,
    val uhidError: String? = null,
    val heldButtonsMask: Int = 0,
    val lastAction: String? = null,
) {
    val heldLeftButton: Boolean
        get() = (heldButtonsMask and HidDescriptors.BUTTON_LEFT) != 0

    val heldRightButton: Boolean
        get() = (heldButtonsMask and HidDescriptors.BUTTON_RIGHT) != 0
}

sealed interface ConnectionState {
    data object ProbingDirect : ConnectionState
    data class DirectError(val message: String) : ConnectionState
    data object NotInstalled : ConnectionState
    data object WaitingForBinder : ConnectionState
    data class UnsupportedVersion(val version: Int) : ConnectionState
    data class PermissionRequired(val permanentlyDenied: Boolean) : ConnectionState
    data class Disconnected(val backend: ActiveBackend) : ConnectionState
    data object Binding : ConnectionState
    data class Connected(
        val backend: ActiveBackend,
        val uid: Int,
        val pid: Int,
        val shizukuVersion: Int? = null,
        val uhid: UhidUiState = UhidUiState(),
    ) : ConnectionState {
        val identity: UidIdentity = UidIdentity.fromUid(uid)
    }
    data class Error(val message: String) : ConnectionState
}

data class BackendUiState(
    val mode: BackendMode = BackendMode.AUTO,
    val fallbackDiagnostic: String? = null,
    val connection: ConnectionState = ConnectionState.ProbingDirect,
) {
    val activeBackend: ActiveBackend?
        get() = when (val current = connection) {
            is ConnectionState.Connected -> current.backend
            is ConnectionState.Disconnected -> current.backend
            ConnectionState.ProbingDirect,
            is ConnectionState.DirectError,
            -> ActiveBackend.DIRECT_UINPUT

            ConnectionState.NotInstalled,
            ConnectionState.WaitingForBinder,
            is ConnectionState.UnsupportedVersion,
            is ConnectionState.PermissionRequired,
            ConnectionState.Binding,
            is ConnectionState.Error,
            -> ActiveBackend.SHIZUKU
        }
}
