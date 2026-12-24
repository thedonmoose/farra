package com.thedonmoose.farra.ui

import com.thedonmoose.farra.keyboard.KeySpec
import com.thedonmoose.farra.keyboard.KeyboardLayouts
import com.thedonmoose.farra.keyboard.isShiftKey
import com.thedonmoose.farra.settings.KeyboardLayoutId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyIndicatorTest {
    private val layouts = KeyboardLayoutId.entries.map(KeyboardLayouts::forId)
    private val allKeys = layouts.flatMap { it.layers.values.flatten().flatMap { row -> row.keys } }

    private fun key(id: String): KeySpec = allKeys.first { it.id == id }

    @Test
    fun everyShiftKeyDistinguishesShiftFromCapsLock() {
        val shiftKeys = allKeys.filter { it.isShiftKey }
        assertEquals(6, shiftKeys.size)
        for (shift in shiftKeys) {
            assertEquals(KeyIndicator.IDLE, indicator(shift))
            assertEquals(KeyIndicator.MODIFIER_ACTIVE, indicator(shift, isPressed = true, shiftActive = true))
            assertEquals(KeyIndicator.CAPS_LOCK, indicator(shift, capsLockOn = true))
        }
    }

    @Test
    fun shiftHeldWhileCapsLockOnShowsShift() {
        assertEquals(
            KeyIndicator.MODIFIER_ACTIVE,
            indicator(key("primary_shift"), isPressed = true, shiftActive = true, capsLockOn = true),
        )
    }

    @Test
    fun capsLockTapOnShiftKeyIsNotShownAsShift() {
        assertEquals(KeyIndicator.PRESSED, indicator(key("primary_shift"), isPressed = true))
    }

    @Test
    fun capsLockAndShiftLeaveOtherKeysIdle() {
        for (id in listOf("primary_a", "primary_ctrl", "primary_1")) {
            assertEquals(id, KeyIndicator.IDLE, indicator(key(id), shiftActive = true, capsLockOn = true))
        }
    }

    @Test
    fun heldModifiersLightTheirLedAndOtherKeysOnlyPress() {
        assertEquals(KeyIndicator.MODIFIER_ACTIVE, indicator(key("primary_ctrl"), isPressed = true))
        assertEquals(KeyIndicator.PRESSED, indicator(key("primary_a"), isPressed = true))
        assertEquals(KeyIndicator.PRESSED, indicator(key("sym_esc"), isPressed = true))
    }

    @Test
    fun modifierKeysExcludeModifierStyledCommandKeysAndShiftedSymbols() {
        assertTrue(key("primary_shift").isModifierKey)
        assertTrue(key("sym_gui").isModifierKey)
        assertFalse(key("sym_esc").isModifierKey)
        assertFalse(key("sym_at").isModifierKey)
        assertFalse(key("primary_symbols").isModifierKey)
    }

    private fun indicator(
        key: KeySpec,
        isPressed: Boolean = false,
        shiftActive: Boolean = false,
        capsLockOn: Boolean = false,
    ): KeyIndicator = keyIndicatorFor(key, isPressed, shiftActive, capsLockOn)
}
