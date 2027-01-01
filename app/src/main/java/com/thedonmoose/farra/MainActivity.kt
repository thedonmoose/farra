package com.thedonmoose.farra

import android.Manifest
import android.app.ActivityOptions
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thedonmoose.farra.onboarding.OnboardingActivity
import com.thedonmoose.farra.onboarding.OnboardingPreviewScreen
import com.thedonmoose.farra.onboarding.OnboardingSession
import com.thedonmoose.farra.restore.RestoreCoordinator
import com.thedonmoose.farra.restore.RestoreSession
import com.thedonmoose.farra.restore.resolveSecondaryHomeIntent
import com.thedonmoose.farra.settings.RestorePermissions
import com.thedonmoose.farra.settings.RestoreSelectionStep
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.settings.restoreSelectionStep
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.ui.InputMode
import com.thedonmoose.farra.ui.SettingsScreen
import com.thedonmoose.farra.ui.StatusScreen
import com.thedonmoose.farra.ui.TouchpadScreen
import com.thedonmoose.farra.ui.UhidDebugCallbacks
import com.thedonmoose.farra.ui.theme.FarraTheme

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: MainViewModel
    private var showSettings by mutableStateOf(false)
    private var currentDisplayId by mutableIntStateOf(Display.DEFAULT_DISPLAY)
    private var restorePermissions by mutableStateOf(RestorePermissions(false, false))
    private var notificationsBlocked by mutableStateOf(false)
    private var pendingOverlayTrigger: RestoreTrigger? = null
    private var isQuitting = false
    private var pendingMinimizeRestore = false
    private val minimizeHandler = Handler(Looper.getMainLooper())
    private val minimizeFallback = Runnable { revealHomeIfStillResumed() }
    private val quitFromNotification: () -> Unit = { quitApp() }
    private val quitFromOnboarding: () -> Unit = { quitApp() }
    private val closeOnboardingPreview: () -> Unit = {
        if (currentDisplayId != Display.DEFAULT_DISPLAY) finishAndRemoveTask()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        refreshRestorePermissions()
        notificationsBlocked = !granted
        if (granted) viewModel.setRestoreTrigger(RestoreTrigger.NOTIFICATION)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        showSettings = savedInstanceState?.getBoolean(KEY_SHOW_SETTINGS, false) == true
        pendingOverlayTrigger = savedInstanceState?.getString(KEY_PENDING_OVERLAY_TRIGGER)
            ?.let { name -> RestoreTrigger.entries.firstOrNull { it.name == name } }
        refreshCurrentDisplayId()
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        refreshRestorePermissions()
        RestoreSession.register(quitFromNotification)
        OnboardingSession.registerQuit(quitFromOnboarding)
        OnboardingSession.registerClosePreview(closeOnboardingPreview)
        updateNonFocusableFlag(shouldUseNonFocusableWindow(displayId = currentDisplayId))
        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                    viewModel.releaseAll()
                }
            },
        )

        val uhidCallbacks = UhidDebugCallbacks(
            onEnsureUhid = viewModel::ensureUhidDevices,
            onDestroyUhid = viewModel::destroyUhidDevices,
            onReleaseAll = viewModel::releaseAll,
            onMoveCursor = viewModel::moveCursor,
            onSweepCursor = viewModel::sweepCursor,
            onClickButton = viewModel::clickButton,
            onSetLeftButtonHeld = viewModel::setLeftButtonHeld,
            onScroll = viewModel::scroll,
            onTapKey = viewModel::tapKey,
            onTypeText = viewModel::typeText,
        )

        setContent {
            val uiState by viewModel.state.collectAsStateWithLifecycle()
            val capsLockOn by viewModel.capsLockOn.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
            var inputMode by rememberSaveable { mutableStateOf(InputMode.PAD) }
            var showDebugSheet by rememberSaveable { mutableStateOf(false) }
            var keepDebugSheetAcrossSwitch by remember { mutableStateOf(false) }
            val onboarding by OnboardingSession.state.collectAsStateWithLifecycle()
            val preview = onboarding?.takeIf { currentDisplayId != Display.DEFAULT_DISPLAY }
            val connection = uiState.connection
            val clearDebugSheet = {
                showDebugSheet = false
                keepDebugSheetAcrossSwitch = false
            }

            LaunchedEffect(connection, showSettings) {
                if (showSettings) {
                    clearDebugSheet()
                } else if (connection is ConnectionState.Connected && connection.uhid.uhidReady) {
                    keepDebugSheetAcrossSwitch = false
                } else if (
                    !shouldKeepDebugSheetOpen(
                        showDebugSheet = showDebugSheet,
                        keepAcrossSwitch = keepDebugSheetAcrossSwitch,
                        showSettings = showSettings,
                        connection = connection,
                    )
                ) {
                    clearDebugSheet()
                }
            }

            LaunchedEffect(preview != null) {
                if (preview != null) {
                    showSettings = false
                    clearDebugSheet()
                    inputMode = InputMode.PAD
                }
            }

            val nonFocusable = shouldUseNonFocusableWindow(displayId = currentDisplayId)

            DisposableEffect(nonFocusable) {
                updateNonFocusableFlag(nonFocusable)
                onDispose {}
            }

            DisposableEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            FarraTheme {
                when {
                    preview != null -> {
                        OnboardingPreviewScreen(
                            state = preview,
                            uiState = uiState,
                            settings = settings,
                            loaded = settingsLoaded,
                            capsLockOn = capsLockOn,
                            onInputModeChange = { mode -> OnboardingSession.update { it.copy(inputMode = mode) } },
                            onTouchpadAction = viewModel::onTouchpadAction,
                            onKeyboardAction = viewModel::onKeyboardAction,
                            onButtonHeld = viewModel::setButtonHeld,
                            onReleaseAll = viewModel::releaseAll,
                            onPreviewRestore = { OnboardingSession.update { it.copy(restorePreviewed = true) } },
                            onQuit = ::quitApp,
                        )
                    }

                    showSettings -> {
                        SettingsScreen(
                            settings = settings,
                            loaded = settingsLoaded,
                            onBack = { showSettings = false },
                            onPointerSensitivityChange = viewModel::setPointerSensitivity,
                            onScrollSpeedChange = viewModel::setScrollSpeed,
                            onNaturalScrollChange = viewModel::setNaturalScroll,
                            onPadLayoutChange = viewModel::setPadLayout,
                            onHapticsEnabledChange = viewModel::setHapticsEnabled,
                            onKeypressPreviewEnabledChange = viewModel::setKeypressPreviewEnabled,
                            onKeepScreenOnChange = viewModel::setKeepScreenOn,
                            onBackendModeChange = viewModel::setBackendMode,
                            onKeyboardLayoutChange = viewModel::setKeyboardLayout,
                            onModifierBehaviorChange = viewModel::setModifierBehavior,
                            onLongPressDragEnabledChange = viewModel::setLongPressDragEnabled,
                            onLongPressDragTimeoutChange = viewModel::setLongPressDragTimeoutMs,
                            sessionActionsEnabled = connection is ConnectionState.Connected &&
                                connection.uhid.uhidReady,
                            onOpenDebugPanel = {
                                showSettings = false
                                showDebugSheet = true
                            },
                            onReleaseAllInputs = viewModel::releaseAll,
                            onDisconnect = {
                                clearDebugSheet()
                                showSettings = false
                                viewModel.disconnect()
                            },
                            restorePermissions = restorePermissions,
                            notificationsBlocked = notificationsBlocked,
                            onSelectRestoreTrigger = ::selectRestoreTrigger,
                            onOpenNotificationSettings = ::openNotificationSettings,
                            onResetDefaults = viewModel::resetSettingsToDefaults,
                            onRunSetupAgain = ::runSetupAgain,
                        )
                    }

                    connection is ConnectionState.Connected && connection.uhid.uhidReady -> {
                        TouchpadScreen(
                            uiState = uiState,
                            connected = connection,
                            settings = settings,
                            loaded = settingsLoaded,
                            inputMode = inputMode,
                            showDebugSheet = showDebugSheet,
                            onShowDebugSheetChange = { showDebugSheet = it },
                            onInputModeChange = { inputMode = it },
                            onOpenSettings = {
                                clearDebugSheet()
                                showSettings = true
                            },
                            onMinimize = ::minimizeApp,
                            onQuit = ::quitApp,
                            onSelectBackendMode = { mode ->
                                if (showDebugSheet && mode != uiState.mode) {
                                    keepDebugSheetAcrossSwitch = true
                                }
                                viewModel.setBackendMode(mode)
                            },
                            onTouchpadAction = viewModel::onTouchpadAction,
                            onKeyboardAction = viewModel::onKeyboardAction,
                            onButtonHeld = viewModel::setButtonHeld,
                            onReleaseAll = viewModel::releaseAll,
                            uhidCallbacks = uhidCallbacks,
                            capsLockOn = capsLockOn,
                        )
                    }

                    else -> {
                        StatusScreen(
                            uiState = uiState,
                            loaded = settingsLoaded,
                            onSelectBackendMode = { mode ->
                                clearDebugSheet()
                                viewModel.setBackendMode(mode)
                            },
                            onRequestPermission = {
                                clearDebugSheet()
                                viewModel.requestPermission()
                            },
                            onConnect = {
                                clearDebugSheet()
                                viewModel.connect()
                            },
                            onDisconnect = {
                                clearDebugSheet()
                                viewModel.disconnect()
                            },
                            onRefresh = {
                                clearDebugSheet()
                                viewModel.refresh()
                            },
                            onOpenSettings = {
                                clearDebugSheet()
                                showSettings = true
                            },
                            onQuit = ::quitApp,
                            uhidCallbacks = uhidCallbacks,
                        )
                    }
                }
            }
        }
    }

    private fun refreshRestorePermissions() {
        restorePermissions = RestoreCoordinator.permissions(this)
        if (restorePermissions.notificationsGranted) notificationsBlocked = false
    }

    private fun selectRestoreTrigger(trigger: RestoreTrigger) {
        refreshRestorePermissions()
        pendingOverlayTrigger = null
        when (restoreSelectionStep(trigger, restorePermissions)) {
            RestoreSelectionStep.SAVE -> {
                notificationsBlocked = false
                viewModel.setRestoreTrigger(trigger)
            }

            RestoreSelectionStep.REQUEST_NOTIFICATION_PERMISSION ->
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)

            RestoreSelectionStep.REQUEST_OVERLAY_PERMISSION -> {
                pendingOverlayTrigger = trigger
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                runCatching { startActivity(intent) }.onFailure { pendingOverlayTrigger = null }
            }
        }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        runCatching { startActivity(intent) }
    }

    private fun runSetupAgain() {
        showSettings = false
        viewModel.releaseAll()
        startOnDisplay(OnboardingActivity.intent(this, rerun = true), Display.DEFAULT_DISPLAY)
    }

    private fun minimizeApp() {
        cancelMinimizeFallback()
        viewModel.releaseAll()
        pendingMinimizeRestore = true
        moveTaskToBack(true)
        minimizeHandler.postDelayed(minimizeFallback, MINIMIZE_FALLBACK_DELAY_MS)
    }

    private fun revealHomeIfStillResumed() {
        if (!pendingMinimizeRestore || isFinishing || isDestroyed ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            return
        }
        val launched = if (currentDisplayId == Display.DEFAULT_DISPLAY) {
            val home = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(home) }.isSuccess
        } else {
            val home = resolveSecondaryHomeIntent(this)
                ?: Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(currentDisplayId).toBundle()
            runCatching { startActivity(home, options) }.isSuccess
        }
        if (!launched) pendingMinimizeRestore = false
    }

    private fun cancelMinimizeFallback() {
        minimizeHandler.removeCallbacks(minimizeFallback)
    }

    private fun clearPendingMinimize() {
        pendingMinimizeRestore = false
        cancelMinimizeFallback()
    }

    private fun quitApp() {
        if (isQuitting) return
        isQuitting = true
        OnboardingSession.requestQuit()
        clearPendingMinimize()
        RestoreCoordinator.dismissAll(this)
        viewModel.quit { finishAndRemoveTask() }
    }

    private fun resolvePendingOverlayTrigger() {
        val pending = pendingOverlayTrigger ?: return
        pendingOverlayTrigger = null
        if (RestoreCoordinator.permissions(this).overlayGranted) {
            viewModel.setRestoreTrigger(pending)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SHOW_SETTINGS, showSettings)
        pendingOverlayTrigger?.let { outState.putString(KEY_PENDING_OVERLAY_TRIGGER, it.name) }
    }

    override fun onResume() {
        super.onResume()
        clearPendingMinimize()
        refreshCurrentDisplayId()
        RestoreCoordinator.dismissAll(this)
        refreshRestorePermissions()
        resolvePendingOverlayTrigger()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        clearPendingMinimize()
        refreshCurrentDisplayId()
        RestoreCoordinator.dismissAll(this)
    }

    override fun onStart() {
        super.onStart()
        refreshCurrentDisplayId()
        OnboardingSession.previewDisplayId = currentDisplayId
    }

    override fun onStop() {
        if (!isChangingConfigurations) OnboardingSession.previewDisplayId = null
        cancelMinimizeFallback()
        if (pendingMinimizeRestore && !isFinishing && !isChangingConfigurations) {
            pendingMinimizeRestore = false
            RestoreCoordinator.activate(this, viewModel.settings.value.restoreTrigger, currentDisplayId)
        }
        super.onStop()
    }

    override fun onDestroy() {
        cancelMinimizeFallback()
        RestoreSession.unregister(quitFromNotification)
        OnboardingSession.unregisterQuit(quitFromOnboarding)
        OnboardingSession.unregisterClosePreview(closeOnboardingPreview)
        if (isFinishing) RestoreCoordinator.dismissAll(this)
        super.onDestroy()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refreshCurrentDisplayId()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshCurrentDisplayId()
    }

    private fun refreshCurrentDisplayId() {
        currentDisplayId = display?.displayId ?: Display.DEFAULT_DISPLAY
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::viewModel.isInitialized) {
            viewModel.releaseAll()
        }
    }

    private fun updateNonFocusableFlag(nonFocusable: Boolean) {
        val hasFlag = (window.attributes.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0
        if (nonFocusable == hasFlag) return
        if (nonFocusable) {
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        }
    }

    private companion object {
        const val KEY_SHOW_SETTINGS = "show_settings"
        const val KEY_PENDING_OVERLAY_TRIGGER = "pending_overlay_trigger"
        const val MINIMIZE_FALLBACK_DELAY_MS = 120L
    }
}

internal fun shouldUseNonFocusableWindow(
    displayId: Int = Display.DEFAULT_DISPLAY,
): Boolean = displayId != Display.DEFAULT_DISPLAY

internal fun shouldKeepDebugSheetOpen(
    showDebugSheet: Boolean,
    keepAcrossSwitch: Boolean,
    showSettings: Boolean = false,
    connection: ConnectionState,
): Boolean {
    if (!showDebugSheet || showSettings) return false
    if (connection is ConnectionState.Connected && connection.uhid.uhidReady) return true
    return keepAcrossSwitch && (
        connection is ConnectionState.ProbingDirect ||
            connection is ConnectionState.WaitingForBinder ||
            connection is ConnectionState.Binding
        )
}
