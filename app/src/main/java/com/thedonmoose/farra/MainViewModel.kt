package com.thedonmoose.farra

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.ModifierBehavior
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.touchpad.TouchpadAction
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val runtime = FarraRuntime.acquire(application)
    private val backendController = runtime.backend

    val state: StateFlow<BackendUiState> = backendController.state

    val capsLockOn: StateFlow<Boolean> = backendController.capsLockOn

    val settings: StateFlow<AppSettings> = runtime.settings
    val settingsLoaded: StateFlow<Boolean> = runtime.settingsLoaded

    fun setBackendMode(mode: BackendMode) {
        runtime.update(applyBackendMode = true) { it.copy(backendMode = mode) }
    }

    fun setPointerSensitivity(pointerSensitivity: Float) {
        runtime.update { it.copy(pointerSensitivity = pointerSensitivity) }
    }

    fun setScrollSpeed(scrollSpeed: Float) {
        runtime.update { it.copy(scrollSpeed = scrollSpeed) }
    }

    fun setNaturalScroll(naturalScroll: Boolean) {
        runtime.update { it.copy(naturalScroll = naturalScroll) }
    }

    fun setPadLayout(padLayout: PadLayout) {
        runtime.update { it.copy(padLayout = padLayout) }
    }

    fun stepPadLayout(delta: Int) {
        runtime.update { it.copy(padLayout = PadLayout.entries.stepFrom(it.padLayout, delta)) }
    }

    fun stepKeyboardLayout(delta: Int) {
        runtime.update { it.copy(keyboardLayout = KeyboardLayoutId.entries.stepFrom(it.keyboardLayout, delta)) }
    }

    fun setHapticsEnabled(hapticsEnabled: Boolean) {
        runtime.update { it.copy(hapticsEnabled = hapticsEnabled) }
    }

    fun setKeypressPreviewEnabled(keypressPreviewEnabled: Boolean) {
        runtime.update { it.copy(keypressPreviewEnabled = keypressPreviewEnabled) }
    }

    fun setKeepScreenOn(keepScreenOn: Boolean) {
        runtime.update { it.copy(keepScreenOn = keepScreenOn) }
    }

    fun setRestoreTrigger(restoreTrigger: RestoreTrigger) {
        runtime.update { it.copy(restoreTrigger = restoreTrigger) }
    }

    fun setKeyboardLayout(keyboardLayout: KeyboardLayoutId) {
        runtime.update { it.copy(keyboardLayout = keyboardLayout) }
    }

    fun setModifierBehavior(modifierBehavior: ModifierBehavior) {
        runtime.update { it.copy(modifierBehavior = modifierBehavior) }
    }

    fun setLongPressDragEnabled(enabled: Boolean) {
        runtime.update { it.copy(longPressDragEnabled = enabled) }
    }

    fun setLongPressDragTimeoutMs(timeoutMs: Int) {
        runtime.update { it.copy(longPressDragTimeoutMs = timeoutMs) }
    }

    fun completeOnboarding() {
        runtime.update { it.copy(onboardingCompleted = true) }
    }

    fun resetSettingsToDefaults() {
        runtime.update(applyBackendMode = true) { it.resetToDefaults() }
    }

    fun requestPermission() = backendController.requestPermission()

    fun connect() = backendController.connect()

    fun disconnect() = backendController.disconnect()

    fun refresh(onChecked: () -> Unit = {}) = backendController.refresh(onChecked)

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

    fun quit(onFinished: () -> Unit) = runtime.quit(onFinished)

    override fun onCleared() = runtime.release()
}

internal fun <T> List<T>.stepFrom(current: T, delta: Int): T = this[(indexOf(current) + delta).mod(size)]
