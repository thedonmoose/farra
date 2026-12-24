package com.thedonmoose.farra.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldDeckThemeTest {
    private val colors = FieldDeckTheme.colors

    @Test
    fun tokensMatchFieldDeckPalette() {
        assertEquals(Color(0xFF141517), colors.chassis)
        assertEquals(Color(0xFF1C1E22), colors.well)
        assertEquals(Color(0xFF23262C), colors.plate)
        assertEquals(CapTone.from(Color(0xFF24272C)), colors.keycap)
        assertEquals(CapTone.from(Color(0xFF1E2025)), colors.modCap)
        assertEquals(CapTone.from(Color(0xFF1A1C20)), colors.quietCap)
        assertEquals(Color(0xFFECEAE4), colors.ink)
        assertEquals(Color(0xFF8A8E96), colors.inkDim)
        assertEquals(Color(0xFFFF5500), colors.accent)
        assertEquals(Color(0xFF22C55E), colors.success)
        assertEquals(Color(0xFFEF4444), colors.danger)
    }

    @Test
    fun capTonesAreLitFromAbove() {
        for (tone in listOf(colors.keycap, colors.modCap, colors.quietCap, colors.accentCap, colors.faderCap)) {
            assertTrue(tone.top.luminance() > tone.bottom.luminance())
        }
    }

    @Test
    fun touchpadPlateSitsAboveQuietControls() {
        assertTrue(colors.plate.luminance() > colors.quietCap.top.luminance())
        assertTrue(colors.plateRim.alpha > colors.quietBevel.alpha)
    }

    @Test
    fun touchpadPaletteFollowsThemeColors() {
        val palette = colors.toTouchpadPalette()
        assertEquals(colors.chassis.toArgb(), palette.chassis)
        assertEquals(colors.plate.toArgb(), palette.plate)
        assertEquals(colors.plateRim.toArgb(), palette.plateRim)
        assertEquals(colors.accent.toArgb(), palette.drag)
        assertNotEquals(palette.touch, palette.drag)

        val alternate = colors.copy(accent = Color.Cyan).toTouchpadPalette()
        assertEquals(Color.Cyan.toArgb(), alternate.drag)
    }
}
