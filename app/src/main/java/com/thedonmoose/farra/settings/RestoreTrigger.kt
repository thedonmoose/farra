package com.thedonmoose.farra.settings

enum class RestoreTrigger(val label: String) {
    NONE("None"),
    NOTIFICATION("Notification"),
    FLOATING_PILL("Floating Pill"),
}

data class RestorePermissions(
    val notificationsGranted: Boolean,
    val overlayGranted: Boolean,
)

fun RestoreTrigger.isPermissionGranted(permissions: RestorePermissions): Boolean = when (this) {
    RestoreTrigger.NONE -> true
    RestoreTrigger.NOTIFICATION -> permissions.notificationsGranted
    RestoreTrigger.FLOATING_PILL -> permissions.overlayGranted
}

fun resolveEffectiveRestoreTrigger(
    configured: RestoreTrigger,
    permissions: RestorePermissions,
): RestoreTrigger = if (configured.isPermissionGranted(permissions)) configured else RestoreTrigger.NONE

enum class RestoreSelectionStep { SAVE, REQUEST_NOTIFICATION_PERMISSION, REQUEST_OVERLAY_PERMISSION }

fun restoreSelectionStep(target: RestoreTrigger, permissions: RestorePermissions): RestoreSelectionStep =
    when {
        target.isPermissionGranted(permissions) -> RestoreSelectionStep.SAVE
        target == RestoreTrigger.NOTIFICATION -> RestoreSelectionStep.REQUEST_NOTIFICATION_PERMISSION
        else -> RestoreSelectionStep.REQUEST_OVERLAY_PERMISSION
    }
