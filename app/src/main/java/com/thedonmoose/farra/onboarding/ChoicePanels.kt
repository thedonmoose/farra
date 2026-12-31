package com.thedonmoose.farra.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.R
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.ui.GamepadGlyph
import com.thedonmoose.farra.ui.KeyboardLayoutSelector
import com.thedonmoose.farra.ui.SchematicSelector
import com.thedonmoose.farra.ui.SelectableTile
import com.thedonmoose.farra.ui.label
import com.thedonmoose.farra.ui.padSchematic
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckWell
import com.thedonmoose.farra.ui.tileTag

private val PanelShape = RoundedCornerShape(8.dp)

@Composable
private fun OnboardingPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(FarraTheme.colors.panel, PanelShape)
            .border(1.dp, FarraTheme.colors.border, PanelShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
internal fun ControlsPanel(settings: AppSettings, loaded: Boolean, callbacks: OnboardingCallbacks) {
    OnboardingPanel {
        ControlHeader(title = "Pad Buttons", previous = "LB", next = "RB")
        SchematicSelector(
            options = PadLayout.entries,
            selected = settings.padLayout,
            label = { it.label },
            tag = { it.tileTag },
            schematic = ::padSchematic,
            enabled = loaded,
            onSelect = callbacks.onPadLayout,
            modifier = Modifier.fillMaxWidth(),
        )
        ControlHeader(
            title = "Keyboard Layout",
            previous = "LT",
            next = "RT",
            modifier = Modifier.padding(top = 4.dp),
        )
        KeyboardLayoutSelector(
            selected = settings.keyboardLayout,
            label = { it.label },
            enabled = loaded,
            onSelect = callbacks.onKeyboardLayout,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ControlHeader(title: String, previous: String, next: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = FarraTheme.typography.label, modifier = Modifier.weight(1f))
        Row(
            modifier = Modifier.clearAndSetSemantics { contentDescription = "$previous and $next change $title" },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GamepadGlyph(label = previous, ink = FarraTheme.colors.inkMod)
            GamepadGlyph(label = next, ink = FarraTheme.colors.inkMod)
        }
    }
}

internal val RestoreTrigger.tileTag: String
    get() = "restore_tile_$name"

internal val RestoreTrigger.description: String
    get() = when (this) {
        RestoreTrigger.NONE -> "Reopen from Recents or the app icon"
        RestoreTrigger.NOTIFICATION -> "Reopen from a silent notification on the top screen"
        RestoreTrigger.FLOATING_PILL -> "Reopen from a tab on the bottom screen’s edge"
    }

@Composable
internal fun RestorePanel(selected: RestoreTrigger, loaded: Boolean, onSelect: (RestoreTrigger) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .deckWell()
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (trigger in RestoreTrigger.entries) {
            val on = trigger == selected
            SelectableTile(
                selected = on,
                enabled = loaded,
                onClick = { onSelect(trigger) },
                modifier = Modifier
                    .weight(1f)
                    .testTag(trigger.tileTag),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RestoreArt(trigger, selected = on, width = 130.dp)
                    Text(
                        text = trigger.label,
                        style = FarraTheme.typography.control,
                        color = if (on) FarraTheme.colors.ink else FarraTheme.colors.inkDim,
                        maxLines = 1,
                    )
                    Text(
                        text = trigger.description,
                        style = FarraTheme.typography.body,
                        color = if (on) FarraTheme.colors.inkMod else FarraTheme.colors.inkDim,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}

private val ArtBackdrop = Color(0xFF1B2431)

@Composable
private fun RestoreArt(trigger: RestoreTrigger, selected: Boolean, width: Dp) {
    val colors = FarraTheme.colors
    Canvas(modifier = Modifier.size(width = width, height = width * (132f / 300f))) {
        val unit = size.width / 300f
        val line = 1.dp.toPx()

        fun block(x: Float, y: Float, w: Float, h: Float, radius: Float, color: Color, rim: Color? = null) {
            val topLeft = Offset(x * unit, y * unit)
            val extent = Size(w * unit, h * unit)
            val corner = CornerRadius(radius * unit)
            drawRoundRect(color, topLeft, extent, corner)
            if (rim != null) drawRoundRect(rim, topLeft, extent, corner, style = Stroke(line))
        }

        val plate = if (selected) colors.schematicPadSelected else colors.plate
        val plateRim = if (selected) colors.accent else colors.schematicPadRim
        block(0f, 0f, 300f, 132f, 10f, ArtBackdrop)
        for (i in 0 until 4) {
            block(48f + i * 54f, 58f, 36f, 36f, 9f, if (selected) colors.schematicModifierSelected else colors.schematicModifier)
        }
        when (trigger) {
            RestoreTrigger.NONE -> {
                block(102f, 58f, 36f, 36f, 9f, plate, plateRim)
                block(115f, 71f, 10f, 10f, 2f, colors.accent)
            }
            RestoreTrigger.NOTIFICATION -> {
                block(60f, 10f, 180f, 34f, 9f, plate, plateRim)
                block(70f, 20f, 14f, 14f, 3f, colors.accent)
                drawLine(colors.inkDim, Offset(94f * unit, 22f * unit), Offset(184f * unit, 22f * unit), line)
                drawLine(colors.inkDim, Offset(94f * unit, 32f * unit), Offset(150f * unit, 32f * unit), line)
            }
            RestoreTrigger.FLOATING_PILL -> {
                block(284f, 38f, 16f, 56f, 5f, plate, plateRim)
                block(290f, 54f, 4f, 24f, 2f, colors.accent)
            }
        }
    }
}

@Composable
internal fun FarraIcon(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.22f)),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            modifier = Modifier.size(size),
        )
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(size),
        )
    }
}

private val SystemDim = Color(0xFFB4B6BD)

private data class RationaleCopy(val prompt: String, val how: String, val why: String, val limit: String)

private fun rationaleCopy(pick: RestoreTrigger): RationaleCopy = if (pick == RestoreTrigger.FLOATING_PILL) {
    RationaleCopy(
        prompt = "Allow display over other apps",
        how = "Opens Android Settings. Turn it on, then go back.",
        why = "To draw the Pull Tab on the edge of the bottom screen while Farra is minimized.",
        limit = "It doesn’t read your screen. Farra has no internet access.",
    )
} else {
    RationaleCopy(
        prompt = "Allow Farra to send you notifications?",
        how = "Appears as a prompt on this screen.",
        why = "To show one silent notification while Farra is minimized. Tap it to bring Farra back.",
        limit = "No alerts or ads. Farra has no internet access.",
    )
}

@Composable
internal fun RationalePanel(pick: RestoreTrigger) {
    val copy = rationaleCopy(pick)
    val colors = FarraTheme.colors
    OnboardingPanel {
        PanelLabel("WHAT ANDROID ASKS")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SystemSurface, RoundedCornerShape(14.dp))
                .padding(horizontal = 15.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FarraIcon(38.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = copy.prompt,
                    color = SystemInk,
                    fontFamily = FontFamily.Default,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                )
                Text(
                    text = copy.how,
                    color = SystemDim,
                    fontFamily = FontFamily.Default,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
        PanelLabel("WHY FARRA NEEDS IT", modifier = Modifier.padding(top = 8.dp))
        Text(text = copy.why, style = FarraTheme.typography.label.copy(fontSize = 16.sp, lineHeight = 23.sp))
        Text(text = copy.limit, style = FarraTheme.typography.label.copy(lineHeight = 20.sp), color = colors.inkMod)
    }
}

@Composable
private fun PanelLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = FarraTheme.typography.panelTitle,
        color = FarraTheme.colors.accent,
        modifier = modifier,
    )
}

@Composable
internal fun DeniedPanel() {
    OnboardingPanel {
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RestoreArt(RestoreTrigger.NONE, selected = false, width = 180.dp)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(text = RestoreTrigger.NONE.label, style = FarraTheme.typography.heading)
                Text(
                    text = RestoreTrigger.NONE.description,
                    style = FarraTheme.typography.label,
                    color = FarraTheme.colors.inkMod,
                )
            }
        }
    }
}
