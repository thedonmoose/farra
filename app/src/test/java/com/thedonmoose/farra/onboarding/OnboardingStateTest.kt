package com.thedonmoose.farra.onboarding

import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.RestorePermissions
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UhidUiState
import com.thedonmoose.farra.ui.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingStateTest {

    private val connected = ConnectionState.Connected(
        backend = ActiveBackend.DIRECT_UINPUT,
        uid = 1,
        pid = 1,
        uhid = UhidUiState(uhidReady = true),
    )

    private val denied = RestorePermissions(notificationsGranted = false, overlayGranted = false)

    private fun footer(
        state: OnboardingState,
        connection: ConnectionState = connected,
        pick: RestoreTrigger = RestoreTrigger.NONE,
        runtimeGranted: Boolean = false,
    ) = onboardingFooter(state, connection, pick, runtimeGranted, loaded = true)

    private fun at(step: OnboardingStep) = OnboardingState(step = step)

    @Test
    fun stepsAdvanceInOrderAndStopAtTryIt() {
        var state = OnboardingState()
        val visited = mutableListOf(state.step)
        repeat(5) {
            state = state.next()
            visited += state.step
        }

        assertEquals(OnboardingStep.entries + OnboardingStep.TRY_IT, visited)
    }

    @Test
    fun backLeavesTheRationaleBeforeLeavingTheStep() {
        val explaining = at(OnboardingStep.MINIMIZE).pick(RestoreTrigger.FLOATING_PILL).explain(Rationale.ASK)

        val options = explaining.back()
        assertEquals(OnboardingStep.MINIMIZE, options.step)
        assertNull(options.rationale)
        assertEquals(RestoreTrigger.FLOATING_PILL, options.restorePick)
        assertEquals(OnboardingStep.CONTROLS, options.back().step)
    }

    @Test
    fun welcomeHasNoBack() {
        assertFalse(OnboardingState().canGoBack)
        assertNull(footer(OnboardingState()).back)
        assertEquals(OnboardingAction.NEXT, footer(OnboardingState()).primary.action)
    }

    @Test
    fun bottomScreenIsLiveOnlyForControlsAndTryIt() {
        val live = OnboardingStep.entries.filter { at(it).bottomIsLive }

        assertEquals(listOf(OnboardingStep.CONTROLS, OnboardingStep.TRY_IT), live)
    }

    @Test
    fun changingStepReturnsTheBottomScreenToPad() {
        val typing = at(OnboardingStep.CONTROLS).copy(inputMode = InputMode.KEYS)

        assertEquals(InputMode.PAD, typing.next().inputMode)
    }

    @Test
    fun restorePickDefaultsToTheSavedSetting() {
        val saved = AppSettings(restoreTrigger = RestoreTrigger.FLOATING_PILL)

        assertEquals(RestoreTrigger.FLOATING_PILL, OnboardingState().restorePick(saved))
        assertEquals(RestoreTrigger.NONE, OnboardingState().pick(RestoreTrigger.NONE).restorePick(saved))
    }

    @Test
    fun connectOffersTheRightWayForward() {
        val connect = at(OnboardingStep.CONNECT)
        fun actions(connection: ConnectionState) =
            footer(connect, connection).let { listOfNotNull(it.secondary?.action, it.primary.action) }

        assertEquals(listOf(OnboardingAction.NEXT), actions(connected))
        assertEquals(
            listOf(OnboardingAction.GRANT_SHIZUKU),
            actions(ConnectionState.PermissionRequired(permanentlyDenied = false)),
        )
        assertEquals(
            listOf(OnboardingAction.OPEN_SHIZUKU, OnboardingAction.RETRY),
            actions(ConnectionState.PermissionRequired(permanentlyDenied = true)),
        )
        assertEquals(listOf(OnboardingAction.RETRY), actions(ConnectionState.NotInstalled))
        assertEquals(
            listOf(OnboardingAction.OPEN_SHIZUKU, OnboardingAction.RETRY),
            actions(ConnectionState.WaitingForBinder),
        )
        assertEquals(
            listOf(OnboardingAction.CONNECT),
            actions(ConnectionState.Disconnected(ActiveBackend.SHIZUKU)),
        )
    }

    @Test
    fun connectingCannotContinue() {
        for (connection in listOf(ConnectionState.ProbingDirect, ConnectionState.Binding)) {
            assertFalse(footer(at(OnboardingStep.CONNECT), connection).primary.enabled)
        }
    }

    @Test
    fun unsupportedDeviceIsExplained() {
        val copy = connectCopy(ConnectionState.NotInstalled)

        assertEquals("Can’t connect on this device", copy.title)
        assertTrue(copy.body.contains("Shizuku isn’t installed"))
    }

    @Test
    fun channelsDescribeTheShizukuFallback() {
        val channels = backendChannels(
            BackendUiState(
                fallbackDiagnostic = "open(/dev/uinput): Permission denied (errno=13)",
                connection = ConnectionState.PermissionRequired(permanentlyDenied = false),
            ),
        )

        assertEquals(listOf("Permission denied", "Permission required"), channels.map { it.status })
    }

    @Test
    fun rationaleAppearsOnlyWhenThePermissionIsMissing() {
        val granted = RestorePermissions(notificationsGranted = true, overlayGranted = true)

        for (pick in RestoreTrigger.entries) {
            assertNull(rationaleFor(pick, granted, notificationRuntimeGranted = true))
        }
        assertNull(rationaleFor(RestoreTrigger.NONE, denied, notificationRuntimeGranted = false))
        assertEquals(Rationale.ASK, rationaleFor(RestoreTrigger.NOTIFICATION, denied, false))
        assertEquals(Rationale.ASK, rationaleFor(RestoreTrigger.FLOATING_PILL, denied, false))
    }

    @Test
    fun blockedNotificationsSkipTheAndroidPrompt() {
        assertEquals(Rationale.DENIED, rationaleFor(RestoreTrigger.NOTIFICATION, denied, true))
        assertEquals(
            PermissionPrompt.NOTIFICATION_SETTINGS,
            permissionPrompt(RestoreTrigger.NOTIFICATION, 0, notificationRuntimeGranted = true),
        )
    }

    @Test
    fun secondNotificationRefusalSwitchesToSettings() {
        val once = at(OnboardingStep.MINIMIZE).refused(RestoreTrigger.NOTIFICATION)
        val twice = once.refused(RestoreTrigger.NOTIFICATION)

        fun promptLabel(state: OnboardingState) =
            footer(state, pick = RestoreTrigger.NOTIFICATION).secondary?.label

        assertEquals("Ask again", promptLabel(once))
        assertEquals("Open Settings", promptLabel(twice))
    }

    @Test
    fun overlayRefusalsDoNotCountAgainstNotifications() {
        val state = at(OnboardingStep.MINIMIZE)
            .refused(RestoreTrigger.FLOATING_PILL)
            .refused(RestoreTrigger.FLOATING_PILL)

        assertEquals(0, state.notificationRefusals)
    }

    @Test
    fun rationaleAndDenialOfferNoneAsAnEscape() {
        val minimize = at(OnboardingStep.MINIMIZE)
        val asking = footer(minimize.explain(Rationale.ASK), pick = RestoreTrigger.FLOATING_PILL)
        val refused = footer(minimize.explain(Rationale.DENIED), pick = RestoreTrigger.FLOATING_PILL)

        assertEquals("Open Android Settings", asking.primary.label)
        assertEquals(OnboardingAction.USE_NONE, asking.secondary?.action)
        assertEquals(OnboardingAction.BACK, asking.back?.action)
        assertEquals("Continue with None", refused.primary.label)
        assertEquals(OnboardingAction.PROMPT_PERMISSION, refused.secondary?.action)
    }
}
