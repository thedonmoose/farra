package com.thedonmoose.farra.touchpad

sealed interface TouchpadAction {
    data class Move(val dx: Int, val dy: Int) : TouchpadAction

    data class Scroll(val vertical: Int, val horizontal: Int) : TouchpadAction

    data class TapClick(val buttonMask: Int) : TouchpadAction

    data object DragStart : TouchpadAction

    data object DragEnd : TouchpadAction
}

fun interface TouchpadActionListener {
    fun onAction(action: TouchpadAction)
}
