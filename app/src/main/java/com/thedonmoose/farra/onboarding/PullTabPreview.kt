package com.thedonmoose.farra.onboarding

import android.os.SystemClock
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.viewinterop.AndroidView
import com.thedonmoose.farra.restore.DockSide
import com.thedonmoose.farra.restore.PillPlacement
import com.thedonmoose.farra.restore.PullTabAction
import com.thedonmoose.farra.restore.PullTabDrawer
import com.thedonmoose.farra.restore.PullTabEngine
import com.thedonmoose.farra.restore.PullTabLook
import com.thedonmoose.farra.restore.PullTabMetrics
import com.thedonmoose.farra.restore.PullTabPhase
import com.thedonmoose.farra.restore.PullTabView
import com.thedonmoose.farra.restore.TabRail
import kotlinx.coroutines.delay

private const val SETTLE_MS = 200

@Composable
internal fun PullTabPreview(onRestore: () -> Unit) {
    val density = LocalDensity.current.density
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val currentOnRestore by rememberUpdatedState(onRestore)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val metrics = remember(density, touchSlop) { PullTabMetrics.fromDensity(density, touchSlop) }
        val engine = remember(metrics, width, height) {
            PullTabEngine(metrics, TabRail(0, 0, width, height), PillPlacement())
        }
        var frame by remember(engine) { mutableIntStateOf(0) }

        LaunchedEffect(engine, frame) {
            val deadline = engine.peekDeadlineMs ?: return@LaunchedEffect
            delay((deadline - SystemClock.uptimeMillis()).coerceAtLeast(0L))
            engine.onTimeout(deadline)
            frame++
        }

        val look = remember(engine, frame) { previewLook(engine) }
        val side = remember(engine, frame) { engine.side }
        val following = remember(engine, frame) {
            engine.phase == PullTabPhase.PULL || engine.phase == PullTabPhase.CARRY
        }
        val target = remember(engine, frame) { IntOffset(engine.windowX, engine.windowY) }
        val position by animateIntOffsetAsState(
            targetValue = target,
            animationSpec = if (following) snap() else tween(SETTLE_MS),
            label = "pullTab",
        )
        val context = LocalContext.current
        key(side) {
            AndroidView(
                modifier = Modifier.offset { position },
                factory = { PullTabView(context, metrics, side) },
                update = { it.look = look },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = "Pull Tab preview" }
                .pointerInput(engine) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        if (!engine.accepts(down.position, metrics)) {
                            engine.onOutsideTouch()
                            frame++
                            return@awaitEachGesture
                        }
                        down.consume()
                        engine.onDown(down.position.x, down.position.y, down.uptimeMillis)
                        frame++
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (change.pressed) {
                                engine.onMove(change.position.x, change.position.y, change.uptimeMillis)
                                frame++
                            } else {
                                val action = engine.onUp(change.position.x, change.position.y, change.uptimeMillis)
                                frame++
                                if (action == PullTabAction.RESTORE) currentOnRestore()
                                return@awaitEachGesture
                            }
                        }
                        engine.onCancel()
                        frame++
                    }
                },
        )
    }
}

private fun previewLook(engine: PullTabEngine): PullTabLook = PullTabLook(
    drawer = when (engine.phase) {
        PullTabPhase.PULL -> PullTabDrawer.PULL
        PullTabPhase.PEEK, PullTabPhase.PEEK_PRESS -> PullTabDrawer.PEEK
        PullTabPhase.REST, PullTabPhase.PRESS, PullTabPhase.CARRY -> PullTabDrawer.NONE
    },
    armed = engine.armed,
    pressedKey = engine.pressedKey,
    active = engine.phase != PullTabPhase.REST,
    undocked = engine.phase == PullTabPhase.CARRY,
)

private fun PullTabEngine.accepts(position: Offset, metrics: PullTabMetrics): Boolean {
    val x = position.x - windowX
    val y = position.y - windowY
    if (y < 0f || y >= metrics.windowHeight) return false
    if (phase == PullTabPhase.PEEK) return x >= 0f && x < metrics.windowWidth
    val touchLeft = if (side == DockSide.RIGHT) 0 else metrics.drawerReach
    return x >= touchLeft && x < touchLeft + metrics.touchWidth
}
