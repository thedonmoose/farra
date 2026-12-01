package com.thedonmoose.farra.shizuku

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
    ) : ShizukuState {
        val identity: UidIdentity = UidIdentity.fromUid(uid)
    }
    data class Error(val message: String) : ShizukuState
}
