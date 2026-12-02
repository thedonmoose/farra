package com.thedonmoose.farra.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(private val store: SettingsStore) {
    private val lock = Any()
    private val mutableSettings = MutableStateFlow(store.load().sanitized())

    val settings: StateFlow<AppSettings> = mutableSettings.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings): AppSettings = synchronized(lock) {
        val current = mutableSettings.value
        val next = transform(current).sanitized()
        if (next != current) {
            store.save(next)
            mutableSettings.value = next
        }
        next
    }

    fun resetToDefaults(): AppSettings = update { AppSettings() }
}
