package com.thedonmoose.farra.onboarding

import android.Manifest
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thedonmoose.farra.MainActivity
import com.thedonmoose.farra.MainViewModel
import com.thedonmoose.farra.restore.RestoreCoordinator
import com.thedonmoose.farra.selectLaunchDisplayId
import com.thedonmoose.farra.settings.RestorePermissions
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.settings.isPermissionGranted
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.startOnDisplay
import com.thedonmoose.farra.stepFrom
import com.thedonmoose.farra.ui.InputMode
import com.thedonmoose.farra.ui.theme.FarraTheme
import kotlinx.coroutines.delay
import kotlin.math.max

class OnboardingActivity : ComponentActivity() {
    private lateinit var viewModel: MainViewModel
    private var permissions by mutableStateOf(RestorePermissions(false, false))
    private var notificationRuntimeGranted by mutableStateOf(false)
    private var secondaryDisplayId by mutableIntStateOf(Display.DEFAULT_DISPLAY)
    private var isQuitting = false
    private var completed = false
    private val heldFooterKeys = mutableSetOf<Int>()
    private val leftTrigger = TriggerPull()
    private val rightTrigger = TriggerPull()
    private val quitHandler: () -> Unit = { quit() }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { resolvePermissionAnswer() }

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { resolvePermissionAnswer() }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = onDisplaysChanged()

        override fun onDisplayRemoved(displayId: Int) = onDisplaysChanged()

        override fun onDisplayChanged(displayId: Int) = onDisplaysChanged()
    }

    private val currentState: OnboardingState? get() = OnboardingSession.state.value

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        OnboardingSession.start(
            savedInstanceState?.getSerializable(KEY_STATE, OnboardingState::class.java)
                ?: OnboardingState(rerun = intent.getBooleanExtra(EXTRA_RERUN, false)),
        )
        OnboardingSession.registerQuit(quitHandler)
        getSystemService(DisplayManager::class.java)
            ?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        refreshPermissions()
        secondaryDisplayId = selectLaunchDisplayId(this)

        setContent {
            val session by OnboardingSession.state.collectAsStateWithLifecycle()
            val backend by viewModel.state.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val loaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
            val state = session ?: return@setContent

            LaunchedEffect(state.step) { ensurePreview() }
            LaunchedEffect(state.restorePreviewed) {
                if (state.restorePreviewed) {
                    delay(RESTORE_PREVIEW_MS)
                    OnboardingSession.update { it.copy(restorePreviewed = false) }
                }
            }
            BackHandler { leaveOrGoBack() }

            FarraTheme {
                OnboardingScreen(
                    ui = OnboardingUi(
                        state = state,
                        backend = backend,
                        settings = settings,
                        loaded = loaded,
                        notificationRuntimeGranted = notificationRuntimeGranted,
                        hasSecondaryDisplay = secondaryDisplayId != Display.DEFAULT_DISPLAY,
                    ),
                    callbacks = OnboardingCallbacks(
                        onAction = ::perform,
                        onPadLayout = { layout ->
                            viewModel.setPadLayout(layout)
                            OnboardingSession.update { it.copy(inputMode = InputMode.PAD) }
                        },
                        onKeyboardLayout = { layout ->
                            viewModel.setKeyboardLayout(layout)
                            OnboardingSession.update { it.copy(inputMode = InputMode.KEYS) }
                        },
                        onPickRestore = { trigger -> OnboardingSession.update { it.pick(trigger) } },
                        onPreviewRestore = { OnboardingSession.update { it.copy(restorePreviewed = true) } },
                        onQuit = ::quit,
                    ),
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        commitGrantedRestore()
        secondaryDisplayId = selectLaunchDisplayId(this)
        ensurePreview()
        refreshStaleConnection()
    }

    override fun onPause() {
        heldFooterKeys.clear()
        super.onPause()
    }

    override fun onStop() {
        OnboardingSession.requestedPreviewDisplayId = null
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        ensurePreview()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        currentState?.let { outState.putSerializable(KEY_STATE, it) }
    }

    override fun onDestroy() {
        getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(displayListener)
        OnboardingSession.unregisterQuit(quitHandler)
        if (isFinishing && !completed) {
            val abandonedFirstRun = currentState?.rerun == false && !isQuitting
            if (abandonedFirstRun) OnboardingSession.requestQuit()
            OnboardingSession.end()
        }
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B -> onFooterKey(event)
            KeyEvent.KEYCODE_BUTTON_L1 -> if (event.isFirstPress) onBumper(PREVIOUS)
            KeyEvent.KEYCODE_BUTTON_R1 -> if (event.isFirstPress) onBumper(NEXT)
            KeyEvent.KEYCODE_BUTTON_L2 -> onTriggerKey(event, leftTrigger, PREVIOUS)
            KeyEvent.KEYCODE_BUTTON_R2 -> onTriggerKey(event, rightTrigger, NEXT)
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.actionMasked == MotionEvent.ACTION_MOVE) {
            onTriggerAxis(event, leftTrigger, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE, PREVIOUS)
            onTriggerAxis(event, rightTrigger, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS, NEXT)
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private val KeyEvent.isFirstPress: Boolean
        get() = action == KeyEvent.ACTION_DOWN && repeatCount == 0

    private fun onFooterKey(event: KeyEvent) {
        if (event.isFirstPress) heldFooterKeys.add(event.keyCode)
        if (event.action != KeyEvent.ACTION_UP || !heldFooterKeys.remove(event.keyCode) || event.isCanceled) return
        val footer = footer() ?: return
        val button = if (event.keyCode == KeyEvent.KEYCODE_BUTTON_A) footer.primary else footer.back
        if (button != null && button.enabled) perform(button.action)
    }

    private fun onTriggerKey(event: KeyEvent, trigger: TriggerPull, delta: Int) {
        if (event.action == KeyEvent.ACTION_UP) {
            trigger.keyUp(event.eventTime)
        } else if (event.isFirstPress && trigger.keyDown(event.eventTime)) {
            stepKeyboardLayout(delta)
        }
    }

    private fun onTriggerAxis(event: MotionEvent, trigger: TriggerPull, axis: Int, alternateAxis: Int, delta: Int) {
        for (sample in 0 until event.historySize) {
            val value = max(
                event.getHistoricalAxisValue(axis, sample),
                event.getHistoricalAxisValue(alternateAxis, sample),
            )
            if (trigger.axis(value, event.getHistoricalEventTime(sample))) stepKeyboardLayout(delta)
        }
        val value = max(event.getAxisValue(axis), event.getAxisValue(alternateAxis))
        if (trigger.axis(value, event.eventTime)) stepKeyboardLayout(delta)
    }

    private fun controlsAcceptInput(): Boolean =
        currentState?.step == OnboardingStep.CONTROLS && viewModel.settingsLoaded.value

    private fun onBumper(delta: Int) {
        stepPadLayout(delta)
        stepRestorePick(delta)
    }

    private fun stepRestorePick(delta: Int) {
        val state = currentState ?: return
        if (state.step != OnboardingStep.MINIMIZE || state.rationale != null) return
        if (!viewModel.settingsLoaded.value) return
        val settings = viewModel.settings.value
        OnboardingSession.update { it.pick(RestoreTrigger.entries.stepFrom(it.restorePick(settings), delta)) }
    }

    private fun stepPadLayout(delta: Int) {
        if (!controlsAcceptInput()) return
        viewModel.stepPadLayout(delta)
        OnboardingSession.update { it.copy(inputMode = InputMode.PAD) }
    }

    private fun stepKeyboardLayout(delta: Int) {
        if (!controlsAcceptInput()) return
        viewModel.stepKeyboardLayout(delta)
        OnboardingSession.update { it.copy(inputMode = InputMode.KEYS) }
    }

    private fun footer(): OnboardingFooter? {
        val state = currentState ?: return null
        return onboardingFooter(
            state = state,
            connection = viewModel.state.value.connection,
            pick = state.restorePick(viewModel.settings.value),
            notificationRuntimeGranted = notificationRuntimeGranted,
            loaded = viewModel.settingsLoaded.value,
        )
    }

    private fun perform(action: OnboardingAction) {
        when (action) {
            OnboardingAction.NEXT -> next()
            OnboardingAction.BACK -> OnboardingSession.update { it.back() }
            OnboardingAction.GRANT_SHIZUKU -> viewModel.requestPermission()
            OnboardingAction.OPEN_SHIZUKU -> openShizuku()
            OnboardingAction.RETRY -> {
                OnboardingSession.update { it.copy(connectionRetried = false) }
                viewModel.refresh { OnboardingSession.update { it.copy(connectionRetried = true) } }
            }
            OnboardingAction.CONNECT -> viewModel.connect()
            OnboardingAction.PROMPT_PERMISSION -> promptPermission()
            OnboardingAction.USE_NONE -> keepRestore(RestoreTrigger.NONE)
            OnboardingAction.FINISH -> finishSetup()
        }
    }

    private fun next() {
        val state = currentState ?: return
        if (state.step != OnboardingStep.MINIMIZE) {
            OnboardingSession.update { it.next() }
            return
        }
        refreshPermissions()
        val pick = state.restorePick(viewModel.settings.value)
        val stage = rationaleFor(pick, permissions, notificationRuntimeGranted)
        if (stage == null) {
            keepRestore(pick)
        } else {
            OnboardingSession.update { it.copy(restorePick = pick).explain(stage) }
        }
    }

    private fun keepRestore(trigger: RestoreTrigger) {
        viewModel.setRestoreTrigger(trigger)
        OnboardingSession.update { it.copy(restorePick = trigger).goTo(OnboardingStep.TRY_IT) }
    }

    private fun promptPermission() {
        val state = currentState ?: return
        val pick = state.restorePick(viewModel.settings.value)
        val launched = runCatching {
            when (permissionPrompt(pick, state.notificationRefusals, notificationRuntimeGranted)) {
                PermissionPrompt.NOTIFICATION_DIALOG ->
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                PermissionPrompt.NOTIFICATION_SETTINGS -> settingsLauncher.launch(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                )
                PermissionPrompt.OVERLAY_SETTINGS -> settingsLauncher.launch(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                )
            }
        }.isSuccess
        if (!launched) OnboardingSession.update { it.refused(pick) }
    }

    private fun pendingRestorePick(): RestoreTrigger? {
        val state = currentState ?: return null
        if (state.step != OnboardingStep.MINIMIZE || state.rationale == null) return null
        return state.restorePick(viewModel.settings.value)
    }

    private fun resolvePermissionAnswer() {
        refreshPermissions()
        val pick = pendingRestorePick() ?: return
        if (pick.isPermissionGranted(permissions)) {
            keepRestore(pick)
        } else {
            OnboardingSession.update { it.refused(pick) }
        }
    }

    private fun commitGrantedRestore() {
        val pick = pendingRestorePick() ?: return
        if (pick.isPermissionGranted(permissions)) keepRestore(pick)
    }

    private fun refreshPermissions() {
        permissions = RestoreCoordinator.permissions(this)
        notificationRuntimeGranted =
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun refreshStaleConnection() {
        if (currentState?.step != OnboardingStep.CONNECT) return
        val stale = when (val connection = viewModel.state.value.connection) {
            ConnectionState.NotInstalled,
            ConnectionState.WaitingForBinder,
            -> true
            is ConnectionState.PermissionRequired -> connection.permanentlyDenied
            else -> false
        }
        if (stale) viewModel.refresh()
    }

    private fun openShizuku() {
        val launch = packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) ?: return
        runCatching { startActivity(launch) }
    }

    private fun onDisplaysChanged() {
        secondaryDisplayId = selectLaunchDisplayId(this)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) ensurePreview()
    }

    private fun ensurePreview() {
        val target = secondaryDisplayId
        val state = currentState ?: return
        if (target == Display.DEFAULT_DISPLAY) return
        if (OnboardingSession.previewDisplayId == target) return
        if (OnboardingSession.requestedPreviewDisplayId == target) return
        OnboardingSession.requestedPreviewDisplayId = target
        val onTarget = ActivityOptions.makeBasic().setLaunchDisplayId(target).toBundle()
        if (runCatching { startActivity(farraIntent(), onTarget) }.isSuccess) {
            startOnDisplay(intent(this, state.rerun), Display.DEFAULT_DISPLAY)
        }
    }

    private fun farraIntent(): Intent = Intent(this, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun leaveOrGoBack() {
        val state = currentState ?: return
        when {
            state.canGoBack -> OnboardingSession.update { it.back() }
            state.rerun -> finishAndRemoveTask()
            else -> {
                OnboardingSession.requestClosePreview()
                moveTaskToBack(true)
            }
        }
    }

    private fun finishSetup() {
        if (completed || currentState?.step != OnboardingStep.TRY_IT) return
        completed = true
        viewModel.completeOnboarding()
        val target = selectLaunchDisplayId(this)
        val alreadyShowing = target != Display.DEFAULT_DISPLAY && OnboardingSession.previewDisplayId == target
        OnboardingSession.end()
        if (!alreadyShowing) startOnDisplay(farraIntent(), target)
        finishAndRemoveTask()
    }

    private fun quit() {
        if (isQuitting) return
        isQuitting = true
        OnboardingSession.requestQuit()
        viewModel.quit { finishAndRemoveTask() }
    }

    companion object {
        private const val EXTRA_RERUN = "com.thedonmoose.farra.extra.RERUN_SETUP"
        private const val KEY_STATE = "onboarding_state"
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val RESTORE_PREVIEW_MS = 2_200L
        private const val PREVIOUS = -1
        private const val NEXT = 1

        fun intent(context: Context, rerun: Boolean): Intent =
            Intent(context, OnboardingActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_RERUN, rerun)
    }
}
