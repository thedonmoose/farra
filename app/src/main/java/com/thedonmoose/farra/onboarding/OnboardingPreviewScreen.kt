package com.thedonmoose.farra.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.touchpad.TouchpadAction
import com.thedonmoose.farra.ui.InputMode
import com.thedonmoose.farra.ui.TouchpadScreen
import com.thedonmoose.farra.ui.TouchpadTopBarHeight
import com.thedonmoose.farra.ui.UhidDebugCallbacks

private const val DIMMED_ALPHA = 0.38f
private const val DROP_MS = 420
private val DropEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

private val NoDebugCallbacks = UhidDebugCallbacks({}, {}, {}, { _, _ -> }, {}, {}, {}, { _, _ -> }, { _, _ -> }, {})

@Composable
internal fun OnboardingPreviewScreen(
    state: OnboardingState,
    uiState: BackendUiState,
    settings: AppSettings,
    loaded: Boolean,
    capsLockOn: Boolean,
    onInputModeChange: (InputMode) -> Unit,
    onTouchpadAction: (TouchpadAction) -> Unit,
    onKeyboardAction: (KeyboardAction) -> Unit,
    onButtonHeld: (buttonMask: Int, down: Boolean) -> Unit,
    onReleaseAll: () -> Unit,
    onPreviewRestore: () -> Unit,
    onQuit: () -> Unit,
) {
    if (state.step == OnboardingStep.MINIMIZE && !state.restorePreviewed) {
        FauxHome(
            showPullTab = state.restorePick(settings) == RestoreTrigger.FLOATING_PILL,
            onRestore = onPreviewRestore,
        )
        return
    }

    val connection = uiState.connection
    val live = state.bottomIsLive && connection.isReady
    val dimmed = state.step == OnboardingStep.WELCOME ||
        (state.step == OnboardingStep.CONNECT && !connection.isReady)
    val connected = connection as? ConnectionState.Connected
        ?: ConnectionState.Connected(backend = ActiveBackend.DIRECT_UINPUT, uid = 0, pid = 0)
    val drops = state.step == OnboardingStep.TRY_IT || state.restorePreviewed
    val drop = remember(drops) { Animatable(if (drops) -1f else 0f) }
    LaunchedEffect(drop) { drop.animateTo(0f, tween(DROP_MS, easing = DropEasing)) }
    LaunchedEffect(live) { if (!live) onReleaseAll() }

    val inertAction: (() -> Unit)? = if (live && state.step != OnboardingStep.TRY_IT) ({}) else null

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = drop.value * size.height }
                .alpha(if (dimmed) DIMMED_ALPHA else 1f)
                .then(if (live) Modifier else Modifier.clearAndSetSemantics {}),
        ) {
            TouchpadScreen(
                uiState = uiState,
                connected = connected,
                settings = settings,
                loaded = loaded,
                inputMode = state.inputMode,
                showDebugSheet = false,
                onShowDebugSheetChange = {},
                onInputModeChange = onInputModeChange,
                onOpenSettings = inertAction,
                onMinimize = inertAction,
                onQuit = onQuit,
                onSelectBackendMode = {},
                onTouchpadAction = onTouchpadAction,
                onKeyboardAction = onKeyboardAction,
                onButtonHeld = onButtonHeld,
                onReleaseAll = onReleaseAll,
                uhidCallbacks = NoDebugCallbacks,
                capsLockOn = capsLockOn,
                brandLedColor = connectionLed(connection),
            )
        }
        if (!live) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = TouchpadTopBarHeight)
                    .semantics { contentDescription = "Preview" }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    },
            )
        }
        if (state.step == OnboardingStep.WELCOME) TouchDemo()
    }
}

private val HomeTop = Color(0xFF1A2536)
private val HomeBottom = Color(0xFF0F151F)
private val HomeLabel = Color(0xFFC3CEDE)

private val HomeApps = listOf(
    "Games" to Color(0xFF6D5BD0),
    "Files" to Color(0xFFD79B2E),
    "Browser" to Color(0xFF2F8FD8),
)

@Composable
private fun FauxHome(showPullTab: Boolean, onRestore: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(HomeTop, HomeBottom)))
            .semantics { contentDescription = "Bottom screen after minimizing" },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp, vertical = 44.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            for ((label, color) in HomeApps) {
                HomeApp(label = label, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(color, RoundedCornerShape(14.dp)),
                    )
                }
            }
            HomeApp(
                label = "Farra",
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClickLabel = "Open Farra", onClick = onRestore),
            ) {
                FarraIcon(56.dp)
            }
        }
        if (showPullTab) PullTabPreview(onRestore = onRestore)
    }
}

@Composable
private fun HomeApp(label: String, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    Column(
        modifier = modifier.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icon()
        Text(text = label, color = HomeLabel, fontFamily = FontFamily.Default, fontSize = 13.sp)
    }
}
