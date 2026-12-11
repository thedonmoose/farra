package com.thedonmoose.farra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val BubbleBackground = Color(0xFF474E61)
private val BubbleBorder = Color(0xFF2F333D)
private val BubbleLabel = Color(0xFFEEF1F6)
private val BubbleShape = RoundedCornerShape(10.dp)

@Composable
fun KeypressPreviewOverlay(state: KeypressPreviewState) {
    val bubbles = state.bubbles
    if (bubbles.isEmpty()) return
    val density = LocalDensity.current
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
                        .shadow(8.dp, BubbleShape)
                        .background(BubbleBackground, BubbleShape)
                        .border(1.dp, BubbleBorder, BubbleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = bubble.label,
                        color = BubbleLabel,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
