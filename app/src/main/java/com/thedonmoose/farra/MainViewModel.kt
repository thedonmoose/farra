package com.thedonmoose.farra

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.HidBackendController
import com.thedonmoose.farra.touchpad.TouchpadAction
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val backendController = HidBackendController(application).apply { start() }

    val state: StateFlow<BackendUiState> = backendController.state

    fun setBackendMode(mode: BackendMode) = backendController.setBackendMode(mode)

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
        backendController.release()
    }
}
