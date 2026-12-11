package com.thedonmoose.farra.restore

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class FarraActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_QUIT) return
        val appContext = context.applicationContext
        val pending = goAsync()
        val route = RestoreSession.requestQuit {
            removeAppTasks(appContext)
            pending.finish()
        }
        if (route == RestoreSession.QuitRoute.ACTIVITY) {
            pending.finish()
            return
        }
        RestoreCoordinator.dismissAll(appContext)
        if (route == RestoreSession.QuitRoute.NONE) {
            removeAppTasks(appContext)
            pending.finish()
        }
    }

    private fun removeAppTasks(context: Context) {
        runCatching {
            context.getSystemService(ActivityManager::class.java)?.appTasks?.forEach { it.finishAndRemoveTask() }
        }
    }

    companion object {
        const val ACTION_QUIT = "com.thedonmoose.farra.action.QUIT"
    }
}
