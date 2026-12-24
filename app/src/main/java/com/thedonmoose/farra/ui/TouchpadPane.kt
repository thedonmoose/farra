package com.thedonmoose.farra.ui

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.touchpad.PadTuning
import com.thedonmoose.farra.touchpad.PointerSample
import com.thedonmoose.farra.touchpad.TouchpadAction
import com.thedonmoose.farra.touchpad.TouchpadActionListener
import com.thedonmoose.farra.touchpad.TouchpadSurfaceView
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.toTouchpadPalette

internal enum class TouchpadInput { VIEW, SCOPED }

internal class TouchpadViewHolder(var view: TouchpadSurfaceView? = null)

@Composable
internal fun TouchpadPane(
    settings: AppSettings,
    enabled: Boolean,
    hiddenFromAccessibility: Boolean,
    holder: TouchpadViewHolder,
    onTouchpadAction: (TouchpadAction) -> Unit,
    modifier: Modifier = Modifier,
    input: TouchpadInput = TouchpadInput.VIEW,
    tuning: PadTuning = PadTuning.DEFAULT,
    plateInset: Dp = 6.dp,
    backdrop: Color = FarraTheme.colors.chassis,
) {
    val currentOnTouchpadAction by rememberUpdatedState(onTouchpadAction)
    val colors = FarraTheme.colors
    val palette = remember(colors, backdrop) { colors.copy(chassis = backdrop).toTouchpadPalette() }

    fun configure(view: TouchpadSurfaceView) {
        holder.view = view
        view.palette = palette
        view.plateInsetDp = plateInset.value
        view.updateSettings(
            pointerBaseSensitivity = settings.pointerSensitivity,
            scrollSpeed = settings.scrollSpeed,
            naturalScroll = settings.naturalScroll,
            hapticsEnabled = settings.hapticsEnabled,
            longPressDragEnabled = settings.longPressDragEnabled,
            longPressTimeoutMs = settings.longPressDragTimeoutMs.toLong(),
            tuning = tuning,
        )
        if (view.isEnabled != enabled) {
            view.isEnabled = enabled
        }
        val targetAccessibility = if (hiddenFromAccessibility) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        if (view.importantForAccessibility != targetAccessibility) {
            view.importantForAccessibility = targetAccessibility
        }
    }

    Box(modifier = modifier.clipToBounds()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                TouchpadSurfaceView(context, palette).also { view ->
                    view.actionListener = TouchpadActionListener { action ->
                        currentOnTouchpadAction(action)
                    }
                    configure(view)
                }
            },
            update = ::configure,
            onRelease = { view ->
                view.resetInput()
                view.actionListener = null
                if (holder.view === view) {
                    holder.view = null
                }
            },
        )
        if (input == TouchpadInput.SCOPED) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .scopedTouchInput(enabled) { holder.view },
            )
        }
    }
}

private fun Modifier.scopedTouchInput(
    enabled: Boolean,
    target: () -> TouchpadSurfaceView?,
): Modifier = pointerInput(enabled) {
    if (!enabled) return@pointerInput
    awaitPointerEventScope {
        try {
            while (true) {
                val event = awaitPointerEvent()
                target()?.dispatchScoped(event)
                event.changes.forEach { it.consume() }
            }
        } finally {
            target()?.resetInput()
        }
    }
}

private fun TouchpadSurfaceView.dispatchScoped(event: PointerEvent) {
    if (event.changes.any { it.isCancellation }) {
        resetInput()
        return
    }
    val continuing = event.changes.filter { it.previousPressed }
    val historySize = continuing.maxOfOrNull { it.historical.size } ?: 0
    for (h in 0 until historySize) {
        val timed = continuing.mapNotNull { change -> change.historical.getOrNull(h)?.let { change to it } }
        onScopedMove(
            moved = timed.map { (change, past) -> change.sampleAt(past.position) },
            eventTimeMs = timed.maxOf { (_, past) -> past.uptimeMillis },
        )
    }
    val held = continuing.filter { it.pressed }
    if (held.isNotEmpty()) {
        onScopedMove(held.map { it.sampleAt(it.position) }, held.first().uptimeMillis)
    }
    for (change in event.changes) {
        when {
            change.changedToDownIgnoreConsumed() -> onScopedDown(change.sampleAt(change.position), change.uptimeMillis)
            change.changedToUpIgnoreConsumed() -> onScopedUp(change.sampleAt(change.position), change.uptimeMillis)
        }
    }
}

private val PointerInputChange.isCancellation: Boolean
    get() = changedToUpIgnoreConsumed() && isConsumed

private fun PointerInputChange.sampleAt(position: Offset): PointerSample =
    PointerSample(id = id.value.toInt(), x = position.x, y = position.y)
