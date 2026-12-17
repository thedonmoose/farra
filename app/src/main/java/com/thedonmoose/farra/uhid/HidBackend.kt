package com.thedonmoose.farra.uhid

interface HidBackend {
    fun ensureDevices(): String?

    fun destroyDevices()

    fun isReady(): Boolean

    fun move(dx: Int, dy: Int)

    fun button(buttonMask: Int, down: Boolean)

    fun scroll(vertical: Int, horizontal: Int)

    fun key(usageCode: Int, down: Boolean)

    fun releaseAll()

    fun setCapsLockListener(listener: CapsLockListener?) {}
}
