package com.thedonmoose.farra.restore

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class FarraActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_QUIT) return
        RestoreNotifier.cancel(context)
        RestoreSession.requestQuit()
    }

    companion object {
        const val ACTION_QUIT = "com.thedonmoose.farra.action.QUIT"
    }
}
