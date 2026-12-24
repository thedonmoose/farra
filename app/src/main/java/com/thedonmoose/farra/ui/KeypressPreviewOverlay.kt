package com.thedonmoose.farra.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckCap
import kotlin.math.roundToInt

private val BubbleCornerRadius = 8.dp

@Composable
fun KeypressPreviewOverlay(state: KeypressPreviewState) {
    val bubbles = state.bubbles
    if (bubbles.isEmpty()) return
    val density = LocalDensity.current
    val colors = FarraTheme.colors
    Box(modifier = Modifier.fillMaxSize().clearAndSetSemantics { }) {
        for (bubble in bubbles) {
            key(bubble.keyId) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(bubble.bounds.left.roundToInt(), bubble.bounds.top.roundToInt()) }
                        .size(
                            width = with(density) { bubble.bounds.width.toDp() },
                            height = with(density) { bubble.bounds.height.toDp() },
                        )
                        .shadow(8.dp, RoundedCornerShape(BubbleCornerRadius))
                        .deckCap(
                            tone = colors.keycap,
                            cornerRadius = BubbleCornerRadius,
                            borderColor = colors.accent.copy(alpha = 0.75f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = bubble.label,
                        style = FarraTheme.typography.keyMono,
                        color = colors.ink,
                        fontSize = 24.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
