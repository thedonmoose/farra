package com.thedonmoose.farra.shizuku

import android.os.DeadObjectException
import android.os.RemoteException
import com.thedonmoose.farra.uhid.AsciiHidMapper
import com.thedonmoose.farra.uhid.CapsLockListener
import com.thedonmoose.farra.uhid.HidBackend
import com.thedonmoose.farra.uhid.HidDescriptors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

internal data class BackendIdentity(
    val uid: Int,
    val pid: Int,
    val shizukuVersion: Int? = null,
)

internal class UhidCommandBridge(
    private val mutableState: MutableStateFlow<BackendUiState>,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "farra-uhid-ipc").apply { isDaemon = true }
    },
    private val sleeper: (Long) -> Unit = Thread::sleep,
    private val stateLock: Any = Any(),
) {
    private val mutableCapsLockOn = MutableStateFlow(false)
    val capsLockOn: StateFlow<Boolean> = mutableCapsLockOn.asStateFlow()

    private val activeBackend = AtomicReference<HidBackend?>(null)
    private val backendActiveCheck = AtomicReference<() -> Boolean>({ true })
    private val cancelGeneration = AtomicLong(0)
    private val attachGeneration = AtomicLong(0)
    private var activeCapsListener: CapsLockListener? = null
    private val isReleased = AtomicBoolean(false)
    private val detachCallbacks = mutableListOf<() -> Unit>()
    private var detachCompleted = false

    private val motionLock = Any()
    private var pendingMoveDx = 0
    private var pendingMoveDy = 0
    private var pendingScrollV = 0
    private var pendingScrollH = 0
    private var motionDrainScheduled = false

    private var leftHoldSources = 0
    private var otherHeldButtonsMask = 0

    fun submit(block: () -> Unit) {
        if (isReleased.get()) return
        try {
            executor.execute(block)
        } catch (_: RejectedExecutionException) {
        }
    }

    fun attachReady(
        backend: HidBackend,
        backendKind: ActiveBackend,
        identity: BackendIdentity,
        isBackendActive: () -> Boolean = { true },
    ) {
        synchronized(stateLock) {
            if (isReleased.get()) return
            clearPendingMotion()
            clearButtonHoldsLocked()
            val previousBackend = activeBackend.getAndSet(backend)
            backendActiveCheck.set(isBackendActive)
            cancelGeneration.incrementAndGet()
            mutableCapsLockOn.value = false
            mutableState.update { current ->
                current.copy(
                    fallbackDiagnostic = null,
                    connection = ConnectionState.Connected(
                        backend = backendKind,
                        uid = identity.uid,
                        pid = identity.pid,
                        shizukuVersion = identity.shizukuVersion,
                        uhid = UhidUiState(
                            uhidReady = true,
                            uhidError = null,
                            heldButtonsMask = 0,
                            lastAction = readyMessage(backendKind),
                        ),
                    ),
                )
            }
            val generation = attachGeneration.incrementAndGet()
            val listener = capsListenerFor(backend, generation)
            activeCapsListener = listener
            submit {
                clearReplacedBackendListener(previousBackend, backend)
                registerCapsLockListener(backend, generation, listener)
            }
        }
    }

    fun onConnected(
        backend: HidBackend,
        backendKind: ActiveBackend,
        resolveIdentity: () -> BackendIdentity,
        isBackendActive: () -> Boolean = { true },
        onConnectionFailed: (String) -> Unit,
    ) {
        synchronized(stateLock) {
            if (isReleased.get()) return
            clearPendingMotion()
            clearButtonHoldsLocked()
            val previousBackend = activeBackend.getAndSet(backend)
            backendActiveCheck.set(isBackendActive)
            cancelGeneration.incrementAndGet()
            mutableCapsLockOn.value = false
            val generation = attachGeneration.incrementAndGet()
            val listener = capsListenerFor(backend, generation)
            activeCapsListener = listener
            submit {
                clearReplacedBackendListener(previousBackend, backend)
                if (!isCurrentBackend(backend, isBackendActive)) return@submit

                val identity: BackendIdentity
                try {
                    identity = resolveIdentity()
                } catch (e: RemoteException) {
                    if (clearIfCurrentBackend(backend, isBackendActive)) {
                        onConnectionFailed(e.message ?: "AIDL call failed")
                    }
                    return@submit
                } catch (e: RuntimeException) {
                    if (clearIfCurrentBackend(backend, isBackendActive)) {
                        onConnectionFailed(e.message ?: "Backend initialization failed")
                    }
                    return@submit
                }

                if (!isCurrentBackend(backend, isBackendActive)) return@submit

                if (!registerCapsLockListener(backend, generation, listener)) return@submit

                val uhidState = try {
                    val error = backend.ensureDevices()
                    val ready = backend.isReady()
                    UhidUiState(
                        uhidReady = ready,
                        uhidError = error,
                        heldButtonsMask = 0,
                        lastAction = if (error == null && ready) {
                            readyMessage(backendKind)
                        } else {
                            error ?: inactiveMessage(backendKind)
                        },
                    )
                } catch (e: RemoteException) {
                    val message = errorMessage(e)
                    UhidUiState(
                        uhidReady = false,
                        uhidError = message,
                        heldButtonsMask = 0,
                        lastAction = "HID init failed: $message",
                    )
                } catch (e: RuntimeException) {
                    val message = errorMessage(e)
                    UhidUiState(
                        uhidReady = false,
                        uhidError = message,
                        heldButtonsMask = 0,
                        lastAction = "HID init failed: $message",
                    )
                }

                synchronized(stateLock) {
                    if (isReleased.get() || activeBackend.get() !== backend || !isBackendActive()) {
                        return@submit
                    }
                    mutableState.update { current ->
                        current.copy(
                            connection = ConnectionState.Connected(
                                backend = backendKind,
                                uid = identity.uid,
                                pid = identity.pid,
                                shizukuVersion = identity.shizukuVersion,
                                uhid = uhidState,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun detach(onDetached: () -> Unit = {}) {
        synchronized(stateLock) {
            cancelGeneration.incrementAndGet()
            clearPendingMotion()
            clearButtonHoldsLocked()
            backendActiveCheck.set { false }
            mutableCapsLockOn.value = false
            attachGeneration.incrementAndGet()
            activeCapsListener = null
            val backend = activeBackend.getAndSet(null)
            submit {
                val reattached = synchronized(stateLock) {
                    !isReleased.get() && activeBackend.get() === backend
                }
                if (backend != null) {
                    if (reattached) {
                        runCatching { backend.releaseAll() }
                    } else {
                        cleanupBackend(backend)
                    }
                }
                onDetached()
            }
        }
    }

    fun release(onDetached: () -> Unit = {}) {
        val alreadyReleased: Boolean
        val backend = synchronized(stateLock) {
            alreadyReleased = !isReleased.compareAndSet(false, true)
            if (alreadyReleased) {
                null
            } else {
                cancelGeneration.incrementAndGet()
                clearPendingMotion()
                clearButtonHoldsLocked()
                backendActiveCheck.set { false }
                mutableCapsLockOn.value = false
                attachGeneration.incrementAndGet()
                activeCapsListener = null
                activeBackend.getAndSet(null)
            }
        }
        val runNow = synchronized(stateLock) {
            if (detachCompleted) {
                true
            } else {
                detachCallbacks.add(onDetached)
                false
            }
        }
        if (runNow) onDetached()
        if (alreadyReleased) return
        try {
            executor.execute {
                cleanupBackend(backend)
                completeDetach()
            }
        } catch (_: RejectedExecutionException) {
            completeDetach()
        } finally {
            executor.shutdown()
        }
    }

    private fun completeDetach() {
        val callbacks = synchronized(stateLock) {
            detachCompleted = true
            detachCallbacks.toList().also { detachCallbacks.clear() }
        }
        callbacks.forEach { it() }
    }

    fun ensureUhidDevices() {
        enqueueBackendCall("Create HID", drainMotion = false) { backend ->
            val error = backend.ensureDevices()
            val ready = backend.isReady()
            updateUhid(backend) { current ->
                current.copy(
                    uhidReady = ready,
                    uhidError = error,
                    lastAction = if (error == null && ready) {
                        "HID devices ready"
                    } else {
                        error ?: "HID devices inactive"
                    },
                )
            }
        }
    }

    fun destroyUhidDevices() {
        cancelGeneration.incrementAndGet()
        clearPendingMotion()
        enqueueBackendCall("Destroy HID", drainMotion = false) { backend ->
            clearPendingMotion()
            synchronized(stateLock) {
                clearButtonHoldsLocked()
            }
            backend.destroyDevices()
            updateUhid(backend) { current ->
                current.copy(
                    uhidReady = false,
                    uhidError = null,
                    heldButtonsMask = 0,
                    lastAction = "HID devices destroyed",
                )
            }
        }
    }

    fun dispatchTouchpadMove(dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        scheduleMotionDrain {
            pendingMoveDx = addSaturating(pendingMoveDx, dx)
            pendingMoveDy = addSaturating(pendingMoveDy, dy)
        }
    }

    fun dispatchTouchpadScroll(vertical: Int, horizontal: Int) {
        if (vertical == 0 && horizontal == 0) return
        scheduleMotionDrain {
            pendingScrollV = addSaturating(pendingScrollV, vertical)
            pendingScrollH = addSaturating(pendingScrollH, horizontal)
        }
    }

    fun moveCursor(dx: Int, dy: Int) {
        enqueueBackendCall("Move cursor") { backend ->
            backend.move(dx, dy)
            updateUhid(backend) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Move ($dx, $dy)",
                )
            }
        }
    }

    fun sweepCursor() {
        val startGeneration = cancelGeneration.get()
        enqueueBackendCall("Sweep cursor") { backend ->
            for (index in SWEEP_STEPS.indices) {
                if (isCancelled(backend, startGeneration)) {
                    updateUhid(backend) { it.copy(lastAction = "Sweep cancelled") }
                    return@enqueueBackendCall
                }
                val (dx, dy) = SWEEP_STEPS[index]
                backend.move(dx, dy)
                if (index < SWEEP_STEPS.lastIndex && !sleepQuietly(SWEEP_STEP_DELAY_MS)) {
                    updateUhid(backend) { it.copy(lastAction = "Sweep cancelled") }
                    return@enqueueBackendCall
                }
            }
            updateUhid(backend) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Cursor sweep complete",
                )
            }
        }
    }

    fun clickButton(buttonMask: Int) {
        val masked = buttonMask and HidDescriptors.BUTTON_MASK_ALL
        if (masked == 0) return
        enqueueBackendCall("Click button") { backend ->
            performMomentaryClick(backend, masked, CLICK_HOLD_DELAY_MS)
            updateUhid(backend) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Click ${buttonLabel(masked)}",
                )
            }
        }
    }

    fun tapClick(buttonMask: Int) {
        val masked = buttonMask and HidDescriptors.BUTTON_MASK_ALL
        if (masked == 0) return
        enqueueBackendCall("Tap click") { backend ->
            val heldMask = synchronized(stateLock) { computeHeldMask(leftHoldSources, otherHeldButtonsMask) }
            val unheld = masked and heldMask.inv()
            if (unheld != 0) {
                performMomentaryClick(backend, unheld, holdMillis = 0L)
            }
        }
    }

    private fun performMomentaryClick(
        backend: HidBackend,
        masked: Int,
        holdMillis: Long,
    ) {
        val startGeneration = cancelGeneration.get()
        if (!isCurrentBackend(backend, backendActiveCheck.get())) {
            return
        }
        backend.button(masked, true)
        try {
            if (holdMillis > 0L) {
                sleepQuietly(holdMillis)
            }
        } finally {
            backend.button(masked, false)
            val repressMask = synchronized(stateLock) {
                if (isReleased.get() ||
                    activeBackend.get() !== backend ||
                    !backendActiveCheck.get()() ||
                    cancelGeneration.get() != startGeneration
                ) {
                    0
                } else {
                    computeHeldMask(leftHoldSources, otherHeldButtonsMask) and masked
                }
            }
            if (repressMask != 0) {
                backend.button(repressMask, true)
            }
        }
    }

    fun setButtonHeld(buttonMask: Int, down: Boolean) {
        val masked = buttonMask and HidDescriptors.BUTTON_MASK_ALL
        if (masked == 0) return
        enqueueBackendCall("Button ${buttonLabel(masked)}") { backend ->
            applyButtonHoldUpdate(
                backend = backend,
                actionName = null,
                nextLeftSources = { current ->
                    if ((masked and HidDescriptors.BUTTON_LEFT) != 0) {
                        updateSourceBit(current, LEFT_SOURCE_BUTTON, down)
                    } else {
                        current
                    }
                },
                nextOtherMask = { current ->
                    val nonLeftMask = masked and HidDescriptors.BUTTON_LEFT.inv()
                    if (nonLeftMask == 0) {
                        current
                    } else if (down) {
                        current or nonLeftMask
                    } else {
                        current and nonLeftMask.inv()
                    }
                },
            )
        }
    }

    fun setTouchpadDragHeld(held: Boolean) {
        enqueueBackendCall("Touchpad drag") { backend ->
            applyButtonHoldUpdate(
                backend = backend,
                actionName = null,
                nextLeftSources = { current -> updateSourceBit(current, LEFT_SOURCE_DRAG, held) },
            )
        }
    }

    fun setLeftButtonHeld(held: Boolean) {
        enqueueBackendCall("Left button") { backend ->
            applyButtonHoldUpdate(
                backend = backend,
                actionName = if (held) "Left button held" else "Left button released",
                nextLeftSources = { current -> updateSourceBit(current, LEFT_SOURCE_DEBUG, held) },
            )
        }
    }

    fun scroll(vertical: Int, horizontal: Int) {
        enqueueBackendCall("Scroll") { backend ->
            backend.scroll(vertical, horizontal)
            updateUhid(backend) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Scroll (v=$vertical, h=$horizontal)",
                )
            }
        }
    }

    fun dispatchKey(usageCode: Int, down: Boolean) {
        enqueueBackendCall("Key", drainMotion = true) { backend ->
            backend.key(usageCode, down)
        }
    }

    fun tapKey(usageCode: Int, shift: Boolean = false) {
        enqueueBackendCall("Tap key") { backend ->
            sendKeyStroke(backend, usageCode, shift)
            updateUhid(backend) { current ->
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
        enqueueBackendCall("Type text") { backend ->
            if (strokes.isEmpty()) {
                updateUhid(backend) { it.copy(lastAction = "No mappable ASCII characters") }
                return@enqueueBackendCall
            }
            for (index in strokes.indices) {
                if (isCancelled(backend, startGeneration)) {
                    updateUhid(backend) { it.copy(lastAction = "Typing cancelled") }
                    return@enqueueBackendCall
                }
                val stroke = strokes[index]
                sendKeyStroke(backend, stroke.usageCode, stroke.shift)
                if (index < strokes.lastIndex && !sleepQuietly(TYPE_CHAR_DELAY_MS)) {
                    updateUhid(backend) { it.copy(lastAction = "Typing cancelled") }
                    return@enqueueBackendCall
                }
            }
            updateUhid(backend) { current ->
                current.copy(
                    uhidError = null,
                    lastAction = "Typed ${strokes.size} key(s)",
                )
            }
        }
    }

    fun releaseAll() {
        cancelGeneration.incrementAndGet()
        clearPendingMotion()
        enqueueBackendCall("Release all", drainMotion = false) { backend ->
            clearPendingMotion()
            synchronized(stateLock) {
                clearButtonHoldsLocked()
            }
            backend.releaseAll()
            var probeError: String? = null
            val ready = try {
                backend.isReady()
            } catch (e: RemoteException) {
                probeError = errorMessage(e)
                false
            } catch (e: RuntimeException) {
                probeError = errorMessage(e)
                false
            }
            updateUhid(backend) { current ->
                current.copy(
                    heldButtonsMask = 0,
                    uhidReady = ready,
                    uhidError = when {
                        probeError != null -> probeError
                        ready -> null
                        current.uhidError != null -> current.uhidError
                        current.uhidReady -> "HID devices destroyed after release error"
                        else -> null
                    },
                    lastAction = when {
                        probeError != null -> "Released inputs; HID check failed: $probeError"
                        !ready && current.uhidReady -> "Release failed; HID devices destroyed"
                        else -> "Released all inputs"
                    },
                )
            }
        }
    }

    private fun scheduleMotionDrain(update: () -> Unit) {
        val shouldSchedule = synchronized(motionLock) {
            if (isReleased.get() || activeBackend.get() == null) return
            update()
            val hasPending = pendingMoveDx != 0 ||
                pendingMoveDy != 0 ||
                pendingScrollV != 0 ||
                pendingScrollH != 0
            if (!motionDrainScheduled && hasPending) {
                motionDrainScheduled = true
                true
            } else {
                false
            }
        }
        if (shouldSchedule) {
            enqueueBackendCall("Touchpad motion", drainMotion = false) { backend ->
                drainPendingMotion(backend)
            }
        }
    }

    private fun drainPendingMotion(backend: HidBackend) {
        val pending = takePendingMotion()
        if (pending.moveDx != 0 || pending.moveDy != 0) {
            backend.move(pending.moveDx, pending.moveDy)
        }
        if (pending.scrollV != 0 || pending.scrollH != 0) {
            backend.scroll(pending.scrollV, pending.scrollH)
        }
    }

    private fun takePendingMotion(): PendingMotion = synchronized(motionLock) {
        motionDrainScheduled = false
        val snapshot = PendingMotion(
            moveDx = pendingMoveDx,
            moveDy = pendingMoveDy,
            scrollV = pendingScrollV,
            scrollH = pendingScrollH,
        )
        pendingMoveDx = 0
        pendingMoveDy = 0
        pendingScrollV = 0
        pendingScrollH = 0
        snapshot
    }

    private fun clearPendingMotion() {
        synchronized(motionLock) {
            pendingMoveDx = 0
            pendingMoveDy = 0
            pendingScrollV = 0
            pendingScrollH = 0
            motionDrainScheduled = false
        }
    }

    private fun applyButtonHoldUpdate(
        backend: HidBackend,
        actionName: String?,
        nextLeftSources: (Int) -> Int = { it },
        nextOtherMask: (Int) -> Int = { it },
    ) {
        val plan = synchronized(stateLock) {
            if (isReleased.get() || activeBackend.get() !== backend || !backendActiveCheck.get()()) {
                return
            }
            val targetLeft = nextLeftSources(leftHoldSources)
            val targetOther = nextOtherMask(otherHeldButtonsMask)
            val prevMask = computeHeldMask(leftHoldSources, otherHeldButtonsMask)
            val nextMask = computeHeldMask(targetLeft, targetOther)
            ButtonHoldPlan(prevMask, nextMask, targetLeft, targetOther)
        }
        val toPress = plan.nextMask and plan.prevMask.inv()
        val toRelease = plan.prevMask and plan.nextMask.inv()
        if (toPress != 0) {
            backend.button(toPress, true)
        }
        if (toRelease != 0) {
            backend.button(toRelease, false)
        }
        synchronized(stateLock) {
            if (isReleased.get() || activeBackend.get() !== backend || !backendActiveCheck.get()()) {
                return
            }
            leftHoldSources = plan.targetLeft
            otherHeldButtonsMask = plan.targetOther
            if (plan.prevMask != plan.nextMask || actionName != null) {
                mutableState.update { current ->
                    val conn = current.connection
                    if (conn is ConnectionState.Connected) {
                        current.copy(
                            connection = conn.copy(
                                uhid = conn.uhid.copy(
                                    heldButtonsMask = plan.nextMask,
                                    uhidError = null,
                                    lastAction = actionName ?: conn.uhid.lastAction,
                                ),
                            ),
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    private fun clearButtonHoldsLocked() {
        leftHoldSources = 0
        otherHeldButtonsMask = 0
    }

    private fun enqueueBackendCall(
        actionName: String,
        drainMotion: Boolean = true,
        block: (HidBackend) -> Unit,
    ) {
        submit {
            val backend = synchronized(stateLock) {
                if (isReleased.get()) return@submit
                val current = activeBackend.get() ?: return@submit
                if (!backendActiveCheck.get()()) return@submit
                current
            }
            try {
                if (drainMotion) {
                    drainPendingMotion(backend)
                }
                block(backend)
            } catch (e: DeadObjectException) {
                handleIpcFailure(backend, actionName, e, binderDead = true)
            } catch (e: RemoteException) {
                handleIpcFailure(backend, actionName, e, binderDead = false)
            } catch (e: RuntimeException) {
                handleIpcFailure(backend, actionName, e, binderDead = false)
            }
        }
    }

    private fun handleIpcFailure(
        backend: HidBackend,
        actionName: String,
        error: Throwable,
        binderDead: Boolean,
    ) {
        val message = errorMessage(error)
        val stillReady = if (binderDead) {
            false
        } else {
            val readyBeforeRelease = runCatching { backend.isReady() }.getOrDefault(false)
            if (readyBeforeRelease) {
                runCatching {
                    backend.releaseAll()
                    backend.isReady()
                }.getOrDefault(false)
            } else {
                false
            }
        }
        clearPendingMotion()
        synchronized(stateLock) {
            if (isReleased.get() || activeBackend.get() !== backend || !backendActiveCheck.get()()) {
                return
            }
            clearButtonHoldsLocked()
            mutableState.update { current ->
                val conn = current.connection
                if (conn is ConnectionState.Connected) {
                    current.copy(
                        connection = conn.copy(
                            uhid = conn.uhid.copy(
                                uhidReady = stillReady,
                                uhidError = message,
                                heldButtonsMask = 0,
                                lastAction = "$actionName failed: $message",
                            ),
                        ),
                    )
                } else {
                    current
                }
            }
        }
    }

    private fun sendKeyStroke(backend: HidBackend, usageCode: Int, shift: Boolean) {
        if (shift) {
            backend.key(HidDescriptors.KEY_LEFT_SHIFT, true)
        }
        try {
            backend.key(usageCode, true)
            backend.key(usageCode, false)
        } finally {
            if (shift) {
                backend.key(HidDescriptors.KEY_LEFT_SHIFT, false)
            }
        }
    }

    private fun registerCapsLockListener(
        backend: HidBackend,
        generation: Long,
        listener: CapsLockListener,
    ): Boolean {
        if (!isCurrentAttachment(backend, generation, listener)) return false
        runCatching { backend.setCapsLockListener(listener) }
        if (!isCurrentAttachment(backend, generation, listener)) {
            val shouldClear = synchronized(stateLock) {
                isReleased.get() ||
                    activeBackend.get() !== backend ||
                    activeCapsListener == null ||
                    !backendActiveCheck.get()()
            }
            if (shouldClear) {
                runCatching { backend.setCapsLockListener(null) }
            }
            return false
        }
        return true
    }

    private fun isCurrentAttachment(
        backend: HidBackend,
        generation: Long,
        listener: CapsLockListener,
    ): Boolean = synchronized(stateLock) {
        !isReleased.get() &&
            activeBackend.get() === backend &&
            attachGeneration.get() == generation &&
            activeCapsListener === listener &&
            backendActiveCheck.get()()
    }

    private fun capsListenerFor(backend: HidBackend, generation: Long): CapsLockListener = { on ->
        synchronized(stateLock) {
            if (!isReleased.get() &&
                activeBackend.get() === backend &&
                attachGeneration.get() == generation
            ) {
                mutableCapsLockOn.value = on
            }
        }
    }

    private fun clearReplacedBackendListener(previousBackend: HidBackend?, nextBackend: HidBackend) {
        if (previousBackend == null || previousBackend === nextBackend) return
        val stillReplaced = synchronized(stateLock) {
            isReleased.get() || activeBackend.get() !== previousBackend
        }
        if (stillReplaced) {
            runCatching { previousBackend.setCapsLockListener(null) }
        }
    }

    private fun cleanupBackend(backend: HidBackend?) {
        if (backend == null) return
        runCatching { backend.setCapsLockListener(null) }
        runCatching { backend.releaseAll() }
        runCatching { backend.destroyDevices() }
    }

    private fun isCurrentBackend(backend: HidBackend, isBackendActive: () -> Boolean): Boolean =
        synchronized(stateLock) {
            !isReleased.get() && activeBackend.get() === backend && isBackendActive()
        }

    private fun clearIfCurrentBackend(backend: HidBackend, isBackendActive: () -> Boolean): Boolean {
        val cleared = synchronized(stateLock) {
            if (!isReleased.get() && activeBackend.get() === backend && isBackendActive()) {
                clearPendingMotion()
                clearButtonHoldsLocked()
                activeBackend.set(null)
                attachGeneration.incrementAndGet()
                activeCapsListener = null
                backendActiveCheck.set { false }
                mutableCapsLockOn.value = false
                true
            } else {
                false
            }
        }
        if (cleared) {
            runCatching { backend.setCapsLockListener(null) }
        }
        return cleared
    }

    private fun isCancelled(backend: HidBackend, startGeneration: Long): Boolean =
        synchronized(stateLock) {
            isReleased.get() ||
                activeBackend.get() !== backend ||
                !backendActiveCheck.get()() ||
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

    private fun updateUhid(backend: HidBackend, transform: (UhidUiState) -> UhidUiState) {
        synchronized(stateLock) {
            if (isReleased.get() || activeBackend.get() !== backend || !backendActiveCheck.get()()) {
                return
            }
            mutableState.update { current ->
                val conn = current.connection
                if (conn is ConnectionState.Connected) {
                    current.copy(connection = conn.copy(uhid = transform(conn.uhid)))
                } else {
                    current
                }
            }
        }
    }

    private fun readyMessage(kind: ActiveBackend): String = when (kind) {
        ActiveBackend.DIRECT_UINPUT -> "uinput devices ready"
        ActiveBackend.SHIZUKU -> "UHID devices ready"
    }

    private fun inactiveMessage(kind: ActiveBackend): String = when (kind) {
        ActiveBackend.DIRECT_UINPUT -> "uinput devices inactive"
        ActiveBackend.SHIZUKU -> "UHID devices inactive"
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

    private fun updateSourceBit(sources: Int, bit: Int, enabled: Boolean): Int =
        if (enabled) sources or bit else sources and bit.inv()

    private fun computeHeldMask(leftSources: Int, otherMask: Int): Int {
        val leftBit = if (leftSources != 0) HidDescriptors.BUTTON_LEFT else 0
        return leftBit or (otherMask and HidDescriptors.BUTTON_LEFT.inv())
    }

    private fun addSaturating(current: Int, delta: Int): Int =
        (current.toLong() + delta.toLong()).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()

    private data class PendingMotion(
        val moveDx: Int,
        val moveDy: Int,
        val scrollV: Int,
        val scrollH: Int,
    )

    private data class ButtonHoldPlan(
        val prevMask: Int,
        val nextMask: Int,
        val targetLeft: Int,
        val targetOther: Int,
    )

    private companion object {
        const val LEFT_SOURCE_BUTTON = 1 shl 0
        const val LEFT_SOURCE_DRAG = 1 shl 1
        const val LEFT_SOURCE_DEBUG = 1 shl 2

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
