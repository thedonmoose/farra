package com.thedonmoose.farra.onboarding

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.thedonmoose.farra.FarraRuntime
import com.thedonmoose.farra.MainActivity
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.settings.createSettingsStore
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.ui.InputMode
import com.thedonmoose.farra.ui.tileTag
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.shadows.ShadowSettings
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w832dp-h468dp-land-369dpi", application = Application::class)
class OnboardingActivityTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val device = FakeDevice()
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var controller: ActivityController<OnboardingActivity>
    private val activity: OnboardingActivity get() = controller.get()

    @Before
    fun setUp() {
        forgetCachedViewModelApplication()
        device.install()
        ShadowSettings.setCanDrawOverlays(false)
    }

    @After
    fun tearDown() {
        OnboardingSession.resetForTest()
        FarraRuntime.resetForTest()
    }

    private fun forgetCachedViewModelApplication() {
        ViewModelProvider.AndroidViewModelFactory::class.java
            .getDeclaredField("_instance")
            .apply { isAccessible = true }
            .set(null, null)
    }

    private fun launch(rerun: Boolean = false, savedState: Bundle? = null) {
        controller = Robolectric.buildActivity(OnboardingActivity::class.java, OnboardingActivity.intent(app, rerun))
        controller.create(savedState).start().resume().visible()
        compose.waitForIdle()
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Condition not met" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        compose.waitForIdle()
    }

    private val saved get() = createSettingsStore(app).load()

    private val step get() = OnboardingSession.state.value?.step

    private fun click(label: String) {
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    private fun clickTile(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun openControls() {
        click("Start")
        await { shows("Connected") }
        click("Continue")
    }

    private fun openMinimize() {
        openControls()
        click("Continue")
        assertEquals(OnboardingStep.MINIMIZE, step)
    }

    private fun shows(text: String): Boolean {
        compose.waitForIdle()
        return compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun nextSettingsIntent(): Intent? = shadowOf(activity).peekNextStartedActivityForResult()?.intent

    private fun answerNotificationPrompt(grant: Boolean) {
        val request = shadowOf(activity).lastRequestedPermission
        if (grant) shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val result = if (grant) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(result))
        compose.waitForIdle()
    }

    private fun returnFromSettings() {
        val request = shadowOf(activity).nextStartedActivityForResult
        shadowOf(activity).receiveResult(request.intent, Activity.RESULT_CANCELED, null)
        compose.waitForIdle()
    }

    private fun addSecondScreen(): Int {
        val id = ShadowDisplayManager.addDisplay("w538dp-h468dp-369dpi")
        val display = app.getSystemService(DisplayManager::class.java).getDisplay(id)
        shadowOf(display).setFlags(Display.FLAG_PRESENTATION)
        return id
    }

    private fun startedIntents(): List<Intent> = generateSequence { shadowOf(app).nextStartedActivity }.toList()

    @Test
    fun walksWelcomeConnectControlsAndSavesPicks() {
        launch()
        compose.onNodeWithText("The bottom screen becomes a mouse and keyboard").assertExists()
        compose.onNodeWithContentDescription("Step 1 of 5").assertExists()

        openControls()
        compose.onNodeWithText("Choose your controls").assertExists()
        clickTile(PadLayout.SPINE_LEFT.tileTag)
        await { saved.padLayout == PadLayout.SPINE_LEFT }
        assertEquals(InputMode.PAD, OnboardingSession.state.value?.inputMode)
        clickTile(KeyboardLayoutId.SPLIT_THUMB_HANDHELD.tileTag)
        await { saved.keyboardLayout == KeyboardLayoutId.SPLIT_THUMB_HANDHELD }
        assertEquals(InputMode.KEYS, OnboardingSession.state.value?.inputMode)
        compose.onNodeWithTag(KeyboardLayoutId.SPLIT_THUMB_HANDHELD.tileTag).assertIsSelected()
        assertFalse(saved.onboardingCompleted)
    }

    @Test
    fun shizukuPermissionIsRequestedFromTheConnectStep() {
        device.directWorks = false
        device.shizukuState = ConnectionState.PermissionRequired(permanentlyDenied = false)
        launch()
        click("Start")
        await { shows("Shizuku needs permission") }
        assertEquals(0, device.permissionRequests)

        click("Grant Shizuku Permission")

        await { shows("Farra is running through Shizuku.") }
        assertEquals(1, device.permissionRequests)
        click("Continue")
        assertEquals(OnboardingStep.CONTROLS, step)
    }

    @Test
    fun unsupportedDeviceStopsSetupUntilRetryFindsABackend() {
        device.directWorks = false
        launch()
        click("Start")
        await { shows("Can’t connect on this device") }
        compose.onNodeWithText("Continue").assertDoesNotExist()

        val gate = CountDownLatch(1)
        device.probeGate = gate
        click("Retry")
        compose.onNodeWithText("Checked again. No change.").assertDoesNotExist()
        gate.countDown()
        await { shows("Checked again. No change.") }

        device.probeGate = null
        device.directWorks = true
        click("Retry")
        await { shows("Connected") }
        click("Continue")
        assertEquals(OnboardingStep.CONTROLS, step)
    }

    @Test
    fun togglingMinimizeOptionsNeverAsksForAPermission() {
        launch()
        openMinimize()

        for (trigger in listOf(
            RestoreTrigger.NOTIFICATION,
            RestoreTrigger.FLOATING_PILL,
            RestoreTrigger.NONE,
            RestoreTrigger.NOTIFICATION,
            RestoreTrigger.FLOATING_PILL,
        )) {
            clickTile(trigger.tileTag)
            compose.onNodeWithTag(trigger.tileTag).assertIsSelected()
        }

        assertNull(shadowOf(activity).lastRequestedPermission)
        assertNull(nextSettingsIntent())
        assertEquals(RestoreTrigger.NONE, saved.restoreTrigger)
    }

    @Test
    fun notificationPreviewShowsOnlyForThatPick() {
        launch()
        openMinimize()
        compose.onNodeWithText(NOTIFICATION_PREVIEW_NOTE).assertDoesNotExist()

        clickTile(RestoreTrigger.NOTIFICATION.tileTag)
        compose.onNodeWithText(NOTIFICATION_PREVIEW_NOTE).assertExists()

        click("Tap to restore the touchpad")
        assertEquals(true, OnboardingSession.state.value?.restorePreviewed)
        compose.onNodeWithText(NOTIFICATION_PREVIEW_NOTE).assertDoesNotExist()
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        assertEquals(false, OnboardingSession.state.value?.restorePreviewed)

        clickTile(RestoreTrigger.FLOATING_PILL.tileTag)
        compose.onNodeWithText(NOTIFICATION_PREVIEW_NOTE).assertDoesNotExist()
    }

    private fun assertPreviewClearsContent() {
        val preview = compose.onNodeWithContentDescription("Farra notification preview").getUnclippedBoundsInRoot()
        val content = listOf(compose.onNodeWithText("When you minimize Farra")) +
            RestoreTrigger.entries.map { compose.onNodeWithTag(it.tileTag) }
        for (node in content) {
            assertTrue(preview.bottom <= node.getUnclippedBoundsInRoot().top)
        }
    }

    private fun tileTop() =
        compose.onNodeWithTag(RestoreTrigger.NONE.tileTag).getUnclippedBoundsInRoot().top

    @Test
    fun notificationPreviewSitsAboveTheHeadingAndOptionsWithoutMovingThem() {
        launch()
        openMinimize()
        val before = tileTop()

        clickTile(RestoreTrigger.NOTIFICATION.tileTag)

        assertPreviewClearsContent()
        assertEquals(before, tileTop())
    }

    @Test
    fun expandedNotificationPreviewStillClearsContent() {
        launch()
        openMinimize()
        clickTile(RestoreTrigger.NOTIFICATION.tileTag)

        compose.onNodeWithContentDescription("Show notification actions").performClick()
        compose.waitForIdle()

        assertPreviewClearsContent()
    }

    @Test
    @Config(qualifiers = "w832dp-h400dp-land-369dpi")
    fun notificationPreviewAndOptionsFitWhenSystemBarsTakeHeight() {
        launch()
        openMinimize()

        clickTile(RestoreTrigger.NOTIFICATION.tileTag)

        assertPreviewClearsContent()
        val footerTop = compose.onNodeWithText("Continue").getUnclippedBoundsInRoot().top
        for (trigger in RestoreTrigger.entries) {
            val tile = compose.onNodeWithTag(trigger.tileTag).getUnclippedBoundsInRoot()
            assertTrue(tile.bottom <= footerTop)
        }
    }

    @Test
    fun noneAdvancesStraightToTryIt() {
        launch()
        openMinimize()

        click("Continue")

        assertEquals(OnboardingStep.TRY_IT, step)
        assertNull(shadowOf(activity).lastRequestedPermission)
    }

    @Test
    fun alreadyGrantedPermissionSkipsTheRationale() {
        ShadowSettings.setCanDrawOverlays(true)
        launch()
        openMinimize()

        clickTile(RestoreTrigger.FLOATING_PILL.tileTag)
        click("Continue")

        assertEquals(OnboardingStep.TRY_IT, step)
        await { saved.restoreTrigger == RestoreTrigger.FLOATING_PILL }
    }

    @Test
    fun notificationRationaleComesBeforeThePromptAndGrantSaves() {
        launch()
        openMinimize()
        clickTile(RestoreTrigger.NOTIFICATION.tileTag)
        click("Continue")
        compose.onNodeWithText("Android will ask to send notifications").assertExists()
        assertNull(shadowOf(activity).lastRequestedPermission)

        click("Continue to Android prompt")
        assertEquals(
            listOf(Manifest.permission.POST_NOTIFICATIONS),
            shadowOf(activity).lastRequestedPermission.requestedPermissions.toList(),
        )
        answerNotificationPrompt(grant = true)

        assertEquals(OnboardingStep.TRY_IT, step)
        await { saved.restoreTrigger == RestoreTrigger.NOTIFICATION }
    }

    @Test
    fun notificationRefusalOffersRetryThenSettings() {
        launch()
        openMinimize()
        clickTile(RestoreTrigger.NOTIFICATION.tileTag)
        click("Continue")
        click("Continue to Android prompt")
        answerNotificationPrompt(grant = false)
        compose.onNodeWithText("Notifications are off").assertExists()

        click("Ask again")
        answerNotificationPrompt(grant = false)
        click("Open Settings")

        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, nextSettingsIntent()?.action)
        returnFromSettings()
        click("Continue with None")
        assertEquals(OnboardingStep.TRY_IT, step)
        assertEquals(RestoreTrigger.NONE, saved.restoreTrigger)
    }

    @Test
    fun overlayGrantSavesPullTabWhenSettingsReturnsAResult() {
        launch()
        openMinimize()
        clickTile(RestoreTrigger.FLOATING_PILL.tileTag)
        click("Continue")
        compose.onNodeWithText("Android will ask to display over apps").assertExists()
        assertNull(nextSettingsIntent())

        click("Open Android Settings")
        assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, nextSettingsIntent()?.action)
        ShadowSettings.setCanDrawOverlays(true)
        returnFromSettings()

        assertEquals(OnboardingStep.TRY_IT, step)
        await { saved.restoreTrigger == RestoreTrigger.FLOATING_PILL }
        assertFalse(startedIntents().any { it.component?.className == MainActivity::class.java.name })
    }

    @Test
    fun overlayGrantSavesPullTabOnResumeWithoutAResult() {
        launch()
        openMinimize()
        clickTile(RestoreTrigger.FLOATING_PILL.tileTag)
        click("Continue")
        click("Open Android Settings")
        controller.pause().stop()

        ShadowSettings.setCanDrawOverlays(true)
        controller.restart().start().resume()
        compose.waitForIdle()

        assertEquals(OnboardingStep.TRY_IT, step)
        await { saved.restoreTrigger == RestoreTrigger.FLOATING_PILL }
    }

    @Test
    fun overlayGrantSurvivesProcessDeathWhileSettingsIsOpen() {
        launch()
        openMinimize()
        clickTile(RestoreTrigger.FLOATING_PILL.tileTag)
        click("Continue")
        click("Open Android Settings")
        val state = Bundle()
        controller.saveInstanceState(state).pause().stop()
        OnboardingSession.resetForTest()

        ShadowSettings.setCanDrawOverlays(true)
        launch(savedState = state)

        await { saved.restoreTrigger == RestoreTrigger.FLOATING_PILL }
        assertEquals(OnboardingStep.TRY_IT, step)
    }

    @Test
    fun overlayRefusalContinuesWithNone() {
        launch()
        openMinimize()
        clickTile(RestoreTrigger.FLOATING_PILL.tileTag)
        click("Continue")
        click("Open Android Settings")
        returnFromSettings()
        compose.onNodeWithText("The Pull Tab is off").assertExists()

        click("Continue with None")

        assertEquals(OnboardingStep.TRY_IT, step)
        assertEquals(RestoreTrigger.NONE, saved.restoreTrigger)
    }

    @Test
    fun useNoneInsteadSkipsThePrompt() {
        launch()
        openMinimize()
        clickTile(RestoreTrigger.NOTIFICATION.tileTag)
        click("Continue")

        click("Use None instead")

        assertEquals(OnboardingStep.TRY_IT, step)
        assertNull(shadowOf(activity).lastRequestedPermission)
    }

    @Test
    fun finishOnASingleScreenCompletesAndOpensFarraThere() {
        launch()
        compose.onNodeWithText(NO_SECOND_SCREEN_NOTE).assertExists()
        openMinimize()
        click("Continue")
        startedIntents()

        click("Finish")

        await { saved.onboardingCompleted }
        assertTrue(activity.isFinishing)
        assertNull(OnboardingSession.state.value)
        assertEquals(MainActivity::class.java.name, startedIntents().single().component?.className)
    }

    @Test
    fun secondScreenGetsFarraForThePreview() {
        val second = addSecondScreen()
        launch()

        assertEquals(MainActivity::class.java.name to second, requestedActivities().first())
        compose.onNodeWithText(NO_SECOND_SCREEN_NOTE).assertDoesNotExist()
    }

    @Test
    fun finishWithThePreviewShowingDoesNotRelaunchFarra() {
        OnboardingSession.previewDisplayId = addSecondScreen()
        launch()
        openMinimize()
        click("Continue")
        startedIntents()

        click("Finish")

        await { saved.onboardingCompleted }
        assertTrue(startedIntents().isEmpty())
    }

    @Test
    fun gamepadAContinuesAndBGoesBack() {
        launch()
        fun press(code: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            compose.waitForIdle()
        }

        press(KeyEvent.KEYCODE_BUTTON_B)
        assertEquals(OnboardingStep.WELCOME, step)
        press(KeyEvent.KEYCODE_BUTTON_A)
        assertEquals(OnboardingStep.CONNECT, step)
        press(KeyEvent.KEYCODE_BUTTON_B)
        assertEquals(OnboardingStep.WELCOME, step)
    }

    private var clock = 1_000L

    private fun key(code: Int, action: Int, repeat: Int = 0, at: Long = ++clock) {
        activity.dispatchKeyEvent(KeyEvent(at, at, action, code, repeat))
        compose.waitForIdle()
    }

    private fun tap(code: Int) {
        key(code, KeyEvent.ACTION_DOWN)
        key(code, KeyEvent.ACTION_UP)
    }

    private fun joystick(axis: Int, vararg values: Float, at: Long = ++clock) {
        val properties = arrayOf(MotionEvent.PointerProperties().apply { id = 0 })
        fun coords(value: Float) = arrayOf(MotionEvent.PointerCoords().apply { setAxisValue(axis, value) })
        val event = MotionEvent.obtain(
            at, at, MotionEvent.ACTION_MOVE, 1, properties, coords(values.first()),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_JOYSTICK, 0,
        )
        values.drop(1).forEachIndexed { index, value -> event.addBatch(at + index + 1, coords(value), 0) }
        clock = at + values.size
        activity.dispatchGenericMotionEvent(event)
        event.recycle()
        compose.waitForIdle()
    }

    private fun showsSelected(tag: String): Boolean {
        compose.waitForIdle()
        return compose.onAllNodes(hasTestTag(tag) and isSelected()).fetchSemanticsNodes().isNotEmpty()
    }

    private fun awaitPad(layout: PadLayout) = await { saved.padLayout == layout && showsSelected(layout.tileTag) }

    private fun awaitKeyboard(layout: KeyboardLayoutId) =
        await { saved.keyboardLayout == layout && showsSelected(layout.tileTag) }

    private fun settleSettings() {
        val runtime = FarraRuntime.acquire(app)
        val marker = !saved.hapticsEnabled
        runtime.update { it.copy(hapticsEnabled = marker) }
        await { saved.hapticsEnabled == marker }
        runtime.release()
    }

    @Test
    fun controlsShowShoulderAndTriggerBadges() {
        launch()
        openControls()

        compose.onNodeWithContentDescription("LB and RB change Pad Buttons").assertExists()
        compose.onNodeWithContentDescription("LT and RT change Keyboard Layout").assertExists()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()

    @Test
    fun bumpersAreFlatAndTriggersAreDeeper() {
        launch()
        openControls()

        for (label in listOf("LB", "RB")) {
            val bumper = bounds(glyphTag(label))
            assertTrue(bumper.right - bumper.left >= (bumper.bottom - bumper.top) * 1.8f)
        }
        for (label in listOf("LT", "RT")) {
            val trigger = bounds(glyphTag(label))
            val bumper = bounds(glyphTag("LB"))
            assertTrue(trigger.bottom - trigger.top > (bumper.bottom - bumper.top) * 1.4f)
        }
    }

    @Test
    fun chevronsFrameEachPair() {
        launch()
        openControls()

        for (pair in ShoulderPair.entries) {
            val left = bounds(chevronTag(pair.previous))
            val previous = bounds(glyphTag(pair.previous))
            val next = bounds(glyphTag(pair.next))
            val right = bounds(chevronTag(pair.next))
            assertTrue(left.right <= previous.left)
            assertTrue(previous.right <= next.left)
            assertTrue(next.right <= right.left)
        }
    }

    @Test
    fun shouldersStepPadButtonsAndWrap() {
        launch()
        openControls()

        tap(KeyEvent.KEYCODE_BUTTON_R1)
        awaitPad(PadLayout.SPINE_LEFT)
        assertEquals(InputMode.PAD, OnboardingSession.state.value?.inputMode)
        tap(KeyEvent.KEYCODE_BUTTON_R1)
        awaitPad(PadLayout.SPINE_RIGHT)
        tap(KeyEvent.KEYCODE_BUTTON_R1)
        awaitPad(PadLayout.BOTTOM)
        tap(KeyEvent.KEYCODE_BUTTON_L1)
        awaitPad(PadLayout.SPINE_RIGHT)
    }

    @Test
    fun quickShoulderPressesAllCountAndRepeatsDoNot() {
        launch()
        openControls()

        tap(KeyEvent.KEYCODE_BUTTON_R1)
        key(KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.ACTION_DOWN)
        key(KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.ACTION_DOWN, repeat = 1)
        key(KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.ACTION_DOWN, repeat = 2)
        key(KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.ACTION_UP)
        settleSettings()

        assertEquals(PadLayout.SPINE_RIGHT, saved.padLayout)
    }

    @Test
    fun triggerKeysStepTheKeyboardLayout() {
        launch()
        openControls()

        tap(KeyEvent.KEYCODE_BUTTON_R2)
        awaitKeyboard(KeyboardLayoutId.MECHANICAL_65)
        assertEquals(InputMode.KEYS, OnboardingSession.state.value?.inputMode)
        tap(KeyEvent.KEYCODE_BUTTON_L2)
        awaitKeyboard(KeyboardLayoutId.THUMB_FIRST_HYBRID)
        tap(KeyEvent.KEYCODE_BUTTON_L2)
        awaitKeyboard(KeyboardLayoutId.SPLIT_THUMB_HANDHELD)
    }

    @Test
    fun analogTriggersStepOncePerPullWithHysteresis() {
        launch()
        openControls()

        joystick(MotionEvent.AXIS_RTRIGGER, 0.2f, 0.45f)
        settleSettings()
        assertEquals(KeyboardLayoutId.THUMB_FIRST_HYBRID, saved.keyboardLayout)

        joystick(MotionEvent.AXIS_RTRIGGER, 0.6f, 0.9f, 0.3f, 0.8f)
        settleSettings()
        assertEquals(KeyboardLayoutId.MECHANICAL_65, saved.keyboardLayout)

        joystick(MotionEvent.AXIS_RTRIGGER, 0.1f)
        joystick(MotionEvent.AXIS_RTRIGGER, 1f)
        awaitKeyboard(KeyboardLayoutId.SPLIT_THUMB_HANDHELD)

        joystick(MotionEvent.AXIS_LTRIGGER, 1f)
        awaitKeyboard(KeyboardLayoutId.MECHANICAL_65)
    }

    @Test
    fun brakeAndGasAxesWorkAsTriggers() {
        launch()
        openControls()

        joystick(MotionEvent.AXIS_GAS, 1f, 0f)
        awaitKeyboard(KeyboardLayoutId.MECHANICAL_65)
        joystick(MotionEvent.AXIS_BRAKE, 1f, 0f)
        awaitKeyboard(KeyboardLayoutId.THUMB_FIRST_HYBRID)
    }

    @Test
    fun aPullThatSendsKeyAndAxisStepsOnce() {
        launch()
        openControls()

        key(KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.ACTION_DOWN)
        joystick(MotionEvent.AXIS_RTRIGGER, 0.7f, 1f)
        key(KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.ACTION_UP)
        joystick(MotionEvent.AXIS_RTRIGGER, 0f)
        settleSettings()
        assertEquals(KeyboardLayoutId.MECHANICAL_65, saved.keyboardLayout)

        joystick(MotionEvent.AXIS_RTRIGGER, 0.7f)
        key(KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.ACTION_DOWN)
        joystick(MotionEvent.AXIS_RTRIGGER, 0f)
        key(KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.ACTION_UP)
        settleSettings()
        assertEquals(KeyboardLayoutId.SPLIT_THUMB_HANDHELD, saved.keyboardLayout)
    }

    @Test
    fun anAxisBatchDeliveredAfterTheKeyReleaseIsTheSamePull() {
        launch()
        openControls()
        val pulledAt = clock + 10

        key(KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.ACTION_DOWN, at = pulledAt)
        key(KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.ACTION_UP, at = pulledAt + 40)
        joystick(MotionEvent.AXIS_RTRIGGER, 0.8f, 1f, 0f, at = pulledAt + 5)
        settleSettings()

        assertEquals(KeyboardLayoutId.MECHANICAL_65, saved.keyboardLayout)
    }

    @Test
    fun shouldersAndTriggersOnlyWorkOnControls() {
        launch()
        fun pressEverything() {
            tap(KeyEvent.KEYCODE_BUTTON_L1)
            tap(KeyEvent.KEYCODE_BUTTON_R1)
            tap(KeyEvent.KEYCODE_BUTTON_L2)
            tap(KeyEvent.KEYCODE_BUTTON_R2)
            joystick(MotionEvent.AXIS_LTRIGGER, 1f, 0f)
            joystick(MotionEvent.AXIS_RTRIGGER, 1f, 0f)
        }

        pressEverything()
        click("Start")
        await { shows("Connected") }
        pressEverything()
        joystick(MotionEvent.AXIS_RTRIGGER, 1f)
        click("Continue")
        joystick(MotionEvent.AXIS_RTRIGGER, 1f)
        click("Continue")
        pressEverything()
        click("Continue")
        pressEverything()
        settleSettings()

        assertEquals(PadLayout.BOTTOM, saved.padLayout)
        assertEquals(KeyboardLayoutId.THUMB_FIRST_HYBRID, saved.keyboardLayout)
    }

    @Test
    fun quitClosesBothScreensAndLeavesSetupUnfinished() {
        var bottomClosed = false
        OnboardingSession.registerQuit { bottomClosed = true }
        launch()
        openControls()

        compose.onNodeWithContentDescription("Quit Farra").performClick()

        await { activity.isFinishing }
        assertTrue(bottomClosed)
        assertFalse(saved.onboardingCompleted)
    }

    @Test
    fun removingAnUnfinishedFirstRunClosesTheBottomScreen() {
        var bottomClosed = false
        OnboardingSession.registerQuit { bottomClosed = true }
        launch()

        activity.finish()
        controller.pause().stop().destroy()

        assertTrue(bottomClosed)
        assertNull(OnboardingSession.state.value)
    }

    @Test
    fun backOnWelcomeKeepsAFirstRunAlive() {
        launch()

        activity.onBackPressedDispatcher.onBackPressed()

        assertFalse(activity.isFinishing)
    }

    @Test
    fun backOnWelcomeCancelsARerunWithoutQuitting() {
        var bottomClosed = false
        OnboardingSession.registerQuit { bottomClosed = true }
        launch(rerun = true)

        activity.onBackPressedDispatcher.onBackPressed()
        controller.pause().stop().destroy()

        assertTrue(activity.isFinishing)
        assertFalse(bottomClosed)
        assertNull(OnboardingSession.state.value)
    }

    private fun requestedActivities(): List<Pair<String?, Int?>> =
        generateSequence { shadowOf(activity).nextStartedActivityForResult }
            .map { it.intent.component?.className to it.options?.getInt(LAUNCH_DISPLAY_ID) }
            .toList()
            .asReversed()

    private fun previewThenTopScreen(second: Int) = listOf<Pair<String?, Int?>>(
        MainActivity::class.java.name to second,
        OnboardingActivity::class.java.name to Display.DEFAULT_DISPLAY,
    )

    @Test
    fun thePreviewRequestHandsFocusBackToTheTopScreenOnce() {
        val second = addSecondScreen()
        launch()
        assertEquals(previewThenTopScreen(second), requestedActivities())

        controller.newIntent(OnboardingActivity.intent(app, false))
        controller.pause().resume()
        click("Start")

        assertEquals(emptyList<Pair<String?, Int?>>(), requestedActivities())
    }

    @Test
    fun aClosedPreviewIsRequestedAgain() {
        val second = addSecondScreen()
        launch()
        requestedActivities()
        OnboardingSession.previewDisplayId = second
        OnboardingSession.previewDisplayId = null

        controller.pause().resume()

        assertEquals(previewThenTopScreen(second), requestedActivities())
    }

    @Test
    fun aPreviewThatNeverArrivedIsRequestedAgainAfterSetupWasHidden() {
        val second = addSecondScreen()
        launch()
        requestedActivities()

        controller.pause().stop().restart().start().resume()

        assertEquals(previewThenTopScreen(second), requestedActivities())
    }

    @Test
    fun aDisplayChangeWhileStoppedDoesNotRelaunchTheBottomScreen() {
        addSecondScreen()
        launch()
        controller.pause().stop()
        startedIntents()

        ShadowDisplayManager.addDisplay("w320dp-h240dp")
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(startedIntents().isEmpty())
    }

    @Test
    fun aButtonReleaseWithoutItsPressIsIgnored() {
        launch()

        key(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.ACTION_UP)
        assertEquals(OnboardingStep.WELCOME, step)

        click("Start")
        key(KeyEvent.KEYCODE_BUTTON_B, KeyEvent.ACTION_UP)
        assertEquals(OnboardingStep.CONNECT, step)
    }

    @Test
    fun pausingForgetsAPressInFlight() {
        launch()
        key(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.ACTION_DOWN)

        controller.pause().resume()
        key(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.ACTION_UP)

        assertEquals(OnboardingStep.WELCOME, step)
    }

    @Test
    fun continuingWithTheSavedOptionKeepsItInSetupState() {
        val store = createSettingsStore(app)
        store.save(store.load().copy(onboardingCompleted = true, restoreTrigger = RestoreTrigger.FLOATING_PILL))
        launch(rerun = true)
        openMinimize()
        assertNull(OnboardingSession.state.value?.restorePick)

        click("Continue")

        assertEquals(RestoreTrigger.FLOATING_PILL, OnboardingSession.state.value?.restorePick)
    }

    @Test
    fun bumpersCycleTheMinimizeOptionsWithoutAsking() {
        launch()
        openMinimize()
        compose.onNodeWithContentDescription("LB and RB change Minimize & Restore").assertExists()
        fun assertPicked(trigger: RestoreTrigger) {
            assertEquals(trigger, OnboardingSession.state.value?.restorePick)
            compose.onNodeWithTag(trigger.tileTag).assertIsSelected()
        }

        tap(KeyEvent.KEYCODE_BUTTON_R1)
        assertPicked(RestoreTrigger.NOTIFICATION)
        tap(KeyEvent.KEYCODE_BUTTON_R1)
        assertPicked(RestoreTrigger.FLOATING_PILL)
        tap(KeyEvent.KEYCODE_BUTTON_R1)
        assertPicked(RestoreTrigger.NONE)
        tap(KeyEvent.KEYCODE_BUTTON_L1)
        assertPicked(RestoreTrigger.FLOATING_PILL)
        key(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.ACTION_DOWN, repeat = 1)
        assertPicked(RestoreTrigger.FLOATING_PILL)
        tap(KeyEvent.KEYCODE_BUTTON_L1)
        assertPicked(RestoreTrigger.NOTIFICATION)

        assertNull(OnboardingSession.state.value?.rationale)
        assertNull(shadowOf(activity).lastRequestedPermission)
        assertNull(nextSettingsIntent())
        settleSettings()
        assertEquals(RestoreTrigger.NONE, saved.restoreTrigger)
        assertEquals(PadLayout.BOTTOM, saved.padLayout)
    }

    @Test
    fun bumpersLeaveTheChoiceAloneOnTheRationale() {
        launch()
        openMinimize()
        tap(KeyEvent.KEYCODE_BUTTON_R1)
        click("Continue")
        assertEquals(Rationale.ASK, OnboardingSession.state.value?.rationale)

        tap(KeyEvent.KEYCODE_BUTTON_R1)
        tap(KeyEvent.KEYCODE_BUTTON_L1)
        tap(KeyEvent.KEYCODE_BUTTON_L1)

        assertEquals(RestoreTrigger.NOTIFICATION, OnboardingSession.state.value?.restorePick)
        assertEquals(Rationale.ASK, OnboardingSession.state.value?.rationale)
        assertNull(shadowOf(activity).lastRequestedPermission)
    }

    @Test
    fun backOnWelcomeClosesTheBottomPreviewOfAFirstRun() {
        var closes = 0
        OnboardingSession.registerClosePreview { closes++ }
        launch()

        activity.onBackPressedDispatcher.onBackPressed()

        assertEquals(1, closes)
        assertNotNull(OnboardingSession.state.value)
    }

    @Test
    fun cancellingARerunLeavesTheBottomScreenOpen() {
        var closes = 0
        OnboardingSession.registerClosePreview { closes++ }
        launch(rerun = true)

        activity.onBackPressedDispatcher.onBackPressed()

        assertEquals(0, closes)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val LAUNCH_DISPLAY_ID = "android.activity.launchDisplayId"
    }
}
