package com.thedonmoose.farra.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.thedonmoose.farra.touchpad.TouchpadPalette

fun FarraColors.toTouchpadPalette(): TouchpadPalette = TouchpadPalette(
    chassis = chassis.toArgb(),
    wellShadow = recess.toArgb(),
    wellTop = lerp(well, Color.Black, 0.18f).toArgb(),
    wellBottom = well.toArgb(),
    wellBorder = border.toArgb(),
    tick = ink.copy(alpha = 0.2f).toArgb(),
    touch = ink.copy(alpha = 0.6f).toArgb(),
    touchFill = ink.copy(alpha = 0.1f).toArgb(),
    drag = accent.toArgb(),
    dragFill = accent.copy(alpha = 0.22f).toArgb(),
    dragGlow = accent.copy(alpha = 0.18f).toArgb(),
)
