package com.thedonmoose.farra

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.restore.RestoreSession
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.ModifierBehavior
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.settings.PadSpineSide
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.settings.SettingsRepository
import com.thedonmoose.farra.settings.SplitThumbPadPosition
import com.thedonmoose.farra.settings.createSettingsStore
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.HidBackendController
import com.thedonmoose.farra.touchpad.TouchpadAction
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = SettingsRepository(
        storeProvider = { createSettingsStore(application) },
        loadOnInit = false,
    )
    private val backendController = HidBackendController(application)
    private val settingsExecutor = Executors.newSingleThreadExecutor()
    private val executorLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var released = false

    val state: StateFlow<BackendUiState> = backendController.state

    val capsLockOn: StateFlow<Boolean> = backendController.capsLockOn

    val settings: StateFlow<AppSettings> = settingsRepository.settings
    val settingsLoaded: StateFlow<Boolean> = settingsRepository.loaded

    init {
        settingsExecutor.execute {
            runCatching {
                val initial = settingsRepository.ensureLoaded()
                postToMain { backendController.start(initial.backendMode) }
            }.onFailure {
                Log.e(TAG, "Failed to load settings", it)
                postToMain { backendController.start(AppSettings().backendMode) }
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

    fun setPadLayout(padLayout: PadLayout) {
        updateSettings { it.copy(padLayout = padLayout) }
    }

    fun setPadSpineSide(padSpineSide: PadSpineSide) {
        updateSettings { it.copy(padSpineSide = padSpineSide) }
    }

    fun setHapticsEnabled(hapticsEnabled: Boolean) {
        updateSettings { it.copy(hapticsEnabled = hapticsEnabled) }
    }

    fun setKeypressPreviewEnabled(keypressPreviewEnabled: Boolean) {
        updateSettings { it.copy(keypressPreviewEnabled = keypressPreviewEnabled) }
    }

    fun setKeepScreenOn(keepScreenOn: Boolean) {
        updateSettings { it.copy(keepScreenOn = keepScreenOn) }
    }

    fun setRestoreTrigger(restoreTrigger: RestoreTrigger) {
        updateSettings { it.copy(restoreTrigger = restoreTrigger) }
    }

    fun setKeyboardLayout(keyboardLayout: KeyboardLayoutId) {
        updateSettings { it.copy(keyboardLayout = keyboardLayout) }
    }

    fun setSplitThumbPadPosition(splitThumbPadPosition: SplitThumbPadPosition) {
        updateSettings { it.copy(splitThumbPadPosition = splitThumbPadPosition) }
    }

    fun setModifierBehavior(modifierBehavior: ModifierBehavior) {
        updateSettings { it.copy(modifierBehavior = modifierBehavior) }
    }

    fun setLongPressDragEnabled(enabled: Boolean) {
        updateSettings { it.copy(longPressDragEnabled = enabled) }
    }

    fun setLongPressDragTimeoutMs(timeoutMs: Int) {
        updateSettings { it.copy(longPressDragTimeoutMs = timeoutMs) }
    }

    fun resetSettingsToDefaults() {
        updateSettings(applyBackendMode = true) { AppSettings() }
    }

    private fun isReleased(): Boolean = synchronized(executorLock) { released }

    private fun postToMain(block: () -> Unit) {
        mainHandler.post {
            if (!isReleased()) block()
        }
    }

    private fun updateSettings(
        applyBackendMode: Boolean = false,
        transform: (AppSettings) -> AppSettings,
    ) {
        synchronized(executorLock) {
            if (released) return
            settingsExecutor.execute {
                runCatching {
                    val updated = settingsRepository.update(transform)
                    if (applyBackendMode) {
                        postToMain { backendController.setBackendMode(updated.backendMode) }
                    }
                }.onFailure {
                    Log.e(TAG, "Failed to update settings", it)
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

    fun quit(onFinished: () -> Unit) {
        val finished = AtomicBoolean(false)
        val finishOnce = {
            if (finished.compareAndSet(false, true)) {
                mainHandler.post(onFinished)
            }
        }
        mainHandler.postDelayed(finishOnce, QUIT_TIMEOUT_MS)
        backendController.releaseAll()
        backendController.release { finishOnce() }
    }

    private val headlessQuit: (() -> Unit) -> Unit = { onFinished -> quit(onFinished) }

    init {
        RestoreSession.registerFallback(headlessQuit)
    }

    override fun onCleared() {
        RestoreSession.unregisterFallback(headlessQuit)
        backendController.releaseAll()
        backendController.release()
        synchronized(executorLock) {
            released = true
            settingsExecutor.shutdown()
        }
        mainHandler.removeCallbacksAndMessages(null)
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val QUIT_TIMEOUT_MS = 400L
    }
}
