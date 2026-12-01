package com.thedonmoose.farra.uhid

import java.io.IOException

class UhidManager internal constructor(
    private val transportFactory: () -> UhidTransport,
) {
    constructor() : this({ AndroidUhidTransport() })

    private val lock = Any()
    private val mouseState = MouseReportState()
    private val keyboardState = KeyboardReportState()

    private var mouseDevice: UhidDevice? = null
    private var keyboardDevice: UhidDevice? = null

    fun ensureDevices(): String? = synchronized(lock) {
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
            )
            mouseDevice = createdMouse
            keyboardDevice = createdKeyboard
            null
        } catch (t: Throwable) {
            runCatching { createdMouse?.destroy() }
            mouseDevice = null
            keyboardDevice = null
            t.message ?: t::class.java.simpleName
        }
    }

    fun destroyDevices() {
        synchronized(lock) {
            releaseAndDestroyUnlocked()
        }
    }

    fun isReady(): Boolean = synchronized(lock) {
        isReadyUnlocked()
    }

    fun move(dx: Int, dy: Int) {
        synchronized(lock) {
            val device = mouseDevice ?: return
            sendInputOrReset(device, mouseState.move(dx, dy))
        }
    }

    fun button(buttonMask: Int, down: Boolean) {
        synchronized(lock) {
            val device = mouseDevice ?: return
            sendInputOrReset(device, mouseState.button(buttonMask, down))
        }
    }

    fun scroll(vertical: Int, horizontal: Int) {
        synchronized(lock) {
            val device = mouseDevice ?: return
            sendInputOrReset(device, mouseState.scroll(vertical, horizontal))
        }
    }

    fun key(usageCode: Int, down: Boolean) {
        synchronized(lock) {
            val device = keyboardDevice ?: return
            val report = keyboardState.key(usageCode, down) ?: return
            sendInputOrReset(device, report)
        }
    }

    fun releaseAll() {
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
    }

    private fun releaseAndDestroyUnlocked() {
        releaseAllUnlocked()
        destroyDevicesUnlocked()
    }
}
