package com.thedonmoose.farra.ui

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UhidUiState
import com.thedonmoose.farra.touchpad.TouchpadAction
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.ui.theme.FarraTheme
import java.time.Duration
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
class BottomPadTouchTest {

    private sealed interface Event {
        data class Pad(val action: TouchpadAction) : Event
        data class Button(val mask: Int, val down: Boolean) : Event
    }

    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(HostActivityRule()).around(compose)

    private val events = mutableListOf<Event>()
    private var padPoint = Offset.Unspecified
    private var inputMode by mutableStateOf(InputMode.PAD)

    @Before
    fun showBottomPad() {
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
                    settings = AppSettings(padLayout = PadLayout.BOTTOM),
                    loaded = true,
                    inputMode = inputMode,
                    showDebugSheet = false,
                    onShowDebugSheetChange = {},
                    onInputModeChange = {},
                    onOpenSettings = {},
                    onMinimize = {},
                    onQuit = {},
                    onSelectBackendMode = {},
                    onTouchpadAction = { events += Event.Pad(it) },
                    onKeyboardAction = {},
                    onButtonHeld = { mask, down -> events += Event.Button(mask, down) },
                    onReleaseAll = {},
                    uhidCallbacks = UhidDebugCallbacks({}, {}, {}, { _, _ -> }, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}),
                )
            }
        }
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        padPoint = Offset(root.width * 0.4f, root.height * 0.25f)
    }

    @Test
    fun tapClicksLeft() {
        val result = touch {
            down(padPoint)
            advanceEventTime(TAP_MS)
            up()
        }

        assertEquals(listOf(pad(TouchpadAction.TapClick(HidDescriptors.BUTTON_LEFT))), result)
    }

    @Test
    fun twoFingerTapClicksRight() {
        val result = touch {
            down(PAD_FINGER, padPoint)
            down(SECOND_FINGER, padPoint + SECOND_FINGER_OFFSET)
            advanceEventTime(TAP_MS)
            up(PAD_FINGER)
            up(SECOND_FINGER)
        }

        assertEquals(listOf(pad(TouchpadAction.TapClick(HidDescriptors.BUTTON_RIGHT))), result)
    }

    @Test
    fun twoFingerDragScrollsBothAxes() {
        val vertical = touch { twoFingerDrag(Offset(0f, STEP_PX)) }.map { padAction(it) as TouchpadAction.Scroll }
        assertTrue(vertical.sumOf { it.vertical } > 0)
        assertEquals(0, vertical.sumOf { it.horizontal })

        val horizontal = touch { twoFingerDrag(Offset(STEP_PX, 0f)) }.map { padAction(it) as TouchpadAction.Scroll }
        assertTrue(horizontal.sumOf { it.horizontal } < 0)
        assertEquals(0, horizontal.sumOf { it.vertical })
    }

    @Test
    fun longPressThenMoveDrags() {
        val result = touch { down(padPoint) } + waitForLongPress() + touch {
            glide()
            up()
        }

        val actions = result.map(::padAction)
        assertEquals(TouchpadAction.DragStart, actions.first())
        assertEquals(TouchpadAction.DragEnd, actions.last())
        assertTrue(actions.drop(1).dropLast(1).sumOf { (it as TouchpadAction.Move).dx } > 0)
    }

    @Test
    fun buttonsPressAndRelease() {
        for ((label, mask) in BUTTONS) {
            val result = touch {
                down(buttonCenter(label))
                advanceEventTime(TAP_MS)
                up()
            }

            assertEquals(listOf(Event.Button(mask, true), Event.Button(mask, false)), result)
        }
    }

    @Test
    fun buttonsStayHeldAfterSlidingOffUntilLift() {
        val freeGlide = touch { padGlide() }

        for ((label, mask) in BUTTONS) {
            val otherButton = buttonCenter(BUTTONS.keys.single { it != label })

            val slide = touch {
                down(BUTTON_FINGER, buttonCenter(label))
                for (target in listOf(padPoint + SECOND_FINGER_OFFSET, otherButton, OUTSIDE_SCREEN)) {
                    moveTo(BUTTON_FINGER, target)
                }
            }
            assertEquals(label, listOf(Event.Button(mask, true)), slide)

            assertEquals(label, freeGlide, touch { padGlide() })
            assertEquals(label, listOf(Event.Button(mask, false)), touch { up(BUTTON_FINGER) })
        }
    }

    @Test
    fun cancelReleasesButtonAfterSlidingOff() {
        for ((label, mask) in BUTTONS) {
            val slide = touch {
                down(BUTTON_FINGER, buttonCenter(label))
                moveTo(BUTTON_FINGER, padPoint)
            }
            assertEquals(label, listOf(Event.Button(mask, true)), slide)

            assertEquals(label, listOf(Event.Button(mask, false)), touch { cancel() })
        }
    }

    @Test
    fun glidesNormallyWhileButtonIsHeld() {
        val freeGlide = touch { padGlide() }
        assertTrue(cursorTravel(freeGlide) > 0)

        for ((label, mask) in BUTTONS) {
            val heldGlide = touch {
                down(BUTTON_FINGER, buttonCenter(label))
                advanceEventTime(HOLD_MS)
                padGlide()
                advanceEventTime(HOLD_MS)
                up(BUTTON_FINGER)
            }

            assertEquals(label, listOf(Event.Button(mask, true)) + freeGlide + Event.Button(mask, false), heldGlide)
        }
    }

    @Test
    fun pressingButtonMidGlideDoesNotInterruptCursor() {
        val freeGlide = touch {
            down(PAD_FINGER, padPoint)
            glide(steps = GLIDE_STEPS * 3)
            up(PAD_FINGER)
        }

        for ((label, mask) in BUTTONS) {
            val result = touch {
                down(PAD_FINGER, padPoint)
                glide()
                down(BUTTON_FINGER, buttonCenter(label))
                glide()
                up(BUTTON_FINGER)
                glide()
                up(PAD_FINGER)
            }

            assertEquals(label, freeGlide, result.filterIsInstance<Event.Pad>())
            assertEquals(
                label,
                listOf(Event.Button(mask, true), Event.Button(mask, false)),
                result.filterIsInstance<Event.Button>(),
            )
            val whileHeld = result.subList(
                result.indexOf(Event.Button(mask, true)),
                result.indexOf(Event.Button(mask, false)),
            )
            assertTrue(label, cursorTravel(whileHeld.drop(1)) > 0)
        }
    }

    @Test
    fun twoFingerScrollWorksWhileButtonIsHeld() {
        val freeScroll = touch { twoFingerDrag(Offset(0f, STEP_PX)) }

        val result = touch {
            down(BUTTON_FINGER, buttonCenter("Left"))
            twoFingerDrag(Offset(0f, STEP_PX))
            up(BUTTON_FINGER)
        }

        assertEquals(freeScroll, result.filterIsInstance<Event.Pad>())
    }

    @Test
    fun padKeepsWorkingAcrossModeSwitches() {
        val freeGlide = touch { padGlide() }

        for (mode in listOf(InputMode.KEYS, InputMode.PAD)) {
            inputMode = mode
            compose.waitForIdle()

            assertEquals(mode.name, freeGlide, touch { padGlide() })
        }
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit): List<Event> {
        events.clear()
        compose.onRoot().performTouchInput(gesture)
        compose.waitForIdle()
        return events.toList()
    }

    private fun waitForLongPress(): List<Event> {
        events.clear()
        shadowOf(Looper.getMainLooper()).idleFor(LONG_PRESS_WAIT)
        return events.toList()
    }

    private fun buttonCenter(label: String): Offset =
        compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot.center

    private fun TouchInjectionScope.glide(steps: Int = GLIDE_STEPS) {
        repeat(steps) { moveBy(PAD_FINGER, Offset(STEP_PX, 0f)) }
    }

    private fun TouchInjectionScope.padGlide() {
        down(PAD_FINGER, padPoint)
        glide()
        up(PAD_FINGER)
    }

    private fun TouchInjectionScope.twoFingerDrag(step: Offset) {
        down(PAD_FINGER, padPoint)
        down(SECOND_FINGER, padPoint + SECOND_FINGER_OFFSET)
        repeat(GLIDE_STEPS) {
            updatePointerBy(PAD_FINGER, step)
            updatePointerBy(SECOND_FINGER, step)
            move()
        }
        up(PAD_FINGER)
        up(SECOND_FINGER)
    }

    private fun cursorTravel(events: List<Event>): Int = events.sumOf { (padAction(it) as TouchpadAction.Move).dx }

    private fun pad(action: TouchpadAction): Event = Event.Pad(action)

    private fun padAction(event: Event): TouchpadAction = (event as Event.Pad).action

    private companion object {
        const val PAD_FINGER = 0
        const val SECOND_FINGER = 1
        const val BUTTON_FINGER = 2
        const val TAP_MS = 60L
        const val HOLD_MS = 300L
        const val STEP_PX = 20f
        const val GLIDE_STEPS = 8
        val SECOND_FINGER_OFFSET = Offset(150f, 0f)
        val OUTSIDE_SCREEN = Offset(-50f, -50f)
        val LONG_PRESS_WAIT: Duration = Duration.ofMillis(AppSettings.DEFAULT_LONG_PRESS_DRAG_TIMEOUT_MS + 100L)
        val BUTTONS = mapOf("Left" to HidDescriptors.BUTTON_LEFT, "Right" to HidDescriptors.BUTTON_RIGHT)
    }
}
