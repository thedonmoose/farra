package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickyShiftCapsLockTest {
    private val actions = mutableListOf<KeyboardAction>()
    private var now = 1_000L
    private val engine = KeyboardEngine(
        listener = KeyboardActionListener { actions += it },
        stickyModifiers = true,
        clockMs = { now },
    )
    private val keys = KeyboardLayouts.THUMB_FIRST_HYBRID.layers.values
        .flatMap { rows -> rows.flatMap { it.keys } }
    private fun key(id: String) = keys.first { it.id == id }
    private val shift = key("primary_shift")
    private val ctrl = key("primary_ctrl")
    private val letterA = key("primary_a")
    private val digit1 = key("primary_1")

    private fun tap(k: KeySpec, pointerId: Int = 1, holdMs: Long = 50) {
        engine.onPointerDown(pointerId, k)
        now += holdMs
        engine.onPointerUp(pointerId)
    }

    private val shiftDown = KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT)
    private val shiftUp = KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT)
    private val capsDown = KeyboardAction.KeyDown(HidDescriptors.KEY_CAPS_LOCK)
    private val capsUp = KeyboardAction.KeyUp(HidDescriptors.KEY_CAPS_LOCK)
    private val aDown = KeyboardAction.KeyDown(HidDescriptors.KEY_A)
    private val aUp = KeyboardAction.KeyUp(HidDescriptors.KEY_A)

    @Test
    fun latchedShiftDrivesShiftedLabelsUntilConsumed() {
        tap(shift)
        assertTrue(engine.snapshot.shiftActive)
        assertEquals("A", resolveKeyLabel(letterA, engine.snapshot.shiftActive).label)
        assertEquals(ResolvedKeyLabel("!", "1"), resolveKeyLabel(digit1, engine.snapshot.shiftActive))

        tap(letterA)
        assertFalse(engine.snapshot.shiftActive)
        assertEquals("a", resolveKeyLabel(letterA, engine.snapshot.shiftActive).label)
        assertEquals(listOf(shiftDown, aDown, aUp, shiftUp), actions)
    }

    @Test
    fun latchedShiftWithCapsLockOnShowsLowercaseLetters() {
        tap(shift)
        assertEquals("a", resolveKeyLabel(letterA, engine.snapshot.shiftActive, capsLockOn = true).label)
    }

    @Test
    fun capsLockPreviewKeepsCapturedLabelAfterStickyShiftConsumed() {
        val tracker = KeypressPreviewTracker()
        tap(shift)
        engine.onPointerDown(1, letterA)
        val pressedLabel = resolveKeyLabel(
            key = letterA,
            shiftActive = engine.snapshot.shiftActive,
            capsLockOn = true,
        ).label
        assertEquals("a", pressedLabel)
        tracker.press(1, letterA, label = pressedLabel)

        engine.onPointerUp(1)
        tracker.release(1, nowMs = now)
        assertFalse(engine.snapshot.shiftActive)
        assertEquals("A", resolveKeyLabel(letterA, engine.snapshot.shiftActive, capsLockOn = true).label)
        assertEquals("a", tracker.labelFor(letterA.id))
    }

    @Test
    fun doubleTapReleasesShiftLatchAndTogglesCaps() {
        tap(shift)
        now += SHIFT_DOUBLE_TAP_WINDOW_MS
        tap(shift)
        assertEquals(listOf(shiftDown, shiftUp, capsDown, capsUp), actions)
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
        assertFalse(engine.snapshot.shiftActive)

        actions.clear()
        tap(letterA)
        assertEquals(listOf(aDown, aUp), actions)
    }

    @Test
    fun shiftTapAfterCapsLatchesAgainWithBalancedRefCounts() {
        tap(shift)
        tap(shift)
        actions.clear()

        tap(shift)
        assertEquals(setOf(HidDescriptors.KEY_LEFT_SHIFT), engine.snapshot.latchedUsages)
        tap(letterA)
        assertEquals(listOf(shiftDown, aDown, aUp, shiftUp), actions)

        actions.clear()
        engine.reset()
        assertTrue(actions.isEmpty())
    }

    @Test
    fun capsTapKeepsOtherLatchedModifiers() {
        tap(ctrl)
        tap(shift)
        tap(shift)
        assertEquals(setOf(HidDescriptors.KEY_LEFT_CTRL), engine.snapshot.latchedUsages)

        actions.clear()
        tap(letterA)
        assertEquals(
            listOf(aDown, aUp, KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL)),
            actions,
        )
    }

    @Test
    fun keyBetweenShiftTapsCancelsDoubleTap() {
        tap(shift)
        tap(letterA)
        tap(shift)
        assertFalse(capsDown in actions)
        assertTrue(engine.snapshot.shiftActive)
    }

    @Test
    fun resetReleasesLatchedShiftAndHeldCapsAndClearsDetector() {
        tap(ctrl)
        tap(shift)
        engine.onPointerDown(1, shift)
        assertTrue(capsDown in actions)

        actions.clear()
        engine.reset()
        assertEquals(listOf(capsUp, KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL)), actions)
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
        assertFalse(engine.snapshot.shiftActive)

        actions.clear()
        tap(shift)
        assertEquals(listOf(shiftDown), actions)
        assertTrue(engine.snapshot.shiftActive)
    }

    @Test
    fun resetReleasesLatchedShift() {
        tap(shift)
        actions.clear()
        engine.reset()
        assertEquals(listOf(shiftUp), actions)
        assertFalse(engine.snapshot.shiftActive)
    }

    @Test
    fun switchingToHoldClearsLatchedShiftActive() {
        tap(shift)
        engine.stickyModifiers = false
        assertFalse(engine.snapshot.shiftActive)
        assertEquals(shiftUp, actions.last())
    }

    @Test
    fun singleTapShiftWhileCapsLockOnDisengagesWithoutLatching() {
        engine.capsLockOn = true
        tap(shift)
        assertEquals(listOf(shiftDown, shiftUp, capsDown, capsUp), actions)
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
        assertFalse(engine.snapshot.shiftActive)

        actions.clear()
        engine.capsLockOn = false
        now += 50
        tap(shift)
        assertEquals(listOf(shiftDown), actions)
        assertEquals(setOf(HidDescriptors.KEY_LEFT_SHIFT), engine.snapshot.latchedUsages)
    }

    @Test
    fun singleTapShiftWhileCapsLockOnKeepsOtherLatchedModifiers() {
        tap(ctrl)
        engine.capsLockOn = true
        actions.clear()

        tap(shift)
        assertEquals(listOf(shiftDown, shiftUp, capsDown, capsUp), actions)
        assertEquals(setOf(HidDescriptors.KEY_LEFT_CTRL), engine.snapshot.latchedUsages)
    }

    @Test
    fun chordedShiftWhileCapsLockOnDoesNotDisengageOrLatch() {
        engine.capsLockOn = true
        engine.onPointerDown(1, shift)
        engine.onPointerDown(2, letterA)
        engine.onPointerUp(2)
        engine.onPointerUp(1)
        assertEquals(listOf(shiftDown, aDown, aUp, shiftUp), actions)
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun singleTapShiftWhileCapsLockOnUnlatchesExistingShiftAndDisengages() {
        tap(shift)
        engine.capsLockOn = true
        actions.clear()

        tap(shift)
        assertEquals(listOf(shiftUp, capsDown, capsUp), actions)
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
        assertFalse(engine.snapshot.shiftActive)
    }

    @Test
    fun switchingToSymbolsWhileCapsLockOnDisengagesAndKeepsOtherLatches() {
        tap(ctrl)
        engine.capsLockOn = true
        actions.clear()

        tap(key("primary_symbols"))
        assertEquals(KeyboardLayer.SYMBOLS, engine.snapshot.activeLayer)
        assertEquals(listOf(capsDown, capsUp), actions)
        assertEquals(setOf(HidDescriptors.KEY_LEFT_CTRL), engine.snapshot.latchedUsages)
    }
}
