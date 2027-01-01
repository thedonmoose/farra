package com.thedonmoose.farra.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.ui.theme.FarraTheme

private val GlyphSlotWidth = 36.dp

private class OutlinePen(private val path: Path, private val size: Size, private val mirrored: Boolean) {
    private fun x(fraction: Float) = size.width * if (mirrored) 1f - fraction else fraction

    private fun y(fraction: Float) = size.height * fraction

    fun moveTo(px: Float, py: Float) = path.moveTo(x(px), y(py))

    fun lineTo(px: Float, py: Float) = path.lineTo(x(px), y(py))

    fun curveTo(ax: Float, ay: Float, bx: Float, by: Float, px: Float, py: Float) =
        path.cubicTo(x(ax), y(ay), x(bx), y(by), x(px), y(py))
}

private fun silhouette(mirrored: Boolean, outline: OutlinePen.() -> Unit): Shape = GenericShape { size, _ ->
    OutlinePen(this, size, mirrored).outline()
    close()
}

private val BumperOutline: OutlinePen.() -> Unit = {
    moveTo(0f, 0.82f)
    lineTo(0f, 0.72f)
    curveTo(0f, 0.28f, 0.22f, 0f, 0.52f, 0f)
    lineTo(0.9f, 0f)
    curveTo(0.96f, 0f, 1f, 0.08f, 1f, 0.2f)
    lineTo(1f, 0.8f)
    curveTo(1f, 0.92f, 0.96f, 1f, 0.9f, 1f)
    lineTo(0.1f, 1f)
    curveTo(0.04f, 1f, 0f, 0.93f, 0f, 0.82f)
}

private val TriggerOutline: OutlinePen.() -> Unit = {
    moveTo(0.6f, 0f)
    lineTo(0.82f, 0f)
    curveTo(0.93f, 0f, 1f, 0.07f, 1f, 0.18f)
    lineTo(1f, 0.84f)
    curveTo(1f, 0.94f, 0.93f, 1f, 0.83f, 1f)
    lineTo(0.6f, 1f)
    curveTo(0.36f, 0.94f, 0f, 0.74f, 0f, 0.44f)
    curveTo(0f, 0.18f, 0.24f, 0f, 0.6f, 0f)
}

internal enum class ShoulderPair(
    val previous: String,
    val next: String,
    val width: Dp,
    val height: Dp,
    val labelInset: Dp,
    private val outline: OutlinePen.() -> Unit,
) {
    BUMPERS("LB", "RB", width = 36.dp, height = 18.dp, labelInset = 1.dp, outline = BumperOutline),
    TRIGGERS("LT", "RT", width = 28.dp, height = 28.dp, labelInset = 2.dp, outline = TriggerOutline);

    val previousShape: Shape = silhouette(mirrored = false, outline)
    val nextShape: Shape = silhouette(mirrored = true, outline)
}

internal fun glyphTag(label: String) = "glyph_$label"

internal fun chevronTag(label: String) = "chevron_$label"

@Composable
internal fun CycleHint(pair: ShoulderPair, title: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics { contentDescription = "${pair.previous} and ${pair.next} change $title" },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Chevron(pointsLeft = true, tag = chevronTag(pair.previous))
        ShoulderGlyph(pair, pair.previous, pair.previousShape, inset = pair.labelInset)
        ShoulderGlyph(pair, pair.next, pair.nextShape, inset = -pair.labelInset)
        Chevron(pointsLeft = false, tag = chevronTag(pair.next))
    }
}

@Composable
private fun ShoulderGlyph(pair: ShoulderPair, label: String, shape: Shape, inset: Dp) {
    val colors = FarraTheme.colors
    Box(modifier = Modifier.width(GlyphSlotWidth), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .clearAndSetSemantics { testTag = glyphTag(label) }
                .size(width = pair.width, height = pair.height)
                .border(1.5.dp, colors.ink, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = FarraTheme.typography.note.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                maxLines = 1,
                modifier = Modifier.padding(start = inset.coerceAtLeast(0.dp), end = (-inset).coerceAtLeast(0.dp)),
            )
        }
    }
}

@Composable
private fun Chevron(pointsLeft: Boolean, tag: String) {
    val ink = FarraTheme.colors.inkDim
    Canvas(
        modifier = Modifier
            .testTag(tag)
            .size(width = 6.dp, height = 10.dp),
    ) {
        val stroke = 1.75.dp.toPx()
        val near = stroke / 2f
        val far = size.width - stroke / 2f
        val tail = if (pointsLeft) far else near
        val tip = if (pointsLeft) near else far
        val path = Path().apply {
            moveTo(tail, near)
            lineTo(tip, size.height / 2f)
            lineTo(tail, size.height - near)
        }
        drawPath(path, ink, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
