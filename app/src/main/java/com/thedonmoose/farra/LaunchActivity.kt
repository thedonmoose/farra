package com.thedonmoose.farra

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import android.view.Display
import com.thedonmoose.farra.onboarding.OnboardingActivity
import com.thedonmoose.farra.onboarding.OnboardingSession
import com.thedonmoose.farra.settings.createSettingsStore

class LaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            if (needsOnboarding()) {
                startOnDisplay(OnboardingActivity.intent(this, rerun = false), Display.DEFAULT_DISPLAY)
                return
            }
            val targetDisplayId = selectLaunchDisplayId(this)
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                action = intent?.action ?: Intent.ACTION_MAIN
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (targetDisplayId == Display.DEFAULT_DISPLAY) {
                startActivity(launchIntent)
            } else {
                try {
                    val options = ActivityOptions.makeBasic().setLaunchDisplayId(targetDisplayId)
                    startActivity(launchIntent, options.toBundle())
                } catch (_: RuntimeException) {
                    startActivity(launchIntent)
                }
            }
        } finally {
            finish()
        }
    }

    private fun needsOnboarding(): Boolean =
        OnboardingSession.state.value != null || !createSettingsStore(this).load().onboardingCompleted
}
