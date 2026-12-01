package com.thedonmoose.farra.shizuku

import android.os.DeadObjectException
import android.os.IBinder
import android.os.RemoteException
import com.thedonmoose.farra.IFarraService
import com.thedonmoose.farra.uhid.HidDescriptors
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class UhidCommandBridgeTest {

    @Test
    fun onConnectedInitializesUhidDevicesOffMainThread() {
        val state = MutableStateFlow<ShizukuState>(ShizukuState.Binding)
        val service = FakeFarraService()
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "test-ipc-thread").apply { isDaemon = true }
        }
        val bridge = UhidCommandBridge(state, executor, sleeper = {})
        val callerThread = Thread.currentThread().name

        var bindingFailure: String? = null
        bridge.onConnected(service, shizukuVersion = 13) { bindingFailure = it }
        drain(bridge)

        assertNull(bindingFailure)
        val connected = state.value as ShizukuState.Connected
        assertEquals(2000, connected.uid)
        assertEquals(4242, connected.pid)
        assertEquals(13, connected.shizukuVersion)
        assertTrue(connected.uhid.uhidReady)
        assertNull(connected.uhid.uhidError)
        assertFalse(connected.uhid.heldLeftButton)
        assertTrue(service.calls.contains("ensureUhidDevices"))
        assertTrue(service.calls.contains("isUhidReady"))
        assertTrue(service.threadNames.all { it != callerThread })

        bridge.release()
        assertTrue(executor.isShutdown)
    }

    @Test
    fun onConnectedSurfacesEnsureUhidErrorInConnectedState() {
        val state = MutableStateFlow<ShizukuState>(ShizukuState.Binding)
        val service = FakeFarraService(ensureError = "Permission denied on /dev/uhid")
        val bridge = UhidCommandBridge(state, sleeper = {})

        bridge.onConnected(service, shizukuVersion = 13) {}
        drain(bridge)

        val connected = state.value as ShizukuState.Connected
        assertFalse(connected.uhid.uhidReady)
        assertEquals("Permission denied on /dev/uhid", connected.uhid.uhidError)
        bridge.release()
    }

    @Test
    fun onConnectedReportsBindingFailureWhenUidThrowsRemoteException() {
        val state = MutableStateFlow<ShizukuState>(ShizukuState.Binding)
        val service = FakeFarraService(failOnUid = RemoteException("Binder died"))
        val bridge = UhidCommandBridge(state, sleeper = {})

        var failure: String? = null
        bridge.onConnected(service, shizukuVersion = 13) { failure = it }
        drain(bridge)

        assertNotNull(failure)
        assertTrue(failure!!.isNotBlank())
        assertEquals(ShizukuState.Binding, state.value)
        bridge.release()
    }

    @Test
    fun mouseInputsAndHoldReleaseExecuteInFifoOrder() {
        val state = MutableStateFlow<ShizukuState>(ShizukuState.Binding)
        val service = FakeFarraService()
        val sleeps = mutableListOf<Long>()
        val bridge = UhidCommandBridge(state, sleeper = { sleeps += it })

        bridge.onConnected(service, shizukuVersion = 13) {}
        drain(bridge)
        service.calls.clear()

        bridge.moveCursor(80, -40)
        bridge.sweepCursor()
        bridge.clickButton(HidDescriptors.BUTTON_RIGHT)
        bridge.scroll(vertical = 3, horizontal = -3)
        bridge.setLeftButtonHeld(true)
        drain(bridge)

        val heldState = state.value as ShizukuState.Connected
        assertTrue(heldState.uhid.heldLeftButton)

        bridge.releaseAll()
        drain(bridge)

        val releasedState = state.value as ShizukuState.Connected
        assertFalse(releasedState.uhid.heldLeftButton)
        assertEquals("Released all inputs", releasedState.uhid.lastAction)

        assertEquals(
            listOf(
                "move(80,-40)",
                "move(120,0)",
                "move(0,120)",
                "move(-120,0)",
                "move(0,-120)",
                "button(2,true)",
                "button(2,false)",
                "scroll(3,-3)",
                "button(1,true)",
                "releaseAll",
            ),
            service.calls,
        )
        assertEquals(listOf(80L, 80L, 80L, 25L), sleeps)
        bridge.release()
    }

    @Test
    fun tapKeyAndTypeTextEmitCorrectShiftAndKeySequences() {
        val state = MutableStateFlow<ShizukuState>(ShizukuState.Binding)
        val service = FakeFarraService()
        val sleeps = mutableListOf<Long>()
        val bridge = UhidCommandBridge(state, sleeper = { sleeps += it })

        bridge.onConnected(service, shizukuVersion = 13) {}
        drain(bridge)
        service.calls.clear()

        bridge.tapKey(HidDescriptors.KEY_ENTER, shift = false)
        bridge.tapKey(HidDescriptors.KEY_A, shift = true)
        bridge.typeText("aB🚀")
        drain(bridge)

        assertEquals(
            listOf(
                "key(40,true)",
                "key(40,false)",
                "key(225,true)",
                "key(4,true)",
                "key(4,false)",
                "key(225,false)",
                "key(4,true)",
                "key(4,false)",
                "key(225,true)",
                "key(5,true)",
                "key(5,false)",
                "key(225,false)",
            ),
            service.calls,
        )
        assertEquals(listOf(10L), sleeps)
        val connected = state.value as ShizukuState.Connected
        assertEquals("Typed 2 key(s)", connected.uhid.lastAction)
        bridge.release()
    }

    @Test
    fun releaseAllCancelsInFlightTypeTextAndClearsInputs() {
        val state = MutableStateFlow<ShizukuState>(ShizukuState.Binding)
        val service = FakeFarraService()
        val firstKeySent = CountDownLatch(1)
        val allowContinue = CountDownLatch(1)
        val bridge = UhidCommandBridge(
            mutableState = state,
            sleeper = {
                firstKeySent.countDown()
                allowContinue.await(2, TimeUnit.SECONDS)
            },
        )

        bridge.onConnected(service, shizukuVersion = 13) {}
        drain(bridge)
        service.calls.clear()

        bridge.typeText("abcdef")
        assertTrue(firstKeySent.await(2, TimeUnit.SECONDS))
        bridge.releaseAll()
        allowContinue.countDown()
        drain(bridge)

        assertEquals(
            listOf(
                "key(4,true)",
                "key(4,false)",
                "releaseAll",
            ),
            service.calls,
        )
        val connected = state.value as ShizukuState.Connected
        assertEquals("Released all inputs", connected.uhid.lastAction)
        bridge.release()
    }

    @Test
    fun deadObjectExceptionSurfacesErrorAndMarksUhidNotReady() {
        val state = MutableStateFlow<ShizukuState>(ShizukuState.Binding)
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        bridge.onConnected(service, shizukuVersion = 13) {}
        bridge.setLeftButtonHeld(true)
        drain(bridge)

        service.failOnMove = DeadObjectException("Process died")
        bridge.moveCursor(10, 10)
        drain(bridge)

        val connected = state.value as ShizukuState.Connected
        assertFalse(connected.uhid.uhidReady)
        assertFalse(connected.uhid.heldLeftButton)
        assertNotNull(connected.uhid.uhidError)
        assertTrue(connected.uhid.lastAction!!.contains("Move cursor failed"))
        bridge.release()
    }

    @Test
    fun destroyAndDetachInvokeBestEffortCleanup() {
        val state = MutableStateFlow<ShizukuState>(ShizukuState.Binding)
        val service = FakeFarraService(failOnReleaseAll = RemoteException("Transient"))
        val bridge = UhidCommandBridge(state, sleeper = {})

        bridge.onConnected(service, shizukuVersion = 13) {}
        drain(bridge)
        service.calls.clear()

        bridge.destroyUhidDevices()
        drain(bridge)

        val destroyed = state.value as ShizukuState.Connected
        assertFalse(destroyed.uhid.uhidReady)
        assertEquals(listOf("releaseAll", "destroyUhidDevices"), service.calls)

        service.calls.clear()
        var detachedCallbackCalled = false
        bridge.detach { detachedCallbackCalled = true }
        drain(bridge)

        assertTrue(detachedCallbackCalled)
        assertEquals(listOf("releaseAll", "destroyUhidDevices"), service.calls)
        bridge.release()
    }

    private fun drain(bridge: UhidCommandBridge) {
        val latch = CountDownLatch(1)
        bridge.submit { latch.countDown() }
        assertTrue(latch.await(2, TimeUnit.SECONDS))
    }

    private class FakeFarraService(
        private val ensureError: String? = null,
        private val failOnUid: Throwable? = null,
        private val failOnReleaseAll: Throwable? = null,
        var failOnMove: Throwable? = null,
    ) : IFarraService {
        val calls = mutableListOf<String>()
        val threadNames = mutableListOf<String>()
        private var ready = false

        override fun asBinder(): IBinder? = null

        override fun destroy() = Unit

        override fun exit() = Unit

        override fun getUid(): Int {
            record("getUid")
            failOnUid?.let { throw it }
            return 2000
        }

        override fun getPid(): Int {
            record("getPid")
            return 4242
        }

        override fun ensureUhidDevices(): String? {
            record("ensureUhidDevices")
            ready = ensureError == null
            return ensureError
        }

        override fun destroyUhidDevices() {
            record("destroyUhidDevices")
            ready = false
        }

        override fun isUhidReady(): Boolean {
            record("isUhidReady")
            return ready
        }

        override fun move(dx: Int, dy: Int) {
            record("move($dx,$dy)")
            failOnMove?.let { throw it }
        }

        override fun button(buttonMask: Int, down: Boolean) {
            record("button($buttonMask,$down)")
        }

        override fun scroll(vertical: Int, horizontal: Int) {
            record("scroll($vertical,$horizontal)")
        }

        override fun key(usageCode: Int, down: Boolean) {
            record("key($usageCode,$down)")
        }

        override fun releaseAll() {
            record("releaseAll")
            failOnReleaseAll?.let { throw it }
        }

        private fun record(name: String) {
            calls += name
            threadNames += Thread.currentThread().name
        }
    }
}
