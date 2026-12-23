package com.thedonmoose.farra.uhid

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.io.FileDescriptor
import java.io.IOException

internal interface UhidTransport {
    fun write(data: ByteArray)
    fun readNonBlocking(buffer: ByteArray): Int
    fun awaitReadable(timeoutMs: Int): Boolean {
        Thread.sleep(timeoutMs.toLong())
        return true
    }
    fun close()
}

internal class AndroidUhidTransport(
    private val path: String = UHID_DEVICE_PATH,
) : UhidTransport {
    private val fd: FileDescriptor = Os.open(path, OsConstants.O_RDWR or OsConstants.O_NONBLOCK, 0)
    private var closed = false

    override fun write(data: ByteArray) {
        while (true) {
            try {
                val written = Os.write(fd, data, 0, data.size)
                if (written != data.size) {
                    throw IOException("Short write to $path: wrote $written of ${data.size} bytes")
                }
                return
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

    override fun awaitReadable(timeoutMs: Int): Boolean {
        val pollFd = StructPollfd().apply {
            fd = this@AndroidUhidTransport.fd
            events = OsConstants.POLLIN.toShort()
        }
        while (true) {
            try {
                if (Os.poll(arrayOf(pollFd), timeoutMs) <= 0) return false
                val revents = pollFd.revents.toInt()
                if ((revents and OsConstants.POLLIN) == 0 &&
                    (revents and (OsConstants.POLLERR or OsConstants.POLLHUP or OsConstants.POLLNVAL)) != 0
                ) {
                    throw IOException("Polling $path failed: revents=$revents")
                }
                return true
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EINTR) continue
                throw IOException("Failed polling $path: ${e.message}", e)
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
    private val onCapsLock: CapsLockListener?,
) {
    private val drainBuffer = ByteArray(UhidProtocol.UHID_EVENT_SIZE)
    private val readLock = Any()
    private val callbackLock = Any()
    private var capsSeq = 0L
    private var deliveredCapsSeq = 0L

    @Volatile
    private var closed = false
    private var reader: Thread? = null

    val isOpen: Boolean
        get() = !closed

    fun sendInput(report: ByteArray) {
        check(!closed) { "UHID device is closed" }
        drainEvents()
        transport.write(UhidProtocol.encodeInput2(report))
    }

    fun drainEvents(): Boolean {
        var latestCapsLock: Boolean? = null
        var seq = 0L
        var ok = true
        synchronized(readLock) {
            if (closed) return false
            for (i in 0 until MAX_DRAIN_ITERATIONS) {
                val read = try {
                    transport.readNonBlocking(drainBuffer)
                } catch (_: IOException) {
                    ok = false
                    break
                }
                if (read <= 0) break
                LedReports.capsLockFromUhidOutput(drainBuffer, read)?.let { latestCapsLock = it }
            }
            if (latestCapsLock != null) {
                seq = ++capsSeq
            }
        }
        latestCapsLock?.let { deliverCapsLock(it, seq) }
        return ok
    }

    private fun deliverCapsLock(on: Boolean, seq: Long) {
        synchronized(callbackLock) {
            if (seq <= deliveredCapsSeq) return
            deliveredCapsSeq = seq
            onCapsLock?.invoke(on)
        }
    }

    private fun startReader() {
        if (onCapsLock == null) return
        reader = Thread(::readLoop, "farra-uhid-led").apply {
            isDaemon = true
            start()
        }
    }

    private fun readLoop() {
        while (!closed) {
            val readable = try {
                transport.awaitReadable(POLL_TIMEOUT_MS)
            } catch (_: IOException) {
                return
            } catch (_: InterruptedException) {
                return
            }
            if (readable && !drainEvents()) return
        }
    }

    fun destroy() {
        if (closed) return
        closed = true
        reader?.let {
            it.interrupt()
            runCatching { it.join(STOP_JOIN_MS) }
        }
        runCatching { transport.write(UhidProtocol.encodeDestroy()) }
        runCatching { transport.close() }
        val seq = synchronized(readLock) { ++capsSeq }
        deliverCapsLock(false, seq)
    }

    companion object {
        private const val MAX_DRAIN_ITERATIONS = 32
        private const val POLL_TIMEOUT_MS = 100
        private const val STOP_JOIN_MS = 1000L

        fun create(
            transport: UhidTransport,
            config: UhidDeviceConfig,
            reportDescriptor: ByteArray,
            onCapsLock: CapsLockListener? = null,
        ): UhidDevice {
            try {
                transport.write(UhidProtocol.encodeCreate2(config, reportDescriptor))
                val device = UhidDevice(transport, onCapsLock)
                device.drainEvents()
                device.startReader()
                return device
            } catch (t: Throwable) {
                runCatching { transport.close() }
                throw t
            }
        }
    }
}
