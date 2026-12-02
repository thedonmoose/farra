package com.thedonmoose.farra.settings

import com.thedonmoose.farra.shizuku.BackendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {

    private class FakeSettingsStore(
        initial: AppSettings = AppSettings(),
    ) : SettingsStore {
        var current: AppSettings = initial
        var saveCalls: Int = 0
            private set

        override fun load(): AppSettings = current

        override fun save(settings: AppSettings) {
            saveCalls++
            current = settings
        }
    }

    @Test
    fun initLoadsAndSanitizesInitialSettings() {
        val store = FakeSettingsStore(
            initial = AppSettings(pointerSensitivity = 10f, scrollSpeed = Float.NaN),
        )
        val repository = SettingsRepository(store)

        assertEquals(AppSettings.MAX_POINTER_SENSITIVITY, repository.settings.value.pointerSensitivity, 1e-6f)
        assertEquals(AppSettings.DEFAULT_SCROLL_SPEED, repository.settings.value.scrollSpeed, 1e-6f)
        assertEquals(0, store.saveCalls)
    }

    @Test
    fun updateClampsAndPersistsOnlyWhenValueChanges() {
        val store = FakeSettingsStore()
        val repository = SettingsRepository(store)

        val first = repository.update { it.copy(pointerSensitivity = 3.5f, keepScreenOn = true) }
        assertEquals(AppSettings.MAX_POINTER_SENSITIVITY, first.pointerSensitivity, 1e-6f)
        assertTrue(first.keepScreenOn)
        assertEquals(first, repository.settings.value)
        assertEquals(1, store.saveCalls)

        val unchanged = repository.update { it.copy(pointerSensitivity = 9.9f) }
        assertEquals(first, unchanged)
        assertEquals(1, store.saveCalls)
    }

    @Test
    fun resetToDefaultsRestoresDefaultsAndSkipsDuplicateSave() {
        val store = FakeSettingsStore(
            initial = AppSettings(
                pointerSensitivity = 2.0f,
                scrollSpeed = 0.5f,
                naturalScroll = false,
                hapticsEnabled = false,
                keepScreenOn = true,
                backendMode = BackendMode.SHIZUKU,
            ),
        )
        val repository = SettingsRepository(store)

        val reset = repository.resetToDefaults()
        assertEquals(AppSettings(), reset)
        assertEquals(AppSettings(), repository.settings.value)
        assertFalse(repository.settings.value.keepScreenOn)
        assertEquals(1, store.saveCalls)

        repository.resetToDefaults()
        assertEquals(1, store.saveCalls)
    }
}
