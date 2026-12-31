package com.thedonmoose.farra.settings

import android.app.Application
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OnboardingSettingsTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val prefs get() = context.getSharedPreferences("farra_settings", Context.MODE_PRIVATE)

    private fun installed(firstInstallMs: Long, lastUpdateMs: Long) {
        val info = shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName)
        info.firstInstallTime = firstInstallMs
        info.lastUpdateTime = lastUpdateMs
    }

    @Test
    fun freshInstallNeedsOnboarding() {
        installed(firstInstallMs = 100, lastUpdateMs = 100)

        assertFalse(createSettingsStore(context).load().onboardingCompleted)
    }

    @Test
    fun freshInstallStillNeedsOnboardingAfterAnUpdateThatFollowsTheFirstLaunch() {
        installed(firstInstallMs = 100, lastUpdateMs = 100)
        createSettingsStore(context).load()

        installed(firstInstallMs = 100, lastUpdateMs = 200)

        assertFalse(createSettingsStore(context).load().onboardingCompleted)
    }

    @Test
    fun choicesSavedDuringSetupDoNotCompleteIt() {
        installed(firstInstallMs = 100, lastUpdateMs = 100)
        val store = createSettingsStore(context)
        store.save(store.load().copy(padLayout = PadLayout.SPINE_LEFT))

        assertFalse(createSettingsStore(context).load().onboardingCompleted)
    }

    @Test
    fun upgradeWithoutAnySavedPreferenceSkipsOnboarding() {
        installed(firstInstallMs = 100, lastUpdateMs = 200)

        assertTrue(createSettingsStore(context).load().onboardingCompleted)
    }

    @Test
    fun savedPreferencesFromBeforeOnboardingSkipIt() {
        installed(firstInstallMs = 100, lastUpdateMs = 100)
        prefs.edit().putString("backend_mode", "AUTO").putString("pad_layout", "SPINE_RIGHT").commit()

        val settings = createSettingsStore(context).load()

        assertTrue(settings.onboardingCompleted)
        assertEquals(PadLayout.SPINE_RIGHT, settings.padLayout)
    }

    @Test
    fun completionPersists() {
        installed(firstInstallMs = 100, lastUpdateMs = 100)
        val repository = SettingsRepository(createSettingsStore(context))

        repository.update { it.copy(onboardingCompleted = true) }

        assertTrue(createSettingsStore(context).load().onboardingCompleted)
    }

    @Test
    fun resetToDefaultsKeepsCompletion() {
        val repository = SettingsRepository(createSettingsStore(context))
        repository.update { it.copy(onboardingCompleted = true, padLayout = PadLayout.SPINE_LEFT) }

        val reset = repository.resetToDefaults()

        assertEquals(AppSettings(onboardingCompleted = true), reset)
    }
}
