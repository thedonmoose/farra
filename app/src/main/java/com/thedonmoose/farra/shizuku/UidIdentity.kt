package com.thedonmoose.farra.shizuku

enum class UidIdentity(
    val displayName: String,
    val isPrivilegedUid: Boolean,
) {
    ROOT("Root (UID 0)", isPrivilegedUid = true),
    SHELL("Shell (UID 2000)", isPrivilegedUid = true),
    OTHER("Unprivileged", isPrivilegedUid = false),
    ;

    companion object {
        const val ROOT_UID = 0
        const val SHELL_UID = 2000

        fun fromUid(uid: Int): UidIdentity = when (uid) {
            ROOT_UID -> ROOT
            SHELL_UID -> SHELL
            else -> OTHER
        }
    }
}
