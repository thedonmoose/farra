package com.thedonmoose.farra.shizuku

import android.content.Context
import android.system.Os
import com.thedonmoose.farra.uhid.HidBackend
import com.thedonmoose.farra.uinput.UinputManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

class HidBackendController internal constructor(
    private val directBackendFactory: () -> HidBackend,
    private val identityProvider: () -> BackendIdentity,
    private val mutableState: MutableStateFlow<BackendUiState>,
    private val stateLock: Any,
    internal val uhidBridge: UhidCommandBridge,
    private val shizukuFactory: (MutableStateFlow<BackendUiState>, UhidCommandBridge, Any) -> ShizukuGateway,
) {
    internal constructor(
        context: Context,
        directBackendFactory: () -> HidBackend = { UinputManager() },
        identityProvider: () -> BackendIdentity = {
            BackendIdentity(uid = Os.getuid(), pid = Os.getpid())
        },
        stateLock: Any = Any(),
        mutableState: MutableStateFlow<BackendUiState> = MutableStateFlow(BackendUiState()),
        uhidBridge: UhidCommandBridge = UhidCommandBridge(mutableState, stateLock = stateLock),
        shizukuFactory: (MutableStateFlow<BackendUiState>, UhidCommandBridge, Any) -> ShizukuGateway =
            { stateFlow, bridge, lock ->
                ShizukuServiceController(context, stateFlow, bridge, lock)
            },
    ) : this(
        directBackendFactory = directBackendFactory,
        identityProvider = identityProvider,
        mutableState = mutableState,
        stateLock = stateLock,
        uhidBridge = uhidBridge,
        shizukuFactory = shizukuFactory,
    )

    val state: StateFlow<BackendUiState> = mutableState.asStateFlow()

    val capsLockOn: StateFlow<Boolean> = uhidBridge.capsLockOn

    private val shizukuOpLock = Any()
    private val shizuku: ShizukuGateway = shizukuFactory(mutableState, uhidBridge, stateLock)
    private val isStarted = AtomicBoolean(false)
    private var modeGeneration: Long = 0L
    private var currentMode: BackendMode = BackendMode.AUTO
    private var activeDirectBackend: HidBackend? = null
    private var shizukuStarted: Boolean = false

    fun start(initialMode: BackendMode = BackendMode.AUTO) {
        synchronized(shizukuOpLock) {
            val action = synchronized(stateLock) {
                if (!isStarted.compareAndSet(false, true)) return
                activateModeLocked(initialMode)
            }
            action?.invoke()
        }
    }

    fun setBackendMode(mode: BackendMode) {
        synchronized(shizukuOpLock) {
            val action = synchronized(stateLock) {
                if (!isStarted.get() || mode == currentMode) return
                activateModeLocked(mode)
            }
            action?.invoke()
        }
    }

    fun refresh(onChecked: () -> Unit = {}) {
        synchronized(shizukuOpLock) {
            val action: (() -> Unit)? = synchronized(stateLock) {
                if (!isStarted.get()) return
                when (currentMode) {
                    BackendMode.DIRECT_UINPUT -> {
                        val gen = ++modeGeneration
                        teardownDirectLocked()
                        mutableState.update {
                            it.copy(
                                fallbackDiagnostic = null,
                                connection = ConnectionState.ProbingDirect,
                            )
                        }
                        probeDirect(gen, fallbackToShizuku = false, preferRefreshShizuku = false)
                        null
                    }

                    BackendMode.SHIZUKU -> ({ shizuku.refresh() })

                    BackendMode.AUTO -> {
                        if (shizukuStarted) {
                            val gen = ++modeGeneration
                            probeDirect(gen, fallbackToShizuku = true, preferRefreshShizuku = true)
                        } else {
                            val gen = ++modeGeneration
                            teardownDirectLocked()
                            mutableState.update {
                                it.copy(
                                    fallbackDiagnostic = null,
                                    connection = ConnectionState.ProbingDirect,
                                )
                            }
                            probeDirect(gen, fallbackToShizuku = true, preferRefreshShizuku = false)
                        }
                        null
                    }
                }
            }
            action?.invoke()
            uhidBridge.submit(onChecked)
        }
    }

    fun connect() {
        synchronized(shizukuOpLock) {
            val action: (() -> Unit)? = synchronized(stateLock) {
                if (!isStarted.get()) return
                when (currentMode) {
                    BackendMode.SHIZUKU -> ({ shizuku.connect() })
                    BackendMode.DIRECT_UINPUT -> {
                        val gen = ++modeGeneration
                        teardownDirectLocked()
                        mutableState.update {
                            it.copy(
                                fallbackDiagnostic = null,
                                connection = ConnectionState.ProbingDirect,
                            )
                        }
                        probeDirect(gen, fallbackToShizuku = false, preferRefreshShizuku = false)
                        null
                    }
                    BackendMode.AUTO -> {
                        val conn = mutableState.value.connection
                        if (shizukuStarted && conn is ConnectionState.Disconnected && conn.backend == ActiveBackend.SHIZUKU) {
                            ({ shizuku.connect() })
                        } else {
                            val gen = ++modeGeneration
                            val stopShizuku = teardownAllLocked()
                            mutableState.update {
                                it.copy(
                                    fallbackDiagnostic = null,
                                    connection = ConnectionState.ProbingDirect,
                                )
                            }
                            probeDirect(gen, fallbackToShizuku = true, preferRefreshShizuku = false)
                            if (stopShizuku) ({ shizuku.stop() }) else null
                        }
                    }
                }
            }
            action?.invoke()
        }
    }

    fun disconnect() {
        synchronized(shizukuOpLock) {
            val shouldDisconnectShizuku = synchronized(stateLock) {
                if (!isStarted.get()) return
                if (shizukuStarted) {
                    true
                } else {
                    modeGeneration++
                    teardownDirectLocked()
                    mutableState.update {
                        it.copy(connection = ConnectionState.Disconnected(ActiveBackend.DIRECT_UINPUT))
                    }
                    false
                }
            }
            if (shouldDisconnectShizuku) {
                shizuku.disconnect()
            }
        }
    }

    fun requestPermission() {
        synchronized(shizukuOpLock) {
            val allow = synchronized(stateLock) { isStarted.get() && shizukuStarted }
            if (allow) {
                shizuku.requestPermission()
            }
        }
    }

    fun release(onDetached: () -> Unit = {}) {
        synchronized(shizukuOpLock) {
            val shouldStopShizuku = synchronized(stateLock) {
                isStarted.set(false)
                modeGeneration++
                activeDirectBackend = null
                val wasStarted = shizukuStarted
                shizukuStarted = false
                wasStarted
            }
            if (shouldStopShizuku) {
                shizuku.stop()
            }
        }
        uhidBridge.release(onDetached)
    }

    fun close() = release()

    fun ensureUhidDevices() = uhidBridge.ensureUhidDevices()

    fun destroyUhidDevices() = uhidBridge.destroyUhidDevices()

    fun moveCursor(dx: Int, dy: Int) = uhidBridge.moveCursor(dx, dy)

    fun sweepCursor() = uhidBridge.sweepCursor()

    fun clickButton(buttonMask: Int) = uhidBridge.clickButton(buttonMask)

    fun tapClick(buttonMask: Int) = uhidBridge.tapClick(buttonMask)

    fun setButtonHeld(buttonMask: Int, down: Boolean) = uhidBridge.setButtonHeld(buttonMask, down)

    fun setTouchpadDragHeld(held: Boolean) = uhidBridge.setTouchpadDragHeld(held)

    fun setLeftButtonHeld(held: Boolean) = uhidBridge.setLeftButtonHeld(held)

    fun dispatchTouchpadMove(dx: Int, dy: Int) = uhidBridge.dispatchTouchpadMove(dx, dy)

    fun dispatchTouchpadScroll(vertical: Int, horizontal: Int) =
        uhidBridge.dispatchTouchpadScroll(vertical, horizontal)

    fun scroll(vertical: Int, horizontal: Int) = uhidBridge.scroll(vertical, horizontal)

    fun dispatchKey(usageCode: Int, down: Boolean) = uhidBridge.dispatchKey(usageCode, down)

    fun tapKey(usageCode: Int, shift: Boolean = false) = uhidBridge.tapKey(usageCode, shift)

    fun typeText(text: String) = uhidBridge.typeText(text)

    fun releaseAll() = uhidBridge.releaseAll()

    private fun activateModeLocked(mode: BackendMode): (() -> Unit)? {
        val gen = ++modeGeneration
        currentMode = mode
        val stopPreviousShizuku = teardownAllLocked()

        return when (mode) {
            BackendMode.AUTO -> {
                mutableState.value = BackendUiState(
                    mode = BackendMode.AUTO,
                    fallbackDiagnostic = null,
                    connection = ConnectionState.ProbingDirect,
                )
                probeDirect(gen, fallbackToShizuku = true, preferRefreshShizuku = false)
                if (stopPreviousShizuku) ({ shizuku.stop() }) else null
            }

            BackendMode.DIRECT_UINPUT -> {
                mutableState.value = BackendUiState(
                    mode = BackendMode.DIRECT_UINPUT,
                    fallbackDiagnostic = null,
                    connection = ConnectionState.ProbingDirect,
                )
                probeDirect(gen, fallbackToShizuku = false, preferRefreshShizuku = false)
                if (stopPreviousShizuku) ({ shizuku.stop() }) else null
            }

            BackendMode.SHIZUKU -> {
                mutableState.value = BackendUiState(
                    mode = BackendMode.SHIZUKU,
                    fallbackDiagnostic = null,
                    connection = ConnectionState.WaitingForBinder,
                )
                shizukuStarted = true
                ({
                    if (stopPreviousShizuku) {
                        shizuku.stop()
                    }
                    shizuku.start()
                })
            }
        }
    }

    private fun teardownAllLocked(): Boolean {
        teardownDirectLocked()
        val wasStarted = shizukuStarted
        shizukuStarted = false
        return wasStarted
    }

    private fun teardownDirectLocked() {
        if (activeDirectBackend != null) {
            activeDirectBackend = null
            uhidBridge.detach()
        }
    }

    private fun probeDirect(
        attemptGeneration: Long,
        fallbackToShizuku: Boolean,
        preferRefreshShizuku: Boolean,
    ) {
        uhidBridge.submit {
            val shouldProceed = synchronized(stateLock) {
                isStarted.get() && modeGeneration == attemptGeneration
            }
            if (!shouldProceed) return@submit

            val candidate = directBackendFactory()
            val error: String?
            val ready: Boolean
            val identity: BackendIdentity
            try {
                error = candidate.ensureDevices()
                ready = error == null && candidate.isReady()
                identity = if (error == null && ready) {
                    identityProvider()
                } else {
                    BackendIdentity(0, 0)
                }
            } catch (t: Throwable) {
                runCatching { candidate.destroyDevices() }
                onDirectProbeFailed(
                    attemptGeneration = attemptGeneration,
                    reason = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName,
                    fallbackToShizuku = fallbackToShizuku,
                    preferRefreshShizuku = preferRefreshShizuku,
                )
                return@submit
            }

            if (error != null || !ready) {
                runCatching { candidate.destroyDevices() }
                onDirectProbeFailed(
                    attemptGeneration = attemptGeneration,
                    reason = error ?: "Direct /dev/uinput devices inactive",
                    fallbackToShizuku = fallbackToShizuku,
                    preferRefreshShizuku = preferRefreshShizuku,
                )
                return@submit
            }

            val attached = synchronized(shizukuOpLock) {
                val shouldStopShizuku = synchronized(stateLock) {
                    if (isStarted.get() && modeGeneration == attemptGeneration && shizukuStarted) {
                        shizukuStarted = false
                        true
                    } else {
                        false
                    }
                }
                if (shouldStopShizuku) {
                    shizuku.stop()
                }
                synchronized(stateLock) {
                    if (!isStarted.get() || modeGeneration != attemptGeneration) {
                        false
                    } else {
                        activeDirectBackend = candidate
                        uhidBridge.attachReady(
                            backend = candidate,
                            backendKind = ActiveBackend.DIRECT_UINPUT,
                            identity = identity,
                            isBackendActive = {
                                isStarted.get() &&
                                    modeGeneration == attemptGeneration &&
                                    activeDirectBackend === candidate
                            },
                        )
                        true
                    }
                }
            }
            if (!attached) {
                runCatching { candidate.destroyDevices() }
            }
        }
    }

    private fun onDirectProbeFailed(
        attemptGeneration: Long,
        reason: String,
        fallbackToShizuku: Boolean,
        preferRefreshShizuku: Boolean,
    ) {
        synchronized(shizukuOpLock) {
            val action: (() -> Unit)? = synchronized(stateLock) {
                if (!isStarted.get() || modeGeneration != attemptGeneration) {
                    return@synchronized null
                }
                if (!fallbackToShizuku) {
                    mutableState.update {
                        it.copy(
                            fallbackDiagnostic = null,
                            connection = ConnectionState.DirectError(reason),
                        )
                    }
                    return@synchronized null
                }

                mutableState.update {
                    it.copy(fallbackDiagnostic = reason)
                }
                if (preferRefreshShizuku && shizukuStarted) {
                    ({ shizuku.refresh() })
                } else {
                    shizukuStarted = true
                    ({ shizuku.start() })
                }
            }
            action?.invoke()
        }
    }
}
