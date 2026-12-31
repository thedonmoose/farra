package com.thedonmoose.farra.shizuku

import android.os.DeadObjectException
import android.os.IBinder
import android.os.RemoteException
import com.thedonmoose.farra.ICapsLockListener
import com.thedonmoose.farra.IFarraService
import com.thedonmoose.farra.uhid.CapsLockListener
import com.thedonmoose.farra.uhid.HidBackend
import com.thedonmoose.farra.uhid.HidDescriptors
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class UhidCommandBridgeTest {

    @Test
    fun onConnectedInitializesUhidDevicesOffMainThread() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "test-ipc-thread").apply { isDaemon = true }
        }
        val bridge = UhidCommandBridge(state, executor, sleeper = {})
        val callerThread = Thread.currentThread().name

        var bindingFailure: String? = null
        connectShizuku(bridge, service) { bindingFailure = it }
        drain(bridge)

        assertNull(bindingFailure)
        val connected = state.value.connection as ConnectionState.Connected
        assertEquals(ActiveBackend.SHIZUKU, connected.backend)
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
    fun releaseRunsOnDetachedAfterQueuedWorkOnExecutorThread() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "test-ipc-thread").apply { isDaemon = true }
        }
        val bridge = UhidCommandBridge(state, executor, sleeper = {})
        connectShizuku(bridge, service)
        drain(bridge)

        val detached = CountDownLatch(1)
        var detachThread: String? = null
        var callsAtDetach: List<String> = emptyList()
        bridge.release {
            detachThread = Thread.currentThread().name
            callsAtDetach = service.calls.toList()
            detached.countDown()
        }

        assertTrue(detached.await(2, TimeUnit.SECONDS))
        assertEquals("test-ipc-thread", detachThread)
        assertTrue(callsAtDetach.contains("destroyUhidDevices"))
        assertTrue(executor.isShutdown)
    }

    @Test
    fun duplicateReleaseWaitsForFirstCleanupBeforeInvokingOnDetached() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})
        connectShizuku(bridge, service)
        drain(bridge)

        val detached = CountDownLatch(1)
        var callsAtDetach: List<String> = emptyList()
        bridge.release()
        bridge.release {
            callsAtDetach = service.calls.toList()
            detached.countDown()
        }

        assertTrue(detached.await(2, TimeUnit.SECONDS))
        assertTrue(callsAtDetach.contains("destroyUhidDevices"))
    }

    @Test
    fun releaseAfterCompletedReleaseInvokesOnDetachedImmediately() {
        val bridge = UhidCommandBridge(MutableStateFlow(BackendUiState()), sleeper = {})
        val first = CountDownLatch(1)
        bridge.release { first.countDown() }
        assertTrue(first.await(2, TimeUnit.SECONDS))

        var invoked = 0
        bridge.release { invoked++ }

        assertEquals(1, invoked)
    }

    @Test
    fun releaseWithoutActiveBackendInvokesOnDetachedOnce() {
        val bridge = UhidCommandBridge(MutableStateFlow(BackendUiState()), sleeper = {})
        val detached = CountDownLatch(1)

        bridge.release { detached.countDown() }

        assertTrue(detached.await(2, TimeUnit.SECONDS))
    }

    @Test
    fun onConnectedSurfacesEnsureUhidErrorInConnectedState() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService(ensureError = "Permission denied on /dev/uhid")
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)

        val connected = state.value.connection as ConnectionState.Connected
        assertFalse(connected.uhid.uhidReady)
        assertEquals("Permission denied on /dev/uhid", connected.uhid.uhidError)
        bridge.release()
    }

    @Test
    fun onConnectedReportsBindingFailureWhenUidThrowsRemoteException() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService(failOnUid = RemoteException("Binder died"))
        val bridge = UhidCommandBridge(state, sleeper = {})

        var failure: String? = null
        connectShizuku(bridge, service) { failure = it }
        drain(bridge)

        assertNotNull(failure)
        assertTrue(failure!!.isNotBlank())
        assertEquals(ConnectionState.Binding, state.value.connection)
        bridge.release()
    }

    @Test
    fun mouseInputsAndHoldReleaseExecuteInFifoOrder() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val sleeps = mutableListOf<Long>()
        val bridge = UhidCommandBridge(state, sleeper = { sleeps += it })

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()

        bridge.moveCursor(80, -40)
        bridge.sweepCursor()
        bridge.clickButton(HidDescriptors.BUTTON_RIGHT)
        bridge.scroll(vertical = 3, horizontal = -3)
        bridge.setLeftButtonHeld(true)
        drain(bridge)

        val heldState = state.value.connection as ConnectionState.Connected
        assertTrue(heldState.uhid.heldLeftButton)

        bridge.releaseAll()
        drain(bridge)

        val releasedState = state.value.connection as ConnectionState.Connected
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
                "isUhidReady",
            ),
            service.calls,
        )
        assertEquals(listOf(80L, 80L, 80L, 25L), sleeps)
        bridge.release()
    }

    @Test
    fun tapKeyAndTypeTextEmitCorrectShiftAndKeySequences() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val sleeps = mutableListOf<Long>()
        val bridge = UhidCommandBridge(state, sleeper = { sleeps += it })

        connectShizuku(bridge, service)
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
        val connected = state.value.connection as ConnectionState.Connected
        assertEquals("Typed 2 key(s)", connected.uhid.lastAction)
        bridge.release()
    }

    @Test
    fun releaseAllCancelsInFlightTypeTextAndClearsInputs() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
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

        connectShizuku(bridge, service)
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
                "isUhidReady",
            ),
            service.calls,
        )
        val connected = state.value.connection as ConnectionState.Connected
        assertEquals("Released all inputs", connected.uhid.lastAction)
        bridge.release()
    }

    @Test
    fun deadObjectExceptionSurfacesErrorAndMarksUhidNotReady() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setLeftButtonHeld(true)
        drain(bridge)

        service.failOnMove = DeadObjectException("Process died")
        bridge.moveCursor(10, 10)
        drain(bridge)

        val connected = state.value.connection as ConnectionState.Connected
        assertFalse(connected.uhid.uhidReady)
        assertFalse(connected.uhid.heldLeftButton)
        assertNotNull(connected.uhid.uhidError)
        assertTrue(connected.uhid.lastAction!!.contains("Move cursor failed"))
        bridge.release()
    }

    @Test
    fun destroyAndDetachInvokeBestEffortCleanup() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService(failOnReleaseAll = RemoteException("Transient"))
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()

        bridge.destroyUhidDevices()
        drain(bridge)

        val destroyed = state.value.connection as ConnectionState.Connected
        assertFalse(destroyed.uhid.uhidReady)
        assertEquals(listOf("destroyUhidDevices"), service.calls)

        service.calls.clear()
        var detachedCallbackCalled = false
        bridge.detach { detachedCallbackCalled = true }
        drain(bridge)

        assertTrue(detachedCallbackCalled)
        assertEquals(listOf("releaseAll", "destroyUhidDevices"), service.calls)
        bridge.release()
    }

    @Test
    fun staleOnConnectedDoesNotOverwriteDisconnectedStateAfterDetach() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val ensureEntered = CountDownLatch(1)
        val allowEnsureReturn = CountDownLatch(1)
        val service = FakeFarraService(
            onEnsureUhidDevices = {
                ensureEntered.countDown()
                allowEnsureReturn.await(2, TimeUnit.SECONDS)
            },
        )
        val stateLock = Any()
        val bridge = UhidCommandBridge(state, stateLock = stateLock, sleeper = {})

        var active = true
        connectShizuku(
            bridge = bridge,
            service = service,
            isBackendActive = { active },
        )

        assertTrue(ensureEntered.await(2, TimeUnit.SECONDS))
        synchronized(stateLock) {
            active = false
            bridge.detach()
            state.value = state.value.copy(
                connection = ConnectionState.Disconnected(ActiveBackend.SHIZUKU),
            )
        }
        allowEnsureReturn.countDown()
        drain(bridge)

        assertEquals(
            ConnectionState.Disconnected(ActiveBackend.SHIZUKU),
            state.value.connection,
        )
        bridge.release()
    }

    @Test
    fun illegalStateExceptionOnInputUpdatesUhidReadyAndClearsHeldButton() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setLeftButtonHeld(true)
        drain(bridge)
        assertTrue((state.value.connection as ConnectionState.Connected).uhid.heldLeftButton)

        service.failOnMove = IllegalStateException("Broken /dev/uhid pipe")
        service.readyOverride = false
        bridge.moveCursor(15, 25)
        drain(bridge)

        val connected = state.value.connection as ConnectionState.Connected
        assertFalse(connected.uhid.uhidReady)
        assertFalse(connected.uhid.heldLeftButton)
        assertEquals("Broken /dev/uhid pipe", connected.uhid.uhidError)
        assertEquals("Move cursor failed: Broken /dev/uhid pipe", connected.uhid.lastAction)
        assertTrue(service.calls.last() == "isUhidReady")
        bridge.release()
    }

    @Test
    fun inputFailureFallsBackToNotReadyWhenIsUhidReadyAlsoThrows() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setLeftButtonHeld(true)
        drain(bridge)

        service.failOnMove = IllegalStateException("Write failed")
        service.failOnIsUhidReady = RemoteException("Binder unavailable")
        bridge.moveCursor(5, 5)
        drain(bridge)

        val connected = state.value.connection as ConnectionState.Connected
        assertFalse(connected.uhid.uhidReady)
        assertFalse(connected.uhid.heldLeftButton)
        assertEquals("Write failed", connected.uhid.uhidError)
        bridge.release()
    }

    @Test
    fun releaseAllPreservesUhidErrorWhenInactive() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService(ensureError = "/dev/uhid EACCES")
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)

        val initial = state.value.connection as ConnectionState.Connected
        assertFalse(initial.uhid.uhidReady)
        assertEquals("/dev/uhid EACCES", initial.uhid.uhidError)

        bridge.releaseAll()
        drain(bridge)

        val afterRelease = state.value.connection as ConnectionState.Connected
        assertFalse(afterRelease.uhid.uhidReady)
        assertEquals("/dev/uhid EACCES", afterRelease.uhid.uhidError)
        assertEquals("Released all inputs", afterRelease.uhid.lastAction)
        bridge.release()
    }

    @Test
    fun releaseAllUpdatesUhidReadyAndSurfacesErrorWhenDevicesDestroyedDuringRelease() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setLeftButtonHeld(true)
        drain(bridge)

        service.readyOverride = false
        bridge.releaseAll()
        drain(bridge)

        val afterRelease = state.value.connection as ConnectionState.Connected
        assertFalse(afterRelease.uhid.uhidReady)
        assertFalse(afterRelease.uhid.heldLeftButton)
        assertEquals("HID devices destroyed after release error", afterRelease.uhid.uhidError)
        assertEquals("Release failed; HID devices destroyed", afterRelease.uhid.lastAction)
        bridge.release()
    }

    @Test
    fun releaseAllClearsHeldButtonWhenIsUhidReadyProbeFails() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setLeftButtonHeld(true)
        drain(bridge)

        service.failOnIsUhidReady = RemoteException()
        bridge.releaseAll()
        drain(bridge)

        val afterRelease = state.value.connection as ConnectionState.Connected
        assertFalse(afterRelease.uhid.uhidReady)
        assertFalse(afterRelease.uhid.heldLeftButton)
        assertEquals("RemoteException", afterRelease.uhid.uhidError)
        assertEquals("Released inputs; HID check failed: RemoteException", afterRelease.uhid.lastAction)
        bridge.release()
    }

    @Test
    fun sleepInterruptionDoesNotLeakInterruptFlagToNextQueuedTask() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        var shouldInterrupt = true
        val sleepResults = mutableListOf<Boolean>()
        val bridge = UhidCommandBridge(
            mutableState = state,
            sleeper = {
                if (shouldInterrupt) {
                    shouldInterrupt = false
                    throw InterruptedException("Simulated")
                }
                sleepResults += !Thread.currentThread().isInterrupted
            },
        )

        connectShizuku(bridge, service)
        bridge.sweepCursor()
        bridge.clickButton(HidDescriptors.BUTTON_LEFT)
        drain(bridge)

        assertEquals(listOf(true), sleepResults)
        val connected = state.value.connection as ConnectionState.Connected
        assertEquals("Click Left", connected.uhid.lastAction)
        bridge.release()
    }

    @Test
    fun dispatchTouchpadMoveCoalescesQueuedDeltasWithoutUpdatingState() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()
        val stateBeforeMoves = state.value

        val gate = CountDownLatch(1)
        val enteredGate = CountDownLatch(1)
        bridge.submit {
            enteredGate.countDown()
            gate.await(2, TimeUnit.SECONDS)
        }
        assertTrue(enteredGate.await(2, TimeUnit.SECONDS))

        bridge.dispatchTouchpadMove(12, -5)
        bridge.dispatchTouchpadMove(8, 15)
        bridge.dispatchTouchpadMove(-3, 2)
        gate.countDown()
        drain(bridge)

        assertEquals(listOf("move(17,12)"), service.calls)
        assertSame(stateBeforeMoves, state.value)
        assertEquals("UHID devices ready", (state.value.connection as ConnectionState.Connected).uhid.lastAction)
        bridge.release()
    }

    @Test
    fun dispatchTouchpadScrollCoalescesQueuedDeltasWithoutUpdatingState() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()
        val stateBeforeScroll = state.value

        val gate = CountDownLatch(1)
        val enteredGate = CountDownLatch(1)
        bridge.submit {
            enteredGate.countDown()
            gate.await(2, TimeUnit.SECONDS)
        }
        assertTrue(enteredGate.await(2, TimeUnit.SECONDS))

        bridge.dispatchTouchpadScroll(vertical = 2, horizontal = -1)
        bridge.dispatchTouchpadScroll(vertical = 3, horizontal = 4)
        bridge.dispatchTouchpadScroll(vertical = -1, horizontal = 2)
        gate.countDown()
        drain(bridge)

        assertEquals(listOf("scroll(4,5)"), service.calls)
        assertSame(stateBeforeScroll, state.value)
        bridge.release()
    }

    @Test
    fun dispatchTouchpadMotionSaturatesInsteadOfOverflowingInt() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()

        val gate = CountDownLatch(1)
        val enteredGate = CountDownLatch(1)
        bridge.submit {
            enteredGate.countDown()
            gate.await(2, TimeUnit.SECONDS)
        }
        assertTrue(enteredGate.await(2, TimeUnit.SECONDS))

        bridge.dispatchTouchpadMove(Int.MAX_VALUE, Int.MIN_VALUE)
        bridge.dispatchTouchpadMove(100, -100)
        bridge.dispatchTouchpadScroll(Int.MAX_VALUE, Int.MIN_VALUE)
        bridge.dispatchTouchpadScroll(50, -50)
        gate.countDown()
        drain(bridge)

        assertEquals(
            listOf(
                "move(${Int.MAX_VALUE},${Int.MIN_VALUE})",
                "scroll(${Int.MAX_VALUE},${Int.MIN_VALUE})",
            ),
            service.calls,
        )
        bridge.release()
    }

    @Test
    fun pendingMotionFlushesStrictlyBeforeButtonReleaseAndTapClick() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setButtonHeld(HidDescriptors.BUTTON_LEFT, true)
        drain(bridge)
        service.calls.clear()

        val gate1 = CountDownLatch(1)
        val entered1 = CountDownLatch(1)
        bridge.submit {
            entered1.countDown()
            gate1.await(2, TimeUnit.SECONDS)
        }
        assertTrue(entered1.await(2, TimeUnit.SECONDS))

        bridge.dispatchTouchpadMove(24, -10)
        bridge.dispatchTouchpadMove(6, 4)
        bridge.setButtonHeld(HidDescriptors.BUTTON_LEFT, false)
        gate1.countDown()
        drain(bridge)

        assertEquals(
            listOf(
                "move(30,-6)",
                "button(1,false)",
            ),
            service.calls,
        )

        service.calls.clear()
        val gate2 = CountDownLatch(1)
        val entered2 = CountDownLatch(1)
        bridge.submit {
            entered2.countDown()
            gate2.await(2, TimeUnit.SECONDS)
        }
        assertTrue(entered2.await(2, TimeUnit.SECONDS))

        bridge.dispatchTouchpadMove(-5, 9)
        bridge.dispatchTouchpadScroll(2, -1)
        bridge.tapClick(HidDescriptors.BUTTON_RIGHT)
        gate2.countDown()
        drain(bridge)

        assertEquals(
            listOf(
                "move(-5,9)",
                "scroll(2,-1)",
                "button(2,true)",
                "button(2,false)",
            ),
            service.calls,
        )
        bridge.release()
    }

    @Test
    fun tapClickSendsDownAndUpWithoutSleeperOrLastActionChurn() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val sleeps = mutableListOf<Long>()
        val bridge = UhidCommandBridge(state, sleeper = { sleeps += it })

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()
        val beforeTap = state.value

        bridge.tapClick(HidDescriptors.BUTTON_LEFT)
        bridge.tapClick(HidDescriptors.BUTTON_RIGHT)
        drain(bridge)

        assertTrue(sleeps.isEmpty())
        assertSame(beforeTap, state.value)
        assertEquals(
            listOf(
                "button(1,true)",
                "button(1,false)",
                "button(2,true)",
                "button(2,false)",
            ),
            service.calls,
        )
        bridge.release()
    }

    @Test
    fun tapClickIsIgnoredForAButtonThatAnySourceAlreadyHolds() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})
        connectShizuku(bridge, service)
        drain(bridge)

        val holds = listOf<Pair<Int, (Boolean) -> Unit>>(
            HidDescriptors.BUTTON_LEFT to { bridge.setButtonHeld(HidDescriptors.BUTTON_LEFT, it) },
            HidDescriptors.BUTTON_LEFT to { bridge.setTouchpadDragHeld(it) },
            HidDescriptors.BUTTON_LEFT to { bridge.setLeftButtonHeld(it) },
            HidDescriptors.BUTTON_RIGHT to { bridge.setButtonHeld(HidDescriptors.BUTTON_RIGHT, it) },
        )
        for ((button, hold) in holds) {
            service.calls.clear()

            hold(true)
            bridge.tapClick(button)
            hold(false)
            drain(bridge)

            assertEquals(listOf("button($button,true)", "button($button,false)"), service.calls)
        }
        bridge.release()
    }

    @Test
    fun multiSourceLeftHoldKeepsButtonHeldUntilAllSourcesRelease() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()

        bridge.setButtonHeld(HidDescriptors.BUTTON_LEFT, true)
        bridge.setTouchpadDragHeld(true)
        drain(bridge)

        var connected = state.value.connection as ConnectionState.Connected
        assertTrue(connected.uhid.heldLeftButton)
        assertEquals(HidDescriptors.BUTTON_LEFT, connected.uhid.heldButtonsMask)
        assertEquals(listOf("button(1,true)"), service.calls)

        bridge.setButtonHeld(HidDescriptors.BUTTON_LEFT, false)
        drain(bridge)

        connected = state.value.connection as ConnectionState.Connected
        assertTrue(connected.uhid.heldLeftButton)
        assertEquals(HidDescriptors.BUTTON_LEFT, connected.uhid.heldButtonsMask)
        assertEquals(listOf("button(1,true)"), service.calls)

        bridge.setTouchpadDragHeld(false)
        drain(bridge)

        connected = state.value.connection as ConnectionState.Connected
        assertFalse(connected.uhid.heldLeftButton)
        assertEquals(0, connected.uhid.heldButtonsMask)
        assertEquals(listOf("button(1,true)", "button(1,false)"), service.calls)
        bridge.release()
    }

    @Test
    fun releaseAllClearsAllLeftHoldSourcesAndDropsPendingMotion() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setButtonHeld(HidDescriptors.BUTTON_LEFT, true)
        bridge.setTouchpadDragHeld(true)
        bridge.setButtonHeld(HidDescriptors.BUTTON_RIGHT, true)
        drain(bridge)

        val held = state.value.connection as ConnectionState.Connected
        assertEquals(HidDescriptors.BUTTON_LEFT or HidDescriptors.BUTTON_RIGHT, held.uhid.heldButtonsMask)
        assertTrue(held.uhid.heldLeftButton)
        assertTrue(held.uhid.heldRightButton)
        service.calls.clear()

        val gate = CountDownLatch(1)
        val enteredGate = CountDownLatch(1)
        bridge.submit {
            enteredGate.countDown()
            gate.await(2, TimeUnit.SECONDS)
        }
        assertTrue(enteredGate.await(2, TimeUnit.SECONDS))

        bridge.dispatchTouchpadMove(45, 60)
        bridge.dispatchTouchpadScroll(3, 2)
        bridge.releaseAll()
        gate.countDown()
        drain(bridge)

        val afterRelease = state.value.connection as ConnectionState.Connected
        assertEquals(0, afterRelease.uhid.heldButtonsMask)
        assertFalse(afterRelease.uhid.heldLeftButton)
        assertFalse(afterRelease.uhid.heldRightButton)
        assertEquals(listOf("releaseAll", "isUhidReady"), service.calls)
        bridge.release()
    }

    @Test
    fun rightButtonHoldAndReleaseUpdatesHeldMaskAndHeldRightButton() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()

        bridge.setButtonHeld(HidDescriptors.BUTTON_RIGHT, true)
        drain(bridge)

        val held = state.value.connection as ConnectionState.Connected
        assertTrue(held.uhid.heldRightButton)
        assertFalse(held.uhid.heldLeftButton)
        assertEquals(HidDescriptors.BUTTON_RIGHT, held.uhid.heldButtonsMask)

        bridge.setButtonHeld(HidDescriptors.BUTTON_RIGHT, false)
        drain(bridge)

        val released = state.value.connection as ConnectionState.Connected
        assertFalse(released.uhid.heldRightButton)
        assertEquals(0, released.uhid.heldButtonsMask)
        assertEquals(listOf("button(2,true)", "button(2,false)"), service.calls)
        bridge.release()
    }

    @Test
    fun destroyUhidDevicesDropsPendingMotionAndClearsAllHoldSources() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setTouchpadDragHeld(true)
        drain(bridge)
        service.calls.clear()

        val gate = CountDownLatch(1)
        val enteredGate = CountDownLatch(1)
        bridge.submit {
            enteredGate.countDown()
            gate.await(2, TimeUnit.SECONDS)
        }
        assertTrue(enteredGate.await(2, TimeUnit.SECONDS))

        bridge.dispatchTouchpadMove(10, 20)
        bridge.destroyUhidDevices()
        gate.countDown()
        drain(bridge)

        val destroyed = state.value.connection as ConnectionState.Connected
        assertFalse(destroyed.uhid.uhidReady)
        assertEquals(0, destroyed.uhid.heldButtonsMask)
        assertEquals(listOf("destroyUhidDevices"), service.calls)
        bridge.release()
    }

    @Test
    fun clickButtonPreservesHeldSourcesFromOtherInputs() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setTouchpadDragHeld(true)
        bridge.setButtonHeld(HidDescriptors.BUTTON_RIGHT, true)
        drain(bridge)
        service.calls.clear()

        bridge.clickButton(HidDescriptors.BUTTON_LEFT)
        bridge.clickButton(HidDescriptors.BUTTON_RIGHT)
        drain(bridge)

        val duringHold = state.value.connection as ConnectionState.Connected
        assertTrue(duringHold.uhid.heldLeftButton)
        assertTrue(duringHold.uhid.heldRightButton)
        assertEquals(
            HidDescriptors.BUTTON_LEFT or HidDescriptors.BUTTON_RIGHT,
            duringHold.uhid.heldButtonsMask,
        )
        assertEquals("Click Right", duringHold.uhid.lastAction)
        assertEquals(
            listOf(
                "button(1,true)",
                "button(1,false)",
                "button(1,true)",
                "button(2,true)",
                "button(2,false)",
                "button(2,true)",
            ),
            service.calls,
        )

        service.calls.clear()
        bridge.setTouchpadDragHeld(false)
        bridge.setButtonHeld(HidDescriptors.BUTTON_RIGHT, false)
        drain(bridge)

        val released = state.value.connection as ConnectionState.Connected
        assertFalse(released.uhid.heldLeftButton)
        assertFalse(released.uhid.heldRightButton)
        assertEquals(0, released.uhid.heldButtonsMask)
        assertEquals(listOf("button(1,false)", "button(2,false)"), service.calls)
        bridge.release()
    }

    @Test
    fun nonFatalInputFailureReleasesAllWhenUhidStillReady() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setTouchpadDragHeld(true)
        drain(bridge)
        service.calls.clear()

        service.failOnMove = IllegalStateException("Transient write failure")
        bridge.moveCursor(10, 15)
        drain(bridge)

        val afterFailure = state.value.connection as ConnectionState.Connected
        assertTrue(afterFailure.uhid.uhidReady)
        assertFalse(afterFailure.uhid.heldLeftButton)
        assertEquals(0, afterFailure.uhid.heldButtonsMask)
        assertEquals("Transient write failure", afterFailure.uhid.uhidError)
        assertEquals(
            listOf("move(10,15)", "isUhidReady", "releaseAll", "isUhidReady"),
            service.calls,
        )

        service.calls.clear()
        service.failOnMove = null
        bridge.setTouchpadDragHeld(false)
        drain(bridge)
        assertEquals(emptyList<String>(), service.calls)
        bridge.release()
    }

    @Test
    fun clickButtonSkipsRepressWhenReleaseAllOccursDuringHold() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val sleepEntered = CountDownLatch(1)
        val allowContinue = CountDownLatch(1)
        val bridge = UhidCommandBridge(
            mutableState = state,
            sleeper = {
                sleepEntered.countDown()
                allowContinue.await(2, TimeUnit.SECONDS)
            },
        )

        connectShizuku(bridge, service)
        bridge.setTouchpadDragHeld(true)
        drain(bridge)
        service.calls.clear()

        bridge.clickButton(HidDescriptors.BUTTON_LEFT)
        assertTrue(sleepEntered.await(2, TimeUnit.SECONDS))
        bridge.releaseAll()
        allowContinue.countDown()
        drain(bridge)

        assertEquals(
            listOf("button(1,true)", "button(1,false)", "releaseAll", "isUhidReady"),
            service.calls,
        )
        assertFalse((state.value.connection as ConnectionState.Connected).uhid.heldLeftButton)
        bridge.release()
    }

    @Test
    fun clickButtonSkipsRepressWhenDetachedDuringHold() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val sleepEntered = CountDownLatch(1)
        val allowContinue = CountDownLatch(1)
        val bridge = UhidCommandBridge(
            mutableState = state,
            sleeper = {
                sleepEntered.countDown()
                allowContinue.await(2, TimeUnit.SECONDS)
            },
        )

        connectShizuku(bridge, service)
        bridge.setTouchpadDragHeld(true)
        drain(bridge)
        service.calls.clear()

        bridge.clickButton(HidDescriptors.BUTTON_LEFT)
        assertTrue(sleepEntered.await(2, TimeUnit.SECONDS))
        bridge.detach()
        allowContinue.countDown()
        drain(bridge)

        assertEquals(
            listOf("button(1,true)", "button(1,false)", "releaseAll", "destroyUhidDevices"),
            service.calls,
        )
        bridge.release()
    }

    @Test
    fun dispatchKeyForwardsEventsInFifoOrderWithoutUpdatingState() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()
        val stateBeforeKeys = state.value

        bridge.dispatchKey(HidDescriptors.KEY_LEFT_SHIFT, true)
        bridge.dispatchKey(HidDescriptors.KEY_A, true)
        bridge.dispatchKey(HidDescriptors.KEY_A, false)
        bridge.dispatchKey(HidDescriptors.KEY_LEFT_SHIFT, false)
        drain(bridge)

        assertSame(stateBeforeKeys, state.value)
        assertEquals(
            "UHID devices ready",
            (state.value.connection as ConnectionState.Connected).uhid.lastAction,
        )
        assertEquals(
            listOf(
                "key(${HidDescriptors.KEY_LEFT_SHIFT},true)",
                "key(${HidDescriptors.KEY_A},true)",
                "key(${HidDescriptors.KEY_A},false)",
                "key(${HidDescriptors.KEY_LEFT_SHIFT},false)",
            ),
            service.calls,
        )
        bridge.release()
    }

    @Test
    fun dispatchKeyDrainsPendingCoalescedMotionBeforeCallingKey() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        drain(bridge)
        service.calls.clear()
        val stateBefore = state.value

        val gate = CountDownLatch(1)
        val enteredGate = CountDownLatch(1)
        bridge.submit {
            enteredGate.countDown()
            gate.await(2, TimeUnit.SECONDS)
        }
        assertTrue(enteredGate.await(2, TimeUnit.SECONDS))

        bridge.dispatchTouchpadMove(14, -6)
        bridge.dispatchTouchpadMove(6, 10)
        bridge.dispatchTouchpadScroll(2, -1)
        bridge.dispatchKey(HidDescriptors.KEY_LEFT_SHIFT, true)
        bridge.dispatchKey(HidDescriptors.KEY_LEFT_SHIFT, false)
        gate.countDown()
        drain(bridge)

        assertSame(stateBefore, state.value)
        assertEquals(
            listOf(
                "move(20,4)",
                "scroll(2,-1)",
                "key(${HidDescriptors.KEY_LEFT_SHIFT},true)",
                "key(${HidDescriptors.KEY_LEFT_SHIFT},false)",
            ),
            service.calls,
        )
        bridge.release()
    }

    @Test
    fun dispatchKeyRoutesIllegalStateAndRemoteExceptionsThroughHandleIpcFailure() {
        val state = MutableStateFlow(BackendUiState(connection = ConnectionState.Binding))
        val service = FakeFarraService()
        val bridge = UhidCommandBridge(state, sleeper = {})

        connectShizuku(bridge, service)
        bridge.setTouchpadDragHeld(true)
        drain(bridge)
        service.calls.clear()

        service.failOnKey = IllegalStateException("Keyboard write failed")
        service.readyOverride = false
        bridge.dispatchKey(HidDescriptors.KEY_A, true)
        drain(bridge)

        val afterIllegalState = state.value.connection as ConnectionState.Connected
        assertFalse(afterIllegalState.uhid.uhidReady)
        assertFalse(afterIllegalState.uhid.heldLeftButton)
        assertEquals("Keyboard write failed", afterIllegalState.uhid.uhidError)
        assertEquals("Key failed: Keyboard write failed", afterIllegalState.uhid.lastAction)
        assertEquals(
            listOf("key(${HidDescriptors.KEY_A},true)", "isUhidReady"),
            service.calls,
        )

        service.failOnKey = null
        service.readyOverride = null
        bridge.ensureUhidDevices()
        drain(bridge)
        service.calls.clear()

        service.failOnKey = RemoteException()
        service.readyOverride = true
        bridge.dispatchKey(HidDescriptors.KEY_ENTER, true)
        drain(bridge)

        val afterRemoteException = state.value.connection as ConnectionState.Connected
        assertTrue(afterRemoteException.uhid.uhidReady)
        assertEquals("RemoteException", afterRemoteException.uhid.uhidError)
        assertEquals("Key failed: RemoteException", afterRemoteException.uhid.lastAction)
        assertEquals(
            listOf("key(${HidDescriptors.KEY_ENTER},true)", "isUhidReady", "releaseAll", "isUhidReady"),
            service.calls,
        )
        bridge.release()
    }

    private fun connectShizuku(
        bridge: UhidCommandBridge,
        service: FakeFarraService,
        shizukuVersion: Int = 13,
        isBackendActive: () -> Boolean = { true },
        onConnectionFailed: (String) -> Unit = {},
    ) {
        bridge.onConnected(
            backend = ShizukuHidBackend(service),
            backendKind = ActiveBackend.SHIZUKU,
            resolveIdentity = {
                BackendIdentity(
                    uid = service.uid,
                    pid = service.pid,
                    shizukuVersion = shizukuVersion,
                )
            },
            isBackendActive = isBackendActive,
            onConnectionFailed = onConnectionFailed,
        )
    }

    @Test
    fun capsLockFollowsActiveBackendAndResetsOnDetach() {
        val state = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(state, sleeper = {})
        val backend = CapsBackend()
        bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))
        drain(bridge)
        assertFalse(bridge.capsLockOn.value)

        backend.listener!!(true)
        assertTrue(bridge.capsLockOn.value)
        backend.listener!!(false)
        assertFalse(bridge.capsLockOn.value)

        val stale = backend.listener!!
        backend.listener!!(true)
        bridge.detach()
        drain(bridge)
        assertFalse(bridge.capsLockOn.value)
        assertNull(backend.listener)
        stale(true)
        assertFalse(bridge.capsLockOn.value)
        bridge.release()
    }

    @Test
    fun attachReadyStillConnectsWhenCapsListenerRegistrationFails() {
        val state = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(state, sleeper = {})
        val backend = CapsBackend(failOnSet = DeadObjectException())
        bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))
        drain(bridge)
        assertTrue(state.value.connection is ConnectionState.Connected)
        assertFalse(bridge.capsLockOn.value)
        bridge.release()
    }

    @Test
    fun attachReadyRegistersCapsListenerOutsideStateLock() {
        val stateLock = Any()
        val state = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(state, stateLock = stateLock, sleeper = {})
        var heldLockDuringSet: Boolean? = null
        val backend = CapsBackend(
            onSetListener = { listener ->
                if (listener != null) {
                    heldLockDuringSet = Thread.holdsLock(stateLock)
                }
            },
        )

        synchronized(stateLock) {
            bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))
        }
        drain(bridge)

        assertEquals(false, heldLockDuringSet)
        assertTrue(state.value.connection is ConnectionState.Connected)
        assertNotNull(backend.listener)
        bridge.release()
    }

    @Test
    fun attachReadyClearsListenerAndIgnoresCallbackWhenDetachedDuringRegistration() {
        val state = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(state, sleeper = {})
        val setEntered = CountDownLatch(1)
        val allowSetReturn = CountDownLatch(1)
        var capturedListener: CapsLockListener? = null
        val backend = CapsBackend(
            onSetListener = { listener ->
                if (listener != null) {
                    capturedListener = listener
                    setEntered.countDown()
                    allowSetReturn.await(2, TimeUnit.SECONDS)
                }
            },
        )

        bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))

        assertTrue(setEntered.await(2, TimeUnit.SECONDS))
        bridge.detach()
        allowSetReturn.countDown()
        drain(bridge)

        assertNull(backend.listener)
        capturedListener!!(true)
        assertFalse(bridge.capsLockOn.value)
        bridge.release()
    }

    @Test
    fun attachReadyIgnoresStaleListenerAndDoesNotClearWhenSameBackendReattached() {
        val state = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(state, sleeper = {})
        val firstSetEntered = CountDownLatch(1)
        val allowFirstSetReturn = CountDownLatch(1)
        val listenerHistory = mutableListOf<CapsLockListener?>()
        var firstCall = true
        val backend = CapsBackend(
            onSetListener = { listener ->
                synchronized(listenerHistory) { listenerHistory += listener }
                if (listener != null && firstCall) {
                    firstCall = false
                    firstSetEntered.countDown()
                    allowFirstSetReturn.await(2, TimeUnit.SECONDS)
                }
            },
        )

        bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))

        assertTrue(firstSetEntered.await(2, TimeUnit.SECONDS))
        bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))
        allowFirstSetReturn.countDown()
        drain(bridge)

        val firstListener = synchronized(listenerHistory) { listenerHistory.first() }
        val secondListener = synchronized(listenerHistory) { listenerHistory.last() }
        assertNotNull(firstListener)
        assertNotNull(secondListener)
        assertSame(secondListener, backend.listener)
        assertFalse(synchronized(listenerHistory) { listenerHistory.contains(null) })

        firstListener!!(true)
        assertFalse(bridge.capsLockOn.value)
        backend.listener!!(true)
        assertTrue(bridge.capsLockOn.value)
        bridge.release()
    }

    @Test
    fun detachAndReattachSameBackendDuringRegistrationPreservesNewListener() {
        val state = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(state, sleeper = {})
        val firstSetEntered = CountDownLatch(1)
        val allowFirstSetReturn = CountDownLatch(1)
        val listenerHistory = mutableListOf<CapsLockListener?>()
        var firstCall = true
        val backend = CapsBackend(
            onSetListener = { listener ->
                synchronized(listenerHistory) { listenerHistory += listener }
                if (listener != null && firstCall) {
                    firstCall = false
                    firstSetEntered.countDown()
                    allowFirstSetReturn.await(2, TimeUnit.SECONDS)
                }
            },
        )

        bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))

        assertTrue(firstSetEntered.await(2, TimeUnit.SECONDS))
        bridge.detach()
        bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))
        allowFirstSetReturn.countDown()
        drain(bridge)

        val firstListener = synchronized(listenerHistory) { listenerHistory.first() }
        val reattachedListener = synchronized(listenerHistory) { listenerHistory.last() }
        assertNotNull(firstListener)
        assertNotNull(reattachedListener)
        assertSame(reattachedListener, backend.listener)
        assertEquals(0, backend.destroyedCount)
        assertEquals(1, backend.releasedCount)

        firstListener!!(true)
        assertFalse(bridge.capsLockOn.value)
        backend.listener!!(true)
        assertTrue(bridge.capsLockOn.value)
        bridge.release()
    }

    @Test
    fun onConnectedResetsCapsLockOnWhenReplacingActiveBackend() {
        val state = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(state, sleeper = {})
        val firstBackend = CapsBackend()
        val secondBackend = CapsBackend()

        bridge.attachReady(firstBackend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))
        drain(bridge)
        val staleListener = firstBackend.listener!!
        staleListener(true)
        assertTrue(bridge.capsLockOn.value)

        bridge.onConnected(
            backend = secondBackend,
            backendKind = ActiveBackend.SHIZUKU,
            resolveIdentity = { BackendIdentity(2000, 4242, shizukuVersion = 13) },
            onConnectionFailed = { throw AssertionError("Unexpected failure: $it") },
        )
        drain(bridge)

        assertFalse(bridge.capsLockOn.value)
        assertNull(firstBackend.listener)
        staleListener(true)
        assertFalse(bridge.capsLockOn.value)
        secondBackend.listener!!(true)
        assertTrue(bridge.capsLockOn.value)
        bridge.release()
    }

    @Test
    fun onConnectedIdentityFailureClearsBackendCapsListenerOutsideStateLock() {
        val stateLock = Any()
        val state = MutableStateFlow(BackendUiState())
        val bridge = UhidCommandBridge(state, stateLock = stateLock, sleeper = {})
        var recordClears = false
        var clearCalled = false
        var heldLockDuringClear: Boolean? = null
        val backend = CapsBackend(
            onSetListener = { listener ->
                if (recordClears && listener == null) {
                    clearCalled = true
                    heldLockDuringClear = Thread.holdsLock(stateLock)
                }
            },
        )

        bridge.attachReady(backend, ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 2))
        drain(bridge)
        backend.listener!!(true)
        assertTrue(bridge.capsLockOn.value)
        recordClears = true

        var failure: String? = null
        bridge.onConnected(
            backend = backend,
            backendKind = ActiveBackend.SHIZUKU,
            resolveIdentity = { throw RemoteException("Binder died") },
            onConnectionFailed = { failure = it },
        )
        drain(bridge)

        assertNotNull(failure)
        assertTrue(failure!!.isNotBlank())
        assertTrue(clearCalled)
        assertEquals(false, heldLockDuringClear)
        assertNull(backend.listener)
        assertFalse(bridge.capsLockOn.value)
        bridge.release()
    }

    private class CapsBackend(
        private val failOnSet: Exception? = null,
        private val onSetListener: ((CapsLockListener?) -> Unit)? = null,
    ) : HidBackend {
        @Volatile
        var listener: CapsLockListener? = null
        @Volatile
        var destroyedCount = 0
        @Volatile
        var releasedCount = 0
        override fun ensureDevices(): String? = null
        override fun destroyDevices() {
            destroyedCount++
        }
        override fun isReady(): Boolean = true
        override fun move(dx: Int, dy: Int) = Unit
        override fun button(buttonMask: Int, down: Boolean) = Unit
        override fun scroll(vertical: Int, horizontal: Int) = Unit
        override fun key(usageCode: Int, down: Boolean) = Unit
        override fun releaseAll() {
            releasedCount++
        }
        override fun setCapsLockListener(listener: CapsLockListener?) {
            onSetListener?.invoke(listener)
            if (listener != null) failOnSet?.let { throw it }
            this.listener = listener
        }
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
        private val onEnsureUhidDevices: (() -> Unit)? = null,
        var failOnMove: Throwable? = null,
        var failOnKey: Throwable? = null,
        var failOnIsUhidReady: Throwable? = null,
        var readyOverride: Boolean? = null,
    ) : IFarraService {
        val calls = mutableListOf<String>()
        val threadNames = mutableListOf<String>()
        private var ready = false

        override fun asBinder(): IBinder? = null

        override fun destroy() = Unit

        override fun exit() = Unit

        override fun setCapsLockListener(listener: ICapsLockListener?) = Unit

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
            onEnsureUhidDevices?.invoke()
            ready = ensureError == null
            return ensureError
        }

        override fun destroyUhidDevices() {
            record("destroyUhidDevices")
            ready = false
        }

        override fun isUhidReady(): Boolean {
            record("isUhidReady")
            failOnIsUhidReady?.let { throw it }
            return readyOverride ?: ready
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
            failOnKey?.let { throw it }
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
