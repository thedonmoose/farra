package com.thedonmoose.farra.ui

import android.view.HapticFeedbackConstants
import android.view.ViewTreeObserver
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckCap

@Composable
internal fun RawMouseButtonPanel(
    label: String,
    buttonMask: Int,
    heldButtonsMask: Int,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onButtonChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FarraTheme.colors
    MouseButtonSurface(
        label = label,
        buttonMask = buttonMask,
        heldButtonsMask = heldButtonsMask,
        enabled = enabled,
        hapticsEnabled = hapticsEnabled,
        onButtonChanged = onButtonChanged,
        modifier = modifier,
    ) { isPressed ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 3.dp, end = 3.dp, bottom = 6.dp)
                .deckCap(
                    tone = colors.quietCap,
                    pressed = isPressed,
                    cornerRadius = 8.dp,
                    depth = 4.dp,
                    borderColor = if (isPressed) colors.accent.copy(alpha = 0.6f) else colors.border,
                    bevelColor = colors.quietBevel,
                )
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label.uppercase(),
                style = FarraTheme.typography.wordmark,
                color = colors.inkDim,
            )
            StatusLed(color = colors.accent, lit = isPressed)
        }
    }
}

@Composable
internal fun MouseButtonSurface(
    label: String,
    buttonMask: Int,
    heldButtonsMask: Int,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onButtonChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    holdUntilLift: Boolean = false,
    content: @Composable (pressed: Boolean) -> Unit,
) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var localPressed by remember { mutableStateOf(false) }
    val currentOnButtonChanged by rememberUpdatedState(onButtonChanged)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    fun releaseLocalPress() {
        if (localPressed) {
            localPressed = false
            currentOnButtonChanged(false)
        }
    }

    DisposableEffect(buttonMask, enabled) {
        if (!enabled) {
            releaseLocalPress()
        }
        onDispose {
            releaseLocalPress()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                releaseLocalPress()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(view) {
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (!hasFocus) {
                releaseLocalPress()
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        }
    }

    val isPressed = enabled && (localPressed || (heldButtonsMask and buttonMask) != 0)

    Box(
        modifier = modifier
            .semantics {
                role = Role.Button
                contentDescription = label
                if (!enabled) {
                    disabled()
                } else {
                    onClick(label = label) {
                        if (!currentEnabled) return@onClick false
                        if (currentHapticsEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        currentOnButtonChanged(true)
                        currentOnButtonChanged(false)
                        true
                    }
                }
            }
            .pointerInput(buttonMask, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    localPressed = true
                    if (currentHapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    currentOnButtonChanged(true)
                    try {
                        if (holdUntilLift) {
                            waitForLift(down.id)
                        } else {
                            waitForUpOrCancellation()
                        }
                    } finally {
                        releaseLocalPress()
                    }
                }
            },
    ) {
        content(isPressed)
    }
}

private suspend fun AwaitPointerEventScope.waitForLift(pointerId: PointerId) {
    do {
        val event = awaitPointerEvent()
    } while (event.changes.any { it.id == pointerId && it.pressed })
}
