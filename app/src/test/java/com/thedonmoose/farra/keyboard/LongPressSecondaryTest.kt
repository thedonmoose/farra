package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongPressSecondaryTest {
    private val actions = mutableListOf<KeyboardAction>()
    private val secondaries = mutableListOf<Pair<String, String>>()
    private var nowMs = 1_000L
    private val engine = KeyboardEngine(
        layout = KeyboardLayouts.THUMB_FIRST_HYBRID,
        listener = KeyboardActionListener { actions += it },
        clockMs = { nowMs },
        onSecondaryTyped = { key, label -> secondaries += key.id to label },
    )

    private val shift = HidDescriptors.KEY_LEFT_SHIFT

    private fun key(layer: KeyboardLayer, id: String): KeySpec =
        KeyboardLayouts.THUMB_FIRST_HYBRID.layers.getValue(layer).flatMap { it.keys }.first { it.id == id }

    private val one get() = key(KeyboardLayer.PRIMARY, "primary_1")
    private val two get() = key(KeyboardLayer.PRIMARY, "primary_2")
    private val shiftKey get() = key(KeyboardLayer.PRIMARY, "primary_shift")

    private fun down(u: Int) = KeyboardAction.KeyDown(u)
    private fun up(u: Int) = KeyboardAction.KeyUp(u)

    private fun tick() = engine.fireDueLongPresses()

    @Test
    fun eligibilityCoversNonLetterShiftedKeysOnly() {
        assertTrue(one.supportsLongPressSecondary)
        assertTrue(key(KeyboardLayer.PRIMARY, "primary_comma").supportsLongPressSecondary)
        assertTrue(key(KeyboardLayer.SYMBOLS, "sym_minus").supportsLongPressSecondary)
        assertFalse(key(KeyboardLayer.PRIMARY, "primary_a").supportsLongPressSecondary)
        assertFalse(key(KeyboardLayer.SYMBOLS, "sym_at").supportsLongPressSecondary)
        assertFalse(shiftKey.supportsLongPressSecondary)
    }

    @Test
    fun pressEmitsNothingUntilReleaseOrTimeout() {
        engine.onPointerDown(0, one)
        assertTrue(actions.isEmpty())
        assertEquals(setOf("primary_1"), engine.snapshot.pressedKeyIds)
    }

    @Test
    fun releaseBeforeTimeoutTypesBase() {
        engine.onPointerDown(0, one)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS - 1
        tick()
        engine.onPointerUp(0)

        assertEquals(listOf(down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1)), actions)
        assertTrue(secondaries.isEmpty())
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
    }

    @Test
    fun holdToTimeoutTypesShiftedSecondaryOnceAndReleaseEmitsNothing() {
        engine.onPointerDown(0, one)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        tick()

        val expected = listOf(
            down(shift), down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1), up(shift),
        )
        assertEquals(expected, actions)
        assertEquals(listOf("primary_1" to "!"), secondaries)

        tick()
        nowMs += 1_000
        tick()
        engine.onPointerUp(0)
        assertEquals(expected, actions)
        assertEquals(1, secondaries.size)
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
    }

    @Test
    fun releaseAtExactTimeoutWithoutTickCountsAsLongPress() {
        engine.onPointerDown(0, one)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        engine.onPointerUp(0)

        assertEquals(
            listOf(down(shift), down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1), up(shift)),
            actions,
        )
    }

    @Test
    fun longPressDelayCountsDownToTimeout() {
        assertEquals(null, engine.longPressDelayMs())
        engine.onPointerDown(0, one)
        assertEquals(LONG_PRESS_SECONDARY_TIMEOUT_MS, engine.longPressDelayMs())
        nowMs += 100
        assertEquals(LONG_PRESS_SECONDARY_TIMEOUT_MS - 100, engine.longPressDelayMs())
        nowMs += 1_000
        assertEquals(0L, engine.longPressDelayMs())
    }

    @Test
    fun tapWhileShiftHeldTypesBaseUnderHeldShift() {
        engine.onPointerDown(0, shiftKey)
        engine.onPointerDown(1, one)
        engine.onPointerUp(1)

        assertEquals(
            listOf(down(shift), down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1)),
            actions,
        )
    }

    @Test
    fun longPressWhileShiftHeldTypesUnshiftedAndRestoresShift() {
        engine.onPointerDown(0, shiftKey)
        engine.onPointerDown(1, one)
        actions.clear()
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        tick()

        assertEquals(
            listOf(up(shift), down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1), down(shift)),
            actions,
        )
        assertEquals(listOf("primary_1" to "1"), secondaries)

        engine.onPointerUp(1)
        engine.onPointerUp(0)
        assertEquals(up(shift), actions.last())
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
    }

    @Test
    fun shiftRefCountsStayConsistentWhenShiftedSymbolAlsoHoldsShift() {
        val at = key(KeyboardLayer.SYMBOLS, "sym_at")
        engine.onPointerDown(0, shiftKey)
        engine.onPointerDown(1, at)
        engine.onPointerDown(2, one)
        actions.clear()
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        tick()
        engine.onPointerUp(2)
        engine.onPointerUp(1)
        engine.onPointerUp(0)

        assertEquals(
            listOf(
                up(shift), down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1), down(shift),
                up(HidDescriptors.KEY_2), up(shift),
            ),
            actions,
        )
    }

    @Test
    fun rolloverCommitsPendingTapBeforeNewKey() {
        engine.onPointerDown(0, one)
        engine.onPointerDown(1, key(KeyboardLayer.PRIMARY, "primary_a"))
        engine.onPointerUp(0)
        engine.onPointerUp(1)

        assertEquals(
            listOf(
                down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1),
                down(HidDescriptors.KEY_A), up(HidDescriptors.KEY_A),
            ),
            actions,
        )
    }

    @Test
    fun rolloverBetweenTwoEligibleKeysKeepsPressOrder() {
        engine.onPointerDown(0, one)
        nowMs += 10
        engine.onPointerDown(1, two)
        engine.onPointerUp(0)
        engine.onPointerUp(1)

        assertEquals(
            listOf(
                down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1),
                down(HidDescriptors.KEY_2), up(HidDescriptors.KEY_2),
            ),
            actions,
        )
    }

    @Test
    fun rolloverAfterTimeoutCommitsSecondaryNotTap() {
        engine.onPointerDown(0, one)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS + 5
        engine.onPointerDown(1, key(KeyboardLayer.PRIMARY, "primary_a"))

        assertEquals(
            listOf(down(shift), down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1), up(shift), down(HidDescriptors.KEY_A)),
            actions,
        )
        assertEquals(listOf("primary_1" to "!"), secondaries)
    }

    @Test
    fun modifierPressCommitsPendingTapFirst() {
        engine.onPointerDown(0, one)
        engine.onPointerDown(1, shiftKey)

        assertEquals(
            listOf(down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1), down(shift)),
            actions,
        )
    }

    @Test
    fun layerSwitchCommitsPendingTapAndSwitches() {
        val toSymbols = engine.currentRows().flatMap { it.keys }
            .first { (it.behavior as? KeyBehavior.SwitchLayer)?.targetLayer == KeyboardLayer.SYMBOLS }
        engine.onPointerDown(0, one)
        engine.onPointerDown(1, toSymbols)

        assertEquals(listOf(down(HidDescriptors.KEY_1), up(HidDescriptors.KEY_1)), actions)
        assertEquals(KeyboardLayer.SYMBOLS, engine.snapshot.activeLayer)
        engine.onPointerUp(0)
        assertEquals(2, actions.size)
    }

    @Test
    fun resetWhilePendingEmitsNothingAndDiscardsPending() {
        engine.onPointerDown(0, one)
        engine.reset(resetLayer = true)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS * 2
        tick()
        engine.onPointerUp(0)

        assertTrue(actions.isEmpty())
        assertTrue(secondaries.isEmpty())
        assertEquals(null, engine.longPressDelayMs())
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
    }

    @Test
    fun liftingShiftBeforePendingKeyCommitsItUnderShift() {
        engine.onPointerDown(0, shiftKey)
        engine.onPointerDown(1, one)
        engine.onPointerUp(0)
        engine.onPointerUp(1)
        assertEquals(
            listOf(
                down(shift),
                down(HidDescriptors.KEY_1),
                up(HidDescriptors.KEY_1),
                up(shift),
            ),
            actions,
        )
    }

    @Test
    fun liftingCapsLockTapDoesNotCommitPendingKey() {
        engine.onPointerDown(0, shiftKey)
        engine.onPointerUp(0)
        engine.onPointerDown(0, shiftKey)
        engine.onPointerDown(1, one)
        engine.onPointerUp(0)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        tick()
        assertEquals(listOf("primary_1" to "!"), secondaries)
    }

    @Test
    fun liftingRequiresShiftKeyBeforePendingKeyCommitsItUnderShift() {
        val at = key(KeyboardLayer.SYMBOLS, "sym_at")
        val slash = key(KeyboardLayer.SYMBOLS, "sym_slash")
        val slashUsage = (slash.behavior as KeyBehavior.HidKey).usageCode
        engine.onPointerDown(0, at)
        engine.onPointerDown(1, slash)
        engine.onPointerUp(0)
        engine.onPointerUp(1)
        val shiftUpIndex = actions.indexOf(up(shift))
        assertTrue(actions.indexOf(up(slashUsage)) in 0 until shiftUpIndex)
    }

    @Test
    fun pendingKeyBetweenShiftTapsCancelsDoubleTap() {
        engine.onPointerDown(0, shiftKey)
        engine.onPointerUp(0)
        engine.onPointerDown(1, one)
        engine.onPointerUp(1)
        engine.onPointerDown(0, shiftKey)
        engine.onPointerUp(0)
        assertFalse(KeyboardAction.KeyDown(HidDescriptors.KEY_CAPS_LOCK) in actions)
    }

    @Test
    fun resetAfterLongPressFiredEmitsNothingMore() {
        engine.onPointerDown(0, one)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        tick()
        val before = actions.toList()
        engine.reset()
        assertEquals(before, actions)
    }

    @Test
    fun lettersKeepImmediateDownAndHoldIndefinitely() {
        val a = key(KeyboardLayer.PRIMARY, "primary_a")
        engine.onPointerDown(0, a)
        assertEquals(listOf(down(HidDescriptors.KEY_A)), actions)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS * 5
        tick()
        assertEquals(listOf(down(HidDescriptors.KEY_A)), actions)
        engine.onPointerUp(0)
        assertEquals(listOf(down(HidDescriptors.KEY_A), up(HidDescriptors.KEY_A)), actions)
        assertTrue(secondaries.isEmpty())
    }

    @Test
    fun ineligibleKeysKeepImmediateBehavior() {
        val at = key(KeyboardLayer.SYMBOLS, "sym_at")
        engine.onPointerDown(0, at)
        assertEquals(listOf(down(shift), down(HidDescriptors.KEY_2)), actions)
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS * 2
        tick()
        engine.onPointerUp(0)
        assertEquals(
            listOf(down(shift), down(HidDescriptors.KEY_2), up(HidDescriptors.KEY_2), up(shift)),
            actions,
        )
    }

    @Test
    fun symbolsBasePunctuationLongPressTypesItsShiftedValue() {
        engine.onPointerDown(0, key(KeyboardLayer.SYMBOLS, "sym_slash"))
        nowMs += LONG_PRESS_SECONDARY_TIMEOUT_MS
        tick()
        assertEquals(
            listOf(down(shift), down(HidDescriptors.KEY_SLASH), up(HidDescriptors.KEY_SLASH), up(shift)),
            actions,
        )
        assertEquals(listOf("sym_slash" to "?"), secondaries)
    }
}
