package com.thedonmoose.farra.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckCap
import com.thedonmoose.farra.ui.theme.deckWell

internal const val DISABLED_ALPHA = 0.42f
private val PanelShape = RoundedCornerShape(8.dp)
private val PanelHorizontalPadding = 12.dp
private val GlyphSize = 19.dp

internal enum class DeckButtonStyle { DEFAULT, PRIMARY, DANGER }

@Composable
internal fun StatusLed(
    color: Color,
    modifier: Modifier = Modifier,
    lit: Boolean = true,
    size: Dp = 8.dp,
) {
    val fill = if (lit) color else FarraTheme.colors.ledOff
    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                val radius = this.size.minDimension / 2f
                if (lit) {
                    val glow = radius * 2.4f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(color.copy(alpha = 0.55f), Color.Transparent),
                            center = center,
                            radius = glow,
                        ),
                        radius = glow,
                    )
                }
                drawCircle(fill, radius)
            },
    )
}

@Composable
internal fun BrandCluster(ledColor: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatusLed(color = ledColor)
        Text(
            text = "FARRA",
            style = FarraTheme.typography.wordmark,
            color = FarraTheme.colors.ink,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = "FD-01",
            style = FarraTheme.typography.modelCode,
            color = FarraTheme.colors.inkFaint,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun DeckDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = FarraTheme.colors.hairline)
}

@Composable
internal fun DeckPanel(
    title: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    tagColor: Color = FarraTheme.colors.accent,
    spacing: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .deckPanelSurface()
            .padding(horizontal = PanelHorizontalPadding, vertical = spacing),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        DeckPanelHeader(title = title, tag = tag, tagColor = tagColor)
        DeckDivider()
        content()
    }
}

@Composable
internal fun DeckCollapsiblePanel(
    title: String,
    tag: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    spacing: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FarraTheme.colors
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "panelChevron")
    Column(
        modifier = modifier
            .fillMaxWidth()
            .deckPanelSurface()
            .clip(PanelShape),
    ) {
        DeckPanelHeader(
            title = title,
            tag = tag,
            modifier = Modifier
                .clickable(role = Role.Button) { onExpandedChange(!expanded) }
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .heightIn(min = 44.dp)
                .padding(horizontal = PanelHorizontalPadding),
            trailing = {
                Canvas(modifier = Modifier.size(width = 12.dp, height = 7.dp).rotate(chevronRotation)) {
                    val stroke = 2.dp.toPx()
                    val tip = Offset(size.width / 2f, size.height - stroke / 2f)
                    drawLine(colors.accent, Offset(stroke / 2f, stroke / 2f), tip, stroke, StrokeCap.Round)
                    drawLine(colors.accent, Offset(size.width - stroke / 2f, stroke / 2f), tip, stroke, StrokeCap.Round)
                }
            },
        )
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PanelHorizontalPadding)
                    .padding(bottom = spacing),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                DeckDivider()
                content()
            }
        }
    }
}

@Composable
private fun DeckPanelHeader(
    title: String,
    tag: String?,
    modifier: Modifier = Modifier,
    tagColor: Color = FarraTheme.colors.accent,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = FarraTheme.typography.panelTitle,
            color = FarraTheme.colors.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
        if (tag != null) {
            Text(
                text = tag,
                style = FarraTheme.typography.note,
                color = tagColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Modifier.deckPanelSurface(): Modifier =
    background(FarraTheme.colors.panel, PanelShape).border(1.dp, FarraTheme.colors.border, PanelShape)

@Composable
internal fun DeckButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: DeckButtonStyle = DeckButtonStyle.DEFAULT,
    enabled: Boolean = true,
    minHeight: Dp = 42.dp,
    glyph: String? = null,
) {
    val colors = FarraTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val primary = style == DeckButtonStyle.PRIMARY
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .heightIn(min = minHeight)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .deckCap(
                tone = if (primary) colors.accentCap else colors.keycap,
                pressed = pressed,
                borderColor = when {
                    style == DeckButtonStyle.DANGER -> colors.danger.copy(alpha = 0.4f)
                    pressed -> colors.accent.copy(alpha = 0.6f)
                    else -> colors.border
                },
                shadowColor = if (primary) colors.accentCapShadow else colors.capShadow,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ink = when (style) {
            DeckButtonStyle.DEFAULT -> colors.ink
            DeckButtonStyle.PRIMARY -> colors.onAccent
            DeckButtonStyle.DANGER -> colors.dangerInk
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            if (glyph != null) {
                GamepadGlyph(label = glyph, ink = ink, modifier = Modifier.clearAndSetSemantics {})
            }
            Text(
                text = label,
                style = FarraTheme.typography.control,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun GamepadGlyph(label: String, ink: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(GlyphSize)
            .widthIn(min = GlyphSize)
            .border(1.5.dp, ink, CircleShape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = FarraTheme.typography.note, color = ink, maxLines = 1)
    }
}

@Composable
internal fun <T> DeckSegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    height: Dp = 40.dp,
    segmentWidth: Dp? = null,
    showLed: Boolean = false,
) {
    val colors = FarraTheme.colors
    val segmentShape = RoundedCornerShape(4.dp)
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .height(height)
            .deckWell()
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (option in options) {
            val isSelected = option == selected
            Row(
                modifier = Modifier
                    .then(if (segmentWidth != null) Modifier.width(segmentWidth) else Modifier.weight(1f))
                    .fillMaxHeight()
                    .clip(segmentShape)
                    .selectable(
                        selected = isSelected,
                        enabled = enabled,
                        role = role,
                        onClick = { onSelect(option) },
                    )
                    .then(if (isSelected) Modifier.deckCap(colors.keycap, cornerRadius = 4.dp, depth = 1.dp) else Modifier)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (showLed && isSelected) {
                    StatusLed(color = colors.accent, size = 5.dp, modifier = Modifier.padding(end = 1.dp))
                    Box(modifier = Modifier.width(5.dp))
                }
                BasicText(
                    text = label(option),
                    style = FarraTheme.typography.control.copy(
                        color = if (isSelected) colors.ink else colors.inkDim,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 11.5.sp, stepSize = 0.5.sp),
                )
            }
        }
    }
}

@Composable
internal fun SpecNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = FarraTheme.typography.note,
        color = FarraTheme.colors.inkDim,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
internal fun DeckSwitch(checked: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    val colors = FarraTheme.colors
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .size(width = 46.dp, height = 24.dp)
            .deckWell()
            .border(
                width = 1.dp,
                color = if (checked) colors.accent.copy(alpha = 0.5f) else Color.Transparent,
                shape = RoundedCornerShape(6.dp),
            )
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .offset(x = if (checked) 20.dp else 0.dp)
                .width(20.dp)
                .fillMaxHeight()
                .deckCap(
                    tone = if (checked) colors.accentCap else colors.keycap,
                    cornerRadius = 3.dp,
                    depth = 1.dp,
                ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeckFader(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    val colors = FarraTheme.colors
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = steps,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
        thumb = {
            Box(
                modifier = Modifier
                    .size(width = 26.dp, height = 22.dp)
                    .deckCap(colors.faderCap, cornerRadius = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 2.dp, height = 10.dp)
                        .background(colors.accent),
                )
            }
        },
        track = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .deckWell(cornerRadius = 4.dp),
            )
        },
    )
}

@Composable
internal fun DeckMetaCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = FarraTheme.colors.ink,
) {
    val shape = RoundedCornerShape(5.dp)
    Column(
        modifier = modifier
            .background(FarraTheme.colors.chassis, shape)
            .border(1.dp, FarraTheme.colors.hairline, shape)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label.uppercase(),
            style = FarraTheme.typography.note,
            color = FarraTheme.colors.inkDim,
            maxLines = 1,
        )
        Text(
            text = value,
            style = FarraTheme.typography.value,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
