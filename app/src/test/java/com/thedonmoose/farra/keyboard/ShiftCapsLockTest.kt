package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftCapsLockTest {
    private val actions = mutableListOf<KeyboardAction>()
    private var now = 1_000L
    private val engine = KeyboardEngine(
        listener = KeyboardActionListener { actions += it },
        clockMs = { now },
    )
    private val keys = KeyboardLayouts.THUMB_FIRST_HYBRID.layers.values
        .flatMap { rows -> rows.flatMap { it.keys } }
    private fun key(id: String) = keys.first { it.id == id }
    private val shift = key("primary_shift")

    private fun tap(k: KeySpec, holdMs: Long = 50) {
        engine.onPointerDown(1, k)
        now += holdMs
        engine.onPointerUp(1)
    }

    private val shiftDown = KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT)
    private val shiftUp = KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT)
    private val capsDown = KeyboardAction.KeyDown(HidDescriptors.KEY_CAPS_LOCK)
    private val capsUp = KeyboardAction.KeyUp(HidDescriptors.KEY_CAPS_LOCK)

    @Test
    fun secondTapWithinWindowTogglesCapsInsteadOfShift() {
        tap(shift)
        now += SHIFT_DOUBLE_TAP_WINDOW_MS
        tap(shift)
        assertEquals(listOf(shiftDown, shiftUp, capsDown, capsUp), actions)
    }

    @Test
    fun secondTapAfterWindowIsMomentaryShift() {
        tap(shift)
        now += SHIFT_DOUBLE_TAP_WINDOW_MS + 1
        tap(shift)
        assertEquals(listOf(shiftDown, shiftUp, shiftDown, shiftUp), actions)
    }

    @Test
    fun differentShiftKeysDoNotDoubleTap() {
        tap(shift)
        engine.onPointerDown(1, key("primary_symbols"))
        engine.onPointerUp(1)
        engine.onPointerDown(1, key("sym_abc"))
        engine.onPointerUp(1)
        tap(key("sym_shift"))
        assertFalse(capsDown in actions)
    }

    @Test
    fun shiftUsedAsModifierIsNotATap() {
        engine.onPointerDown(1, shift)
        engine.onPointerDown(2, key("primary_a"))
        engine.onPointerUp(2)
        engine.onPointerUp(1)
        now += 100
        tap(shift)
        assertFalse(capsDown in actions)
    }

    @Test
    fun keyBetweenShiftTapsCancelsDoubleTap() {
        tap(shift)
        tap(key("primary_a"))
        tap(shift)
        assertFalse(capsDown in actions)
    }

    @Test
    fun capsTapDoesNotActivateShiftOrLeaveItStuck() {
        tap(shift)
        engine.onPointerDown(1, shift)
        assertFalse(engine.snapshot.shiftActive)
        assertTrue("primary_shift" in engine.snapshot.pressedKeyIds)
        engine.onPointerUp(1)
        assertEquals(
            listOf(shiftDown, shiftUp, capsDown, capsUp),
            actions,
        )
    }

    @Test
    fun eachDoubleTapTogglesAndTripleTapStartsOver() {
        tap(shift); tap(shift)
        tap(shift); tap(shift)
        assertEquals(2, actions.count { it == capsDown })
        assertEquals(2, actions.count { it == capsUp })
        assertEquals(2, actions.count { it == shiftDown })
    }

    @Test
    fun resetWhileCapsHeldReleasesCapsAndClearsDetector() {
        tap(shift)
        engine.onPointerDown(1, shift)
        engine.reset()
        assertEquals(capsUp, actions.last())
        actions.clear()
        tap(shift)
        assertEquals(listOf(shiftDown, shiftUp), actions)
    }

    @Test
    fun shiftActiveTracksHeldShiftKey() {
        assertFalse(engine.snapshot.shiftActive)
        engine.onPointerDown(1, shift)
        assertTrue(engine.snapshot.shiftActive)
        engine.onPointerUp(1)
        assertFalse(engine.snapshot.shiftActive)
    }

    @Test
    fun shiftedSymbolKeysDoNotCountAsShiftActive() {
        engine.onPointerDown(1, key("primary_symbols"))
        engine.onPointerUp(1)
        engine.onPointerDown(1, key("sym_at"))
        assertFalse(engine.snapshot.shiftActive)
    }

    @Test
    fun singleTapShiftDisengagesCapsLockAndClearsDoubleTap() {
        engine.capsLockOn = true
        tap(shift)
        assertEquals(listOf(shiftDown, shiftUp, capsDown, capsUp), actions)

        actions.clear()
        engine.capsLockOn = false
        now += 50
        tap(shift)
        assertEquals(listOf(shiftDown, shiftUp), actions)
    }

    @Test
    fun chordedShiftWhileCapsLockOnDoesNotDisengageCapsLock() {
        engine.capsLockOn = true
        engine.onPointerDown(1, shift)
        engine.onPointerDown(2, key("primary_a"))
        engine.onPointerUp(2)
        engine.onPointerUp(1)
        assertEquals(
            listOf(
                shiftDown,
                KeyboardAction.KeyDown(HidDescriptors.KEY_A),
                KeyboardAction.KeyUp(HidDescriptors.KEY_A),
                shiftUp,
            ),
            actions,
        )
    }

    @Test
    fun resetWhileShiftHeldWithCapsLockOnDoesNotToggleCapsLock() {
        engine.capsLockOn = true
        engine.onPointerDown(1, shift)
        actions.clear()
        engine.reset()
        assertEquals(listOf(shiftUp), actions)
    }

    @Test
    fun capsLockClearedBeforeShiftReleaseDoesNotToggleCapsLock() {
        engine.capsLockOn = true
        engine.onPointerDown(1, shift)
        engine.capsLockOn = false
        engine.onPointerUp(1)
        assertEquals(listOf(shiftDown, shiftUp), actions)
    }

    @Test
    fun switchingToSymbolsWhileCapsLockOnDisengagesCapsLock() {
        engine.capsLockOn = true
        tap(key("primary_symbols"))
        assertEquals(KeyboardLayer.SYMBOLS, engine.snapshot.activeLayer)
        assertEquals(listOf(capsDown, capsUp), actions)

        actions.clear()
        engine.capsLockOn = false
        tap(key("sym_abc"))
        assertEquals(KeyboardLayer.PRIMARY, engine.snapshot.activeLayer)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun switchingBackToPrimaryWhileCapsLockOnDisengagesCapsLock() {
        tap(key("primary_symbols"))
        engine.capsLockOn = true
        actions.clear()

        tap(key("sym_abc"))
        assertEquals(KeyboardLayer.PRIMARY, engine.snapshot.activeLayer)
        assertEquals(listOf(capsDown, capsUp), actions)
    }
}
