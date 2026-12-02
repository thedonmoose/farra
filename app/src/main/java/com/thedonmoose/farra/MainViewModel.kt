package com.thedonmoose.farra

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.SettingsRepository
import com.thedonmoose.farra.settings.createSettingsStore
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.HidBackendController
import com.thedonmoose.farra.touchpad.TouchpadAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = SettingsRepository(
        storeProvider = { createSettingsStore(application) },
        loadOnInit = false,
    )
    private val backendController = HidBackendController(application)
    private val backendStartLock = Any()
    private var released = false

    val state: StateFlow<BackendUiState> = backendController.state
    val settings: StateFlow<AppSettings> = settingsRepository.settings

    init {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.ensureLoaded()
            synchronized(backendStartLock) {
                if (!released) {
                    backendController.start(settingsRepository.settings.value.backendMode)
                }
            }
        }
    }

    fun setBackendMode(mode: BackendMode) {
        val updated = settingsRepository.update { it.copy(backendMode = mode) }
        synchronized(backendStartLock) {
            if (!released) {
                backendController.setBackendMode(updated.backendMode)
            }
        }
    }

    fun setPointerSensitivity(pointerSensitivity: Float) {
        settingsRepository.update { it.copy(pointerSensitivity = pointerSensitivity) }
    }

    fun setScrollSpeed(scrollSpeed: Float) {
        settingsRepository.update { it.copy(scrollSpeed = scrollSpeed) }
    }

    fun setNaturalScroll(naturalScroll: Boolean) {
        settingsRepository.update { it.copy(naturalScroll = naturalScroll) }
    }

    fun setHapticsEnabled(hapticsEnabled: Boolean) {
        settingsRepository.update { it.copy(hapticsEnabled = hapticsEnabled) }
    }

    fun setKeepScreenOn(keepScreenOn: Boolean) {
        settingsRepository.update { it.copy(keepScreenOn = keepScreenOn) }
    }

    fun resetSettingsToDefaults() {
        val defaults = settingsRepository.resetToDefaults()
        synchronized(backendStartLock) {
            if (!released) {
                backendController.setBackendMode(defaults.backendMode)
            }
        }
    }

    fun requestPermission() = backendController.requestPermission()

    fun connect() = backendController.connect()

    fun disconnect() = backendController.disconnect()

    fun refresh() = backendController.refresh()

    fun ensureUhidDevices() = backendController.ensureUhidDevices()

    fun destroyUhidDevices() = backendController.destroyUhidDevices()

    fun moveCursor(dx: Int, dy: Int) = backendController.moveCursor(dx, dy)

    fun sweepCursor() = backendController.sweepCursor()

    fun clickButton(buttonMask: Int) = backendController.clickButton(buttonMask)

    fun setButtonHeld(buttonMask: Int, down: Boolean) = backendController.setButtonHeld(buttonMask, down)

    fun setLeftButtonHeld(held: Boolean) = backendController.setLeftButtonHeld(held)

    fun onTouchpadAction(action: TouchpadAction) {
        when (action) {
            is TouchpadAction.Move -> backendController.dispatchTouchpadMove(action.dx, action.dy)
            is TouchpadAction.Scroll -> backendController.dispatchTouchpadScroll(action.vertical, action.horizontal)
            is TouchpadAction.TapClick -> backendController.tapClick(action.buttonMask)
            TouchpadAction.DragStart -> backendController.setTouchpadDragHeld(true)
            TouchpadAction.DragEnd -> backendController.setTouchpadDragHeld(false)
        }
    }

    fun onKeyboardAction(action: KeyboardAction) {
        when (action) {
            is KeyboardAction.KeyDown -> backendController.dispatchKey(action.usageCode, true)
            is KeyboardAction.KeyUp -> backendController.dispatchKey(action.usageCode, false)
        }
    }

    fun scroll(vertical: Int, horizontal: Int) = backendController.scroll(vertical, horizontal)

    fun tapKey(usageCode: Int, shift: Boolean = false) = backendController.tapKey(usageCode, shift)

    fun typeText(text: String) = backendController.typeText(text)

    fun releaseAll() = backendController.releaseAll()

    override fun onCleared() {
        synchronized(backendStartLock) {
            released = true
            backendController.release()
        }
    }
}
