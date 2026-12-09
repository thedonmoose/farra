package com.thedonmoose.farra.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState

private val FallbackAmber = Color(0xFFFBBF24)

@Composable
internal fun BackendModeSelector(
    selectedMode: BackendMode,
    onSelectMode: (BackendMode) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    SegmentedOptionSelector(
        options = BackendMode.entries,
        selected = selectedMode,
        label = { it.label },
        onSelect = onSelectMode,
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
internal fun RestoreTriggerSelector(
    selected: RestoreTrigger,
    onSelect: (RestoreTrigger) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    SegmentedOptionSelector(
        options = RestoreTrigger.entries,
        selected = selected,
        label = { it.label },
        onSelect = onSelect,
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
private fun <T> SegmentedOptionSelector(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (option in options) {
            if (option == selected) {
                FilledTonalButton(
                    onClick = { onSelect(option) },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp),
                ) {
                    Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                OutlinedButton(
                    onClick = { onSelect(option) },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp),
                ) {
                    Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun FallbackDiagnosticBanner(
    diagnostic: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = FallbackAmber.copy(alpha = 0.14f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Direct fallback: $diagnostic",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = FallbackAmber,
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
    val activeLabel = uiState.activeBackend?.displayName ?: "Selecting..."
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Input Backend",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
}

internal fun ConnectionState.Connected.identityDisplayName(): String = when (backend) {
    ActiveBackend.DIRECT_UINPUT -> "App Sandbox"
    ActiveBackend.SHIZUKU -> identity.displayName
}
