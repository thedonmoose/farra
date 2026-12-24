package com.thedonmoose.farra.settings

import com.thedonmoose.farra.shizuku.BackendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun defaultsMatchExpectedValues() {
        val defaults = AppSettings()

        assertEquals(AppSettings.DEFAULT_POINTER_SENSITIVITY, defaults.pointerSensitivity, 1e-6f)
        assertEquals(1.15f, defaults.pointerSensitivity, 1e-6f)
        assertEquals(AppSettings.DEFAULT_SCROLL_SPEED, defaults.scrollSpeed, 1e-6f)
        assertEquals(1.0f, defaults.scrollSpeed, 1e-6f)
        assertTrue(defaults.naturalScroll)
        assertEquals(PadLayout.BOTTOM, defaults.padLayout)
        assertEquals(PadSpineSide.LEFT, defaults.padSpineSide)
        assertTrue(defaults.hapticsEnabled)
        assertFalse(defaults.keepScreenOn)
        assertEquals(BackendMode.AUTO, defaults.backendMode)
        assertEquals(RestoreTrigger.NONE, defaults.restoreTrigger)
        assertEquals(KeyboardLayoutId.THUMB_FIRST_HYBRID, defaults.keyboardLayout)
        assertEquals(SplitThumbPadPosition.TOP, defaults.splitThumbPadPosition)
        assertEquals(ModifierBehavior.HOLD, defaults.modifierBehavior)
        assertTrue(defaults.longPressDragEnabled)
        assertEquals(500, defaults.longPressDragTimeoutMs)
    }

    @Test
    fun sanitizedClampsOutOfRangeValuesToBounds() {
        val low = AppSettings(pointerSensitivity = 0.05f, scrollSpeed = -2.0f).sanitized()
        assertEquals(AppSettings.MIN_POINTER_SENSITIVITY, low.pointerSensitivity, 1e-6f)
        assertEquals(AppSettings.MIN_SCROLL_SPEED, low.scrollSpeed, 1e-6f)

        val high = AppSettings(pointerSensitivity = 9.0f, scrollSpeed = 5.0f).sanitized()
        assertEquals(AppSettings.MAX_POINTER_SENSITIVITY, high.pointerSensitivity, 1e-6f)
        assertEquals(AppSettings.MAX_SCROLL_SPEED, high.scrollSpeed, 1e-6f)

        val valid = AppSettings(pointerSensitivity = 1.8f, scrollSpeed = 0.65f).sanitized()
        assertEquals(1.8f, valid.pointerSensitivity, 1e-6f)
        assertEquals(0.65f, valid.scrollSpeed, 1e-6f)
    }

    @Test
    fun sanitizedReplacesNonFiniteFloatsWithDefaults() {
        val nanSettings = AppSettings(
            pointerSensitivity = Float.NaN,
            scrollSpeed = Float.NaN,
        ).sanitized()
        assertEquals(AppSettings.DEFAULT_POINTER_SENSITIVITY, nanSettings.pointerSensitivity, 1e-6f)
        assertEquals(AppSettings.DEFAULT_SCROLL_SPEED, nanSettings.scrollSpeed, 1e-6f)

        val infSettings = AppSettings(
            pointerSensitivity = Float.POSITIVE_INFINITY,
            scrollSpeed = Float.NEGATIVE_INFINITY,
        ).sanitized()
        assertEquals(AppSettings.DEFAULT_POINTER_SENSITIVITY, infSettings.pointerSensitivity, 1e-6f)
        assertEquals(AppSettings.DEFAULT_SCROLL_SPEED, infSettings.scrollSpeed, 1e-6f)
    }

    @Test
    fun sanitizedClampsLongPressDragTimeoutToBounds() {
        assertEquals(
            AppSettings.MIN_LONG_PRESS_DRAG_TIMEOUT_MS,
            AppSettings(longPressDragTimeoutMs = 0).sanitized().longPressDragTimeoutMs,
        )
        assertEquals(
            AppSettings.MAX_LONG_PRESS_DRAG_TIMEOUT_MS,
            AppSettings(longPressDragTimeoutMs = 60_000).sanitized().longPressDragTimeoutMs,
        )
        assertEquals(650, AppSettings(longPressDragTimeoutMs = 650).sanitized().longPressDragTimeoutMs)
    }
}
