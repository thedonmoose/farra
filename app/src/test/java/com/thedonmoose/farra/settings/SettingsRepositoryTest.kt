package com.thedonmoose.farra.settings

import com.thedonmoose.farra.shizuku.BackendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {

    private class FakeSettingsStore(
        initial: AppSettings = AppSettings(),
    ) : SettingsStore {
        var current: AppSettings = initial
        var failLoad: Boolean = false
        var loadCalls: Int = 0
            private set
        var saveCalls: Int = 0
            private set

        override fun load(): AppSettings {
            loadCalls++
            if (failLoad) throw IllegalStateException("load failed")
            return current
        }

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
    fun updatePersistsRestoreTrigger() {
        val store = FakeSettingsStore()
        val repository = SettingsRepository(store)

        val updated = repository.update { it.copy(restoreTrigger = RestoreTrigger.NOTIFICATION) }

        assertEquals(RestoreTrigger.NOTIFICATION, updated.restoreTrigger)
        assertEquals(RestoreTrigger.NOTIFICATION, repository.settings.value.restoreTrigger)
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
                keypressPreviewEnabled = false,
                keepScreenOn = true,
                backendMode = BackendMode.SHIZUKU,
                restoreTrigger = RestoreTrigger.NOTIFICATION,
            ),
        )
        val repository = SettingsRepository(store)

        val reset = repository.resetToDefaults()
        assertEquals(AppSettings(), reset)
        assertEquals(AppSettings(), repository.settings.value)
        assertFalse(repository.settings.value.keepScreenOn)
        assertTrue(repository.settings.value.keypressPreviewEnabled)
        assertEquals(1, store.saveCalls)

        repository.resetToDefaults()
        assertEquals(1, store.saveCalls)
    }

    @Test
    fun deferredLoadSkipsStoreAccessUntilEnsureLoadedOrUpdate() {
        var providerCalls = 0
        val store = FakeSettingsStore(
            initial = AppSettings(
                pointerSensitivity = 1.6f,
                keepScreenOn = true,
                backendMode = BackendMode.DIRECT_UINPUT,
            ),
        )
        val repository = SettingsRepository(
            storeProvider = {
                providerCalls++
                store
            },
            loadOnInit = false,
        )

        assertEquals(0, providerCalls)
        assertEquals(0, store.loadCalls)
        assertEquals(AppSettings(), repository.settings.value)

        val loaded = repository.ensureLoaded()
        assertEquals(1, providerCalls)
        assertEquals(1, store.loadCalls)
        assertEquals(1.6f, loaded.pointerSensitivity, 1e-6f)
        assertTrue(loaded.keepScreenOn)
        assertEquals(BackendMode.DIRECT_UINPUT, loaded.backendMode)

        repository.ensureLoaded()
        assertEquals(1, store.loadCalls)
    }

    @Test
    fun updateBeforeEnsureLoadedPreservesPersistedFields() {
        val store = FakeSettingsStore(
            initial = AppSettings(
                pointerSensitivity = 1.8f,
                keepScreenOn = true,
                backendMode = BackendMode.SHIZUKU,
            ),
        )
        val repository = SettingsRepository(
            storeProvider = { store },
            loadOnInit = false,
        )

        val updated = repository.update { it.copy(naturalScroll = false) }
        assertEquals(1.8f, updated.pointerSensitivity, 1e-6f)
        assertTrue(updated.keepScreenOn)
        assertEquals(BackendMode.SHIZUKU, updated.backendMode)
        assertFalse(updated.naturalScroll)
        assertEquals(1, store.loadCalls)
        assertEquals(1, store.saveCalls)

        repository.ensureLoaded()
        assertEquals(1, store.loadCalls)
        assertFalse(repository.settings.value.naturalScroll)
    }

    @Test
    fun loadedIsFalseUntilEnsureLoadedWhenLoadOnInitIsDisabled() {
        val repository = SettingsRepository(storeProvider = { FakeSettingsStore() }, loadOnInit = false)
        assertFalse(repository.loaded.value)

        repository.ensureLoaded()

        assertTrue(repository.loaded.value)
    }

    @Test
    fun loadedIsTrueImmediatelyWhenLoadOnInitIsEnabled() {
        val repository = SettingsRepository(FakeSettingsStore())

        assertTrue(repository.loaded.value)
    }

    @Test
    fun failedLoadYieldsDefaultsAndNextUpdateSavesWithoutRetryingLoad() {
        val store = FakeSettingsStore().apply { failLoad = true }
        val repository = SettingsRepository(storeProvider = { store }, loadOnInit = false)

        assertThrows(IllegalStateException::class.java) { repository.ensureLoaded() }

        assertTrue(repository.loaded.value)
        assertEquals(AppSettings(), repository.settings.value)
        assertEquals(0, store.saveCalls)

        val updated = repository.update { it.copy(keepScreenOn = true) }

        assertEquals(1, store.loadCalls)
        assertEquals(1, store.saveCalls)
        assertEquals(AppSettings().copy(keepScreenOn = true), updated)
        assertEquals(updated, store.current)
    }
}
