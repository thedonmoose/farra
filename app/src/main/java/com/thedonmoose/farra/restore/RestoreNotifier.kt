package com.thedonmoose.farra.restore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.thedonmoose.farra.LaunchActivity
import com.thedonmoose.farra.R

internal object RestoreNotifier {
    internal const val CHANNEL_ID = "farra_restore"
    private const val NOTIFICATION_ID = 1001
    private const val REQUEST_RESTORE = 1
    private const val REQUEST_QUIT = 2

    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(manager)

        val restoreIntent = PendingIntent.getActivity(
            context,
            REQUEST_RESTORE,
            Intent(context, LaunchActivity::class.java).setAction(Intent.ACTION_MAIN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val quitIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_QUIT,
            Intent(context, FarraActionReceiver::class.java).setAction(FarraActionReceiver.ACTION_QUIT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_farra)
            .setContentTitle("Farra is running")
            .setContentText("Tap to restore the touchpad")
            .setContentIntent(restoreIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(Notification.Action.Builder(null, "Restore", restoreIntent).build())
            .addAction(Notification.Action.Builder(null, "Quit", quitIntent).build())
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    private fun ensureChannel(manager: NotificationManager) {
        val channel = NotificationChannel(CHANNEL_ID, "Restore Farra", NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}
