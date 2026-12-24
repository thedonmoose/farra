package com.thedonmoose.farra.ui.theme

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val PRESSED_TRAVEL = 0.75f

@Composable
internal fun Modifier.deckCap(
    tone: CapTone,
    pressed: Boolean = false,
    cornerRadius: Dp = 6.dp,
    depth: Dp = 2.dp,
    borderColor: Color = FarraTheme.colors.border,
    shadowColor: Color = FarraTheme.colors.capShadow,
    bevelColor: Color = FarraTheme.colors.bevel,
): Modifier {
    val edgeColor = if (pressed) Color.Black.copy(alpha = 0.45f) else bevelColor
    val travel = if (pressed) depth * PRESSED_TRAVEL else 0.dp
    return drawWithCache {
        val line = 1.dp.toPx()
        val radius = CornerRadius(cornerRadius.toPx())
        val top = travel.toPx()
        val body = Size(size.width, (size.height - depth.toPx()).coerceAtLeast(0f))
        val bodyBrush = Brush.verticalGradient(listOf(tone.top, tone.bottom), startY = top, endY = top + body.height)
        val bevelBrush = Brush.verticalGradient(
            listOf(edgeColor, Color.Transparent),
            startY = top + line,
            endY = top + line + cornerRadius.toPx(),
        )
        val stroke = Stroke(line)
        val outline = Size((body.width - line).coerceAtLeast(0f), (body.height - line).coerceAtLeast(0f))
        val inner = Size((body.width - line * 3f).coerceAtLeast(0f), (body.height - line * 3f).coerceAtLeast(0f))
        onDrawBehind {
            drawRoundRect(shadowColor, topLeft = Offset(0f, depth.toPx()), size = body, cornerRadius = radius)
            drawRoundRect(bodyBrush, topLeft = Offset(0f, top), size = body, cornerRadius = radius)
            drawRoundRect(
                bevelBrush,
                topLeft = Offset(line * 1.5f, top + line * 1.5f),
                size = inner,
                cornerRadius = radius,
                style = stroke,
            )
            drawRoundRect(
                borderColor,
                topLeft = Offset(line / 2f, top + line / 2f),
                size = outline,
                cornerRadius = radius,
                style = stroke,
            )
        }
    }.padding(top = travel, bottom = depth - travel)
}

@Composable
internal fun Modifier.deckWell(
    color: Color = FarraTheme.colors.recess,
    cornerRadius: Dp = 6.dp,
): Modifier {
    val borderColor = FarraTheme.colors.border
    return drawWithCache {
        val line = 1.dp.toPx()
        val radius = CornerRadius(cornerRadius.toPx())
        val innerShadow = Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
            endY = 5.dp.toPx(),
        )
        val outline = Size((size.width - line).coerceAtLeast(0f), (size.height - line).coerceAtLeast(0f))
        onDrawBehind {
            drawRoundRect(color, cornerRadius = radius)
            drawRoundRect(innerShadow, cornerRadius = radius)
            drawRoundRect(
                borderColor,
                topLeft = Offset(line / 2f, line / 2f),
                size = outline,
                cornerRadius = radius,
                style = Stroke(line),
            )
        }
    }
}

@Composable
internal fun Modifier.deckBar(): Modifier {
    val tone = FarraTheme.colors.bar
    val hairline = FarraTheme.colors.hairline
    return drawBehind {
        val line = 1.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(tone.top, tone.bottom)))
        drawRect(hairline, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
    }
}
