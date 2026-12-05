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
    fun `non-focusable always enabled on secondary display`() {
        assertTrue(shouldUseNonFocusableWindow(displayId = SECONDARY_DISPLAY_ID))
        assertTrue(shouldUseNonFocusableWindow(displayId = 1))
    }

    @Test
    fun `non-focusable never enabled on default display`() {
        assertFalse(shouldUseNonFocusableWindow())
        assertFalse(shouldUseNonFocusableWindow(displayId = Display.DEFAULT_DISPLAY))
    }

    @Test
    fun `debug sheet closes on destroy hid or unexpected disconnect`() {
        val destroyHidState = ConnectionState.Connected(
            backend = ActiveBackend.DIRECT_UINPUT,
            uid = 10155,
            pid = 1000,
            uhid = UhidUiState(uhidReady = false),
        )

        assertFalse(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = false,
                connection = destroyHidState,
            ),
        )
        assertFalse(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = false,
                connection = ConnectionState.Disconnected(ActiveBackend.SHIZUKU),
            ),
        )
        assertFalse(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = false,
                connection = ConnectionState.WaitingForBinder,
            ),
        )
    }

    @Test
    fun `debug sheet stays open across active backend switch`() {
        assertTrue(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = true,
                connection = ConnectionState.WaitingForBinder,
            ),
        )
        assertTrue(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = true,
                connection = ConnectionState.Binding,
            ),
        )
        assertTrue(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = true,
                connection = ConnectionState.ProbingDirect,
            ),
        )
        assertFalse(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = true,
                connection = ConnectionState.DirectError("denied"),
            ),
        )
        assertFalse(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = true,
                showSettings = true,
                connection = ConnectionState.WaitingForBinder,
            ),
        )
        assertFalse(
            shouldKeepDebugSheetOpen(
                showDebugSheet = true,
                keepAcrossSwitch = false,
                showSettings = true,
                connection = ConnectionState.Connected(
                    backend = ActiveBackend.SHIZUKU,
                    uid = 2000,
                    pid = 1000,
                    uhid = UhidUiState(uhidReady = true),
                ),
            ),
        )
    }

    private companion object {
        const val SECONDARY_DISPLAY_ID = 4
    }
}
