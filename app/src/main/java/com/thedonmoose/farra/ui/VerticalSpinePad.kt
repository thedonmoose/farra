package com.thedonmoose.farra.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.PadSpineSide
import com.thedonmoose.farra.touchpad.ScrollStripEngine
import com.thedonmoose.farra.touchpad.TouchpadAction
import com.thedonmoose.farra.touchpad.TouchpadActionListener
import com.thedonmoose.farra.touchpad.TouchpadConfig
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckCap
import com.thedonmoose.farra.ui.theme.deckWell
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val SpineRailWidth = 84.dp
private val ScreenEdgeGap = 6.dp

private const val LeftButtonWeight = 168f
private const val ScrollStripWeight = 112f
private const val RightButtonWeight = 118f
private const val MaxDrumAngle = 1.5f

@Stable
private class ScrollDrumState {
    var roll by mutableFloatStateOf(0f)
    var fingerY by mutableFloatStateOf(Float.NaN)
}

@Composable
internal fun VerticalSpinePad(
    settings: AppSettings,
    heldButtonsMask: Int,
    enabled: Boolean,
    hiddenFromAccessibility: Boolean,
    holder: TouchpadViewHolder,
    onTouchpadAction: (TouchpadAction) -> Unit,
    onButtonHeld: (buttonMask: Int, down: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.Absolute.Left) {
        val rail: @Composable () -> Unit = {
            SpineRail(
                settings = settings,
                heldButtonsMask = heldButtonsMask,
                enabled = enabled,
                onTouchpadAction = onTouchpadAction,
                onButtonHeld = onButtonHeld,
                modifier = Modifier
                    .width(SpineRailWidth)
                    .fillMaxHeight(),
            )
        }
        if (settings.padSpineSide == PadSpineSide.LEFT) {
            Spacer(modifier = Modifier.width(ScreenEdgeGap))
            rail()
        }
        TouchpadPane(
            settings = settings,
            enabled = enabled,
            hiddenFromAccessibility = hiddenFromAccessibility,
            holder = holder,
            onTouchpadAction = onTouchpadAction,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            input = TouchpadInput.SCOPED,
        )
        if (settings.padSpineSide == PadSpineSide.RIGHT) {
            rail()
            Spacer(modifier = Modifier.width(ScreenEdgeGap))
        }
    }
}

@Composable
private fun SpineRail(
    settings: AppSettings,
    heldButtonsMask: Int,
    enabled: Boolean,
    onTouchpadAction: (TouchpadAction) -> Unit,
    onButtonHeld: (buttonMask: Int, down: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SpineMouseButton(
            label = "Left",
            buttonMask = HidDescriptors.BUTTON_LEFT,
            heldButtonsMask = heldButtonsMask,
            enabled = enabled,
            hapticsEnabled = settings.hapticsEnabled,
            onButtonHeld = onButtonHeld,
            modifier = Modifier
                .weight(LeftButtonWeight)
                .fillMaxWidth(),
        )
        ScrollStrip(
            settings = settings,
            enabled = enabled,
            onTouchpadAction = onTouchpadAction,
            modifier = Modifier
                .weight(ScrollStripWeight)
                .fillMaxWidth(),
        )
        SpineMouseButton(
            label = "Right",
            buttonMask = HidDescriptors.BUTTON_RIGHT,
            heldButtonsMask = heldButtonsMask,
            enabled = enabled,
            hapticsEnabled = settings.hapticsEnabled,
            onButtonHeld = onButtonHeld,
            modifier = Modifier
                .weight(RightButtonWeight)
                .fillMaxWidth(),
        )
    }
}

@Composable
private fun SpineMouseButton(
    label: String,
    buttonMask: Int,
    heldButtonsMask: Int,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onButtonHeld: (buttonMask: Int, down: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FarraTheme.colors
    MouseButtonSurface(
        label = label,
        buttonMask = buttonMask,
        heldButtonsMask = heldButtonsMask,
        enabled = enabled,
        hapticsEnabled = hapticsEnabled,
        onButtonChanged = { down -> onButtonHeld(buttonMask, down) },
        modifier = modifier,
        holdUntilLift = true,
    ) { pressed ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .deckCap(
                    tone = colors.quietCap,
                    pressed = pressed,
                    cornerRadius = 8.dp,
                    depth = 4.dp,
                    borderColor = if (pressed) colors.accent.copy(alpha = 0.6f) else colors.border,
                    bevelColor = colors.quietBevel,
                )
                .padding(top = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusLed(color = colors.accent, lit = pressed)
            Text(
                text = label.uppercase(),
                style = FarraTheme.typography.wordmark,
                color = colors.inkDim,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun ScrollStrip(
    settings: AppSettings,
    enabled: Boolean,
    onTouchpadAction: (TouchpadAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val currentOnTouchpadAction by rememberUpdatedState(onTouchpadAction)
    val engine = remember(density, settings.scrollSpeed, settings.naturalScroll) {
        ScrollStripEngine(
            config = TouchpadConfig.fromDensity(
                density = density,
                naturalScroll = settings.naturalScroll,
                scrollSpeed = settings.scrollSpeed,
            ),
            listener = TouchpadActionListener { action -> currentOnTouchpadAction(action) },
        )
    }
    val drum = remember { ScrollDrumState() }
    val colors = FarraTheme.colors

    Box(
        modifier = modifier
            .systemGestureExclusion()
            .semantics { contentDescription = "Scroll strip" }
            .deckWell(cornerRadius = 8.dp)
            .drawBehind { drawScrollDrum(drum, lineColor = colors.inkFaint, accent = colors.accent) }
            .pointerInput(enabled, engine) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    try {
                        while (true) {
                            for (change in awaitPointerEvent().changes) {
                                val id = change.id.value
                                val y = change.position.y
                                when {
                                    change.changedToDownIgnoreConsumed() -> {
                                        if (engine.onDown(id, y)) drum.fingerY = y
                                    }
                                    change.changedToUpIgnoreConsumed() -> {
                                        if (engine.onUp(id)) drum.fingerY = Float.NaN
                                    }
                                    else -> {
                                        val dy = engine.onMove(id, y)
                                        if (dy != 0f) {
                                            drum.roll += dy
                                            drum.fingerY = y.coerceIn(0f, size.height.toFloat())
                                        }
                                    }
                                }
                                change.consume()
                            }
                        }
                    } finally {
                        engine.reset()
                        drum.fingerY = Float.NaN
                    }
                }
            },
    )
}

private fun DrawScope.drawScrollDrum(drum: ScrollDrumState, lineColor: Color, accent: Color) {
    val gap = 12.dp.toPx()
    val inset = 18.dp.toPx()
    val radius = size.height / 2f - 5.dp.toPx()
    if (radius <= 0f || size.width <= inset * 2f) return
    val touched = !drum.fingerY.isNaN()
    if (touched) {
        val line = 1.dp.toPx()
        drawRoundRect(
            color = accent.copy(alpha = 0.6f),
            topLeft = Offset(line / 2f, line / 2f),
            size = Size(size.width - line, size.height - line),
            cornerRadius = CornerRadius(8.dp.toPx()),
            style = Stroke(line),
        )
    }
    val highlightReach = 46.dp.toPx()
    var arc = drum.roll.mod(gap)
    while (arc < PI.toFloat() * radius) {
        val angle = arc / radius - PI.toFloat() / 2f
        if (abs(angle) < MaxDrumAngle) {
            val y = size.height / 2f + radius * sin(angle)
            val facing = cos(angle)
            val near = if (touched) (1f - abs(y - drum.fingerY) / highlightReach).coerceIn(0f, 1f) else 0f
            drawLine(
                color = lerp(lineColor, accent, near).copy(alpha = maxOf(facing, near * 0.9f)),
                start = Offset(inset, y),
                end = Offset(size.width - inset, y),
                strokeWidth = (0.8f + 2f * facing).dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        arc += gap
    }
}
