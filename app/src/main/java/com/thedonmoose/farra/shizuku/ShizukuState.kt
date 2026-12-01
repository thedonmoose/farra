package com.thedonmoose.farra.shizuku

data class UhidUiState(
    val uhidReady: Boolean = false,
    val uhidError: String? = null,
    val heldLeftButton: Boolean = false,
    val lastAction: String? = null,
)

sealed interface ShizukuState {
    data object NotInstalled : ShizukuState
    data object WaitingForBinder : ShizukuState
    data class UnsupportedVersion(val version: Int) : ShizukuState
    data class PermissionRequired(val permanentlyDenied: Boolean) : ShizukuState
    data object Disconnected : ShizukuState
    data object Binding : ShizukuState
    data class Connected(
        val uid: Int,
        val pid: Int,
        val shizukuVersion: Int,
        val uhid: UhidUiState = UhidUiState(),
    ) : ShizukuState {
        val identity: UidIdentity = UidIdentity.fromUid(uid)
    }
    data class Error(val message: String) : ShizukuState
}
