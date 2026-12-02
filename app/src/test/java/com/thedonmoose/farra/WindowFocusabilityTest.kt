package com.thedonmoose.farra

import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UhidUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowFocusabilityTest {

    @Test
    fun `non-focusable enabled while probing direct and when uhid is ready`() {
        assertTrue(shouldUseNonFocusableWindow(ConnectionState.ProbingDirect))
        assertTrue(
            shouldUseNonFocusableWindow(
                ConnectionState.Connected(
                    backend = ActiveBackend.DIRECT_UINPUT,
                    uid = 10155,
                    pid = 1000,
                    uhid = UhidUiState(uhidReady = true),
                ),
            ),
        )
    }

    @Test
    fun `non-focusable cleared on interactive status screen states`() {
        val statusStates = listOf(
            ConnectionState.Connected(
                backend = ActiveBackend.DIRECT_UINPUT,
                uid = 10155,
                pid = 1000,
                uhid = UhidUiState(uhidReady = false),
            ),
            ConnectionState.DirectError("denied"),
            ConnectionState.NotInstalled,
            ConnectionState.WaitingForBinder,
            ConnectionState.UnsupportedVersion(10),
            ConnectionState.PermissionRequired(permanentlyDenied = false),
            ConnectionState.Disconnected(ActiveBackend.DIRECT_UINPUT),
            ConnectionState.Binding,
            ConnectionState.Error("failed"),
        )

        statusStates.forEach { state ->
            assertFalse("Expected focusable window for $state", shouldUseNonFocusableWindow(state))
        }
    }

    @Test
    fun `non-focusable cleared while settings screen is open`() {
        val readyConnected = ConnectionState.Connected(
            backend = ActiveBackend.DIRECT_UINPUT,
            uid = 10155,
            pid = 1000,
            uhid = UhidUiState(uhidReady = true),
        )

        assertTrue(shouldUseNonFocusableWindow(ConnectionState.ProbingDirect, showSettings = false))
        assertTrue(shouldUseNonFocusableWindow(readyConnected, showSettings = false))
        assertFalse(shouldUseNonFocusableWindow(ConnectionState.ProbingDirect, showSettings = true))
        assertFalse(shouldUseNonFocusableWindow(readyConnected, showSettings = true))
    }
}
