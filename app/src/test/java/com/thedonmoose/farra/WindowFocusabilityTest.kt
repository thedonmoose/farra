package com.thedonmoose.farra

import android.view.Display
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UhidUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowFocusabilityTest {

    @Test
    fun `non-focusable enabled on secondary display while probing direct and when uhid is ready`() {
        assertTrue(shouldUseNonFocusableWindow(ConnectionState.ProbingDirect, displayId = SECONDARY_DISPLAY_ID))
        assertTrue(
            shouldUseNonFocusableWindow(
                connection = ConnectionState.Connected(
                    backend = ActiveBackend.DIRECT_UINPUT,
                    uid = 10155,
                    pid = 1000,
                    uhid = UhidUiState(uhidReady = true),
                ),
                displayId = SECONDARY_DISPLAY_ID,
            ),
        )
    }

    @Test
    fun `non-focusable never enabled on default display`() {
        val readyConnected = ConnectionState.Connected(
            backend = ActiveBackend.DIRECT_UINPUT,
            uid = 10155,
            pid = 1000,
            uhid = UhidUiState(uhidReady = true),
        )

        assertFalse(shouldUseNonFocusableWindow(ConnectionState.ProbingDirect))
        assertFalse(shouldUseNonFocusableWindow(readyConnected))
        assertFalse(
            shouldUseNonFocusableWindow(
                connection = ConnectionState.ProbingDirect,
                showSettings = false,
                displayId = Display.DEFAULT_DISPLAY,
            ),
        )
        assertFalse(
            shouldUseNonFocusableWindow(
                connection = readyConnected,
                showSettings = false,
                displayId = Display.DEFAULT_DISPLAY,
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
            assertFalse(
                "Expected focusable window for $state",
                shouldUseNonFocusableWindow(state, displayId = SECONDARY_DISPLAY_ID),
            )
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

        assertTrue(
            shouldUseNonFocusableWindow(
                connection = ConnectionState.ProbingDirect,
                showSettings = false,
                displayId = SECONDARY_DISPLAY_ID,
            ),
        )
        assertTrue(
            shouldUseNonFocusableWindow(
                connection = readyConnected,
                showSettings = false,
                displayId = SECONDARY_DISPLAY_ID,
            ),
        )
        assertFalse(
            shouldUseNonFocusableWindow(
                connection = ConnectionState.ProbingDirect,
                showSettings = true,
                displayId = SECONDARY_DISPLAY_ID,
            ),
        )
        assertFalse(
            shouldUseNonFocusableWindow(
                connection = readyConnected,
                showSettings = true,
                displayId = SECONDARY_DISPLAY_ID,
            ),
        )
    }

    private companion object {
        const val SECONDARY_DISPLAY_ID = 4
    }
}
