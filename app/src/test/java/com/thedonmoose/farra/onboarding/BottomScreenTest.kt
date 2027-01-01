package com.thedonmoose.farra.onboarding

import android.app.ActivityOptions
import android.app.Application
import android.os.Looper
import android.view.Display
import android.view.WindowManager
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.thedonmoose.farra.FarraRuntime
import com.thedonmoose.farra.MainActivity
import com.thedonmoose.farra.settings.createSettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w832dp-h468dp-land-369dpi", application = Application::class)
class BottomScreenTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        ViewModelProvider.AndroidViewModelFactory::class.java
            .getDeclaredField("_instance")
            .apply { isAccessible = true }
            .set(null, null)
        FakeDevice().install()
        val store = createSettingsStore(app)
        store.save(store.load().copy(onboardingCompleted = true))
    }

    @After
    fun tearDown() {
        OnboardingSession.resetForTest()
        FarraRuntime.resetForTest()
    }

    private fun launchOnSecondScreen(): MainActivity {
        val id = ShadowDisplayManager.addDisplay("w538dp-h468dp-369dpi")
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(id).toBundle()
        val controller = Robolectric.buildActivity(MainActivity::class.java, null, options)
        controller.create().start().resume().visible()
        compose.waitForIdle()
        return controller.get().also { assertEquals(id, it.display?.displayId) }
    }

    private fun await(description: String) {
        val matcher = hasContentDescription(description)
        val deadline = System.currentTimeMillis() + 5_000
        while (compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) {
            check(System.currentTimeMillis() < deadline) { "Never showed $description" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun MainActivity.isFocusable(): Boolean =
        window.attributes.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE == 0

    @Test
    fun setupTakesOverTheBottomScreenUntilItEnds() {
        OnboardingSession.start(OnboardingState())
        val activity = launchOnSecondScreen()

        compose.onNodeWithContentDescription("Preview").assertExists()
        assertEquals(activity.display?.displayId, OnboardingSession.previewDisplayId)
        assertTrue(!activity.isFocusable())

        OnboardingSession.end()
        await("Settings")

        compose.onNodeWithContentDescription("Preview").assertDoesNotExist()
        assertTrue(!activity.isFocusable())
    }

    @Test
    fun theBottomPreviewCanBeClosedWithoutEndingSetup() {
        OnboardingSession.start(OnboardingState())
        val activity = launchOnSecondScreen()

        OnboardingSession.requestClosePreview()

        assertTrue(activity.isFinishing)
        assertNotNull(OnboardingSession.state.value)
    }

    @Test
    fun runSetupAgainOpensSetupOnTheTopScreen() {
        launchOnSecondScreen()
        await("Settings")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("ADVANCED").performScrollTo().performClick()
        generateSequence { shadowOf(app).nextStartedActivity }.count()

        compose.onNodeWithText("Run Setup Again").performScrollTo().performClick()
        compose.waitForIdle()

        val started = shadowOf(app).peekNextStartedActivity()
        val options = shadowOf(app).nextStartedActivityForResult.options
        assertEquals(OnboardingActivity::class.java.name, started.component?.className)
        assertEquals(Display.DEFAULT_DISPLAY, options?.getInt("android.activity.launchDisplayId", -1))
    }
}
