package com.thedonmoose.farra

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle

class LaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val targetDisplayId = selectLaunchDisplayId(this)
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = intent?.action ?: Intent.ACTION_MAIN
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(targetDisplayId)
        startActivity(launchIntent, options.toBundle())
        finish()
    }
}
