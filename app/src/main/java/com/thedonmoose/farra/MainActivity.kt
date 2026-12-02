package com.thedonmoose.farra

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        updateNonFocusableFlag(shouldUseNonFocusableWindow(viewModel.state.value.connection))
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
            var showSettings by rememberSaveable { mutableStateOf(false) }
            var inputMode by rememberSaveable { mutableStateOf(InputMode.PAD) }
            val connection = uiState.connection

            val nonFocusable = shouldUseNonFocusableWindow(connection, showSettings)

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
                            inputMode = inputMode,
                            onInputModeChange = { inputMode = it },
                            onOpenSettings = {
                                viewModel.releaseAll()
                                showSettings = true
                            },
                            onSelectBackendMode = viewModel::setBackendMode,
                            onTouchpadAction = viewModel::onTouchpadAction,
                            onKeyboardAction = viewModel::onKeyboardAction,
                            onButtonHeld = viewModel::setButtonHeld,
                            onReleaseAll = viewModel::releaseAll,
                            onDisconnect = viewModel::disconnect,
                            uhidCallbacks = uhidCallbacks,
                        )
                    }

                    else -> {
                        StatusScreen(
                            uiState = uiState,
                            loaded = settingsLoaded,
                            onSelectBackendMode = viewModel::setBackendMode,
                            onRequestPermission = viewModel::requestPermission,
                            onConnect = viewModel::connect,
                            onDisconnect = viewModel::disconnect,
                            onRefresh = viewModel::refresh,
                            onOpenSettings = { showSettings = true },
                            uhidCallbacks = uhidCallbacks,
                        )
                    }
                }
            }
        }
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
}

internal fun shouldUseNonFocusableWindow(
    connection: ConnectionState,
    showSettings: Boolean = false,
): Boolean =
    !showSettings && (
        connection is ConnectionState.ProbingDirect ||
            (connection is ConnectionState.Connected && connection.uhid.uhidReady)
        )
