package com.thedonmoose.farra

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thedonmoose.farra.shizuku.ShizukuServiceController
import com.thedonmoose.farra.ui.StatusScreen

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
    private lateinit var shizukuController: ShizukuServiceController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        shizukuController = ShizukuServiceController(applicationContext)
        shizukuController.start()

        setContent {
            val state by shizukuController.state.collectAsStateWithLifecycle()
            MaterialTheme(colorScheme = FarraDarkColorScheme) {
                StatusScreen(
                    state = state,
                    onRequestPermission = shizukuController::requestPermission,
                    onConnect = shizukuController::connect,
                    onDisconnect = shizukuController::disconnect,
                    onRefresh = shizukuController::refresh,
                )
            }
        }
    }

    override fun onDestroy() {
        shizukuController.close()
        super.onDestroy()
    }
}
