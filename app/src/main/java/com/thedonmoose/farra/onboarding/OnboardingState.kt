package com.thedonmoose.farra.onboarding

import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.RestorePermissions
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.settings.isPermissionGranted
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.ui.InputMode
import java.io.Serializable

internal enum class OnboardingStep { WELCOME, CONNECT, CONTROLS, MINIMIZE, TRY_IT }

internal enum class Rationale { ASK, DENIED }

internal data class OnboardingState(
    val rerun: Boolean = false,
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val restorePick: RestoreTrigger? = null,
    val rationale: Rationale? = null,
    val notificationRefusals: Int = 0,
    val inputMode: InputMode = InputMode.PAD,
    val restorePreviewed: Boolean = false,
    val connectionRetried: Boolean = false,
) : Serializable {
    val bottomIsLive: Boolean get() = step == OnboardingStep.CONTROLS || step == OnboardingStep.TRY_IT

    val canGoBack: Boolean get() = rationale != null || step != OnboardingStep.WELCOME

    fun restorePick(settings: AppSettings): RestoreTrigger = restorePick ?: settings.restoreTrigger

    fun goTo(target: OnboardingStep): OnboardingState = copy(
        step = target,
        rationale = null,
        inputMode = InputMode.PAD,
        restorePreviewed = false,
        connectionRetried = false,
    )

    fun next(): OnboardingState = goTo(OnboardingStep.entries.getOrElse(step.ordinal + 1) { step })

    fun back(): OnboardingState = when {
        rationale != null -> copy(rationale = null)
        step == OnboardingStep.WELCOME -> this
        else -> goTo(OnboardingStep.entries[step.ordinal - 1])
    }

    fun pick(trigger: RestoreTrigger): OnboardingState = copy(restorePick = trigger, restorePreviewed = false)

    fun explain(stage: Rationale): OnboardingState = copy(rationale = stage, restorePreviewed = false)

    fun refused(trigger: RestoreTrigger): OnboardingState = explain(Rationale.DENIED).copy(
        notificationRefusals = notificationRefusals + if (trigger == RestoreTrigger.NOTIFICATION) 1 else 0,
    )
}

internal fun rationaleFor(
    pick: RestoreTrigger,
    permissions: RestorePermissions,
    notificationRuntimeGranted: Boolean,
): Rationale? = when {
    pick.isPermissionGranted(permissions) -> null
    pick == RestoreTrigger.NOTIFICATION && notificationRuntimeGranted -> Rationale.DENIED
    else -> Rationale.ASK
}

internal enum class PermissionPrompt { NOTIFICATION_DIALOG, NOTIFICATION_SETTINGS, OVERLAY_SETTINGS }

private const val NOTIFICATION_PROMPT_LIMIT = 2

internal fun permissionPrompt(
    pick: RestoreTrigger,
    notificationRefusals: Int,
    notificationRuntimeGranted: Boolean,
): PermissionPrompt = when {
    pick == RestoreTrigger.FLOATING_PILL -> PermissionPrompt.OVERLAY_SETTINGS
    notificationRuntimeGranted || notificationRefusals >= NOTIFICATION_PROMPT_LIMIT ->
        PermissionPrompt.NOTIFICATION_SETTINGS
    else -> PermissionPrompt.NOTIFICATION_DIALOG
}

internal enum class OnboardingAction {
    NEXT,
    BACK,
    GRANT_SHIZUKU,
    OPEN_SHIZUKU,
    RETRY,
    CONNECT,
    PROMPT_PERMISSION,
    USE_NONE,
    FINISH,
}

internal data class FooterButton(
    val action: OnboardingAction,
    val label: String,
    val enabled: Boolean = true,
)

internal data class OnboardingFooter(
    val primary: FooterButton,
    val secondary: FooterButton? = null,
    val back: FooterButton? = null,
)

internal val ConnectionState.isReady: Boolean
    get() = this is ConnectionState.Connected && uhid.uhidReady

internal fun onboardingFooter(
    state: OnboardingState,
    connection: ConnectionState,
    pick: RestoreTrigger,
    notificationRuntimeGranted: Boolean,
    loaded: Boolean,
): OnboardingFooter {
    val footer = when (state.step) {
        OnboardingStep.WELCOME -> OnboardingFooter(FooterButton(OnboardingAction.NEXT, "Start"))
        OnboardingStep.CONNECT -> connectFooter(connection)
        OnboardingStep.CONTROLS -> OnboardingFooter(FooterButton(OnboardingAction.NEXT, "Continue", loaded))
        OnboardingStep.MINIMIZE -> minimizeFooter(state, pick, notificationRuntimeGranted, loaded)
        OnboardingStep.TRY_IT -> OnboardingFooter(FooterButton(OnboardingAction.FINISH, "Finish"))
    }
    return if (state.canGoBack) footer.copy(back = FooterButton(OnboardingAction.BACK, "Back")) else footer
}

private fun connectFooter(connection: ConnectionState): OnboardingFooter {
    val retry = FooterButton(OnboardingAction.RETRY, "Retry")
    val openShizuku = FooterButton(OnboardingAction.OPEN_SHIZUKU, "Open Shizuku")
    val connect = FooterButton(OnboardingAction.CONNECT, "Connect")
    return when (connection) {
        is ConnectionState.Connected -> OnboardingFooter(
            if (connection.uhid.uhidReady) FooterButton(OnboardingAction.NEXT, "Continue") else connect,
        )
        ConnectionState.ProbingDirect,
        ConnectionState.Binding,
        -> OnboardingFooter(FooterButton(OnboardingAction.NEXT, "Connecting…", enabled = false))
        is ConnectionState.PermissionRequired -> if (connection.permanentlyDenied) {
            OnboardingFooter(primary = retry, secondary = openShizuku)
        } else {
            OnboardingFooter(FooterButton(OnboardingAction.GRANT_SHIZUKU, "Grant Shizuku Permission"))
        }
        ConnectionState.WaitingForBinder -> OnboardingFooter(primary = retry, secondary = openShizuku)
        is ConnectionState.Disconnected -> OnboardingFooter(connect)
        ConnectionState.NotInstalled,
        is ConnectionState.UnsupportedVersion,
        is ConnectionState.DirectError,
        is ConnectionState.Error,
        -> OnboardingFooter(retry)
    }
}

private fun minimizeFooter(
    state: OnboardingState,
    pick: RestoreTrigger,
    notificationRuntimeGranted: Boolean,
    loaded: Boolean,
): OnboardingFooter {
    val stage = state.rationale
        ?: return OnboardingFooter(FooterButton(OnboardingAction.NEXT, "Continue", loaded))
    val prompt = permissionPrompt(pick, state.notificationRefusals, notificationRuntimeGranted)
    val promptLabel = when (prompt) {
        PermissionPrompt.OVERLAY_SETTINGS -> "Open Android Settings"
        PermissionPrompt.NOTIFICATION_SETTINGS -> "Open Settings"
        PermissionPrompt.NOTIFICATION_DIALOG ->
            if (stage == Rationale.ASK) "Continue to Android prompt" else "Ask again"
    }
    val promptButton = FooterButton(OnboardingAction.PROMPT_PERMISSION, promptLabel)
    return if (stage == Rationale.ASK) {
        OnboardingFooter(
            primary = promptButton,
            secondary = FooterButton(OnboardingAction.USE_NONE, "Use None instead"),
        )
    } else {
        OnboardingFooter(
            primary = FooterButton(OnboardingAction.USE_NONE, "Continue with None"),
            secondary = promptButton,
        )
    }
}
