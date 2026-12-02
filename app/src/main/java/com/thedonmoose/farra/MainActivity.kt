package com.thedonmoose.farra

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.ui.InputMode
import com.thedonmoose.farra.ui.SettingsScreen
import com.thedonmoose.farra.ui.StatusScreen
import com.thedonmoose.farra.ui.TouchpadScreen
import com.thedonmoose.farra.ui.UhidDebugCallbacks

private val FarraDarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0A192F),
    background = Color(0xFF0E1116),
    surface = Color(0xFF0E1116),
    surfaceVariant = Color(0xFF1B2230),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF94A3B8),
    outlineVariant = Color(0xFF2B3548),
)

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: MainViewModel
    private var showSettings by mutableStateOf(false)
    private var currentDisplayId by mutableIntStateOf(Display.DEFAULT_DISPLAY)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        showSettings = savedInstanceState?.getBoolean(KEY_SHOW_SETTINGS, false) == true
        refreshCurrentDisplayId()
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        updateNonFocusableFlag(
            shouldUseNonFocusableWindow(
                connection = viewModel.state.value.connection,
                showSettings = showSettings,
                displayId = currentDisplayId,
            ),
        )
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
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
            var inputMode by rememberSaveable { mutableStateOf(InputMode.PAD) }
            var showDebugSheet by rememberSaveable { mutableStateOf(false) }
            var keepDebugSheetAcrossSwitch by remember { mutableStateOf(false) }
            val connection = uiState.connection
            val clearDebugSheet = {
                showDebugSheet = false
                keepDebugSheetAcrossSwitch = false
            }

            LaunchedEffect(connection, showSettings, keepDebugSheetAcrossSwitch) {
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

            val nonFocusable = shouldUseNonFocusableWindow(
                connection = connection,
                showSettings = showSettings,
                displayId = currentDisplayId,
            )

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

            MaterialTheme(colorScheme = FarraDarkColorScheme) {
                when {
                    showSettings -> {
                        SettingsScreen(
                            settings = settings,
                            loaded = settingsLoaded,
                            onBack = { showSettings = false },
                            onPointerSensitivityChange = viewModel::setPointerSensitivity,
                            onScrollSpeedChange = viewModel::setScrollSpeed,
                            onNaturalScrollChange = viewModel::setNaturalScroll,
                            onHapticsEnabledChange = viewModel::setHapticsEnabled,
                            onKeepScreenOnChange = viewModel::setKeepScreenOn,
                            onBackendModeChange = viewModel::setBackendMode,
                            onResetDefaults = viewModel::resetSettingsToDefaults,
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
                            onDisconnect = {
                                clearDebugSheet()
                                viewModel.disconnect()
                            },
                            uhidCallbacks = uhidCallbacks,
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
                            uhidCallbacks = uhidCallbacks,
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SHOW_SETTINGS, showSettings)
    }

    override fun onResume() {
        super.onResume()
        refreshCurrentDisplayId()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        refreshCurrentDisplayId()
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
    }
}

internal fun shouldUseNonFocusableWindow(
    connection: ConnectionState,
    showSettings: Boolean = false,
    displayId: Int = Display.DEFAULT_DISPLAY,
): Boolean =
    displayId != Display.DEFAULT_DISPLAY &&
        !showSettings && (
            connection is ConnectionState.ProbingDirect ||
                (connection is ConnectionState.Connected && connection.uhid.uhidReady)
            )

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
