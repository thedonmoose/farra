package com.thedonmoose.farra

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.thedonmoose.farra.shizuku.ShizukuServiceController
import com.thedonmoose.farra.shizuku.ShizukuState
import com.thedonmoose.farra.touchpad.TouchpadAction
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val shizukuController = ShizukuServiceController(application).apply { start() }

    val state: StateFlow<ShizukuState> = shizukuController.state

    fun requestPermission() = shizukuController.requestPermission()

    fun connect() = shizukuController.connect()

    fun disconnect() = shizukuController.disconnect()

    fun refresh() = shizukuController.refresh()

    fun ensureUhidDevices() = shizukuController.ensureUhidDevices()

    fun destroyUhidDevices() = shizukuController.destroyUhidDevices()

    fun moveCursor(dx: Int, dy: Int) = shizukuController.moveCursor(dx, dy)

    fun sweepCursor() = shizukuController.sweepCursor()

    fun clickButton(buttonMask: Int) = shizukuController.clickButton(buttonMask)

    fun setButtonHeld(buttonMask: Int, down: Boolean) = shizukuController.setButtonHeld(buttonMask, down)

    fun setLeftButtonHeld(held: Boolean) = shizukuController.setLeftButtonHeld(held)

    fun onTouchpadAction(action: TouchpadAction) {
        when (action) {
            is TouchpadAction.Move -> shizukuController.dispatchTouchpadMove(action.dx, action.dy)
            is TouchpadAction.Scroll -> shizukuController.dispatchTouchpadScroll(action.vertical, action.horizontal)
            is TouchpadAction.TapClick -> shizukuController.tapClick(action.buttonMask)
            TouchpadAction.DragStart -> shizukuController.setTouchpadDragHeld(true)
            TouchpadAction.DragEnd -> shizukuController.setTouchpadDragHeld(false)
        }
    }

    fun scroll(vertical: Int, horizontal: Int) = shizukuController.scroll(vertical, horizontal)

    fun tapKey(usageCode: Int, shift: Boolean = false) = shizukuController.tapKey(usageCode, shift)

    fun typeText(text: String) = shizukuController.typeText(text)

    fun releaseAll() = shizukuController.releaseAll()

    override fun onCleared() {
        shizukuController.release()
    }
}
