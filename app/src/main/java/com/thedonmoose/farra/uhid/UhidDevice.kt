package com.thedonmoose.farra.uhid

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.FileDescriptor
import java.io.IOException

internal interface UhidTransport {
    fun write(data: ByteArray)
    fun readNonBlocking(buffer: ByteArray): Int
    fun close()
}

internal class AndroidUhidTransport(
    private val path: String = UHID_DEVICE_PATH,
) : UhidTransport {
    private val fd: FileDescriptor = Os.open(path, OsConstants.O_RDWR or OsConstants.O_NONBLOCK, 0)
    private var closed = false

    override fun write(data: ByteArray) {
        var offset = 0
        while (offset < data.size) {
            try {
                val written = Os.write(fd, data, offset, data.size - offset)
                if (written <= 0) {
                    throw IOException("Short write to $path: wrote $written bytes")
                }
                offset += written
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EINTR) continue
                throw IOException("Failed writing to $path: ${e.message}", e)
            }
        }
    }

    override fun readNonBlocking(buffer: ByteArray): Int {
        while (true) {
            try {
                return Os.read(fd, buffer, 0, buffer.size)
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EINTR) continue
                if (e.errno == OsConstants.EAGAIN) return 0
                throw IOException("Failed reading from $path: ${e.message}", e)
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            Os.close(fd)
        } catch (_: ErrnoException) {
        }
    }

    private companion object {
        const val UHID_DEVICE_PATH = "/dev/uhid"
    }
}

internal class UhidDevice private constructor(
    private val transport: UhidTransport,
) {
    private val drainBuffer = ByteArray(UhidProtocol.UHID_EVENT_SIZE)
    private var closed = false

    val isOpen: Boolean
        get() = !closed

    fun sendInput(report: ByteArray) {
        check(!closed) { "UHID device is closed" }
        drainEvents()
        transport.write(UhidProtocol.encodeInput2(report))
    }

    fun drainEvents() {
        if (closed) return
        for (i in 0 until MAX_DRAIN_ITERATIONS) {
            val read = try {
                transport.readNonBlocking(drainBuffer)
            } catch (_: IOException) {
                break
            }
            if (read <= 0) break
        }
    }

    fun destroy() {
        if (closed) return
        closed = true
        runCatching { transport.write(UhidProtocol.encodeDestroy()) }
        runCatching { transport.close() }
    }

    companion object {
        private const val MAX_DRAIN_ITERATIONS = 32

        fun create(
            transport: UhidTransport,
            config: UhidDeviceConfig,
            reportDescriptor: ByteArray,
        ): UhidDevice {
            try {
                transport.write(UhidProtocol.encodeCreate2(config, reportDescriptor))
                val device = UhidDevice(transport)
                device.drainEvents()
                return device
            } catch (t: Throwable) {
                runCatching { transport.close() }
                throw t
            }
        }
    }
}
