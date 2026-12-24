package com.thedonmoose.farra.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.keyboard.CenterSpineGeometry
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.touchpad.PadTuning
import com.thedonmoose.farra.touchpad.TouchpadAction
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckCap

@Composable
internal fun CenterSpine(
    settings: AppSettings,
    heldButtonsMask: Int,
    enabled: Boolean,
    hiddenFromAccessibility: Boolean,
    holder: TouchpadViewHolder,
    onTouchpadAction: (TouchpadAction) -> Unit,
    onButtonHeld: (buttonMask: Int, down: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            TouchpadPane(
                settings = settings,
                enabled = enabled,
                hiddenFromAccessibility = hiddenFromAccessibility,
                holder = holder,
                onTouchpadAction = onTouchpadAction,
                input = TouchpadInput.SCOPED,
                tuning = PadTuning.CENTER_SPINE,
                plateInset = 1.5.dp,
                backdrop = FarraTheme.colors.recess,
            )
            SpineClickKey(
                label = "Left",
                buttonMask = HidDescriptors.BUTTON_LEFT,
                heldButtonsMask = heldButtonsMask,
                enabled = enabled,
                hapticsEnabled = settings.hapticsEnabled,
                onButtonHeld = onButtonHeld,
            )
            SpineClickKey(
                label = "Right",
                buttonMask = HidDescriptors.BUTTON_RIGHT,
                heldButtonsMask = heldButtonsMask,
                enabled = enabled,
                hapticsEnabled = settings.hapticsEnabled,
                onButtonHeld = onButtonHeld,
            )
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val bounds = CenterSpineGeometry.bounds(constraints.maxWidth, constraints.maxHeight)
        val placements = listOf(bounds.pad, bounds.leftButton, bounds.rightButton).mapIndexed { index, rect ->
            rect to measurables[index].measure(Constraints.fixed(rect.width.toInt(), rect.height.toInt()))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            for ((rect, placeable) in placements) {
                placeable.place(rect.left.toInt(), rect.top.toInt())
            }
        }
    }
}

@Composable
private fun SpineClickKey(
    label: String,
    buttonMask: Int,
    heldButtonsMask: Int,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onButtonHeld: (buttonMask: Int, down: Boolean) -> Unit,
) {
    val colors = FarraTheme.colors
    MouseButtonSurface(
        label = label,
        buttonMask = buttonMask,
        heldButtonsMask = heldButtonsMask,
        enabled = enabled,
        hapticsEnabled = hapticsEnabled,
        onButtonChanged = { down -> onButtonHeld(buttonMask, down) },
        holdUntilLift = true,
    ) { pressed ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(1.5.dp)
                .deckCap(
                    tone = colors.quietCap,
                    pressed = pressed,
                    cornerRadius = 4.dp,
                    borderColor = if (pressed) colors.accent.copy(alpha = 0.7f) else colors.border,
                    bevelColor = colors.quietBevel,
                ),
            contentAlignment = Alignment.Center,
        ) {
            MouseGlyph(filledButton = buttonMask, color = colors.inkDim)
            StatusLed(
                color = colors.accent,
                lit = pressed,
                size = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 5.dp, top = 5.dp),
            )
        }
    }
}

@Composable
private fun MouseGlyph(filledButton: Int, color: Color) {
    Canvas(modifier = Modifier.size(width = 17.dp, height = 24.dp)) {
        val unit = 1.dp.toPx()
        withTransform({
            if (filledButton == HidDescriptors.BUTTON_RIGHT) scale(scaleX = -1f, scaleY = 1f)
        }) {
            val radius = 7.5f * unit
            val button = Path().apply {
                moveTo(8.5f * unit, unit)
                arcTo(
                    rect = Rect(Offset(unit, unit), Size(radius * 2f, radius * 2f)),
                    startAngleDegrees = 270f,
                    sweepAngleDegrees = -90f,
                    forceMoveTo = false,
                )
                lineTo(unit, 10.5f * unit)
                lineTo(8.5f * unit, 10.5f * unit)
                close()
            }
            drawPath(path = button, color = color)
            drawRoundRect(
                color = color,
                topLeft = Offset(unit, unit),
                size = Size(15f * unit, 22f * unit),
                cornerRadius = CornerRadius(radius),
                style = Stroke(1.6f * unit),
            )
        }
    }
}
