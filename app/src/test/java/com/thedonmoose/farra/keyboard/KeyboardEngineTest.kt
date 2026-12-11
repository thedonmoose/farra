package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardEngineTest {
    private val actions = mutableListOf<KeyboardAction>()
    private val engine = KeyboardEngine(
        layout = KeyboardLayouts.THUMB_FIRST_HYBRID,
        listener = KeyboardActionListener { actions += it },
    )

    private fun key(layer: KeyboardLayer, id: String): KeySpec =
        KeyboardLayouts.THUMB_FIRST_HYBRID.layers
            .getValue(layer)
            .flatMap { it.keys }
            .first { it.id == id }

    @Test
    fun standardKeyDownAndUpEmitsExactActionsAndUpdatesPressedIds() {
        val keyA = key(KeyboardLayer.PRIMARY, "primary_a")

        assertTrue(engine.onPointerDown(pointerId = 1, key = keyA))
        assertEquals(listOf(KeyboardAction.KeyDown(HidDescriptors.KEY_A)), actions)
        assertEquals(setOf("primary_a"), engine.snapshot.pressedKeyIds)

        engine.onPointerUp(pointerId = 1)
        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_A),
                KeyboardAction.KeyUp(HidDescriptors.KEY_A),
            ),
            actions,
        )
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
    }

    @Test
    fun spacerIsIgnoredAndDuplicatePointerDownIsLocked() {
        val spacer = key(KeyboardLayer.PRIMARY, "primary_spacer_left")
        val keyA = key(KeyboardLayer.PRIMARY, "primary_a")
        val keyB = key(KeyboardLayer.PRIMARY, "primary_b")

        assertFalse(engine.onPointerDown(pointerId = 0, key = spacer))
        assertTrue(actions.isEmpty())
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())

        assertTrue(engine.onPointerDown(pointerId = 0, key = keyA))
        assertFalse(engine.onPointerDown(pointerId = 0, key = keyB))
        assertEquals(setOf("primary_a"), engine.snapshot.pressedKeyIds)
        assertEquals(listOf(KeyboardAction.KeyDown(HidDescriptors.KEY_A)), actions)

        engine.onPointerUp(pointerId = 0)
        engine.onPointerUp(pointerId = 99)
        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_A),
                KeyboardAction.KeyUp(HidDescriptors.KEY_A),
            ),
            actions,
        )
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
    }

    @Test
    fun multiTouchChordsEmitExpectedModifierAndKeySequences() {
        val shift = key(KeyboardLayer.PRIMARY, "primary_shift")
        val keyA = key(KeyboardLayer.PRIMARY, "primary_a")
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val keyC = key(KeyboardLayer.PRIMARY, "primary_c")
        val alt = key(KeyboardLayer.SYMBOLS, "sym_alt")
        val tab = key(KeyboardLayer.SYMBOLS, "sym_tab")
        val gui = key(KeyboardLayer.SYMBOLS, "sym_gui")
        val keyD = key(KeyboardLayer.PRIMARY, "primary_d")

        engine.onPointerDown(1, shift)
        engine.onPointerDown(2, keyA)
        assertEquals(setOf("primary_shift", "primary_a"), engine.snapshot.pressedKeyIds)
        engine.onPointerUp(2)
        engine.onPointerUp(1)

        engine.onPointerDown(1, ctrl)
        engine.onPointerDown(2, keyC)
        engine.onPointerUp(2)
        engine.onPointerUp(1)

        engine.onPointerDown(1, alt)
        engine.onPointerDown(2, tab)
        engine.onPointerUp(2)
        engine.onPointerUp(1)

        engine.onPointerDown(1, gui)
        engine.onPointerDown(2, keyD)
        engine.onPointerUp(2)
        engine.onPointerUp(1)

        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_A),
                KeyboardAction.KeyUp(HidDescriptors.KEY_A),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_CTRL),
                KeyboardAction.KeyDown(HidDescriptors.KEY_C),
                KeyboardAction.KeyUp(HidDescriptors.KEY_C),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL),
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_ALT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_TAB),
                KeyboardAction.KeyUp(HidDescriptors.KEY_TAB),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_ALT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_GUI),
                KeyboardAction.KeyDown(HidDescriptors.KEY_D),
                KeyboardAction.KeyUp(HidDescriptors.KEY_D),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_GUI),
            ),
            actions,
        )
    }

    @Test
    fun directShiftedSymbolsEmitShiftDownBaseDownBaseUpShiftUp() {
        val shiftedSamples = listOf(
            key(KeyboardLayer.SYMBOLS, "sym_at") to HidDescriptors.KEY_2,
            key(KeyboardLayer.SYMBOLS, "sym_gt") to HidDescriptors.KEY_DOT,
            key(KeyboardLayer.SYMBOLS, "sym_question") to HidDescriptors.KEY_SLASH,
            key(KeyboardLayer.SYMBOLS, "sym_bang") to HidDescriptors.KEY_1,
        )

        for ((spec, expectedUsage) in shiftedSamples) {
            actions.clear()
            assertTrue(engine.onPointerDown(1, spec))
            engine.onPointerUp(1)
            assertEquals(
                listOf(
                    KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                    KeyboardAction.KeyDown(expectedUsage),
                    KeyboardAction.KeyUp(expectedUsage),
                    KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
                ),
                actions,
            )
        }
    }

    @Test
    fun holdingPhysicalShiftAndTappingShiftedSymbolRefcountsShiftCleanly() {
        val physicalShift = key(KeyboardLayer.SYMBOLS, "sym_shift")
        val symAt = key(KeyboardLayer.SYMBOLS, "sym_at")

        engine.onPointerDown(1, physicalShift)
        engine.onPointerDown(2, symAt)
        engine.onPointerUp(2)

        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_2),
                KeyboardAction.KeyUp(HidDescriptors.KEY_2),
            ),
            actions,
        )
        assertEquals(setOf("sym_shift"), engine.snapshot.pressedKeyIds)

        engine.onPointerUp(1)
        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_2),
                KeyboardAction.KeyUp(HidDescriptors.KEY_2),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
            ),
            actions,
        )
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
    }

    @Test
    fun pressingTwoShiftedSymbolsSimultaneouslyHoldsShiftUntilBothRelease() {
        val symAt = key(KeyboardLayer.SYMBOLS, "sym_at")
        val symHash = key(KeyboardLayer.SYMBOLS, "sym_hash")

        engine.onPointerDown(1, symAt)
        engine.onPointerDown(2, symHash)
        engine.onPointerUp(1)

        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_2),
                KeyboardAction.KeyDown(HidDescriptors.KEY_3),
                KeyboardAction.KeyUp(HidDescriptors.KEY_2),
            ),
            actions,
        )
        assertEquals(setOf("sym_hash"), engine.snapshot.pressedKeyIds)

        engine.onPointerUp(2)
        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_2),
                KeyboardAction.KeyDown(HidDescriptors.KEY_3),
                KeyboardAction.KeyUp(HidDescriptors.KEY_2),
                KeyboardAction.KeyUp(HidDescriptors.KEY_3),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
            ),
            actions,
        )
    }

    @Test
    fun pressingSameKeyWithTwoPointersRefcountsCleanly() {
        val keyA = key(KeyboardLayer.PRIMARY, "primary_a")

        engine.onPointerDown(1, keyA)
        engine.onPointerDown(2, keyA)
        assertEquals(listOf(KeyboardAction.KeyDown(HidDescriptors.KEY_A)), actions)
        assertEquals(setOf("primary_a"), engine.snapshot.pressedKeyIds)

        engine.onPointerUp(1)
        assertEquals(listOf(KeyboardAction.KeyDown(HidDescriptors.KEY_A)), actions)
        assertEquals(setOf("primary_a"), engine.snapshot.pressedKeyIds)

        engine.onPointerUp(2)
        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_A),
                KeyboardAction.KeyUp(HidDescriptors.KEY_A),
            ),
            actions,
        )
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
    }

    @Test
    fun layerToggleUpdatesActiveLayerAndReleasesCrossLayerHeldKeysCleanly() {
        val toSymbols = key(KeyboardLayer.PRIMARY, "primary_symbols")
        val toPrimary = key(KeyboardLayer.SYMBOLS, "sym_abc")
        val keyA = key(KeyboardLayer.PRIMARY, "primary_a")
        val symAt = key(KeyboardLayer.SYMBOLS, "sym_at")

        assertEquals(KeyboardLayer.PRIMARY, engine.snapshot.activeLayer)
        assertEquals(
            KeyboardLayouts.THUMB_FIRST_HYBRID.layers.getValue(KeyboardLayer.PRIMARY),
            engine.currentRows(),
        )

        engine.onPointerDown(1, keyA)
        engine.onPointerDown(2, toSymbols)
        assertEquals(KeyboardLayer.SYMBOLS, engine.snapshot.activeLayer)
        assertEquals(setOf("primary_a", "primary_symbols"), engine.snapshot.pressedKeyIds)
        assertEquals(
            KeyboardLayouts.THUMB_FIRST_HYBRID.layers.getValue(KeyboardLayer.SYMBOLS),
            engine.currentRows(),
        )
        engine.onPointerUp(2)
        assertEquals(setOf("primary_a"), engine.snapshot.pressedKeyIds)

        engine.onPointerUp(1)
        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_A),
                KeyboardAction.KeyUp(HidDescriptors.KEY_A),
            ),
            actions,
        )

        actions.clear()
        engine.onPointerDown(3, symAt)
        engine.onPointerDown(4, toPrimary)
        assertEquals(KeyboardLayer.PRIMARY, engine.snapshot.activeLayer)
        engine.onPointerUp(4)
        engine.onPointerUp(3)
        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT),
                KeyboardAction.KeyDown(HidDescriptors.KEY_2),
                KeyboardAction.KeyUp(HidDescriptors.KEY_2),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
            ),
            actions,
        )
    }

    @Test
    fun resetReleasesNonModifiersBeforeModifiersAndIsIdempotent() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val toSymbols = key(KeyboardLayer.PRIMARY, "primary_symbols")
        val symAt = key(KeyboardLayer.SYMBOLS, "sym_at")

        engine.onPointerDown(1, ctrl)
        engine.onPointerDown(2, toSymbols)
        engine.onPointerUp(2)
        engine.onPointerDown(3, symAt)
        actions.clear()

        engine.reset(resetLayer = false)
        assertEquals(
            listOf(
                KeyboardAction.KeyUp(HidDescriptors.KEY_2),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT),
            ),
            actions,
        )
        assertTrue(engine.snapshot.pressedKeyIds.isEmpty())
        assertEquals(KeyboardLayer.SYMBOLS, engine.snapshot.activeLayer)

        actions.clear()
        engine.reset(resetLayer = true)
        assertTrue(actions.isEmpty())
        assertEquals(KeyboardLayer.PRIMARY, engine.snapshot.activeLayer)
    }

    private val stickyActions = mutableListOf<KeyboardAction>()
    private val stickyEngine = KeyboardEngine(
        layout = KeyboardLayouts.THUMB_FIRST_HYBRID,
        listener = KeyboardActionListener { stickyActions += it },
        stickyModifiers = true,
    )

    @Test
    fun stickyTapLatchesModifierAndReleasesAfterNextKey() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val keyC = key(KeyboardLayer.PRIMARY, "primary_c")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)
        assertEquals(listOf(KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_CTRL)), stickyActions)
        assertEquals(setOf(HidDescriptors.KEY_LEFT_CTRL), stickyEngine.snapshot.latchedUsages)

        stickyEngine.onPointerDown(2, keyC)
        stickyEngine.onPointerUp(2)
        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_CTRL),
                KeyboardAction.KeyDown(HidDescriptors.KEY_C),
                KeyboardAction.KeyUp(HidDescriptors.KEY_C),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL),
            ),
            stickyActions,
        )
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun stickyHoldChordReleasesModifierWithoutLatching() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val keyC = key(KeyboardLayer.PRIMARY, "primary_c")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerDown(2, keyC)
        stickyEngine.onPointerUp(2)
        stickyEngine.onPointerUp(1)

        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_CTRL),
                KeyboardAction.KeyDown(HidDescriptors.KEY_C),
                KeyboardAction.KeyUp(HidDescriptors.KEY_C),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL),
            ),
            stickyActions,
        )
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun stickyTapOnLatchedModifierUnlatchesIt() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)
        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)

        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_CTRL),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL),
            ),
            stickyActions,
        )
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun stickyLatchedModifierSurvivesLayerSwitchAndStacks() {
        val shift = key(KeyboardLayer.PRIMARY, "primary_shift")
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")

        stickyEngine.onPointerDown(1, shift)
        stickyEngine.onPointerUp(1)
        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)

        assertEquals(
            setOf(HidDescriptors.KEY_LEFT_SHIFT, HidDescriptors.KEY_LEFT_CTRL),
            stickyEngine.snapshot.latchedUsages,
        )
    }

    @Test
    fun stickyResetReleasesLatchedModifiers() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)
        stickyEngine.reset()

        assertEquals(KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL), stickyActions.last())
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun disablingStickyReleasesLatchedModifiers() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)
        stickyEngine.stickyModifiers = false

        assertEquals(KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL), stickyActions.last())
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun holdModeNeverLatchesModifiers() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")

        engine.onPointerDown(1, ctrl)
        engine.onPointerUp(1)

        assertEquals(
            listOf(
                KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_CTRL),
                KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL),
            ),
            actions,
        )
        assertTrue(engine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun stickyTwoPointersOnSameModifierLatchWithSingleReference() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val keyC = key(KeyboardLayer.PRIMARY, "primary_c")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerDown(2, ctrl)
        stickyEngine.onPointerUp(1)
        stickyEngine.onPointerUp(2)
        stickyEngine.onPointerDown(3, keyC)
        stickyEngine.onPointerUp(3)

        assertEquals(KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL), stickyActions.last())
        assertEquals(
            1,
            stickyActions.count { it == KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL) },
        )
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun stickyUnlatchPressWhoseLatchWasConsumedDoesNotOverRelease() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val keyC = key(KeyboardLayer.PRIMARY, "primary_c")
        val keyD = key(KeyboardLayer.PRIMARY, "primary_d")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)
        stickyEngine.onPointerDown(2, keyC)
        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(2)
        stickyEngine.onPointerUp(1)
        stickyEngine.onPointerDown(3, keyD)
        stickyEngine.onPointerUp(3)

        val ctrlDowns = stickyActions.count { it == KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_CTRL) }
        val ctrlUps = stickyActions.count { it == KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL) }
        assertEquals(ctrlDowns, ctrlUps)
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun disablingStickyWhileModifierHeldDoesNotLatchOnRelease() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.stickyModifiers = false
        stickyEngine.onPointerUp(1)

        assertEquals(KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL), stickyActions.last())
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun stickyKeyUpDoesNotReleaseLatchCreatedAfterItWentDown() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val keyC = key(KeyboardLayer.PRIMARY, "primary_c")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)
        stickyEngine.onPointerDown(2, keyC)
        stickyEngine.stickyModifiers = false
        stickyEngine.stickyModifiers = true
        stickyEngine.onPointerDown(3, ctrl)
        stickyEngine.onPointerUp(3)
        stickyEngine.onPointerUp(2)

        assertEquals(setOf(HidDescriptors.KEY_LEFT_CTRL), stickyEngine.snapshot.latchedUsages)
    }

    @Test
    fun stickyStaleUnlatchPressDoesNotRemoveNewerLatch() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val keyC = key(KeyboardLayer.PRIMARY, "primary_c")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)
        stickyEngine.onPointerDown(2, ctrl)
        stickyEngine.onPointerDown(3, keyC)
        stickyEngine.onPointerUp(3)
        stickyEngine.onPointerDown(4, ctrl)
        stickyEngine.onPointerUp(4)
        stickyEngine.onPointerUp(2)

        assertEquals(setOf(HidDescriptors.KEY_LEFT_CTRL), stickyEngine.snapshot.latchedUsages)
    }

    @Test
    fun stickyLayerSwitchWhileModifierHeldChordsAndDoesNotLatch() {
        val shift = key(KeyboardLayer.PRIMARY, "primary_shift")
        val switchKey = KeyboardLayouts.THUMB_FIRST_HYBRID.layers
            .getValue(KeyboardLayer.PRIMARY)
            .flatMap { it.keys }
            .first { it.behavior is KeyBehavior.SwitchLayer }

        stickyEngine.onPointerDown(1, shift)
        stickyEngine.onPointerDown(2, switchKey)
        stickyEngine.onPointerUp(2)
        stickyEngine.onPointerUp(1)

        assertEquals(KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT), stickyActions.last())
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }

    @Test
    fun stickyReleasingUnlatchPressBeforeChordedKeyKeepsModifierDown() {
        val ctrl = key(KeyboardLayer.PRIMARY, "primary_ctrl")
        val keyC = key(KeyboardLayer.PRIMARY, "primary_c")

        stickyEngine.onPointerDown(1, ctrl)
        stickyEngine.onPointerUp(1)
        stickyEngine.onPointerDown(2, ctrl)
        stickyEngine.onPointerDown(3, keyC)
        stickyEngine.onPointerUp(2)
        assertTrue(stickyActions.none { it == KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL) })

        stickyEngine.onPointerUp(3)
        assertEquals(
            listOf(KeyboardAction.KeyUp(HidDescriptors.KEY_C), KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_CTRL)),
            stickyActions.takeLast(2),
        )
        assertTrue(stickyEngine.snapshot.latchedUsages.isEmpty())
    }
}
