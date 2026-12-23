package com.thedonmoose.farra.uhid

import java.io.IOException

class UhidManager internal constructor(
    private val transportFactory: () -> UhidTransport,
) : HidBackend {
    constructor() : this({ AndroidUhidTransport() })

    private val lock = Any()
    private val mouseState = MouseReportState()
    private val keyboardState = KeyboardReportState()

    private var mouseDevice: UhidDevice? = null
    private var keyboardDevice: UhidDevice? = null

    private val capsStateLock = Any()
    private var capsListener: CapsLockListener? = null
    private var lastCapsLockOn: Boolean? = null

    override fun ensureDevices(): String? = synchronized(lock) {
        if (isReadyUnlocked()) return@synchronized null

        releaseAndDestroyUnlocked()

        var createdMouse: UhidDevice? = null
        return@synchronized try {
            createdMouse = UhidDevice.create(
                transport = transportFactory(),
                config = UhidProtocol.MOUSE_CONFIG,
                reportDescriptor = HidDescriptors.MOUSE_REPORT_DESCRIPTOR,
            )
            val createdKeyboard = UhidDevice.create(
                transport = transportFactory(),
                config = UhidProtocol.KEYBOARD_CONFIG,
                reportDescriptor = HidDescriptors.KEYBOARD_REPORT_DESCRIPTOR,
                onCapsLock = ::onCapsLockChanged,
            )
            mouseDevice = createdMouse
            keyboardDevice = createdKeyboard
            null
        } catch (t: Throwable) {
            runCatching { createdMouse?.destroy() }
            mouseDevice = null
            keyboardDevice = null
            synchronized(capsStateLock) {
                lastCapsLockOn = null
                capsListener?.invoke(false)
            }
            t.message ?: t::class.java.simpleName
        }
    }

    override fun setCapsLockListener(listener: CapsLockListener?) {
        synchronized(capsStateLock) {
            capsListener = listener
            val cached = lastCapsLockOn
            if (listener != null && cached != null) {
                listener(cached)
            }
        }
    }

    internal fun clearCapsLockListenerIfSame(expected: CapsLockListener) {
        synchronized(capsStateLock) {
            if (capsListener === expected) {
                capsListener = null
            }
        }
    }

    private fun onCapsLockChanged(on: Boolean) {
        synchronized(capsStateLock) {
            lastCapsLockOn = on
            capsListener?.invoke(on)
        }
    }

    override fun destroyDevices() {
        synchronized(lock) {
            releaseAndDestroyUnlocked()
        }
    }

    override fun isReady(): Boolean = synchronized(lock) {
        isReadyUnlocked()
    }

    override fun move(dx: Int, dy: Int) {
        synchronized(lock) {
            val device = mouseDevice ?: return
            sendInputOrReset(device, mouseState.move(dx, dy))
        }
    }

    override fun button(buttonMask: Int, down: Boolean) {
        synchronized(lock) {
            val device = mouseDevice ?: return
            sendInputOrReset(device, mouseState.button(buttonMask, down))
        }
    }

    override fun scroll(vertical: Int, horizontal: Int) {
        synchronized(lock) {
            val device = mouseDevice ?: return
            sendInputOrReset(device, mouseState.scroll(vertical, horizontal))
        }
    }

    override fun key(usageCode: Int, down: Boolean) {
        synchronized(lock) {
            val device = keyboardDevice ?: return
            val report = keyboardState.key(usageCode, down) ?: return
            sendInputOrReset(device, report)
        }
    }

    override fun releaseAll() {
        synchronized(lock) {
            if (releaseAllUnlocked()) {
                destroyDevicesUnlocked()
            }
        }
    }

    private fun isReadyUnlocked(): Boolean =
        mouseDevice?.isOpen == true && keyboardDevice?.isOpen == true

    private fun sendInputOrReset(device: UhidDevice, report: ByteArray) {
        try {
            device.sendInput(report)
        } catch (e: IOException) {
            releaseAndDestroyUnlocked()
            throw IllegalStateException(
                "UHID input write failed: ${e.message ?: e::class.java.simpleName}",
                e,
            )
        }
    }

    private fun releaseAllUnlocked(): Boolean {
        val mouseReport = mouseState.releaseAll()
        val keyboardReport = keyboardState.releaseAll()
        var failed = false
        mouseDevice?.let { device ->
            if (runCatching { device.sendInput(mouseReport) }.isFailure) {
                failed = true
            }
        }
        keyboardDevice?.let { device ->
            if (runCatching { device.sendInput(keyboardReport) }.isFailure) {
                failed = true
            }
        }
        return failed
    }

    private fun destroyDevicesUnlocked() {
        runCatching { mouseDevice?.destroy() }
        runCatching { keyboardDevice?.destroy() }
        mouseDevice = null
        keyboardDevice = null
        synchronized(capsStateLock) {
            lastCapsLockOn = null
        }
    }

    private fun releaseAndDestroyUnlocked() {
        releaseAllUnlocked()
        destroyDevicesUnlocked()
    }
}
