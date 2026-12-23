package com.thedonmoose.farra.uinput

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UinputManagerTest {

    @Test
    fun ensureDevicesCreatesMouseAndKeyboardAndIsIdempotent() {
        val transport = FakeUinputTransport()
        val manager = UinputManager(transport)

        assertFalse(manager.isReady())
        assertNull(manager.ensureDevices())
        assertTrue(manager.isReady())
        assertEquals(1, transport.createMouseCalls)
        assertEquals(1, transport.createKeyboardCalls)
        assertTrue(transport.registeredKeyboardCodes.contains(30))

        assertNull(manager.ensureDevices())
        assertEquals(1, transport.createMouseCalls)
        assertEquals(1, transport.createKeyboardCalls)
    }

    @Test
    fun partialFailureDestroysCreatedMouseFdAndReturnsDiagnostic() {
        val transport = FakeUinputTransport(
            failOnCreateKeyboard = IOException("UI_DEV_CREATE: Permission denied (errno=13)"),
        )
        val manager = UinputManager(transport)

        val error = manager.ensureDevices()
        assertNotNull(error)
        assertTrue(error!!.contains("Permission denied"))
        assertFalse(manager.isReady())
        assertEquals(listOf(10), transport.destroyedFds)
    }

    @Test
    fun unsatisfiedLinkErrorDuringEnsureIsCaughtGracefully() {
        val transport = FakeUinputTransport(
            failOnCreateMouse = UnsatisfiedLinkError("dlopen failed: libfarra_uinput.so"),
        )
        val manager = UinputManager(transport)

        val error = manager.ensureDevices()
        assertNotNull(error)
        assertTrue(error!!.contains("libfarra_uinput"))
        assertFalse(manager.isReady())
    }

    @Test
    fun buttonTracksHeldMaskAndEmitsExactPressReleaseDiffs() {
        val transport = FakeUinputTransport()
        val manager = UinputManager(transport)
        assertNull(manager.ensureDevices())

        manager.button(HidDescriptors.BUTTON_LEFT, down = true)
        manager.button(HidDescriptors.BUTTON_LEFT, down = true)
        manager.button(HidDescriptors.BUTTON_RIGHT or HidDescriptors.BUTTON_MIDDLE, down = true)
        manager.button(HidDescriptors.BUTTON_LEFT, down = false)
        manager.button(HidDescriptors.BUTTON_BACK, down = false)

        assertEquals(
            listOf(
                EventBatch(10, listOf(HidToLinuxKeyMap.BTN_LEFT to 1)),
                EventBatch(
                    10,
                    listOf(
                        HidToLinuxKeyMap.BTN_RIGHT to 1,
                        HidToLinuxKeyMap.BTN_MIDDLE to 1,
                    ),
                ),
                EventBatch(10, listOf(HidToLinuxKeyMap.BTN_LEFT to 0)),
            ),
            transport.keyBatches,
        )
    }

    @Test
    fun moveAndScrollSkipZeroDeltasAndForwardNonZeroEvents() {
        val transport = FakeUinputTransport()
        val manager = UinputManager(transport)
        assertNull(manager.ensureDevices())

        manager.move(0, 0)
        manager.move(15, -8)
        manager.scroll(0, 0)
        manager.scroll(3, -2)

        assertEquals(listOf(15 to -8), transport.moves)
        assertEquals(listOf(3 to -2), transport.scrolls)
    }

    @Test
    fun keyTracksHeldKeysAndReleaseAllReleasesAllHeldButtonsAndKeys() {
        val transport = FakeUinputTransport()
        val manager = UinputManager(transport)
        assertNull(manager.ensureDevices())

        manager.button(HidDescriptors.BUTTON_LEFT, down = true)
        manager.button(HidDescriptors.BUTTON_FORWARD, down = true)
        manager.key(HidDescriptors.KEY_LEFT_CTRL, down = true)
        manager.key(HidDescriptors.KEY_A, down = true)
        manager.key(HidDescriptors.KEY_A, down = true)
        manager.key(0x00, down = true)
        manager.key(HidDescriptors.KEY_ENTER, down = false)

        transport.keyBatches.clear()
        manager.releaseAll()

        assertTrue(manager.isReady())
        assertEquals(
            listOf(
                EventBatch(
                    10,
                    listOf(
                        HidToLinuxKeyMap.BTN_LEFT to 0,
                        HidToLinuxKeyMap.BTN_EXTRA to 0,
                    ),
                ),
                EventBatch(
                    11,
                    listOf(
                        29 to 0,
                        30 to 0,
                    ),
                ),
            ),
            transport.keyBatches,
        )

        transport.keyBatches.clear()
        manager.releaseAll()
        assertTrue(transport.keyBatches.isEmpty())
    }

    @Test
    fun destroyDevicesReleasesActiveInputsBeforeClosingFds() {
        val transport = FakeUinputTransport()
        val manager = UinputManager(transport)
        assertNull(manager.ensureDevices())

        manager.button(HidDescriptors.BUTTON_RIGHT, down = true)
        manager.key(HidDescriptors.KEY_SPACE, down = true)
        transport.keyBatches.clear()

        manager.destroyDevices()

        assertFalse(manager.isReady())
        assertEquals(
            listOf(
                EventBatch(10, listOf(HidToLinuxKeyMap.BTN_RIGHT to 0)),
                EventBatch(11, listOf(57 to 0)),
            ),
            transport.keyBatches,
        )
        assertEquals(listOf(10, 11), transport.destroyedFds)
    }

    @Test
    fun writeFailureTearsDownDevicesResetsStateAndThrowsIllegalState() {
        val transport = FakeUinputTransport()
        val manager = UinputManager(transport)
        assertNull(manager.ensureDevices())

        manager.button(HidDescriptors.BUTTON_LEFT, down = true)
        manager.key(HidDescriptors.KEY_A, down = true)
        transport.nextWriteError = IOException("ENODEV")

        val thrown = assertThrows(IllegalStateException::class.java) {
            manager.move(10, 20)
        }
        assertTrue(thrown.message!!.contains("ENODEV"))
        assertFalse(manager.isReady())
        assertEquals(listOf(10, 11), transport.destroyedFds)

        assertNull(manager.ensureDevices())
        assertTrue(manager.isReady())
        transport.keyBatches.clear()
        manager.releaseAll()
        assertTrue(transport.keyBatches.isEmpty())
    }

    @Test
    fun releaseAllTearsDownBrokenDevicesWithoutThrowing() {
        val transport = FakeUinputTransport()
        val manager = UinputManager(transport)
        assertNull(manager.ensureDevices())

        manager.button(HidDescriptors.BUTTON_LEFT, down = true)
        manager.key(HidDescriptors.KEY_A, down = true)
        transport.nextWriteError = IOException("EIO during release")

        manager.releaseAll()

        assertFalse(manager.isReady())
        assertEquals(listOf(10, 11), transport.destroyedFds)
    }

    private data class EventBatch(
        val fd: Int,
        val events: List<Pair<Int, Int>>,
    )

    @Test
    fun ledEventsFromKeyboardFdReachCapsListenerAndResetOnDestroy() {
        val transport = FakeUinputTransport()
        val manager = UinputManager(transport)
        val seen = java.util.concurrent.LinkedBlockingQueue<Boolean>()
        manager.setCapsLockListener { seen.add(it) }
        assertNull(manager.ensureDevices())

        transport.ledEvents.add(intArrayOf(0x11, 1, 1))
        assertEquals(true, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))
        transport.ledEvents.add(intArrayOf(0x11, 1, 0))
        assertEquals(false, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))
        transport.ledEvents.add(intArrayOf(0x11, 1, 1))
        assertEquals(true, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))

        manager.destroyDevices()
        assertEquals(false, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))
    }

    @Test
    fun setCapsLockListenerReplaysEventReceivedBeforeRegistration() {
        val readFinished = java.util.concurrent.CountDownLatch(1)
        val transport = FakeUinputTransport(
            onLedRead = { readFinished.countDown() },
        )
        val manager = UinputManager(transport)
        assertNull(manager.ensureDevices())

        transport.ledEvents.add(intArrayOf(0x11, 1, 1))
        assertTrue(readFinished.await(2, java.util.concurrent.TimeUnit.SECONDS))

        val seen = java.util.concurrent.LinkedBlockingQueue<Boolean>()
        manager.setCapsLockListener { seen.add(it) }
        assertEquals(true, seen.poll(2, java.util.concurrent.TimeUnit.SECONDS))
        manager.destroyDevices()
    }

    private class FakeUinputTransport(
        private val failOnCreateMouse: Throwable? = null,
        private val failOnCreateKeyboard: Throwable? = null,
        private val onLedRead: (() -> Unit)? = null,
    ) : UinputTransport {
        var createMouseCalls = 0
        var createKeyboardCalls = 0
        var registeredKeyboardCodes = intArrayOf()
        val destroyedFds = mutableListOf<Int>()
        val moves = mutableListOf<Pair<Int, Int>>()
        val scrolls = mutableListOf<Pair<Int, Int>>()
        val keyBatches = mutableListOf<EventBatch>()
        var nextWriteError: IOException? = null
        val ledEvents = java.util.concurrent.LinkedBlockingQueue<IntArray>()
        private var nextFd = 10

        override fun readEvents(fd: Int, timeoutMs: Int, out: IntArray): Int {
            val next = ledEvents.poll(timeoutMs.toLong(), java.util.concurrent.TimeUnit.MILLISECONDS) ?: return 0
            next.copyInto(out)
            onLedRead?.invoke()
            return next.size / 3
        }

        override fun createMouse(): Int {
            createMouseCalls++
            failOnCreateMouse?.let { throw it }
            return nextFd++
        }

        override fun createKeyboard(linuxKeyCodes: IntArray): Int {
            createKeyboardCalls++
            registeredKeyboardCodes = linuxKeyCodes.copyOf()
            failOnCreateKeyboard?.let { throw it }
            return nextFd++
        }

        override fun destroyDevice(fd: Int) {
            destroyedFds += fd
        }

        override fun emitMove(fd: Int, dx: Int, dy: Int) {
            consumeWriteError()
            moves += dx to dy
        }

        override fun emitScroll(fd: Int, vertical: Int, horizontal: Int) {
            consumeWriteError()
            scrolls += vertical to horizontal
        }

        override fun emitKeyEvents(fd: Int, codes: IntArray, values: IntArray) {
            consumeWriteError()
            keyBatches += EventBatch(fd, codes.indices.map { codes[it] to values[it] })
        }

        private fun consumeWriteError() {
            nextWriteError?.let {
                nextWriteError = null
                throw it
            }
        }
    }
}
