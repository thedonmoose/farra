package com.thedonmoose.farra.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.keyboard.CenterSpineGeometry
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.ui.theme.CapTone
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckCap
import com.thedonmoose.farra.ui.theme.deckWell

private val TileShape = RoundedCornerShape(4.dp)

private const val SCHEMATIC_WIDTH = 538f
private const val SCHEMATIC_HEIGHT = 422f
private const val SCHEMATIC_INSET = 10f
private const val SCHEMATIC_CONTENT_WIDTH = SCHEMATIC_WIDTH - SCHEMATIC_INSET * 2
private const val TOP_PAD_HEIGHT = 163.2f
private const val TOP_PAD_KEYS_TOP = 181.2f

internal enum class SchematicRole { SCREEN, PAD, KEY, MODIFIER, SPACE, ENTER, ARROW, CLICK }

internal data class SchematicShape(val role: SchematicRole, val bounds: Rect, val radius: Float)

private data class Run(val cols: Int, val role: SchematicRole?)

private fun keys(cols: Int) = Run(cols, SchematicRole.KEY)

private fun modifier(cols: Int) = Run(cols, SchematicRole.MODIFIER)

private fun space(cols: Int) = Run(cols, SchematicRole.SPACE)

private fun enter(cols: Int) = Run(cols, SchematicRole.ENTER)

private fun gap(cols: Int) = Run(cols, null)

private val Arrow = Run(2, SchematicRole.ARROW)

private val ThumbFirstRuns = listOf(
    listOf(keys(20)),
    listOf(keys(20)),
    listOf(gap(1), keys(18), gap(1)),
    listOf(keys(20)),
    listOf(modifier(3), modifier(2), modifier(2), space(8), modifier(2), enter(3)),
)

private val MechanicalRuns = listOf(
    listOf(keys(26)),
    listOf(keys(26)),
    listOf(keys(23), enter(3)),
    listOf(keys(22), Arrow, keys(2)),
    listOf(keys(8), space(12), Arrow, Arrow, Arrow),
)

private val SplitThumbRuns = listOf(
    listOf(keys(10), gap(CenterSpineGeometry.GAP_COLS), keys(10)),
    listOf(keys(10), gap(CenterSpineGeometry.GAP_COLS), keys(10)),
    listOf(keys(10), gap(CenterSpineGeometry.GAP_COLS), keys(10)),
    listOf(keys(10), gap(2), Arrow, gap(2), keys(10)),
    listOf(keys(5), space(5), Arrow, Arrow, Arrow, space(5), keys(2), enter(3)),
)

internal fun layoutSchematic(layout: KeyboardLayoutId): List<SchematicShape> {
    val split = layout == KeyboardLayoutId.SPLIT_THUMB_HANDHELD
    val rows = when (layout) {
        KeyboardLayoutId.THUMB_FIRST_HYBRID -> ThumbFirstRuns
        KeyboardLayoutId.MECHANICAL_65 -> MechanicalRuns
        KeyboardLayoutId.SPLIT_THUMB_HANDHELD -> SplitThumbRuns
    }
    val colWidth = SCHEMATIC_CONTENT_WIDTH / rows.first().sumOf { it.cols }
    val keysTop = if (split) SCHEMATIC_INSET else TOP_PAD_KEYS_TOP
    val rowHeight = (SCHEMATIC_HEIGHT - SCHEMATIC_INSET - keysTop) / CenterSpineGeometry.TOTAL_ROWS

    fun cell(role: SchematicRole, col: Int, cols: Int, top: Float, height: Float, gapX: Float, gapY: Float, radius: Float) =
        SchematicShape(
            role = role,
            bounds = Rect(
                left = SCHEMATIC_INSET + col * colWidth + gapX,
                top = top + gapY,
                right = SCHEMATIC_INSET + (col + cols) * colWidth - gapX,
                bottom = top + height - gapY,
            ),
            radius = radius,
        )

    return buildList {
        add(SchematicShape(SchematicRole.SCREEN, Rect(0f, 0f, SCHEMATIC_WIDTH, SCHEMATIC_HEIGHT), 16f))
        if (split) {
            val spineStart = CenterSpineGeometry.GAP_START_COL
            val clickCols = CenterSpineGeometry.BUTTON_COLS
            val padHeight = rowHeight * CenterSpineGeometry.PAD_ROWS
            add(cell(SchematicRole.PAD, spineStart, CenterSpineGeometry.GAP_COLS, keysTop, padHeight, 5f, 4f, 12f))
            for (col in listOf(spineStart, spineStart + CenterSpineGeometry.GAP_COLS - clickCols)) {
                add(cell(SchematicRole.CLICK, col, clickCols, keysTop + padHeight, rowHeight, 5f, 5f, 7f))
            }
        } else {
            val pad = Rect(
                left = SCHEMATIC_INSET,
                top = SCHEMATIC_INSET,
                right = SCHEMATIC_WIDTH - SCHEMATIC_INSET,
                bottom = SCHEMATIC_INSET + TOP_PAD_HEIGHT,
            )
            add(SchematicShape(SchematicRole.PAD, pad, 14f))
        }
        rows.forEachIndexed { index, runs ->
            var col = 0
            for (run in runs) {
                if (run.role != null) {
                    val gapX = if (run.role == SchematicRole.KEY) 3f else 5f
                    add(cell(run.role, col, run.cols, keysTop + index * rowHeight, rowHeight, gapX, 6f, 9f))
                }
                col += run.cols
            }
        }
    }
}

internal fun padSchematic(layout: PadLayout): List<SchematicShape> {
    fun shape(role: SchematicRole, left: Float, top: Float, width: Float, height: Float, radius: Float) =
        SchematicShape(role, Rect(left, top, left + width, top + height), radius)

    val screen = shape(SchematicRole.SCREEN, 0f, 0f, SCHEMATIC_WIDTH, SCHEMATIC_HEIGHT, 16f)
    if (layout == PadLayout.BOTTOM) {
        return listOf(
            screen,
            shape(SchematicRole.PAD, 12f, 12f, 514f, 306f, 14f),
            shape(SchematicRole.KEY, 12f, 334f, 250f, 76f, 12f),
            shape(SchematicRole.KEY, 276f, 334f, 250f, 76f, 12f),
        )
    }
    val left = layout == PadLayout.SPINE_LEFT
    val rail = if (left) 12f else 432f
    return listOf(
        screen,
        shape(SchematicRole.PAD, if (left) 122f else 12f, 12f, 404f, 398f, 14f),
        shape(SchematicRole.KEY, rail, 12f, 94f, 160f, 12f),
        shape(SchematicRole.MODIFIER, rail, 186f, 94f, 106f, 12f),
        shape(SchematicRole.KEY, rail, 306f, 94f, 104f, 12f),
    )
}

@Composable
private fun Schematic(shapes: List<SchematicShape>, selected: Boolean) {
    val colors = FarraTheme.colors
    Canvas(modifier = Modifier.size(width = 61.dp, height = 48.dp)) {
        val scale = size.width / SCHEMATIC_WIDTH
        val line = 1.dp.toPx()
        for (shape in shapes) {
            val topLeft = Offset(shape.bounds.left * scale, shape.bounds.top * scale)
            val extent = shape.bounds.size * scale
            val radius = CornerRadius(shape.radius * scale)
            val fill = when (shape.role) {
                SchematicRole.SCREEN -> colors.recess
                SchematicRole.PAD -> if (selected) colors.schematicPadSelected else colors.plate
                SchematicRole.KEY, SchematicRole.CLICK -> if (selected) colors.inkDim else colors.ledOff
                SchematicRole.MODIFIER -> if (selected) colors.schematicModifierSelected else colors.schematicModifier
                SchematicRole.SPACE -> if (selected) colors.inkMod else colors.inkFaint
                SchematicRole.ENTER -> if (selected) colors.accent else colors.accent.copy(alpha = 0.45f)
                SchematicRole.ARROW -> if (selected) colors.ink else colors.inkDim
            }
            drawRoundRect(fill, topLeft, extent, radius)
            val rim = when (shape.role) {
                SchematicRole.SCREEN -> if (selected) colors.inkDim else colors.ledOff
                SchematicRole.PAD -> if (selected) colors.accent else colors.schematicPadRim
                else -> null
            }
            if (rim != null) {
                drawRoundRect(
                    rim,
                    topLeft = topLeft + Offset(line / 2f, line / 2f),
                    size = Size(extent.width - line, extent.height - line),
                    cornerRadius = radius,
                    style = Stroke(line),
                )
            }
        }
    }
}

internal val KeyboardLayoutId.tileTag: String
    get() = "layout_tile_$name"

internal val PadLayout.tileTag: String
    get() = "pad_tile_$name"

@Composable
internal fun KeyboardLayoutSelector(
    selected: KeyboardLayoutId,
    label: (KeyboardLayoutId) -> String,
    enabled: Boolean,
    onSelect: (KeyboardLayoutId) -> Unit,
    modifier: Modifier = Modifier,
) {
    SchematicSelector(
        options = KeyboardLayoutId.entries,
        selected = selected,
        label = label,
        tag = { it.tileTag },
        schematic = ::layoutSchematic,
        enabled = enabled,
        onSelect = onSelect,
        modifier = modifier,
    )
}

@Composable
internal fun <T> SchematicSelector(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    tag: (T) -> String,
    schematic: (T) -> List<SchematicShape>,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .height(86.dp)
            .deckWell()
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (option in options) {
            val shapes = remember(option) { schematic(option) }
            SchematicTile(
                shapes = shapes,
                tag = tag(option),
                label = label(option),
                selected = option == selected,
                enabled = enabled,
                onClick = { onSelect(option) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun SchematicTile(
    shapes: List<SchematicShape>,
    tag: String,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FarraTheme.colors
    SelectableTile(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier.testTag(tag),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Schematic(shapes = shapes, selected = selected)
            BasicText(
                text = label,
                style = FarraTheme.typography.control.copy(
                    color = if (selected) colors.ink else colors.inkDim,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier.padding(horizontal = 4.dp),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 11.5.sp, stepSize = 0.5.sp),
            )
        }
    }
}

@Composable
internal fun SelectableTile(
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = FarraTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .clip(TileShape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .then(
                if (selected) {
                    Modifier.deckCap(
                        tone = colors.keycap,
                        pressed = pressed,
                        cornerRadius = 4.dp,
                        depth = 1.dp,
                        borderColor = colors.accent,
                    )
                } else {
                    Modifier
                        .background(restingBrush(if (pressed) colors.modCap else colors.quietCap), TileShape)
                        .border(1.dp, if (pressed) colors.accent.copy(alpha = 0.6f) else colors.hairline, TileShape)
                },
            ),
    ) {
        StatusLed(
            color = colors.accent,
            lit = selected,
            size = 5.dp,
            modifier = Modifier.padding(start = 6.dp, top = 6.dp),
        )
        content()
    }
}

private fun restingBrush(tone: CapTone): Brush = Brush.verticalGradient(listOf(tone.top, tone.bottom))
