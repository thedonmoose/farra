package com.thedonmoose.farra.shizuku

import com.thedonmoose.farra.uhid.HidBackend
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class HidBackendControllerTest {

    @Test
    fun autoModeActivatesDirectWithoutStartingShizukuWhenUinputSucceeds() {
        val direct = FakeHidBackend(ensureError = null)
        val shizuku = FakeShizukuGateway()
        val controller = createController(
            directFactory = { direct },
            shizuku = shizuku,
        )

        controller.start()
        drain(controller)

        val uiState = controller.state.value
        assertEquals(BackendMode.AUTO, uiState.mode)
        assertNull(uiState.fallbackDiagnostic)
        assertEquals(ActiveBackend.DIRECT_UINPUT, uiState.activeBackend)
        val connected = uiState.connection as ConnectionState.Connected
        assertEquals(ActiveBackend.DIRECT_UINPUT, connected.backend)
        assertEquals(10155, connected.uid)
        assertEquals(999, connected.pid)
        assertNull(connected.shizukuVersion)
        assertTrue(connected.uhid.uhidReady)
        assertEquals(0, shizuku.startCalls)
        assertTrue(direct.calls.contains("ensureDevices"))

        controller.release()
    }

    @Test
    fun autoModeFallsBackToShizukuWhenDirectEnsureDevicesFails() {
        val direct = FakeHidBackend(ensureError = "open(/dev/uinput): Permission denied (errno=13)")
        val shizuku = FakeShizukuGateway()
        val controller = createController(
            directFactory = { direct },
            shizuku = shizuku,
        )

        controller.start()
        drain(controller)

        val uiState = controller.state.value
        assertEquals(BackendMode.AUTO, uiState.mode)
        assertEquals("open(/dev/uinput): Permission denied (errno=13)", uiState.fallbackDiagnostic)
        assertEquals(1, shizuku.startCalls)
        assertTrue(direct.calls.contains("ensureDevices"))
        assertTrue(direct.calls.contains("destroyDevices"))
        assertEquals(ConnectionState.WaitingForBinder, uiState.connection)

        controller.release()
    }

    @Test
    fun directModeSurfacesErrorWithoutFallingBackAndRetriesCleanly() {
        var shouldFail = true
        val created = mutableListOf<FakeHidBackend>()
        val shizuku = FakeShizukuGateway()
        val controller = createController(
            directFactory = {
                FakeHidBackend(
                    ensureError = if (shouldFail) "ENOENT: /dev/uinput missing" else null,
                ).also(created::add)
            },
            shizuku = shizuku,
        )

        controller.start()
        drain(controller)
        assertEquals(1, shizuku.startCalls)

        controller.setBackendMode(BackendMode.DIRECT_UINPUT)
        drain(controller)

        val failedState = controller.state.value
        assertEquals(BackendMode.DIRECT_UINPUT, failedState.mode)
        assertNull(failedState.fallbackDiagnostic)
        assertEquals(1, shizuku.stopCalls)
        assertEquals(1, shizuku.startCalls)
        val errorState = failedState.connection as ConnectionState.DirectError
        assertEquals("ENOENT: /dev/uinput missing", errorState.message)

        shouldFail = false
        controller.refresh()
        drain(controller)

        val recovered = controller.state.value.connection as ConnectionState.Connected
        assertEquals(ActiveBackend.DIRECT_UINPUT, recovered.backend)
        assertTrue(recovered.uhid.uhidReady)
        assertEquals(1, shizuku.startCalls)

        controller.release()
    }

    @Test
    fun shizukuModeBypassesDirectEvenWhenWritableAndSwitchingTearsDownPrevious() {
        val direct = FakeHidBackend(ensureError = null)
        val shizuku = FakeShizukuGateway()
        val controller = createController(
            directFactory = { direct },
            shizuku = shizuku,
        )

        controller.start()
        drain(controller)
        assertEquals(ActiveBackend.DIRECT_UINPUT, controller.state.value.activeBackend)

        controller.setBackendMode(BackendMode.SHIZUKU)
        drain(controller)

        assertEquals(BackendMode.SHIZUKU, controller.state.value.mode)
        assertEquals(1, shizuku.startCalls)
        assertTrue(direct.calls.contains("releaseAll"))
        assertTrue(direct.calls.contains("destroyDevices"))

        controller.setBackendMode(BackendMode.DIRECT_UINPUT)
        drain(controller)

        assertEquals(1, shizuku.stopCalls)
        assertEquals(ActiveBackend.DIRECT_UINPUT, controller.state.value.activeBackend)
        assertTrue(controller.state.value.connection is ConnectionState.Connected)

        controller.release()
    }

    @Test
    fun disconnectInDirectModeDestroysDevicesAndDoesNotAutoReconnect() {
        val created = mutableListOf<FakeHidBackend>()
        val shizuku = FakeShizukuGateway()
        val controller = createController(
            directFactory = { FakeHidBackend().also(created::add) },
            shizuku = shizuku,
        )

        controller.start()
        drain(controller)
        assertEquals(1, created.size)

        controller.disconnect()
        drain(controller)

        assertEquals(
            ConnectionState.Disconnected(ActiveBackend.DIRECT_UINPUT),
            controller.state.value.connection,
        )
        assertTrue(created[0].calls.contains("releaseAll"))
        assertTrue(created[0].calls.contains("destroyDevices"))
        assertEquals(1, created.size)

        controller.connect()
        drain(controller)

        assertEquals(2, created.size)
        val reconnected = controller.state.value.connection as ConnectionState.Connected
        assertEquals(ActiveBackend.DIRECT_UINPUT, reconnected.backend)
        assertTrue(reconnected.uhid.uhidReady)

        controller.release()
    }

    @Test
    fun staleDirectProbeCancelledByModeSwitchDestroysCandidateAndDoesNotOverwriteState() {
        val probeEntered = CountDownLatch(1)
        val allowProbeFinish = CountDownLatch(1)
        val direct = FakeHidBackend(
            onEnsure = {
                probeEntered.countDown()
                allowProbeFinish.await(2, TimeUnit.SECONDS)
            },
        )
        val shizuku = FakeShizukuGateway()
        val controller = createController(
            directFactory = { direct },
            shizuku = shizuku,
        )

        controller.start()
        assertTrue(probeEntered.await(2, TimeUnit.SECONDS))

        controller.setBackendMode(BackendMode.SHIZUKU)
        allowProbeFinish.countDown()
        drain(controller)

        assertEquals(BackendMode.SHIZUKU, controller.state.value.mode)
        assertEquals(ConnectionState.WaitingForBinder, controller.state.value.connection)
        assertEquals(1, shizuku.startCalls)
        assertTrue(direct.calls.contains("destroyDevices"))
        assertFalse(direct.isReady())

        controller.release()
    }

    @Test
    fun failedDirectProbeCancelledByModeSwitchDoesNotStartShizuku() {
        val probeEntered = CountDownLatch(1)
        val allowProbeFinish = CountDownLatch(1)
        val direct = FakeHidBackend(
            ensureError = "EACCES",
            onEnsure = {
                probeEntered.countDown()
                allowProbeFinish.await(2, TimeUnit.SECONDS)
            },
        )
        val shizuku = FakeShizukuGateway()
        val controller = createController(
            directFactory = { direct },
            shizuku = shizuku,
        )

        controller.start()
        assertTrue(probeEntered.await(2, TimeUnit.SECONDS))

        controller.setBackendMode(BackendMode.DIRECT_UINPUT)
        allowProbeFinish.countDown()
        drain(controller)

        assertEquals(BackendMode.DIRECT_UINPUT, controller.state.value.mode)
        assertEquals(0, shizuku.startCalls)
        assertEquals(ConnectionState.DirectError("EACCES"), controller.state.value.connection)

        controller.release()
    }

    @Test
    fun startWithShizukuInitialModeActivatesShizukuWithoutProbingDirectFirst() {
        val direct = FakeHidBackend(ensureError = null)
        val shizuku = FakeShizukuGateway()
        val controller = createController(
            directFactory = { direct },
            shizuku = shizuku,
        )

        controller.start(initialMode = BackendMode.SHIZUKU)
        drain(controller)

        assertEquals(BackendMode.SHIZUKU, controller.state.value.mode)
        assertEquals(ConnectionState.WaitingForBinder, controller.state.value.connection)
        assertEquals(1, shizuku.startCalls)
        assertTrue(direct.calls.isEmpty())

        controller.release()
    }

    @Test
    fun releaseInvokesOnDetachedAfterBackendCleanup() {
        val direct = FakeHidBackend(ensureError = null)
        val controller = createController(directFactory = { direct }, shizuku = FakeShizukuGateway())
        controller.start()
        drain(controller)

        val detached = CountDownLatch(1)
        val callsAtDetach = mutableListOf<String>()
        controller.release {
            callsAtDetach += direct.calls
            detached.countDown()
        }

        assertTrue(detached.await(2, TimeUnit.SECONDS))
        assertTrue(callsAtDetach.contains("releaseAll"))
        assertTrue(callsAtDetach.contains("destroyDevices"))
    }

    @Test
    fun duplicateReleaseStillInvokesOnDetached() {
        val controller = createController(directFactory = { FakeHidBackend(ensureError = null) }, shizuku = FakeShizukuGateway())
        controller.start()
        drain(controller)
        controller.release()

        val detached = CountDownLatch(1)
        controller.release { detached.countDown() }

        assertTrue(detached.await(2, TimeUnit.SECONDS))
    }

    private fun createController(
        directFactory: () -> HidBackend,
        shizuku: FakeShizukuGateway,
    ): HidBackendController {
        val stateLock = Any()
        val mutableState = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(mutableState = mutableState, stateLock = stateLock, sleeper = {})
        return HidBackendController(
            directBackendFactory = directFactory,
            identityProvider = { BackendIdentity(uid = 10155, pid = 999) },
            mutableState = mutableState,
            stateLock = stateLock,
            uhidBridge = bridge,
            shizukuFactory = { stateFlow, _, lock ->
                shizuku.attach(stateFlow, lock)
                shizuku
            },
        )
    }

    private fun drain(controller: HidBackendController) {
        val latch = CountDownLatch(1)
        controller.uhidBridge.submit { latch.countDown() }
        assertTrue(latch.await(2, TimeUnit.SECONDS))
    }

    private class FakeShizukuGateway : ShizukuGateway {
        private var stateFlow: MutableStateFlow<BackendUiState>? = null
        private var stateLock: Any? = null
        var startCalls = 0
        var stopCalls = 0
        var refreshCalls = 0
        var connectCalls = 0
        var disconnectCalls = 0
        var requestPermissionCalls = 0

        fun attach(flow: MutableStateFlow<BackendUiState>, lock: Any) {
            stateFlow = flow
            stateLock = lock
        }

        private fun assertStateLockNotHeld() {
            stateLock?.let { lock ->
                assertFalse("Shizuku gateway must not be invoked while holding stateLock", Thread.holdsLock(lock))
            }
        }

        override fun start() {
            assertStateLockNotHeld()
            startCalls++
            stateFlow?.let { flow ->
                flow.value = flow.value.copy(connection = ConnectionState.WaitingForBinder)
            }
        }

        override fun stop() {
            assertStateLockNotHeld()
            stopCalls++
        }

        override fun refresh() {
            assertStateLockNotHeld()
            refreshCalls++
        }

        override fun connect() {
            assertStateLockNotHeld()
            connectCalls++
        }

        override fun disconnect() {
            assertStateLockNotHeld()
            disconnectCalls++
        }

        override fun requestPermission() {
            assertStateLockNotHeld()
            requestPermissionCalls++
        }
    }

    private class FakeHidBackend(
        private val ensureError: String? = null,
        private val onEnsure: (() -> Unit)? = null,
    ) : HidBackend {
        val calls = mutableListOf<String>()
        private var ready = false

        override fun ensureDevices(): String? {
            calls += "ensureDevices"
            onEnsure?.invoke()
            ready = ensureError == null
            return ensureError
        }

        override fun destroyDevices() {
            calls += "destroyDevices"
            ready = false
        }

        override fun isReady(): Boolean = ready

        override fun move(dx: Int, dy: Int) {
            calls += "move($dx,$dy)"
        }

        override fun button(buttonMask: Int, down: Boolean) {
            calls += "button($buttonMask,$down)"
        }

        override fun scroll(vertical: Int, horizontal: Int) {
            calls += "scroll($vertical,$horizontal)"
        }

        override fun key(usageCode: Int, down: Boolean) {
            calls += "key($usageCode,$down)"
        }

        override fun releaseAll() {
            calls += "releaseAll"
        }
    }
}
