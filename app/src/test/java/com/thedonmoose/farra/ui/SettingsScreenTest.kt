package com.thedonmoose.farra.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.RestorePermissions
import com.thedonmoose.farra.ui.theme.FarraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w538dp-h468dp-369dpi", application = Application::class)
class SettingsScreenTest {

    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(HostActivityRule()).around(compose)

    private val opened = mutableListOf<String>()
    private var connected by mutableStateOf(true)
    private var completed by mutableStateOf(false)
    private var keyboardLayout by mutableStateOf(AppSettings().keyboardLayout)
    private val chosenLayouts = mutableListOf<KeyboardLayoutId>()

    @Before
    fun showSettings() {
        compose.setContent {
            FarraTheme {
                SettingsScreen(
                    settings = AppSettings(keyboardLayout = keyboardLayout, onboardingCompleted = completed),
                    loaded = true,
                    onBack = {},
                    onPointerSensitivityChange = {},
                    onScrollSpeedChange = {},
                    onNaturalScrollChange = {},
                    onPadLayoutChange = {},
                    onHapticsEnabledChange = {},
                    onKeypressPreviewEnabledChange = {},
                    onKeepScreenOnChange = {},
                    onBackendModeChange = {},
                    onKeyboardLayoutChange = {
                        chosenLayouts += it
                        keyboardLayout = it
                    },
                    onModifierBehaviorChange = {},
                    onLongPressDragEnabledChange = {},
                    onLongPressDragTimeoutChange = {},
                    sessionActionsEnabled = connected,
                    onOpenDebugPanel = { opened += DEBUG_PANEL },
                    onReleaseAllInputs = { opened += RELEASE_ALL },
                    onDisconnect = { opened += DISCONNECT },
                    restorePermissions = RestorePermissions(notificationsGranted = true, overlayGranted = true),
                    notificationsBlocked = false,
                    onSelectRestoreTrigger = {},
                    onOpenNotificationSettings = {},
                    onResetDefaults = {},
                    onRunSetupAgain = { opened += RUN_SETUP },
                )
            }
        }
    }

    @Test
    fun advancedStartsCollapsedAndTogglesInline() {
        for (label in ADVANCED_LABELS) compose.onNodeWithText(label).assertDoesNotExist()

        toggleAdvanced()
        for (label in ADVANCED_LABELS) compose.onNodeWithText(label).assertExists()

        toggleAdvanced()
        for (label in ADVANCED_LABELS) compose.onNodeWithText(label).assertDoesNotExist()
    }

    @Test
    fun sessionActionsSitAtTheBottomOfAdvancedWithNoSessionPanel() {
        toggleAdvanced()
        compose.onNodeWithText("SESSION").assertDoesNotExist()
        compose.onNodeWithText("05").assertDoesNotExist()
        assertTrue(topOf("Keypress Preview") < topOf(DEBUG_PANEL))
        assertTrue(topOf(DEBUG_PANEL) < topOf(RELEASE_ALL))
        assertTrue(topOf(RELEASE_ALL) < topOf(DISCONNECT))

        for (label in SESSION_ACTIONS) compose.onNodeWithText(label).performScrollTo().performClick()
        assertEquals(SESSION_ACTIONS, opened)
    }

    @Test
    fun runSetupAgainLivesInAdvancedAndWorksWithoutAConnection() {
        connected = false
        toggleAdvanced()
        assertTrue(topOf("Keypress Preview") < topOf(RUN_SETUP))
        assertTrue(topOf(RUN_SETUP) < topOf(DEBUG_PANEL))

        compose.onNodeWithText(RUN_SETUP).performScrollTo().performClick()
        assertEquals(listOf(RUN_SETUP), opened)
    }

    @Test
    fun resetStaysDisabledWhenOnlyOnboardingWasCompleted() {
        compose.onNodeWithText("Reset").assertIsNotEnabled()
        completed = true
        compose.waitForIdle()
        compose.onNodeWithText("Reset").assertIsNotEnabled()
    }

    @Test
    fun sessionActionsRequireConnection() {
        toggleAdvanced()
        for (label in SESSION_ACTIONS) compose.onNodeWithText(label).assertIsEnabled()
        compose.onNodeWithText(DISCONNECTED_HINT).assertDoesNotExist()

        connected = false
        compose.waitForIdle()
        for (label in SESSION_ACTIONS) compose.onNodeWithText(label).assertIsNotEnabled()
        compose.onNodeWithText(DISCONNECTED_HINT).assertExists()
    }

    @Test
    fun layoutTilesRenderAsRadioButtonsWithOneSelected() {
        for ((layout, label) in LAYOUT_LABELS) {
            compose.onNodeWithTag(layout.tileTag)
                .assertExists()
                .assertTextEquals(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assertHeightIsEqualTo(80.dp)
        }
        assertOnlySelected(keyboardLayout)
    }

    @Test
    fun tappingALayoutTileDispatchesItAndMovesSelection() {
        val order = listOf(
            KeyboardLayoutId.MECHANICAL_65,
            KeyboardLayoutId.SPLIT_THUMB_HANDHELD,
            KeyboardLayoutId.THUMB_FIRST_HYBRID,
        )
        for (layout in order) {
            compose.onNodeWithTag(layout.tileTag).performScrollTo().performClick()
            compose.waitForIdle()
            assertOnlySelected(layout)
        }
        assertEquals(order, chosenLayouts)
    }

    private fun assertOnlySelected(selected: KeyboardLayoutId) {
        for (layout in KeyboardLayoutId.entries) {
            val node = compose.onNodeWithTag(layout.tileTag)
            if (layout == selected) node.assertIsSelected() else node.assertIsNotSelected()
        }
    }

    private fun toggleAdvanced() {
        compose.onNodeWithText("ADVANCED").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun topOf(label: String): Float =
        compose.onNodeWithText(label).fetchSemanticsNode().positionInRoot.y

    private companion object {
        const val DEBUG_PANEL = "Debug Panel"
        const val RELEASE_ALL = "Release All Inputs"
        const val DISCONNECT = "Disconnect"
        const val DISCONNECTED_HINT = "Available while connected."
        val SESSION_ACTIONS = listOf(DEBUG_PANEL, RELEASE_ALL, DISCONNECT)
        const val RUN_SETUP = "Run Setup Again"
        val LAYOUT_LABELS = mapOf(
            KeyboardLayoutId.THUMB_FIRST_HYBRID to "Thumb-First",
            KeyboardLayoutId.MECHANICAL_65 to "65% Mech",
            KeyboardLayoutId.SPLIT_THUMB_HANDHELD to "Split-Thumb",
        )
        val ADVANCED_LABELS = listOf(
            "Backend Mode",
            "Long-Press to Drag",
            "Long-Press Delay",
            "Keep Screen On",
            "Keypress Preview",
            RUN_SETUP,
            DEBUG_PANEL,
            RELEASE_ALL,
            DISCONNECT,
        )
    }
}
