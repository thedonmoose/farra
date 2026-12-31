package com.thedonmoose.farra.ui

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendIdentity
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UhidCommandBridge
import com.thedonmoose.farra.shizuku.UhidUiState
import com.thedonmoose.farra.touchpad.TouchpadAction
import com.thedonmoose.farra.uhid.HidBackend
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.ui.theme.FarraTheme
import java.time.Duration
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w538dp-h468dp-369dpi", application = Application::class)
class PadLayoutsTouchTest {

    private sealed interface Event {
        data class Pad(val action: TouchpadAction) : Event
        data class Button(val mask: Int, val down: Boolean) : Event
        data class Key(val action: KeyboardAction) : Event
    }

    private data class Surface(
        val name: String,
        val settings: AppSettings,
        val mode: InputMode,
    )

    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(HostActivityRule()).around(compose)

    private val events = mutableListOf<Event>()
    private val buttonReports = Collections.synchronizedList(mutableListOf<Pair<Int, Boolean>>())
    private val bridge = UhidCommandBridge(MutableStateFlow(BackendUiState()), sleeper = {})
    private var settings by mutableStateOf(AppSettings())
    private var inputMode by mutableStateOf(InputMode.PAD)

    @Before
    fun showTouchpadScreen() {
        bridge.attachReady(RecordingBackend(), ActiveBackend.DIRECT_UINPUT, BackendIdentity(1, 1))
        val connected = ConnectionState.Connected(
            backend = ActiveBackend.DIRECT_UINPUT,
            uid = 1,
            pid = 1,
            shizukuVersion = null,
            uhid = UhidUiState(uhidReady = true),
        )
        compose.setContent {
            FarraTheme {
                TouchpadScreen(
                    uiState = BackendUiState(connection = connected),
                    connected = connected,
                    settings = settings,
                    loaded = true,
                    inputMode = inputMode,
                    showDebugSheet = false,
                    onShowDebugSheetChange = {},
                    onInputModeChange = {},
                    onOpenSettings = {},
                    onMinimize = {},
                    onQuit = {},
                    onSelectBackendMode = {},
                    onTouchpadAction = {
                        events += Event.Pad(it)
                        forward(it)
                    },
                    onKeyboardAction = { events += Event.Key(it) },
                    onButtonHeld = { mask, down ->
                        events += Event.Button(mask, down)
                        bridge.setButtonHeld(mask, down)
                    },
                    onReleaseAll = {},
                    uhidCallbacks = UhidDebugCallbacks({}, {}, {}, { _, _ -> }, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}),
                )
            }
        }
    }

    @After
    fun releaseBridge() {
        bridge.release()
    }

    @Test
    fun cursorGlidesWhileAButtonIsHeld() {
        for (surface in BUTTON_SURFACES) {
            show(surface)
            val pad = padPoint(surface)
            val freeGlide = touch { glideFrom(pad) }
            assertTrue(surface.name, cursorTravel(freeGlide) > 0)

            for ((label, mask) in BUTTONS) {
                val button = center(label)
                val result = touch {
                    down(HOLD_FINGER, button)
                    advanceEventTime(HOLD_MS)
                    glideFrom(pad)
                    up(HOLD_FINGER)
                }

                assertEquals(
                    "${surface.name} $label",
                    listOf(Event.Button(mask, true)) + freeGlide + Event.Button(mask, false),
                    result,
                )
            }
        }
    }

    @Test
    fun tappingThePadWhileLeftIsHeldKeepsItContinuouslyDown() {
        for (surface in BUTTON_SURFACES + KEYS_STRIPS) {
            show(surface)
            val pad = padPoint(surface)
            buttonReports.clear()

            if (surface in BUTTON_SURFACES) {
                val button = center("Left")
                touch { down(HOLD_FINGER, button) }
                touch { tap(pad) }
                assertEquals(surface.name, listOf(LEFT to true), reports())
                touch { up(HOLD_FINGER) }
            } else {
                bridge.setButtonHeld(LEFT, true)
                touch { tap(pad) }
                assertEquals(surface.name, listOf(LEFT to true), reports())
                bridge.setButtonHeld(LEFT, false)
            }

            assertEquals(surface.name, listOf(LEFT to true, LEFT to false), reports())
        }
    }

    @Test
    fun twoFingerTappingWhileRightIsHeldKeepsItContinuouslyDown() {
        for (surface in BUTTON_SURFACES) {
            show(surface)
            val pad = padPoint(surface)
            val button = center("Right")
            buttonReports.clear()

            touch { down(HOLD_FINGER, button) }
            val tap = touch { twoFingerTap(pad) }
            assertEquals(surface.name, listOf<Event>(Event.Pad(TouchpadAction.TapClick(RIGHT))), tap)
            assertEquals(surface.name, listOf(RIGHT to true), reports())
            touch { up(HOLD_FINGER) }

            assertEquals(surface.name, listOf(RIGHT to true, RIGHT to false), reports())
        }
    }

    @Test
    fun tappingStillClicksTheButtonThatIsNotHeld() {
        for (surface in BUTTON_SURFACES) {
            show(surface)
            val pad = padPoint(surface)
            val button = center("Right")
            buttonReports.clear()

            touch { down(HOLD_FINGER, button) }
            touch { tap(pad) }
            touch { up(HOLD_FINGER) }

            assertEquals(
                surface.name,
                listOf(RIGHT to true, LEFT to true, LEFT to false, RIGHT to false),
                reports(),
            )
        }
    }

    @Test
    fun keysStripGlidesWhileAKeyIsHeld() {
        for (surface in KEYS_STRIPS) {
            show(surface)
            val pad = padPoint(surface)
            val freeGlide = touch { glideFrom(pad) }
            assertTrue(surface.name, cursorTravel(freeGlide) > 0)

            for (label in listOf("Ctrl", "a")) {
                val key = compose.onNodeWithText(label, useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot.center
                val result = touch {
                    down(HOLD_FINGER, key)
                    advanceEventTime(HOLD_MS)
                    glideFrom(pad)
                    up(HOLD_FINGER)
                }

                assertEquals("${surface.name} $label", freeGlide, result.filterIsInstance<Event.Pad>())
                assertEquals("${surface.name} $label", 2, result.filterIsInstance<Event.Key>().size)
            }
        }
    }

    @Test
    fun keysStripKeepsTapScrollRightClickAndLongPressDrag() {
        for (surface in KEYS_STRIPS) {
            show(surface)
            val pad = padPoint(surface)

            assertEquals(surface.name, listOf<Event>(Event.Pad(TouchpadAction.TapClick(LEFT))), touch { tap(pad) })
            assertEquals(
                surface.name,
                listOf<Event>(Event.Pad(TouchpadAction.TapClick(RIGHT))),
                touch { twoFingerTap(pad) },
            )

            val scroll = touch { twoFingerDrag(pad) }.map { padAction(it) as TouchpadAction.Scroll }
            assertTrue(surface.name, scroll.sumOf { it.vertical } > 0)

            events.clear()
            compose.onRoot().performTouchInput { down(PAD_FINGER, pad) }
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idleFor(LONG_PRESS_WAIT)
            val drag = events.toList() + touch {
                repeat(GLIDE_STEPS) { moveBy(PAD_FINGER, Offset(STEP_PX, 0f)) }
                up(PAD_FINGER)
            }
            assertEquals(surface.name, Event.Pad(TouchpadAction.DragStart), drag.first())
            assertEquals(surface.name, Event.Pad(TouchpadAction.DragEnd), drag.last())
            assertTrue(surface.name, cursorTravel(drag.drop(1).dropLast(1)) > 0)
        }
    }

    @Test
    fun dragStartingOnTheKeysStripStaysWithTheStripOverTheKeyboard() {
        for (surface in KEYS_STRIPS) {
            show(surface)
            val pad = padPoint(surface)
            val overKeys = center("Enter")

            val result = touch {
                down(PAD_FINGER, pad)
                repeat(GLIDE_STEPS) { moveBy(PAD_FINGER, (overKeys - pad) / GLIDE_STEPS.toFloat()) }
                up(PAD_FINGER)
            }

            assertTrue(surface.name, result.isNotEmpty())
            assertTrue(surface.name, result.all { it is Event.Pad && it.action is TouchpadAction.Move })
        }
    }

    private fun show(surface: Surface) {
        settings = surface.settings
        inputMode = surface.mode
        compose.waitForIdle()
    }

    private fun forward(action: TouchpadAction) {
        when (action) {
            is TouchpadAction.TapClick -> bridge.tapClick(action.buttonMask)
            TouchpadAction.DragStart -> bridge.setTouchpadDragHeld(true)
            TouchpadAction.DragEnd -> bridge.setTouchpadDragHeld(false)
            is TouchpadAction.Move, is TouchpadAction.Scroll -> Unit
        }
    }

    private fun reports(): List<Pair<Int, Boolean>> {
        val drained = CountDownLatch(1)
        bridge.submit { drained.countDown() }
        assertTrue(drained.await(2, TimeUnit.SECONDS))
        return buttonReports.toList()
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit): List<Event> {
        events.clear()
        compose.onRoot().performTouchInput {
            advanceEventTime(GESTURE_GAP_MS)
            gesture()
        }
        compose.waitForIdle()
        return events.toList()
    }

    private fun bounds(description: String): Rect =
        compose.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    private fun center(description: String): Offset = bounds(description).center

    private fun padPoint(surface: Surface): Offset {
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        if (surface.mode == InputMode.PAD) return Offset(root.width * 0.4f, root.height * 0.3f)
        if (surface.settings.keyboardLayout != KeyboardLayoutId.SPLIT_THUMB_HANDHELD) {
            return Offset(root.width * 0.4f, root.height * 0.25f)
        }
        val left = bounds("Left")
        val right = bounds("Right")
        return Offset((left.left + right.right) / 2f - STEP_PX * GLIDE_STEPS / 2f, left.top - left.height * 1.5f)
    }

    private fun TouchInjectionScope.glideFrom(start: Offset) {
        down(PAD_FINGER, start)
        repeat(GLIDE_STEPS) { moveBy(PAD_FINGER, Offset(STEP_PX, 0f)) }
        up(PAD_FINGER)
    }

    private fun TouchInjectionScope.tap(at: Offset) {
        down(PAD_FINGER, at)
        advanceEventTime(TAP_MS)
        up(PAD_FINGER)
    }

    private fun TouchInjectionScope.twoFingerTap(at: Offset) {
        down(PAD_FINGER, at)
        down(SECOND_FINGER, at + SECOND_FINGER_OFFSET)
        advanceEventTime(TAP_MS)
        up(PAD_FINGER)
        up(SECOND_FINGER)
    }

    private fun TouchInjectionScope.twoFingerDrag(at: Offset) {
        down(PAD_FINGER, at)
        down(SECOND_FINGER, at + SECOND_FINGER_OFFSET)
        repeat(GLIDE_STEPS) {
            updatePointerBy(PAD_FINGER, Offset(0f, STEP_PX))
            updatePointerBy(SECOND_FINGER, Offset(0f, STEP_PX))
            move()
        }
        up(PAD_FINGER)
        up(SECOND_FINGER)
    }

    private fun cursorTravel(events: List<Event>): Int = events.sumOf { (padAction(it) as TouchpadAction.Move).dx }

    private fun padAction(event: Event): TouchpadAction = (event as Event.Pad).action

    private inner class RecordingBackend : HidBackend {
        override fun ensureDevices(): String? = null
        override fun destroyDevices() = Unit
        override fun isReady(): Boolean = true
        override fun move(dx: Int, dy: Int) = Unit
        override fun button(buttonMask: Int, down: Boolean) {
            buttonReports += buttonMask to down
        }
        override fun scroll(vertical: Int, horizontal: Int) = Unit
        override fun key(usageCode: Int, down: Boolean) = Unit
        override fun releaseAll() = Unit
    }

    private companion object {
        const val PAD_FINGER = 0
        const val SECOND_FINGER = 1
        const val HOLD_FINGER = 2
        const val TAP_MS = 60L
        const val HOLD_MS = 300L
        const val GESTURE_GAP_MS = 1_000L
        const val STEP_PX = 14f
        const val GLIDE_STEPS = 8
        const val LEFT = HidDescriptors.BUTTON_LEFT
        const val RIGHT = HidDescriptors.BUTTON_RIGHT
        val SECOND_FINGER_OFFSET = Offset(70f, 0f)
        val LONG_PRESS_WAIT: Duration = Duration.ofMillis(AppSettings.DEFAULT_LONG_PRESS_DRAG_TIMEOUT_MS + 100L)
        val BUTTONS = mapOf("Left" to LEFT, "Right" to RIGHT)
        val BUTTON_SURFACES = listOf(
            Surface("Bottom", AppSettings(), InputMode.PAD),
            Surface("Spine L", AppSettings(padLayout = PadLayout.SPINE_LEFT), InputMode.PAD),
            Surface("Spine R", AppSettings(padLayout = PadLayout.SPINE_RIGHT), InputMode.PAD),
            Surface(
                "Center Spine",
                AppSettings(keyboardLayout = KeyboardLayoutId.SPLIT_THUMB_HANDHELD),
                InputMode.KEYS,
            ),
        )
        val KEYS_STRIPS = listOf(
            Surface("Thumb-First strip", AppSettings(), InputMode.KEYS),
            Surface(
                "65% strip",
                AppSettings(keyboardLayout = KeyboardLayoutId.MECHANICAL_65),
                InputMode.KEYS,
            ),
        )
    }
}
