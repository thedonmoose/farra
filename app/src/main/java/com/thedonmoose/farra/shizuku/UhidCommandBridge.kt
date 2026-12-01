package com.thedonmoose.farra.shizuku

import android.os.DeadObjectException
import android.os.RemoteException
import com.thedonmoose.farra.IFarraService
import com.thedonmoose.farra.uhid.AsciiHidMapper
import com.thedonmoose.farra.uhid.HidDescriptors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

internal class UhidCommandBridge(
    private val mutableState: MutableStateFlow<ShizukuState>,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "farra-uhid-ipc").apply { isDaemon = true }
    },
    private val sleeper: (Long) -> Unit = Thread::sleep,
    private val stateLock: Any = Any(),
) {
    private val activeService = AtomicReference<IFarraService?>(null)
    private val serviceActiveCheck = AtomicReference<() -> Boolean>({ true })
    private val cancelGeneration = AtomicLong(0)
    private val isReleased = AtomicBoolean(false)

    fun submit(block: () -> Unit) {
        if (isReleased.get()) return
        try {
            executor.execute(block)
        } catch (_: RejectedExecutionException) {
        }
    }

    fun onConnected(
        service: IFarraService,
        shizukuVersion: Int,
        isServiceActive: () -> Boolean = { true },
        onBindingFailed: (String) -> Unit,
    ) {
        synchronized(stateLock) {
            if (isReleased.get()) return
            activeService.set(service)
            serviceActiveCheck.set(isServiceActive)
            cancelGeneration.incrementAndGet()
        }
        submit {
            if (!isCurrentService(service, isServiceActive)) return@submit

            val uid: Int
            val pid: Int
            try {
                uid = service.uid
                pid = service.pid
            } catch (e: RemoteException) {
                if (clearIfCurrentService(service, isServiceActive)) {
                    onBindingFailed(e.message ?: "AIDL call failed")
                }
                return@submit
            } catch (e: RuntimeException) {
                if (clearIfCurrentService(service, isServiceActive)) {
                    onBindingFailed(e.message ?: "Shizuku IPC failed")
                }
                return@submit
            }

            if (!isCurrentService(service, isServiceActive)) return@submit

            val uhidState = try {
                val error = service.ensureUhidDevices()
                val ready = service.isUhidReady()
                UhidUiState(
                    uhidReady = ready,
                    uhidError = error,
                    heldLeftButton = false,
                    lastAction = if (error == null && ready) {
                        "UHID devices ready"
                    } else {
                        error ?: "UHID devices inactive"
                    },
                )
            } catch (e: RemoteException) {
                val message = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
                UhidUiState(
                    uhidReady = false,
                    uhidError = message,
                    heldLeftButton = false,
                    lastAction = "UHID init failed: $message",
                )
            } catch (e: RuntimeException) {
                val message = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
                UhidUiState(
                    uhidReady = false,
                    uhidError = message,
                    heldLeftButton = false,
                    lastAction = "UHID init failed: $message",
                )
            }

            synchronized(stateLock) {
                if (isReleased.get() || activeService.get() !== service || !isServiceActive()) {
                    return@submit
                }
                mutableState.value = ShizukuState.Connected(
                    uid = uid,
                    pid = pid,
                    shizukuVersion = shizukuVersion,
                    uhid = uhidState,
                )
            }
        }
    }

    fun detach(onDetached: () -> Unit = {}) {
        val service = synchronized(stateLock) {
            cancelGeneration.incrementAndGet()
            serviceActiveCheck.set { false }
            activeService.getAndSet(null)
        }
        submit {
            cleanupService(service)
            onDetached()
        }
    }

    fun release(onDetached: () -> Unit = {}) {
        val service = synchronized(stateLock) {
            if (!isReleased.compareAndSet(false, true)) return
            cancelGeneration.incrementAndGet()
            serviceActiveCheck.set { false }
            activeService.getAndSet(null)
        }
        try {
            executor.execute {
                cleanupService(service)
                onDetached()
            }
        } catch (_: RejectedExecutionException) {
            onDetached()
        } finally {
            executor.shutdown()
        }
    }

    fun ensureUhidDevices() {
        enqueueServiceCall("Create UHID") { service ->
            val error = service.ensureUhidDevices()
            val ready = service.isUhidReady()
            updateUhid(service) { current ->
                current.copy(
                    uhidReady = ready,
                    uhidError = error,
                    lastAction = if (error == null && ready) {
                        "UHID devices ready"
                    } else {
                        error ?: "UHID devices inactive"
                    },
                )
            }
        }
    }

    fun destroyUhidDevices() {
        cancelGeneration.incrementAndGet()
        enqueueServiceCall("Destroy UHID") { service ->
            service.destroyUhidDevices()
            updateUhid(service) { current ->
                current.copy(
                    uhidReady = false,
                    uhidError = null,
                    heldLeftButton = false,
                    lastAction = "UHID devices destroyed",
                )
            }
        }
    }

    fun moveCursor(dx: Int, dy: Int) {
        enqueueServiceCall("Move cursor") { service ->
            service.move(dx, dy)
            updateUhid(service) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Move ($dx, $dy)",
                )
            }
        }
    }

    fun sweepCursor() {
        val startGeneration = cancelGeneration.get()
        enqueueServiceCall("Sweep cursor") { service ->
            for (index in SWEEP_STEPS.indices) {
                if (isCancelled(service, startGeneration)) {
                    updateUhid(service) { it.copy(lastAction = "Sweep cancelled") }
                    return@enqueueServiceCall
                }
                val (dx, dy) = SWEEP_STEPS[index]
                service.move(dx, dy)
                if (index < SWEEP_STEPS.lastIndex && !sleepQuietly(SWEEP_STEP_DELAY_MS)) {
                    updateUhid(service) { it.copy(lastAction = "Sweep cancelled") }
                    return@enqueueServiceCall
                }
            }
            updateUhid(service) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Cursor sweep complete",
                )
            }
        }
    }

    fun clickButton(buttonMask: Int) {
        enqueueServiceCall("Click button") { service ->
            service.button(buttonMask, true)
            try {
                sleepQuietly(CLICK_HOLD_DELAY_MS)
            } finally {
                service.button(buttonMask, false)
            }
            updateUhid(service) { current ->
                current.copy(
                    uhidError = null,
                    heldLeftButton = if (buttonMask and HidDescriptors.BUTTON_LEFT != 0) {
                        false
                    } else {
                        current.heldLeftButton
                    },
                    lastAction = "Click ${buttonLabel(buttonMask)}",
                )
            }
        }
    }

    fun setLeftButtonHeld(held: Boolean) {
        enqueueServiceCall("Left button") { service ->
            service.button(HidDescriptors.BUTTON_LEFT, held)
            updateUhid(service) { current ->
                current.copy(
                    heldLeftButton = held,
                    uhidError = null,
                    lastAction = if (held) "Left button held" else "Left button released",
                )
            }
        }
    }

    fun scroll(vertical: Int, horizontal: Int) {
        enqueueServiceCall("Scroll") { service ->
            service.scroll(vertical, horizontal)
            updateUhid(service) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Scroll (v=$vertical, h=$horizontal)",
                )
            }
        }
    }

    fun tapKey(usageCode: Int, shift: Boolean = false) {
        enqueueServiceCall("Tap key") { service ->
            sendKeyStroke(service, usageCode, shift)
            updateUhid(service) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = keyLabel(usageCode, shift),
                )
            }
        }
    }

    fun typeText(text: String) {
        val startGeneration = cancelGeneration.get()
        val strokes = AsciiHidMapper.mapText(text)
        enqueueServiceCall("Type text") { service ->
            if (strokes.isEmpty()) {
                updateUhid(service) { it.copy(lastAction = "No mappable ASCII characters") }
                return@enqueueServiceCall
            }
            for (index in strokes.indices) {
                if (isCancelled(service, startGeneration)) {
                    updateUhid(service) { it.copy(lastAction = "Typing cancelled") }
                    return@enqueueServiceCall
                }
                val stroke = strokes[index]
                sendKeyStroke(service, stroke.usageCode, stroke.shift)
                if (index < strokes.lastIndex && !sleepQuietly(TYPE_CHAR_DELAY_MS)) {
                    updateUhid(service) { it.copy(lastAction = "Typing cancelled") }
                    return@enqueueServiceCall
                }
            }
            updateUhid(service) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Typed ${strokes.size} key(s)",
                )
            }
        }
    }

    fun releaseAll() {
        cancelGeneration.incrementAndGet()
        enqueueServiceCall("Release all") { service ->
            service.releaseAll()
            var probeError: String? = null
            val ready = try {
                service.isUhidReady()
            } catch (e: RemoteException) {
                probeError = errorMessage(e)
                false
            } catch (e: RuntimeException) {
                probeError = errorMessage(e)
                false
            }
            updateUhid(service) { current ->
                current.copy(
                    heldLeftButton = false,
                    uhidReady = ready,
                    uhidError = when {
                        probeError != null -> probeError
                        ready -> null
                        current.uhidError != null -> current.uhidError
                        current.uhidReady -> "UHID devices destroyed after release error"
                        else -> null
                    },
                    lastAction = when {
                        probeError != null -> "Released inputs; UHID check failed: $probeError"
                        !ready && current.uhidReady -> "Release failed; UHID devices destroyed"
                        else -> "Released all inputs"
                    },
                )
            }
        }
    }

    private fun enqueueServiceCall(actionName: String, block: (IFarraService) -> Unit) {
        submit {
            val service = synchronized(stateLock) {
                if (isReleased.get()) return@submit
                val current = activeService.get() ?: return@submit
                if (!serviceActiveCheck.get()()) return@submit
                current
            }
            try {
                block(service)
            } catch (e: DeadObjectException) {
                handleIpcFailure(service, actionName, e, binderDead = true)
            } catch (e: RemoteException) {
                handleIpcFailure(service, actionName, e, binderDead = false)
            } catch (e: RuntimeException) {
                handleIpcFailure(service, actionName, e, binderDead = false)
            }
        }
    }

    private fun handleIpcFailure(
        service: IFarraService,
        actionName: String,
        error: Throwable,
        binderDead: Boolean,
    ) {
        val message = errorMessage(error)
        val stillReady = if (binderDead) {
            false
        } else {
            runCatching { service.isUhidReady() }.getOrDefault(false)
        }
        updateUhid(service) { current ->
            current.copy(
                uhidReady = stillReady,
                uhidError = message,
                heldLeftButton = if (!stillReady) false else current.heldLeftButton,
                lastAction = "$actionName failed: $message",
            )
        }
    }

    private fun sendKeyStroke(service: IFarraService, usageCode: Int, shift: Boolean) {
        if (shift) {
            service.key(HidDescriptors.KEY_LEFT_SHIFT, true)
        }
        try {
            service.key(usageCode, true)
            service.key(usageCode, false)
        } finally {
            if (shift) {
                service.key(HidDescriptors.KEY_LEFT_SHIFT, false)
            }
        }
    }

    private fun cleanupService(service: IFarraService?) {
        if (service == null) return
        runCatching { service.releaseAll() }
        runCatching { service.destroyUhidDevices() }
    }

    private fun isCurrentService(service: IFarraService, isServiceActive: () -> Boolean): Boolean =
        synchronized(stateLock) {
            !isReleased.get() && activeService.get() === service && isServiceActive()
        }

    private fun clearIfCurrentService(service: IFarraService, isServiceActive: () -> Boolean): Boolean =
        synchronized(stateLock) {
            if (!isReleased.get() && activeService.get() === service && isServiceActive()) {
                activeService.set(null)
                serviceActiveCheck.set { false }
                true
            } else {
                false
            }
        }

    private fun isCancelled(service: IFarraService, startGeneration: Long): Boolean =
        synchronized(stateLock) {
            isReleased.get() ||
                activeService.get() !== service ||
                !serviceActiveCheck.get()() ||
                cancelGeneration.get() != startGeneration
        }

    private fun sleepQuietly(delayMs: Long): Boolean = try {
        sleeper(delayMs)
        true
    } catch (_: InterruptedException) {
        if (isReleased.get()) {
            Thread.currentThread().interrupt()
        }
        false
    }

    private fun updateUhid(service: IFarraService, transform: (UhidUiState) -> UhidUiState) {
        synchronized(stateLock) {
            if (isReleased.get() || activeService.get() !== service || !serviceActiveCheck.get()()) {
                return
            }
            mutableState.update { current ->
                if (current is ShizukuState.Connected) {
                    current.copy(uhid = transform(current.uhid))
                } else {
                    current
                }
            }
        }
    }

    private fun errorMessage(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName

    private fun buttonLabel(buttonMask: Int): String = when (buttonMask) {
        HidDescriptors.BUTTON_LEFT -> "Left"
        HidDescriptors.BUTTON_RIGHT -> "Right"
        HidDescriptors.BUTTON_MIDDLE -> "Middle"
        else -> "0x${buttonMask.toString(16)}"
    }

    private fun keyLabel(usageCode: Int, shift: Boolean): String {
        val base = when (usageCode) {
            HidDescriptors.KEY_A -> "A"
            HidDescriptors.KEY_ENTER -> "Enter"
            HidDescriptors.KEY_BACKSPACE -> "Backspace"
            HidDescriptors.KEY_SPACE -> "Space"
            HidDescriptors.KEY_TAB -> "Tab"
            HidDescriptors.KEY_ESCAPE -> "Escape"
            else -> "0x${usageCode.toString(16)}"
        }
        return if (shift) "Key Shift+$base" else "Key $base"
    }

    private companion object {
        const val CLICK_HOLD_DELAY_MS = 25L
        const val TYPE_CHAR_DELAY_MS = 10L
        const val SWEEP_STEP_DELAY_MS = 80L
        val SWEEP_STEPS = listOf(
            120 to 0,
            0 to 120,
            -120 to 0,
            0 to -120,
        )
    }
}
