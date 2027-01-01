package com.thedonmoose.farra

import android.app.Application
import android.content.Context
import android.content.Intent
import android.view.Display
import com.thedonmoose.farra.onboarding.OnboardingActivity
import com.thedonmoose.farra.onboarding.OnboardingSession
import com.thedonmoose.farra.onboarding.OnboardingState
import com.thedonmoose.farra.settings.createSettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LaunchActivityTest {

    private val app: Application get() = RuntimeEnvironment.getApplication()

    @After
    fun tearDown() = OnboardingSession.resetForTest()

    private fun launchedClass(): String? {
        Robolectric.buildActivity(LaunchActivity::class.java, Intent(Intent.ACTION_MAIN)).create()
        return shadowOf(app).nextStartedActivity?.component?.className
    }

    private fun completeSetup() {
        val store = createSettingsStore(app)
        store.save(store.load().copy(onboardingCompleted = true))
    }

    @Test
    fun freshInstallOpensSetupOnTheTopScreen() {
        Robolectric.buildActivity(LaunchActivity::class.java, Intent(Intent.ACTION_MAIN)).create()

        val started = shadowOf(app).peekNextStartedActivity()
        val options = shadowOf(app).nextStartedActivityForResult.options

        assertEquals(OnboardingActivity::class.java.name, started.component?.className)
        assertEquals(Display.DEFAULT_DISPLAY, options?.getInt("android.activity.launchDisplayId", -1))
    }

    private val prefs get() = app.getSharedPreferences("farra_settings", Context.MODE_PRIVATE)

    private fun updatedSinceInstall() {
        val info = shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName)
        info.firstInstallTime = 100
        info.lastUpdateTime = 200
    }

    @Test
    fun clearedStorageOnAnUpdatedApkOpensSetup() {
        updatedSinceInstall()
        prefs.edit().putBoolean("onboarding_completed", true).commit()
        prefs.edit().clear().commit()

        assertEquals(OnboardingActivity::class.java.name, launchedClass())
    }

    @Test
    fun savedSettingsWithoutTheOnboardingKeySkipSetup() {
        prefs.edit().putString("backend_mode", "AUTO").commit()

        assertEquals(MainActivity::class.java.name, launchedClass())
    }

    @Test
    fun aCompletedFlagAloneSkipsSetup() {
        prefs.edit().putBoolean("onboarding_completed", true).commit()

        assertEquals(MainActivity::class.java.name, launchedClass())
    }

    @Test
    fun unreadableSettingsOpenSetupInsteadOfCrashing() {
        prefs.edit().putString("onboarding_completed", "yes").commit()

        assertEquals(OnboardingActivity::class.java.name, launchedClass())
    }

    @Test
    fun completedSetupOpensFarra() {
        completeSetup()

        assertEquals(MainActivity::class.java.name, launchedClass())
    }

    @Test
    fun aRunningRerunIsBroughtBack() {
        completeSetup()
        OnboardingSession.start(OnboardingState(rerun = true))

        assertEquals(OnboardingActivity::class.java.name, launchedClass())
    }
}
