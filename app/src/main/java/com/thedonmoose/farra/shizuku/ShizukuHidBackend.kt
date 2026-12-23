package com.thedonmoose.farra.shizuku

import com.thedonmoose.farra.ICapsLockListener
import com.thedonmoose.farra.IFarraService
import com.thedonmoose.farra.uhid.CapsLockListener
import com.thedonmoose.farra.uhid.HidBackend

internal class ShizukuHidBackend(
    val service: IFarraService,
) : HidBackend {
    override fun ensureDevices(): String? = service.ensureUhidDevices()

    override fun destroyDevices() {
        service.destroyUhidDevices()
    }

    override fun isReady(): Boolean = service.isUhidReady()

    override fun move(dx: Int, dy: Int) {
        service.move(dx, dy)
    }

    override fun button(buttonMask: Int, down: Boolean) {
        service.button(buttonMask, down)
    }

    override fun scroll(vertical: Int, horizontal: Int) {
        service.scroll(vertical, horizontal)
    }

    override fun key(usageCode: Int, down: Boolean) {
        service.key(usageCode, down)
    }

    override fun releaseAll() {
        service.releaseAll()
    }

    override fun setCapsLockListener(listener: CapsLockListener?) {
        service.setCapsLockListener(
            listener?.let { callback ->
                object : ICapsLockListener.Stub() {
                    override fun onCapsLock(on: Boolean) = callback(on)
                }
            },
        )
    }
}
