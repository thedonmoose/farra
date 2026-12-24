package com.thedonmoose.farra.ui.theme

import androidx.compose.ui.graphics.toArgb
import com.thedonmoose.farra.touchpad.TouchpadPalette

fun FarraColors.toTouchpadPalette(): TouchpadPalette = TouchpadPalette(
    chassis = chassis.toArgb(),
    plate = plate.toArgb(),
    plateRim = plateRim.toArgb(),
    touch = ink.copy(alpha = 0.6f).toArgb(),
    touchFill = ink.copy(alpha = 0.1f).toArgb(),
    drag = accent.toArgb(),
    dragFill = accent.copy(alpha = 0.22f).toArgb(),
    dragGlow = accent.copy(alpha = 0.18f).toArgb(),
)
