package com.thedonmoose.farra.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.ui.theme.FarraTheme

private val BackendMode.specNote: String
    get() = when (this) {
        BackendMode.AUTO -> "Direct /dev/uinput first, Shizuku fallback"
        BackendMode.DIRECT_UINPUT -> "/dev/uinput only, no fallback"
        BackendMode.SHIZUKU -> "/dev/uhid through Shizuku service"
    }

@Composable
internal fun BackendModeSelector(
    selectedMode: BackendMode,
    onSelectMode: (BackendMode) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DeckSegmentedControl(
            options = BackendMode.entries,
            selected = selectedMode,
            label = { it.label },
            onSelect = onSelectMode,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
        SpecNote(text = selectedMode.specNote)
    }
}

@Composable
internal fun FallbackDiagnosticBanner(
    diagnostic: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = FarraTheme.colors.warning.copy(alpha = 0.14f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Direct fallback: $diagnostic",
            style = FarraTheme.typography.note,
            color = FarraTheme.colors.warning,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
internal fun BackendSummaryCard(
    uiState: BackendUiState,
    onSelectBackendMode: (BackendMode) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    DeckPanel(
        title = "Input Backend",
        modifier = modifier,
        tag = uiState.activeBackend?.displayName ?: "Selecting...",
        tagColor = FarraTheme.colors.inkDim,
    ) {
        BackendModeSelector(
            selectedMode = uiState.mode,
            onSelectMode = onSelectBackendMode,
            enabled = enabled,
        )
        uiState.fallbackDiagnostic?.let { diagnostic ->
            FallbackDiagnosticBanner(diagnostic = diagnostic)
        }
    }
}

@Composable
internal fun ConnectionIdentityRow(connected: ConnectionState.Connected) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DeckMetaCell(
            label = "Identity",
            value = connected.identityDisplayName(),
            modifier = Modifier.weight(1f),
        )
        DeckMetaCell(
            label = "UID / PID",
            value = "${connected.uid} / ${connected.pid}",
            modifier = Modifier.weight(1.2f),
        )
        DeckMetaCell(
            label = if (connected.shizukuVersion != null) "Shizuku API" else "Transport",
            value = connected.shizukuVersion?.let { "v$it" } ?: "uinput",
            modifier = Modifier.weight(1f),
        )
    }
}

internal fun ConnectionState.Connected.identityDisplayName(): String = when (backend) {
    ActiveBackend.DIRECT_UINPUT -> "App Sandbox"
    ActiveBackend.SHIZUKU -> identity.displayName
}
