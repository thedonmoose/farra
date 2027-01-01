package com.thedonmoose.farra.onboarding

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UhidUiState
import com.thedonmoose.farra.ui.HostActivityRule
import com.thedonmoose.farra.ui.InputMode
import com.thedonmoose.farra.ui.theme.FarraTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w538dp-h468dp-369dpi", application = Application::class)
class OnboardingPreviewScreenTest {

    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(HostActivityRule()).around(compose)

    private var state by mutableStateOf(OnboardingState())
    private var settings by mutableStateOf(AppSettings())
    private val modes = mutableListOf<InputMode>()
    private var restores = 0
    private var quits = 0

    @Before
    fun showPreview() {
        val connected = ConnectionState.Connected(
            backend = ActiveBackend.DIRECT_UINPUT,
            uid = 1,
            pid = 1,
            uhid = UhidUiState(uhidReady = true),
        )
        compose.setContent {
            FarraTheme {
                OnboardingPreviewScreen(
                    state = state,
                    uiState = BackendUiState(connection = connected),
                    settings = settings,
                    loaded = true,
                    capsLockOn = false,
                    onInputModeChange = { modes += it },
                    onTouchpadAction = {},
                    onKeyboardAction = {},
                    onButtonHeld = { _, _ -> },
                    onReleaseAll = {},
                    onPreviewRestore = { restores++ },
                    onQuit = { quits++ },
                )
            }
        }
    }

    private fun show(step: OnboardingStep, pick: RestoreTrigger? = null) {
        state = OnboardingState(step = step, restorePick = pick)
        compose.waitForIdle()
    }

    @Test
    fun liveStepsExposeTheWorkingControls() {
        for (step in listOf(OnboardingStep.CONTROLS, OnboardingStep.TRY_IT)) {
            show(step)
            compose.onNodeWithText("KEYS").performClick()
            compose.onNodeWithContentDescription("Preview").assertDoesNotExist()
        }

        assertEquals(listOf(InputMode.KEYS, InputMode.KEYS), modes)
    }

    @Test
    fun introStepsAreInert() {
        for (step in listOf(OnboardingStep.WELCOME, OnboardingStep.CONNECT)) {
            show(step)
            compose.onNodeWithContentDescription("Preview").assertExists()
            compose.onNodeWithText("KEYS").assertDoesNotExist()
        }
    }

    private fun tapQuit() {
        compose.onRoot().performTouchInput { click(Offset(width - 24 * density, 23 * density)) }
        compose.waitForIdle()
    }

    @Test
    fun quitStaysReachableOnTheIntroPreviews() {
        for (step in listOf(OnboardingStep.WELCOME, OnboardingStep.CONNECT)) {
            show(step)
            compose.onNodeWithContentDescription("Preview").assertTopPositionInRootIsEqualTo(46.dp)
            tapQuit()
        }

        assertEquals(2, quits)
    }

    @Test
    fun tryItLeavesOnlyTheModeSwitchAndQuitActive() {
        show(OnboardingStep.TRY_IT)

        compose.onNodeWithContentDescription("Minimize Farra").assertDoesNotExist()
        compose.onNodeWithContentDescription("Settings").assertDoesNotExist()
        compose.onNodeWithText("KEYS").performClick()
        compose.onNodeWithContentDescription("Quit Farra").performClick()

        assertEquals(listOf(InputMode.KEYS), modes)
        assertEquals(1, quits)
    }

    @Test
    fun controlsKeepTheFullTopBar() {
        show(OnboardingStep.CONTROLS)

        compose.onNodeWithContentDescription("Minimize Farra").assertExists()
        compose.onNodeWithContentDescription("Settings").assertExists()
    }

    @Test
    fun minimizeShowsTheScreenLeftBehind() {
        show(OnboardingStep.MINIMIZE, RestoreTrigger.NONE)

        compose.onNodeWithContentDescription("Bottom screen after minimizing").assertExists()
        compose.onNodeWithContentDescription("Pull Tab preview").assertDoesNotExist()
        compose.onNodeWithText("Farra").performClick()
        assertEquals(1, restores)
    }

    @Test
    fun pullTabPreviewRestoresWhenPulledInward() {
        show(OnboardingStep.MINIMIZE, RestoreTrigger.FLOATING_PILL)

        compose.onNodeWithContentDescription("Pull Tab preview").performTouchInput {
            val density = density
            val start = Offset(width - 10 * density, restingTabCenterY(height.toFloat(), density))
            down(start)
            moveTo(start - Offset(40 * density, 0f))
            moveTo(start - Offset(110 * density, 0f))
            up()
        }

        compose.runOnIdle { assertEquals(1, restores) }
    }

    @Test
    fun pullTabPreviewIgnoresTouchesAwayFromTheTab() {
        show(OnboardingStep.MINIMIZE, RestoreTrigger.FLOATING_PILL)

        compose.onNodeWithContentDescription("Pull Tab preview").performTouchInput {
            down(Offset(width - 10 * density, 20 * density))
            moveTo(Offset(width - 120 * density, 20 * density))
            up()
        }

        compose.runOnIdle { assertEquals(0, restores) }
    }

    private fun restingTabCenterY(height: Float, density: Float): Float {
        val margin = 8 * density
        val window = 80 * density
        return margin + (height - 2 * margin - window) * 0.7f + window / 2
    }
}
