package com.thedonmoose.farra.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(
    private val storeProvider: () -> SettingsStore,
    loadOnInit: Boolean = true,
) {
    constructor(store: SettingsStore) : this({ store }, loadOnInit = true)

    private val lock = Any()
    private val store: SettingsStore by lazy(LazyThreadSafetyMode.NONE) { storeProvider() }
    private var populated = false
    private val mutableSettings = MutableStateFlow(AppSettings())
    private val mutableLoaded = MutableStateFlow(false)

    init {
        if (loadOnInit) {
            ensureLoaded()
        }
    }

    val settings: StateFlow<AppSettings> = mutableSettings.asStateFlow()
    val loaded: StateFlow<Boolean> = mutableLoaded.asStateFlow()

    fun ensureLoaded(): AppSettings = synchronized(lock) {
        loadLocked()
    }

    private fun loadLocked(): AppSettings {
        if (!populated) {
            try {
                mutableSettings.value = store.load().sanitized()
            } finally {
                populated = true
                mutableLoaded.value = true
            }
        }
        return mutableSettings.value
    }

    fun update(transform: (AppSettings) -> AppSettings): AppSettings = synchronized(lock) {
        val current = loadLocked()
        val next = transform(current).sanitized()
        if (next != current) {
            store.save(next)
            mutableSettings.value = next
        }
        next
    }

    fun resetToDefaults(): AppSettings = update { it.resetToDefaults() }
}
