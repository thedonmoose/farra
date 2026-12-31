package com.thedonmoose.farra

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.thedonmoose.farra.restore.RestoreSession
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.SettingsRepository
import com.thedonmoose.farra.settings.createSettingsStore
import com.thedonmoose.farra.shizuku.HidBackendController
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal class FarraRuntime private constructor(
    private val application: Application,
    val backend: HidBackendController,
) {
    private val settingsRepository = SettingsRepository(
        storeProvider = { createSettingsStore(application) },
        loadOnInit = false,
    )
    private val settingsExecutor = Executors.newSingleThreadExecutor()
    private val executorLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var released = false
    private var holders = 0
    private val headlessQuit: (() -> Unit) -> Unit = { onFinished -> quit(onFinished) }

    val settings: StateFlow<AppSettings> = settingsRepository.settings
    val settingsLoaded: StateFlow<Boolean> = settingsRepository.loaded

    init {
        settingsExecutor.execute {
            runCatching {
                val initial = settingsRepository.ensureLoaded()
                postToMain { backend.start(initial.backendMode) }
            }.onFailure {
                Log.e(TAG, "Failed to load settings", it)
                postToMain { backend.start(AppSettings().backendMode) }
            }
        }
        RestoreSession.registerFallback(headlessQuit)
    }

    fun update(
        applyBackendMode: Boolean = false,
        transform: (AppSettings) -> AppSettings,
    ) {
        synchronized(executorLock) {
            if (released) return
            settingsExecutor.execute {
                runCatching {
                    val updated = settingsRepository.update(transform)
                    if (applyBackendMode) {
                        postToMain { backend.setBackendMode(updated.backendMode) }
                    }
                }.onFailure {
                    Log.e(TAG, "Failed to update settings", it)
                }
            }
        }
    }

    fun quit(onFinished: () -> Unit) {
        retire(this)
        val finished = AtomicBoolean(false)
        val finishOnce = {
            if (finished.compareAndSet(false, true)) {
                mainHandler.post(onFinished)
            }
        }
        mainHandler.postDelayed(finishOnce, QUIT_TIMEOUT_MS)
        backend.releaseAll()
        backend.release { finishOnce() }
    }

    fun release() {
        backend.releaseAll()
        synchronized(FarraRuntime) {
            holders--
            if (holders > 0) return
            retire(this)
        }
        RestoreSession.unregisterFallback(headlessQuit)
        backend.release()
        synchronized(executorLock) {
            released = true
            settingsExecutor.shutdown()
        }
        mainHandler.removeCallbacksAndMessages(null)
    }

    private fun postToMain(block: () -> Unit) {
        mainHandler.post {
            if (!synchronized(executorLock) { released }) block()
        }
    }

    companion object {
        private const val TAG = "FarraRuntime"
        private const val QUIT_TIMEOUT_MS = 400L
        private val defaultBackendFactory: (Context) -> HidBackendController = { HidBackendController(it) }
        private var shared: FarraRuntime? = null

        var backendFactory: (Context) -> HidBackendController = defaultBackendFactory

        @Synchronized
        fun acquire(application: Application): FarraRuntime {
            val runtime = shared?.takeIf { it.application === application }
                ?: FarraRuntime(application, backendFactory(application)).also { shared = it }
            runtime.holders++
            return runtime
        }

        @Synchronized
        private fun retire(runtime: FarraRuntime) {
            if (shared === runtime) shared = null
        }

        @Synchronized
        fun resetForTest() {
            shared = null
            backendFactory = defaultBackendFactory
        }
    }
}
