package com.thedonmoose.farra

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thedonmoose.farra.shizuku.ConnectionState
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
            MaterialTheme(colorScheme = FarraDarkColorScheme) {
                val connection = uiState.connection
                if (connection is ConnectionState.Connected && connection.uhid.uhidReady) {
                    TouchpadScreen(
                        uiState = uiState,
                        connected = connection,
                        onSelectBackendMode = viewModel::setBackendMode,
                        onTouchpadAction = viewModel::onTouchpadAction,
                        onKeyboardAction = viewModel::onKeyboardAction,
                        onButtonHeld = viewModel::setButtonHeld,
                        onReleaseAll = viewModel::releaseAll,
                        onDisconnect = viewModel::disconnect,
                        uhidCallbacks = uhidCallbacks,
                    )
                } else {
                    StatusScreen(
                        uiState = uiState,
                        onSelectBackendMode = viewModel::setBackendMode,
                        onRequestPermission = viewModel::requestPermission,
                        onConnect = viewModel::connect,
                        onDisconnect = viewModel::disconnect,
                        onRefresh = viewModel::refresh,
                        uhidCallbacks = uhidCallbacks,
                    )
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
}
