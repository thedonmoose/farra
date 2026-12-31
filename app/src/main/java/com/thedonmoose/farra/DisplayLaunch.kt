package com.thedonmoose.farra

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent

internal fun Context.startOnDisplay(intent: Intent, displayId: Int) {
    try {
        startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
    } catch (_: RuntimeException) {
        startActivity(intent)
    }
}
