package com.thedonmoose.farra.onboarding

import android.content.Context
import com.thedonmoose.farra.FarraRuntime
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendIdentity
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.HidBackendController
import com.thedonmoose.farra.shizuku.ShizukuGateway
import com.thedonmoose.farra.shizuku.UhidUiState
import com.thedonmoose.farra.uhid.HidBackend
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal class FakeDevice(
    var directWorks: Boolean = true,
    var shizukuState: ConnectionState = ConnectionState.NotInstalled,
) {
    @Volatile
    var probeGate: CountDownLatch? = null
    var controllersCreated = 0
    var permissionRequests = 0

    fun install() {
        FarraRuntime.backendFactory = ::controller
    }

    private fun controller(context: Context): HidBackendController {
        controllersCreated++
        return HidBackendController(
            context = context,
            directBackendFactory = {
                FakeHidBackend {
                    probeGate?.await(GATE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    directWorks
                }
            },
            identityProvider = { BackendIdentity(uid = 10155, pid = 999) },
            shizukuFactory = { state, _, _ -> FakeGateway(state) },
        )
    }

    private companion object {
        const val GATE_TIMEOUT_SECONDS = 5L
    }

    private inner class FakeGateway(private val state: MutableStateFlow<BackendUiState>) : ShizukuGateway {
        private fun publish() = state.update { it.copy(connection = shizukuState) }

        override fun start() = publish()

        override fun stop() = Unit

        override fun refresh() = publish()

        override fun connect() = publish()

        override fun disconnect() = state.update {
            it.copy(connection = ConnectionState.Disconnected(ActiveBackend.SHIZUKU))
        }

        override fun requestPermission() {
            permissionRequests++
            shizukuState = ConnectionState.Connected(
                backend = ActiveBackend.SHIZUKU,
                uid = 2000,
                pid = 1,
                uhid = UhidUiState(uhidReady = true),
            )
            publish()
        }
    }

    private class FakeHidBackend(private val works: () -> Boolean) : HidBackend {
        private var ready = false

        override fun ensureDevices(): String? {
            ready = works()
            return if (ready) null else "open(/dev/uinput): Permission denied (errno=13)"
        }

        override fun destroyDevices() {
            ready = false
        }

        override fun isReady(): Boolean = ready

        override fun move(dx: Int, dy: Int) = Unit

        override fun button(buttonMask: Int, down: Boolean) = Unit

        override fun scroll(vertical: Int, horizontal: Int) = Unit

        override fun key(usageCode: Int, down: Boolean) = Unit

        override fun releaseAll() = Unit
    }
}
