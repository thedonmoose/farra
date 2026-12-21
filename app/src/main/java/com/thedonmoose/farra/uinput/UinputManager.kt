package com.thedonmoose.farra.uinput

import com.thedonmoose.farra.uhid.CapsLockListener
import com.thedonmoose.farra.uhid.HidBackend
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.uhid.LedReports
import java.io.IOException

class UinputManager internal constructor(
    private val transport: UinputTransport,
) : HidBackend {
    constructor() : this(JniUinputTransport())

    private val lock = Any()
    private var mouseFd: Int = INVALID_FD
    private var keyboardFd: Int = INVALID_FD
    private var heldButtonsMask: Int = 0
    private val heldLinuxKeyCodes = LinkedHashSet<Int>()
    private var ledReader: LedReader? = null

    private val capsStateLock = Any()
    private var capsListener: CapsLockListener? = null
    private var lastCapsLockOn: Boolean? = null

    override fun ensureDevices(): String? = synchronized(lock) {
        if (isReadyUnlocked()) return@synchronized null

        releaseAndDestroyUnlocked()

        var createdMouse = INVALID_FD
        var createdKeyboard = INVALID_FD
        return@synchronized try {
            createdMouse = transport.createMouse()
            if (createdMouse < 0) {
                throw IOException("Invalid mouse uinput fd ($createdMouse)")
            }
            createdKeyboard = transport.createKeyboard(HidToLinuxKeyMap.allLinuxKeyCodes())
            if (createdKeyboard < 0) {
                throw IOException("Invalid keyboard uinput fd ($createdKeyboard)")
            }
            mouseFd = createdMouse
            keyboardFd = createdKeyboard
            heldButtonsMask = 0
            heldLinuxKeyCodes.clear()
            ledReader = LedReader(transport, createdKeyboard, ::onCapsLockChanged).also { it.start() }
            null
        } catch (t: Throwable) {
            if (createdMouse >= 0) {
                runCatching { transport.destroyDevice(createdMouse) }
            }
            if (createdKeyboard >= 0) {
                runCatching { transport.destroyDevice(createdKeyboard) }
            }
            mouseFd = INVALID_FD
            keyboardFd = INVALID_FD
            heldButtonsMask = 0
            heldLinuxKeyCodes.clear()
            synchronized(capsStateLock) {
                lastCapsLockOn = null
            }
            t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
        }
    }

    override fun setCapsLockListener(listener: CapsLockListener?) {
        val cached = synchronized(capsStateLock) {
            capsListener = listener
            if (listener != null) lastCapsLockOn else null
        }
        if (listener != null && cached != null) {
            listener(cached)
        }
    }

    private fun onCapsLockChanged(on: Boolean) {
        val listener = synchronized(capsStateLock) {
            lastCapsLockOn = on
            capsListener
        }
        listener?.invoke(on)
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
            val fd = mouseFd
            if (fd < 0 || (dx == 0 && dy == 0)) return
            emitOrReset { transport.emitMove(fd, dx, dy) }
        }
    }

    override fun button(buttonMask: Int, down: Boolean) {
        synchronized(lock) {
            val fd = mouseFd
            if (fd < 0) return
            val masked = buttonMask and HidDescriptors.BUTTON_MASK_ALL
            val nextMask = if (down) {
                heldButtonsMask or masked
            } else {
                heldButtonsMask and masked.inv()
            }
            val changed = heldButtonsMask xor nextMask
            if (changed == 0) return

            val changedCount = Integer.bitCount(changed)
            val codes = IntArray(changedCount)
            val values = IntArray(changedCount)
            var idx = 0
            for ((bit, linuxBtn) in HidToLinuxKeyMap.BUTTON_BIT_TO_LINUX) {
                if ((changed and bit) != 0) {
                    codes[idx] = linuxBtn
                    values[idx] = if ((nextMask and bit) != 0) 1 else 0
                    idx++
                }
            }
            emitOrReset { transport.emitKeyEvents(fd, codes, values) }
            heldButtonsMask = nextMask
        }
    }

    override fun scroll(vertical: Int, horizontal: Int) {
        synchronized(lock) {
            val fd = mouseFd
            if (fd < 0 || (vertical == 0 && horizontal == 0)) return
            emitOrReset { transport.emitScroll(fd, vertical, horizontal) }
        }
    }

    override fun key(usageCode: Int, down: Boolean) {
        synchronized(lock) {
            val fd = keyboardFd
            if (fd < 0) return
            val linuxCode = HidToLinuxKeyMap.toLinuxKeyCode(usageCode) ?: return
            if (down) {
                if (!heldLinuxKeyCodes.contains(linuxCode)) {
                    emitOrReset {
                        transport.emitKeyEvents(fd, intArrayOf(linuxCode), intArrayOf(1))
                    }
                    heldLinuxKeyCodes.add(linuxCode)
                }
            } else {
                if (heldLinuxKeyCodes.contains(linuxCode)) {
                    emitOrReset {
                        transport.emitKeyEvents(fd, intArrayOf(linuxCode), intArrayOf(0))
                    }
                    heldLinuxKeyCodes.remove(linuxCode)
                }
            }
        }
    }

    override fun releaseAll() {
        synchronized(lock) {
            if (releaseAllUnlocked()) {
                destroyDevicesUnlocked()
            }
        }
    }

    private fun isReadyUnlocked(): Boolean = mouseFd >= 0 && keyboardFd >= 0

    private inline fun emitOrReset(block: () -> Unit) {
        try {
            block()
        } catch (e: IOException) {
            releaseAndDestroyUnlocked()
            throw IllegalStateException(
                "uinput write failed: ${e.message ?: e::class.java.simpleName}",
                e,
            )
        }
    }

    private fun releaseAllUnlocked(): Boolean {
        val prevButtons = heldButtonsMask
        val prevKeys = if (heldLinuxKeyCodes.isEmpty()) IntArray(0) else heldLinuxKeyCodes.toIntArray()
        heldButtonsMask = 0
        heldLinuxKeyCodes.clear()

        var failed = false
        if (mouseFd >= 0 && prevButtons != 0) {
            val count = Integer.bitCount(prevButtons)
            val codes = IntArray(count)
            val values = IntArray(count)
            var idx = 0
            for ((bit, linuxBtn) in HidToLinuxKeyMap.BUTTON_BIT_TO_LINUX) {
                if ((prevButtons and bit) != 0) {
                    codes[idx] = linuxBtn
                    values[idx] = 0
                    idx++
                }
            }
            if (runCatching { transport.emitKeyEvents(mouseFd, codes, values) }.isFailure) {
                failed = true
            }
        }
        if (keyboardFd >= 0 && prevKeys.isNotEmpty()) {
            val values = IntArray(prevKeys.size)
            if (runCatching { transport.emitKeyEvents(keyboardFd, prevKeys, values) }.isFailure) {
                failed = true
            }
        }
        return failed
    }

    private fun destroyDevicesUnlocked() {
        ledReader?.stop()
        ledReader = null
        val mFd = mouseFd
        val kFd = keyboardFd
        mouseFd = INVALID_FD
        keyboardFd = INVALID_FD
        if (mFd >= 0) {
            runCatching { transport.destroyDevice(mFd) }
        }
        if (kFd >= 0) {
            runCatching { transport.destroyDevice(kFd) }
            val listener = synchronized(capsStateLock) {
                lastCapsLockOn = null
                capsListener
            }
            listener?.invoke(false)
        }
    }

    private fun releaseAndDestroyUnlocked() {
        releaseAllUnlocked()
        destroyDevicesUnlocked()
    }

    private class LedReader(
        private val transport: UinputTransport,
        private val fd: Int,
        private val onCaps: CapsLockListener,
    ) {
        @Volatile
        private var running = true
        private val thread = Thread(::run, "farra-uinput-led").apply { isDaemon = true }

        fun start() = thread.start()

        fun stop() {
            running = false
            thread.interrupt()
            runCatching { thread.join(STOP_JOIN_MS) }
        }

        private fun run() {
            val buffer = IntArray(EVENT_CAPACITY * 3)
            while (running) {
                val count = try {
                    transport.readEvents(fd, POLL_TIMEOUT_MS, buffer)
                } catch (_: IOException) {
                    return
                } catch (_: InterruptedException) {
                    return
                }
                LedReports.capsLockFromEvdev(buffer, count)?.let(onCaps)
            }
        }
    }

    private companion object {
        const val INVALID_FD = -1
        const val POLL_TIMEOUT_MS = 100
        const val STOP_JOIN_MS = 1000L
        const val EVENT_CAPACITY = 16
    }
}
