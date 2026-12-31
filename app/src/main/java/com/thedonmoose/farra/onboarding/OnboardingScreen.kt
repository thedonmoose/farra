package com.thedonmoose.farra.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.ui.BrandCluster
import com.thedonmoose.farra.ui.DeckButton
import com.thedonmoose.farra.ui.DeckButtonStyle
import com.thedonmoose.farra.ui.TopBarActions
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckBar

internal data class OnboardingUi(
    val state: OnboardingState,
    val backend: BackendUiState,
    val settings: AppSettings,
    val loaded: Boolean,
    val notificationRuntimeGranted: Boolean,
    val hasSecondaryDisplay: Boolean,
) {
    val restorePick: RestoreTrigger get() = state.restorePick(settings)

    val footer: OnboardingFooter
        get() = onboardingFooter(state, backend.connection, restorePick, notificationRuntimeGranted, loaded)

    val reservesNotificationSlot: Boolean
        get() = state.step == OnboardingStep.MINIMIZE && state.rationale == null

    val showsNotificationPreview: Boolean
        get() = reservesNotificationSlot &&
            !state.restorePreviewed &&
            restorePick == RestoreTrigger.NOTIFICATION
}

internal data class OnboardingCallbacks(
    val onAction: (OnboardingAction) -> Unit,
    val onPadLayout: (PadLayout) -> Unit,
    val onKeyboardLayout: (KeyboardLayoutId) -> Unit,
    val onPickRestore: (RestoreTrigger) -> Unit,
    val onPreviewRestore: () -> Unit,
    val onQuit: () -> Unit,
)

internal const val NO_SECOND_SCREEN_NOTE =
    "No second screen is on. The bottom-screen preview appears there on dual-screen devices."

internal const val DEVICE_NOTE = "Tested on AYN Thor · expected on Retroid Pocket Duo"

private val BarHeight = 46.dp
private val FooterHeight = 68.dp
private val StackedBelow = 600.dp
private val NotificationSlotHeight = 96.dp
private val BodyTopPadding = 26.dp
private val BodyTopPaddingUnderSlot = 8.dp

@Composable
internal fun OnboardingScreen(ui: OnboardingUi, callbacks: OnboardingCallbacks) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = FarraTheme.colors.chassis,
        contentColor = FarraTheme.colors.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            OnboardingTopBar(ui = ui, onQuit = callbacks.onQuit)
            if (ui.reservesNotificationSlot) {
                NotificationSlot(visible = ui.showsNotificationPreview, onRestore = callbacks.onPreviewRestore)
            }
            OnboardingBody(
                ui = ui,
                callbacks = callbacks,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
            OnboardingFooterBar(ui = ui, onAction = callbacks.onAction)
        }
    }
}

@Composable
private fun NotificationSlot(visible: Boolean, onRestore: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NotificationSlotHeight)
            .padding(top = 8.dp, start = 8.dp, end = 8.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (visible) NotificationPreview(onRestore = onRestore)
    }
}

@Composable
private fun OnboardingTopBar(ui: OnboardingUi, onQuit: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(BarHeight)
            .deckBar()
            .padding(start = 14.dp, end = 4.dp),
    ) {
        BrandCluster(
            ledColor = connectionLed(ui.backend.connection),
            modifier = Modifier.align(Alignment.CenterStart),
        )
        StepProgress(step = ui.state.step, modifier = Modifier.align(Alignment.Center))
        TopBarActions(onQuit = onQuit, modifier = Modifier.align(Alignment.CenterEnd))
    }
}

@Composable
private fun StepProgress(step: OnboardingStep, modifier: Modifier = Modifier) {
    val colors = FarraTheme.colors
    val label = "Step ${step.ordinal + 1} of ${OnboardingStep.entries.size}"
    Row(
        modifier = modifier.semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        for (entry in OnboardingStep.entries) {
            val tone = when {
                entry < step -> colors.inkDim
                entry == step -> colors.accent
                else -> colors.ledOff
            }
            Box(
                modifier = Modifier
                    .size(width = 26.dp, height = 4.dp)
                    .background(tone, RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun OnboardingBody(
    ui: OnboardingUi,
    callbacks: OnboardingCallbacks,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        if (maxWidth < StackedBelow) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Heading(ui)
                StepContent(ui, callbacks)
            }
        } else {
            val topPadding = if (ui.reservesNotificationSlot) BodyTopPaddingUnderSlot else BodyTopPadding
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 32.dp, end = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                ScrollingColumn(width = headingWidth(ui.state), topPadding = topPadding) { Heading(ui) }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(top = topPadding, bottom = 4.dp),
                ) {
                    StepContent(ui, callbacks)
                }
            }
        }
    }
}

@Composable
private fun ScrollingColumn(width: Dp, topPadding: Dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(top = topPadding),
        content = content,
    )
}

private fun headingWidth(state: OnboardingState): Dp = when {
    state.rationale != null -> 290.dp
    state.step == OnboardingStep.WELCOME || state.step == OnboardingStep.TRY_IT -> 320.dp
    else -> 268.dp
}

@Composable
private fun Heading(ui: OnboardingUi) {
    val (title, body) = headingCopy(ui)
    val colors = FarraTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            style = FarraTheme.typography.heading.copy(fontSize = 28.sp, lineHeight = 33.sp),
            color = colors.ink,
        )
        Text(
            text = body,
            style = FarraTheme.typography.label.copy(fontSize = 16.sp, lineHeight = 23.sp),
            color = colors.inkMod,
        )
        if (ui.state.step == OnboardingStep.WELCOME) {
            Text(text = DEVICE_NOTE, style = FarraTheme.typography.note, color = colors.inkDim)
        }
        if (!ui.hasSecondaryDisplay) {
            Text(text = NO_SECOND_SCREEN_NOTE, style = FarraTheme.typography.body, color = colors.warning)
        }
    }
}

private fun headingCopy(ui: OnboardingUi): Pair<String, String> = when (ui.state.step) {
    OnboardingStep.WELCOME -> "The bottom screen becomes a mouse and keyboard" to
        "Farra is for dual-screen Android handhelds. Use the bottom screen to control anything up here."
    OnboardingStep.CONNECT -> connectCopy(ui.backend.connection).let { it.title to it.body }
    OnboardingStep.CONTROLS -> "Choose your controls" to "Try them on the bottom screen."
    OnboardingStep.MINIMIZE -> minimizeCopy(ui.state.rationale, ui.restorePick)
    OnboardingStep.TRY_IT -> "Now you’re driving" to if (ui.hasSecondaryDisplay) {
        "Slide on the pad below and click Finish."
    } else {
        "Tap Finish to start using Farra."
    }
}

private fun minimizeCopy(rationale: Rationale?, pick: RestoreTrigger): Pair<String, String> {
    val tab = pick == RestoreTrigger.FLOATING_PILL
    return when (rationale) {
        null -> "When you minimize Farra" to "Tap one to see how you’d bring it back."
        Rationale.ASK -> if (tab) {
            "Android will ask to display over apps" to "Turn it on to use the option you picked."
        } else {
            "Android will ask to send notifications" to "Choose Allow to use the option you picked."
        }
        Rationale.DENIED -> (if (tab) "The Pull Tab is off" else "Notifications are off") to
            "Farra will use None for now. You can change this later in Settings."
    }
}

@Composable
private fun StepContent(ui: OnboardingUi, callbacks: OnboardingCallbacks) {
    when (ui.state.step) {
        OnboardingStep.WELCOME -> FauxWindow(animateCursor = true)
        OnboardingStep.CONNECT -> ConnectPanel(ui.backend, retried = ui.state.connectionRetried)
        OnboardingStep.CONTROLS -> ControlsPanel(ui.settings, ui.loaded, callbacks)
        OnboardingStep.MINIMIZE -> when (ui.state.rationale) {
            null -> RestorePanel(ui.restorePick, ui.loaded, callbacks.onPickRestore)
            Rationale.ASK -> RationalePanel(ui.restorePick)
            Rationale.DENIED -> DeniedPanel()
        }
        OnboardingStep.TRY_IT -> FauxWindow(finish = ui.footer.primary, onAction = callbacks.onAction)
    }
}

@Composable
private fun OnboardingFooterBar(ui: OnboardingUi, onAction: (OnboardingAction) -> Unit) {
    val footer = ui.footer
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FooterHeight)
            .padding(start = 32.dp, end = 32.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val back = footer.back
        if (back != null) {
            FooterDeckButton(back, onAction, glyph = "B")
        } else {
            Box(modifier = Modifier)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            footer.secondary?.let { FooterDeckButton(it, onAction) }
            if (ui.state.step != OnboardingStep.TRY_IT) {
                FooterDeckButton(footer.primary, onAction, glyph = "A", style = DeckButtonStyle.PRIMARY)
            }
        }
    }
}

@Composable
private fun FooterDeckButton(
    button: FooterButton,
    onAction: (OnboardingAction) -> Unit,
    glyph: String? = null,
    style: DeckButtonStyle = DeckButtonStyle.DEFAULT,
) {
    DeckButton(
        label = button.label,
        onClick = { onAction(button.action) },
        enabled = button.enabled,
        style = style,
        minHeight = 46.dp,
        glyph = glyph,
    )
}

@Composable
internal fun connectionLed(connection: ConnectionState) = when {
    connection.isReady -> FarraTheme.colors.success
    connection == ConnectionState.ProbingDirect || connection == ConnectionState.Binding -> FarraTheme.colors.accent
    else -> FarraTheme.colors.ledOff
}
