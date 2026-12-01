package com.thedonmoose.farra.shizuku

enum class UidIdentity(
    val displayName: String,
    val hasUhidPrivilege: Boolean,
) {
    ROOT("Root (UID 0)", hasUhidPrivilege = true),
    SHELL("Shell (UID 2000)", hasUhidPrivilege = true),
    OTHER("Unprivileged", hasUhidPrivilege = false),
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
