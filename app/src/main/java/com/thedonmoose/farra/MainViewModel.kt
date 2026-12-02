package com.thedonmoose.farra

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.SettingsRepository
import com.thedonmoose.farra.settings.createSettingsStore
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.HidBackendController
import com.thedonmoose.farra.touchpad.TouchpadAction
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = SettingsRepository(
        storeProvider = { createSettingsStore(application) },
        loadOnInit = false,
    )
    private val backendController = HidBackendController(application)
    private val settingsExecutor = Executors.newSingleThreadExecutor()
    private val executorLock = Any()
    private var released = false

    val state: StateFlow<BackendUiState> = backendController.state
    val settings: StateFlow<AppSettings> = settingsRepository.settings

    init {
        settingsExecutor.execute {
            val initial = settingsRepository.ensureLoaded()
            if (!isReleased()) {
                backendController.start(initial.backendMode)
            }
        }
    }

    fun setBackendMode(mode: BackendMode) {
        updateSettings(applyBackendMode = true) { it.copy(backendMode = mode) }
    }

    fun setPointerSensitivity(pointerSensitivity: Float) {
        updateSettings { it.copy(pointerSensitivity = pointerSensitivity) }
    }

    fun setScrollSpeed(scrollSpeed: Float) {
        updateSettings { it.copy(scrollSpeed = scrollSpeed) }
    }

    fun setNaturalScroll(naturalScroll: Boolean) {
        updateSettings { it.copy(naturalScroll = naturalScroll) }
    }

    fun setHapticsEnabled(hapticsEnabled: Boolean) {
        updateSettings { it.copy(hapticsEnabled = hapticsEnabled) }
    }

    fun setKeepScreenOn(keepScreenOn: Boolean) {
        updateSettings { it.copy(keepScreenOn = keepScreenOn) }
    }

    fun resetSettingsToDefaults() {
        updateSettings(applyBackendMode = true) { AppSettings() }
    }

    private fun isReleased(): Boolean = synchronized(executorLock) { released }

    private fun updateSettings(
        applyBackendMode: Boolean = false,
        transform: (AppSettings) -> AppSettings,
    ) {
        synchronized(executorLock) {
            if (released) return
            settingsExecutor.execute {
                val updated = settingsRepository.update(transform)
                if (applyBackendMode && !isReleased()) {
                    backendController.setBackendMode(updated.backendMode)
                }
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
        backendController.releaseAll()
        synchronized(executorLock) {
            if (released) return
            released = true
            settingsExecutor.execute {
                backendController.release()
            }
            settingsExecutor.shutdown()
        }
        try {
            if (!settingsExecutor.awaitTermination(500, TimeUnit.MILLISECONDS)) {
                backendController.release()
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            backendController.release()
        }
    }
}
