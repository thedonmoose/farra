package com.thedonmoose.farra.uhid

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class UhidManagerTest {

    @Test
    fun ensureDevicesCreatesMouseAndKeyboardAndIsIdempotent() {
        val transports = mutableListOf<FakeUhidTransport>()
        val manager = UhidManager { FakeUhidTransport().also(transports::add) }

        assertFalse(manager.isReady())
        assertNull(manager.ensureDevices())
        assertTrue(manager.isReady())
        assertEquals(2, transports.size)

        assertEquals(UhidProtocol.UHID_CREATE2, eventType(transports[0].writes.single()))
        assertEquals(UhidProtocol.UHID_CREATE2, eventType(transports[1].writes.single()))

        assertNull(manager.ensureDevices())
        assertEquals(2, transports.size)
    }

    @Test
    fun partialFailureCleansUpFirstDeviceAndReturnsDiagnostic() {
        val transports = mutableListOf<FakeUhidTransport>()
        var callCount = 0
        val manager = UhidManager {
            callCount++
            if (callCount == 1) {
                FakeUhidTransport().also(transports::add)
            } else {
                FakeUhidTransport(failOnWrite = IOException("EACCES on keyboard")).also(transports::add)
            }
        }

        val error = manager.ensureDevices()
        assertNotNull(error)
        assertTrue(error!!.contains("EACCES on keyboard"))
        assertFalse(manager.isReady())
        assertTrue(transports[0].closed)
        assertTrue(transports[1].closed)
        assertEquals(UhidProtocol.UHID_DESTROY, eventType(transports[0].writes.last()))
    }

    @Test
    fun inputEventsEmitInput2AndDestroyReleasesInputsBeforeDestroy() {
        val transports = mutableListOf<FakeUhidTransport>()
        val manager = UhidManager {
            val idx = transports.size
            FakeUhidTransport(
                pendingReads = java.util.concurrent.ConcurrentLinkedDeque(
                    listOf(
                        byteArrayOf(UhidProtocol.UHID_START.toByte(), 0, 0, 0),
                        byteArrayOf(UhidProtocol.UHID_OUTPUT.toByte(), 0, 0, 0),
                    ),
                ),
            ).also {
                if (idx >= 0) transports.add(it)
            }
        }

        assertNull(manager.ensureDevices())
        val mouse = transports[0]
        val keyboard = transports[1]
        assertTrue(mouse.pendingReads.isEmpty())
        assertTrue(keyboard.pendingReads.isEmpty())

        manager.button(HidDescriptors.BUTTON_LEFT, down = true)
        manager.move(10, -20)
        manager.scroll(vertical = 1, horizontal = -2)
        manager.key(HidDescriptors.KEY_A, down = true)
        manager.key(0x00, down = true)

        assertEquals(4, mouse.writes.size)
        assertEquals(2, keyboard.writes.size)

        assertArrayEquals(
            byteArrayOf(0x01, 10, 0, (-20).toByte(), 0xFF.toByte(), 0, 0),
            input2Payload(mouse.writes[2]),
        )
        assertArrayEquals(
            byteArrayOf(0x01, 0, 0, 0, 0, 1, (-2).toByte()),
            input2Payload(mouse.writes[3]),
        )
        assertArrayEquals(
            byteArrayOf(0, 0, HidDescriptors.KEY_A.toByte(), 0, 0, 0, 0, 0),
            input2Payload(keyboard.writes[1]),
        )

        manager.destroyDevices()
        assertFalse(manager.isReady())
        assertTrue(mouse.closed)
        assertTrue(keyboard.closed)

        assertEquals(6, mouse.writes.size)
        assertEquals(UhidProtocol.UHID_INPUT2, eventType(mouse.writes[4]))
        assertArrayEquals(ByteArray(HidDescriptors.MOUSE_REPORT_SIZE), input2Payload(mouse.writes[4]))
        assertEquals(UhidProtocol.UHID_DESTROY, eventType(mouse.writes[5]))

        assertEquals(4, keyboard.writes.size)
        assertEquals(UhidProtocol.UHID_INPUT2, eventType(keyboard.writes[2]))
        assertArrayEquals(ByteArray(HidDescriptors.KEYBOARD_REPORT_SIZE), input2Payload(keyboard.writes[2]))
        assertEquals(UhidProtocol.UHID_DESTROY, eventType(keyboard.writes[3]))

        manager.destroyDevices()
        assertEquals(6, mouse.writes.size)
        assertEquals(4, keyboard.writes.size)
    }

    @Test
    fun releaseAllClearsBothDevicesWithoutDestroyingThem() {
        val transports = mutableListOf<FakeUhidTransport>()
        val manager = UhidManager { FakeUhidTransport().also(transports::add) }

        assertNull(manager.ensureDevices())
        manager.button(HidDescriptors.BUTTON_RIGHT, down = true)
        manager.key(HidDescriptors.KEY_LEFT_SHIFT, down = true)
        manager.releaseAll()

        assertTrue(manager.isReady())
        val mouse = transports[0]
        val keyboard = transports[1]
        assertArrayEquals(ByteArray(HidDescriptors.MOUSE_REPORT_SIZE), input2Payload(mouse.writes.last()))
        assertArrayEquals(ByteArray(HidDescriptors.KEYBOARD_REPORT_SIZE), input2Payload(keyboard.writes.last()))
    }

    @Test
    fun writeFailureOnMouseMoveButtonScrollThrowsIllegalStateAndResetsState() {
        val actions = listOf<(UhidManager) -> Unit>(
            { it.move(12, -8) },
            { it.button(HidDescriptors.BUTTON_RIGHT, down = true) },
            { it.scroll(vertical = 3, horizontal = -1) },
        )

        for (failingAction in actions) {
            val transports = mutableListOf<FakeUhidTransport>()
            val manager = UhidManager { FakeUhidTransport().also(transports::add) }
            assertNull(manager.ensureDevices())

            manager.button(HidDescriptors.BUTTON_LEFT, down = true)
            manager.key(HidDescriptors.KEY_LEFT_CTRL, down = true)
            manager.key(HidDescriptors.KEY_A, down = true)

            val mouse = transports[0]
            val keyboard = transports[1]
            mouse.nextWriteError = IOException("ENODEV on mouse")

            val thrown = assertThrows(IllegalStateException::class.java) {
                failingAction(manager)
            }
            assertTrue(thrown.message!!.contains("ENODEV on mouse"))
            assertTrue(thrown.cause is IOException)
            assertFalse(manager.isReady())
            assertTrue(mouse.closed)
            assertTrue(keyboard.closed)

            assertNull(manager.ensureDevices())
            assertTrue(manager.isReady())
            manager.move(1, 2)
            manager.key(HidDescriptors.KEY_ENTER, down = true)

            val newMouse = transports[2]
            val newKeyboard = transports[3]
            assertArrayEquals(
                byteArrayOf(0, 1, 0, 2, 0, 0, 0),
                input2Payload(newMouse.writes.last()),
            )
            assertArrayEquals(
                byteArrayOf(0, 0, HidDescriptors.KEY_ENTER.toByte(), 0, 0, 0, 0, 0),
                input2Payload(newKeyboard.writes.last()),
            )
        }
    }

    @Test
    fun writeFailureOnKeyThrowsIllegalStateAndResetsState() {
        val transports = mutableListOf<FakeUhidTransport>()
        val manager = UhidManager { FakeUhidTransport().also(transports::add) }
        assertNull(manager.ensureDevices())

        manager.button(HidDescriptors.BUTTON_MIDDLE, down = true)
        manager.key(HidDescriptors.KEY_LEFT_SHIFT, down = true)

        val mouse = transports[0]
        val keyboard = transports[1]
        keyboard.nextWriteError = IOException("EIO on keyboard")

        val thrown = assertThrows(IllegalStateException::class.java) {
            manager.key(HidDescriptors.KEY_A, down = true)
        }
        assertTrue(thrown.message!!.contains("EIO on keyboard"))
        assertTrue(thrown.cause is IOException)
        assertFalse(manager.isReady())
        assertTrue(mouse.closed)
        assertTrue(keyboard.closed)

        assertNull(manager.ensureDevices())
        manager.move(5, 0)
        manager.key(HidDescriptors.KEY_SPACE, down = true)
        assertArrayEquals(
            byteArrayOf(0, 5, 0, 0, 0, 0, 0),
            input2Payload(transports[2].writes.last()),
        )
        assertArrayEquals(
            byteArrayOf(0, 0, HidDescriptors.KEY_SPACE.toByte(), 0, 0, 0, 0, 0),
            input2Payload(transports[3].writes.last()),
        )
    }

    @Test
    fun releaseAllTearsDownBrokenDevicesWithoutLeakingIoException() {
        val transports = mutableListOf<FakeUhidTransport>()
        val manager = UhidManager { FakeUhidTransport().also(transports::add) }
        assertNull(manager.ensureDevices())

        manager.button(HidDescriptors.BUTTON_LEFT, down = true)
        manager.key(HidDescriptors.KEY_A, down = true)

        val mouse = transports[0]
        val keyboard = transports[1]
        mouse.nextWriteError = IOException("ENODEV during releaseAll")

        manager.releaseAll()

        assertFalse(manager.isReady())
        assertTrue(mouse.closed)
        assertTrue(keyboard.closed)
        assertArrayEquals(ByteArray(HidDescriptors.KEYBOARD_REPORT_SIZE), input2Payload(keyboard.writes[keyboard.writes.size - 2]))
        assertEquals(UhidProtocol.UHID_DESTROY, eventType(keyboard.writes.last()))
    }

    private fun eventType(packet: ByteArray): Int =
        ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).getInt(0)

    private fun input2Payload(packet: ByteArray): ByteArray {
        val buf = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(UhidProtocol.UHID_INPUT2, buf.getInt(0))
        val size = buf.getShort(4).toInt() and 0xFFFF
        return packet.copyOfRange(6, 6 + size)
    }

    @Test
    fun uhidOutputReportOnKeyboardReachesCapsListener() {
        val transports = mutableListOf<FakeUhidTransport>()
        val manager = UhidManager { FakeUhidTransport().also(transports::add) }
        val seen = java.util.concurrent.LinkedBlockingQueue<Boolean>()
        manager.setCapsLockListener { seen.add(it) }
        assertNull(manager.ensureDevices())

        transports[1].pendingReads.add(outputEvent(0x02))
        assertEquals(true, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))
        transports[1].pendingReads.add(outputEvent(0x00))
        assertEquals(false, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))

        manager.destroyDevices()
        assertEquals(false, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))
    }

    @Test
    fun setCapsLockListenerReplaysEventReceivedBeforeRegistration() {
        val readFinished = java.util.concurrent.CountDownLatch(1)
        val transports = mutableListOf<FakeUhidTransport>()
        val manager = UhidManager {
            FakeUhidTransport(
                onRead = { readFinished.countDown() },
            ).also(transports::add)
        }
        assertNull(manager.ensureDevices())

        transports[1].pendingReads.add(outputEvent(0x02))
        assertTrue(readFinished.await(2, java.util.concurrent.TimeUnit.SECONDS))

        val seen = java.util.concurrent.LinkedBlockingQueue<Boolean>()
        manager.setCapsLockListener { seen.add(it) }
        assertEquals(true, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))
        manager.destroyDevices()
    }

    @Test
    fun drainEventsInvokesCapsCallbackOutsideReadLock() {
        val callbackEntered = java.util.concurrent.CountDownLatch(1)
        val allowCallbackReturn = java.util.concurrent.CountDownLatch(1)
        val transport = FakeUhidTransport()
        val device = UhidDevice.create(
            transport = transport,
            config = UhidProtocol.KEYBOARD_CONFIG,
            reportDescriptor = HidDescriptors.KEYBOARD_REPORT_DESCRIPTOR,
            onCapsLock = {
                callbackEntered.countDown()
                allowCallbackReturn.await(2, java.util.concurrent.TimeUnit.SECONDS)
            },
        )
        transport.pendingReads.add(outputEvent(0x02))
        assertTrue(callbackEntered.await(2, java.util.concurrent.TimeUnit.SECONDS))
        assertTrue(device.drainEvents())
        allowCallbackReturn.countDown()
        device.destroy()
    }

    @Test
    fun drainEventsDeliversDecodedCapsEventWhenLaterReadThrowsIoException() {
        val seen = mutableListOf<Boolean>()
        val transport = FakeUhidTransport(throwIoAfterReads = 1)
        transport.pendingReads.add(outputEvent(0x02))
        val device = UhidDevice.create(
            transport = transport,
            config = UhidProtocol.KEYBOARD_CONFIG,
            reportDescriptor = HidDescriptors.KEYBOARD_REPORT_DESCRIPTOR,
            onCapsLock = { seen += it },
        )
        assertEquals(listOf(true), seen)
        device.destroy()
    }

    @Test
    fun drainEventsSerializesCapsCallbacksInOrder() {
        val firstCallbackEntered = java.util.concurrent.CountDownLatch(1)
        val allowFirstReturn = java.util.concurrent.CountDownLatch(1)
        val secondReadDone = java.util.concurrent.CountDownLatch(1)
        val seen = mutableListOf<Boolean>()
        var calls = 0
        var reads = 0
        val transport = FakeUhidTransport(
            onRead = {
                reads++
                if (reads == 2) secondReadDone.countDown()
            },
        )
        val device = UhidDevice.create(
            transport = transport,
            config = UhidProtocol.KEYBOARD_CONFIG,
            reportDescriptor = HidDescriptors.KEYBOARD_REPORT_DESCRIPTOR,
            onCapsLock = { on ->
                calls++
                synchronized(seen) { seen += on }
                if (calls == 1) {
                    firstCallbackEntered.countDown()
                    allowFirstReturn.await(2, java.util.concurrent.TimeUnit.SECONDS)
                }
            },
        )
        transport.pendingReads.add(outputEvent(0x02))
        assertTrue(firstCallbackEntered.await(2, java.util.concurrent.TimeUnit.SECONDS))

        val secondDrain = Thread {
            transport.pendingReads.add(outputEvent(0x00))
            device.drainEvents()
        }
        secondDrain.start()
        assertTrue(secondReadDone.await(2, java.util.concurrent.TimeUnit.SECONDS))
        allowFirstReturn.countDown()
        secondDrain.join(2_000)

        assertEquals(listOf(true, false), synchronized(seen) { seen.toList() })
        device.destroy()
    }

    private fun outputEvent(led: Int): ByteArray {
        val bytes = ByteArray(UhidProtocol.UHID_EVENT_SIZE)
        java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0, UhidProtocol.UHID_OUTPUT)
            putShort(4 + UhidProtocol.UHID_DATA_MAX, 1)
        }
        bytes[4] = led.toByte()
        bytes[4 + UhidProtocol.UHID_DATA_MAX + 2] = 1
        return bytes
    }

    private class FakeUhidTransport(
        private val failOnWrite: IOException? = null,
        val pendingReads: java.util.concurrent.ConcurrentLinkedDeque<ByteArray> = java.util.concurrent.ConcurrentLinkedDeque(),
        private val onRead: (() -> Unit)? = null,
        private val throwIoAfterReads: Int? = null,
    ) : UhidTransport {
        val writes = mutableListOf<ByteArray>()
        var closed = false
        var nextWriteError: IOException? = null
        private var readCount = 0

        override fun write(data: ByteArray) {
            failOnWrite?.let { throw it }
            nextWriteError?.let {
                nextWriteError = null
                throw it
            }
            writes += data.copyOf()
        }

        override fun readNonBlocking(buffer: ByteArray): Int {
            throwIoAfterReads?.let { limit ->
                if (readCount >= limit) throw IOException("simulated read failure")
            }
            val next = pendingReads.pollFirst() ?: return 0
            readCount++
            next.copyInto(buffer)
            onRead?.invoke()
            return next.size
        }

        override fun close() {
            closed = true
        }
    }
}
