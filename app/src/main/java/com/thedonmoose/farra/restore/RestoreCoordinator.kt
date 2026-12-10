package com.thedonmoose.farra.restore

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.thedonmoose.farra.settings.RestorePermissions
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.settings.resolveEffectiveRestoreTrigger

object RestoreCoordinator {
    private var pill: FloatingPillController? = null

    fun permissions(context: Context): RestorePermissions {
        val manager = context.getSystemService(NotificationManager::class.java)
        val notifications = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED &&
            manager?.areNotificationsEnabled() == true &&
            manager.getNotificationChannel(RestoreNotifier.CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
        return RestorePermissions(
            notificationsGranted = notifications,
            overlayGranted = Settings.canDrawOverlays(context),
        )
    }

    fun activate(context: Context, configured: RestoreTrigger, displayId: Int) {
        val appContext = context.applicationContext
        dismissAll(appContext)
        when (resolveEffectiveRestoreTrigger(configured, permissions(appContext))) {
            RestoreTrigger.NONE -> Unit
            RestoreTrigger.NOTIFICATION -> RestoreNotifier.show(appContext)
            RestoreTrigger.FLOATING_PILL -> {
                val controller = pill ?: FloatingPillController(appContext).also { pill = it }
                controller.show(displayId)
            }
        }
    }

    fun dismissAll(context: Context) {
        RestoreNotifier.cancel(context.applicationContext)
        pill?.dismiss()
    }
}
