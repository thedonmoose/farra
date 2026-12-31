package com.thedonmoose.farra.onboarding

import android.animation.ValueAnimator
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.R
import com.thedonmoose.farra.ui.DeckButton
import com.thedonmoose.farra.ui.DeckButtonStyle
import com.thedonmoose.farra.ui.theme.FarraTheme
import kotlin.math.PI
import kotlin.math.sin

private const val DEMO_REST_PHASE = 0.6f
private const val DEMO_PERIOD_DIVISOR = 1500.0
private const val DEMO_CYCLE_MS = 20.0 * PI * DEMO_PERIOD_DIVISOR

internal data class DemoPoint(val x: Float, val y: Float)

internal fun demoPoint(phase: Float): DemoPoint = DemoPoint(sin(phase), sin(phase * 1.7f + 0.8f))

@Composable
internal fun rememberDemoPhase(): State<Float> = produceState(DEMO_REST_PHASE) {
    if (!ValueAnimator.areAnimatorsEnabled()) return@produceState
    while (true) {
        withInfiniteAnimationFrameMillis { value = ((it % DEMO_CYCLE_MS) / DEMO_PERIOD_DIVISOR).toFloat() }
    }
}

private val WindowTitleBar = Color(0xFF1C1E22)
private val HotHover = Color(0xFF2F333A)
private val WindowHeight = 278.dp
private val TileHeight = 98.dp

@Composable
internal fun FauxWindow(
    finish: FooterButton? = null,
    onAction: (OnboardingAction) -> Unit = {},
    animateCursor: Boolean = false,
) {
    val colors = FarraTheme.colors
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(WindowHeight)
            .background(colors.recess, RoundedCornerShape(8.dp))
            .border(1.dp, colors.border, RoundedCornerShape(8.dp)),
    ) {
        val width = maxWidth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(WindowTitleBar, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
        ) {
            Box(
                modifier = Modifier
                    .padding(start = 12.dp, top = 10.dp)
                    .size(width = 46.dp, height = 6.dp)
                    .background(colors.ledOff, RoundedCornerShape(3.dp)),
            )
        }
        Column(
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (row in 0..1) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (column in 0..2) {
                        val cell = Modifier
                            .weight(1f)
                            .height(TileHeight)
                        if (finish != null && row == 1 && column == 2) {
                            Box(modifier = cell, contentAlignment = Alignment.BottomCenter) {
                                FinishTarget(finish, onAction)
                            }
                        } else {
                            HotTile(cell)
                        }
                    }
                }
            }
        }
        if (animateCursor) {
            val phase by rememberDemoPhase()
            val point = demoPoint(phase)
            PointerGlyph(
                modifier = Modifier.offset(
                    x = width * (0.5f + point.x * 0.36f),
                    y = WindowHeight * (0.55f + point.y * 0.29f),
                ),
            )
        }
    }
}

@Composable
private fun FinishTarget(button: FooterButton, onAction: (OnboardingAction) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    DeckButton(
        label = button.label,
        onClick = { onAction(button.action) },
        style = DeckButtonStyle.PRIMARY,
        minHeight = 46.dp,
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interaction)
            .border(2.dp, if (hovered) FarraTheme.colors.ink else Color.Transparent, RoundedCornerShape(8.dp)),
    )
}

@Composable
private fun HotTile(modifier: Modifier = Modifier) {
    val colors = FarraTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = modifier
            .hoverable(interaction)
            .background(if (hovered) HotHover else colors.panel, RoundedCornerShape(6.dp))
            .border(1.dp, if (hovered) colors.inkDim else colors.hairline, RoundedCornerShape(6.dp)),
    )
}

@Composable
private fun PointerGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 24.dp, height = 30.dp)) {
        val unit = size.width / 24f
        val path = Path().apply {
            moveTo(2f * unit, 2f * unit)
            lineTo(2f * unit, 23f * unit)
            lineTo(7.4f * unit, 18f * unit)
            lineTo(11f * unit, 26.4f * unit)
            lineTo(15f * unit, 24.7f * unit)
            lineTo(11.4f * unit, 16.5f * unit)
            lineTo(19f * unit, 16.5f * unit)
            close()
        }
        drawPath(path, Color(0xFF111111))
        drawPath(path, Color.White, style = Stroke(1.8f * unit))
    }
}

private val NotificationSurface = Color(0xFF2A2C31)
private val NotificationInk = Color(0xFFE8E8EA)
private val NotificationDim = Color(0xFFA9ABB2)
private val NotificationLink = Color(0xFFA8C7FA)

internal const val NOTIFICATION_PREVIEW_NOTE = "Preview only. The real one waits silently in your notification shade."

@Composable
internal fun NotificationPreview(onRestore: () -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .background(NotificationSurface, RoundedCornerShape(18.dp))
            .border(1.dp, FarraTheme.colors.border, RoundedCornerShape(18.dp))
            .semantics { contentDescription = "Farra notification preview" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClick = onRestore)
                    .padding(start = 14.dp, top = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(FarraTheme.colors.accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_notification_farra),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SystemText("Farra is running", NotificationInk, weight = FontWeight.SemiBold)
                        SystemText("Farra · now", NotificationDim, small = true)
                    }
                    SystemText("Tap to restore the touchpad", NotificationInk)
                }
            }
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 60.dp)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .semantics {
                        contentDescription = "Show notification actions"
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                    },
                contentAlignment = Alignment.Center,
            ) {
                SystemText(if (expanded) "▴" else "▾", NotificationDim)
            }
        }
        if (expanded) {
            Row(modifier = Modifier.padding(start = 48.dp)) {
                NotificationActionText("Restore", onRestore)
                NotificationActionText("Quit", onClick = {})
            }
        }
        SystemText(
            NOTIFICATION_PREVIEW_NOTE,
            NotificationDim,
            small = true,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
        )
    }
}

@Composable
private fun NotificationActionText(label: String, onClick: () -> Unit) {
    SystemText(
        label,
        NotificationLink,
        weight = FontWeight.SemiBold,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun SystemText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    weight: FontWeight = FontWeight.Normal,
) {
    Text(
        text = text,
        color = color,
        modifier = modifier,
        fontFamily = FontFamily.Default,
        fontWeight = weight,
        fontSize = if (small) 12.sp else 14.sp,
        lineHeight = if (small) 16.sp else 19.sp,
    )
}

@Composable
internal fun TouchDemo(modifier: Modifier = Modifier) {
    val phase by rememberDemoPhase()
    val ink = FarraTheme.colors.ink
    Canvas(modifier = modifier.fillMaxSize()) {
        val point = demoPoint(phase)
        val center = Offset(
            x = size.width * (0.5f + point.x * 0.154f),
            y = size.height * (0.46f + point.y * 0.098f),
        )
        val radius = 24.dp.toPx()
        val line = 1.5.dp.toPx()
        val tone = ink.copy(alpha = 0.6f)
        drawCircle(ink.copy(alpha = 0.1f), radius, center)
        drawCircle(tone, radius, center, style = Stroke(line))
        val inner = 18.dp.toPx()
        val outer = 42.dp.toPx()
        for ((dx, dy) in listOf(-1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f)) {
            drawLine(
                tone,
                center.copy(x = center.x + dx * inner, y = center.y + dy * inner),
                center.copy(x = center.x + dx * outer, y = center.y + dy * outer),
                line,
            )
        }
    }
}
