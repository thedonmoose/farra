package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LongPressStickyTest {
    private val actions = mutableListOf<KeyboardAction>()
    private val secondaries = mutableListOf<Pair<String, String>>()
    private var nowMs = 1_000L
    private val engine = KeyboardEngine(
        listener = KeyboardActionListener { actions += it },
        stickyModifiers = true,
        clockMs = { nowMs },
        onSecondaryTyped = { key, label -> secondaries += key.id to label },
    )

    private fun key(id: String): KeySpec =
        KeyboardLayouts.THUMB_FIRST_HYBRID.layers.values
            .flatMap { rows -> rows.flatMap { it.keys } }
            .first { it.id == id }

    private val one = key("primary_1")
    private val shiftKey = key("primary_shift")
    private val ctrlKey = key("primary_ctrl")

    private fun down(u: Int) = KeyboardAction.KeyDown(u)
    private fun up(u: Int) = KeyboardAction.KeyUp(u)

    private fun tap(k: KeySpec, pointerId: Int = 0) {
        engine.onPointerDown(pointerId, k)
        engine.onPointerUp(pointerId)
    }

    @Test
    fun shortTapWithLatchedShiftTypesShiftedBaseAndConsumesLatch() {
        tap(shiftKey)
        nowMs += SHIFT_DOUBLE_TAP_WINDOW_MS + 1
        tap(one)
        assertEquals(
            listOf(
                down(HidDescriptors.KEY_LEFT_SHIFT),
                down(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_LEFT_SHIFT),
            ),
            actions,
        )
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun longPressWithLatchedShiftTypesUnshiftedBaseAndConsumesLatch() {
        tap(shiftKey)
        engine.onPointerDown(1, one)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        engine.fireDueLongPresses()
        assertEquals(listOf("primary_1" to "1"), secondaries)
        assertTrue(engine.snapshot.latchedUsages.isEmpty())

        engine.onPointerUp(1)
        assertEquals(
            listOf(
                down(HidDescriptors.KEY_LEFT_SHIFT),
                up(HidDescriptors.KEY_LEFT_SHIFT),
                down(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_1),
                down(HidDescriptors.KEY_LEFT_SHIFT),
                up(HidDescriptors.KEY_LEFT_SHIFT),
            ),
            actions,
        )
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun longPressWithLatchedCtrlTypesSecondaryUnderCtrlAndConsumesLatch() {
        tap(ctrlKey)
        engine.onPointerDown(1, one)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        engine.onPointerUp(1)
        assertEquals(
            listOf(
                down(HidDescriptors.KEY_LEFT_CTRL),
                down(HidDescriptors.KEY_LEFT_SHIFT),
                down(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_LEFT_SHIFT),
                up(HidDescriptors.KEY_LEFT_CTRL),
            ),
            actions,
        )
        assertEquals(listOf("primary_1" to "!"), secondaries)
    }

    @Test
    fun committedPendingTapConsumesLatchBeforeNextKey() {
        tap(shiftKey)
        engine.onPointerDown(1, one)
        engine.onPointerDown(2, key("primary_a"))
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
        engine.onPointerUp(2)
        engine.onPointerUp(1)
        assertEquals(
            listOf(
                down(HidDescriptors.KEY_LEFT_SHIFT),
                down(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_LEFT_SHIFT),
                down(HidDescriptors.KEY_A),
                up(HidDescriptors.KEY_A),
            ),
            actions,
        )
    }

    @Test
    fun liftingChordedCtrlBeforePendingKeyCommitsItUnderCtrl() {
        engine.onPointerDown(0, ctrlKey)
        engine.onPointerDown(1, one)
        engine.onPointerUp(0)
        engine.onPointerUp(1)
        assertEquals(
            listOf(
                down(HidDescriptors.KEY_LEFT_CTRL),
                down(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_LEFT_CTRL),
            ),
            actions,
        )
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun resetDropsPendingKeyAndReleasesLatch() {
        tap(ctrlKey)
        engine.onPointerDown(1, one)
        actions.clear()
        engine.reset()
        assertEquals(listOf(up(HidDescriptors.KEY_LEFT_CTRL)), actions)
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
    }
}
