package com.thedonmoose.farra.uinput

import java.io.IOException

interface UinputTransport {
    @Throws(IOException::class)
    fun createMouse(): Int

    @Throws(IOException::class)
    fun createKeyboard(linuxKeyCodes: IntArray): Int

    fun destroyDevice(fd: Int)

    @Throws(IOException::class)
    fun emitMove(fd: Int, dx: Int, dy: Int)

    @Throws(IOException::class)
    fun emitScroll(fd: Int, vertical: Int, horizontal: Int)

    @Throws(IOException::class)
    fun emitKeyEvents(fd: Int, codes: IntArray, values: IntArray)

    @Throws(IOException::class)
    fun readEvents(fd: Int, timeoutMs: Int, out: IntArray): Int {
        Thread.sleep(timeoutMs.toLong())
        return 0
    }
}

internal object UinputNative {
    private val loadResult: Throwable? = try {
        System.loadLibrary("farra_uinput")
        null
    } catch (t: UnsatisfiedLinkError) {
        t
    } catch (t: SecurityException) {
        t
    }

    fun requireLoaded() {
        loadResult?.let { throw IOException("Native uinput library unavailable: ${it.message ?: it::class.java.simpleName}", it) }
    }

    external fun nativeCreateMouse(errorOut: Array<String?>): Int

    external fun nativeCreateKeyboard(linuxKeyCodes: IntArray, errorOut: Array<String?>): Int

    external fun nativeDestroyDevice(fd: Int)

    external fun nativeEmitMove(fd: Int, dx: Int, dy: Int): Int

    external fun nativeEmitScroll(fd: Int, vertical: Int, horizontal: Int): Int

    external fun nativeEmitKeyEvents(fd: Int, codes: IntArray, values: IntArray): Int

    external fun nativeReadEvents(fd: Int, timeoutMs: Int, out: IntArray): Int

    external fun nativeErrorString(errno: Int): String
}

internal class JniUinputTransport : UinputTransport {
    override fun createMouse(): Int {
        UinputNative.requireLoaded()
        val errorOut = arrayOfNulls<String>(1)
        val fd = try {
            UinputNative.nativeCreateMouse(errorOut)
        } catch (e: UnsatisfiedLinkError) {
            throw IOException("Native uinput symbol unavailable: ${e.message ?: "UnsatisfiedLinkError"}", e)
        }
        if (fd < 0) {
            throw IOException(errorOut[0] ?: "Failed to create /dev/uinput mouse device")
        }
        return fd
    }

    override fun createKeyboard(linuxKeyCodes: IntArray): Int {
        UinputNative.requireLoaded()
        val errorOut = arrayOfNulls<String>(1)
        val fd = try {
            UinputNative.nativeCreateKeyboard(linuxKeyCodes, errorOut)
        } catch (e: UnsatisfiedLinkError) {
            throw IOException("Native uinput symbol unavailable: ${e.message ?: "UnsatisfiedLinkError"}", e)
        }
        if (fd < 0) {
            throw IOException(errorOut[0] ?: "Failed to create /dev/uinput keyboard device")
        }
        return fd
    }

    override fun readEvents(fd: Int, timeoutMs: Int, out: IntArray): Int {
        UinputNative.requireLoaded()
        val rc = try {
            UinputNative.nativeReadEvents(fd, timeoutMs, out)
        } catch (e: UnsatisfiedLinkError) {
            throw IOException("Native uinput symbol unavailable: ${e.message ?: "UnsatisfiedLinkError"}", e)
        }
        if (rc < 0) {
            throw IOException("uinput read failed: ${formatErrno(-rc)}")
        }
        return rc
    }

    override fun destroyDevice(fd: Int) {
        if (fd < 0) return
        runCatching {
            UinputNative.requireLoaded()
            UinputNative.nativeDestroyDevice(fd)
        }
    }

    override fun emitMove(fd: Int, dx: Int, dy: Int) {
        UinputNative.requireLoaded()
        val rc = try {
            UinputNative.nativeEmitMove(fd, dx, dy)
        } catch (e: UnsatisfiedLinkError) {
            throw IOException("Native uinput symbol unavailable: ${e.message ?: "UnsatisfiedLinkError"}", e)
        }
        if (rc != 0) {
            throw IOException("uinput move failed: ${formatErrno(rc)}")
        }
    }

    override fun emitScroll(fd: Int, vertical: Int, horizontal: Int) {
        UinputNative.requireLoaded()
        val rc = try {
            UinputNative.nativeEmitScroll(fd, vertical, horizontal)
        } catch (e: UnsatisfiedLinkError) {
            throw IOException("Native uinput symbol unavailable: ${e.message ?: "UnsatisfiedLinkError"}", e)
        }
        if (rc != 0) {
            throw IOException("uinput scroll failed: ${formatErrno(rc)}")
        }
    }

    override fun emitKeyEvents(fd: Int, codes: IntArray, values: IntArray) {
        UinputNative.requireLoaded()
        val rc = try {
            UinputNative.nativeEmitKeyEvents(fd, codes, values)
        } catch (e: UnsatisfiedLinkError) {
            throw IOException("Native uinput symbol unavailable: ${e.message ?: "UnsatisfiedLinkError"}", e)
        }
        if (rc != 0) {
            throw IOException("uinput key write failed: ${formatErrno(rc)}")
        }
    }

    private fun formatErrno(errno: Int): String =
        runCatching { UinputNative.nativeErrorString(errno) }.getOrDefault("errno=$errno")
}
