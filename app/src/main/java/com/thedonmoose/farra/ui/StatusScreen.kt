package com.thedonmoose.farra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UidIdentity

private val StatusGreen = Color(0xFF4ADE80)
private val StatusAmber = Color(0xFFFBBF24)
private val StatusRed = Color(0xFFF87171)
private val StatusBlue = Color(0xFF60A5FA)
private val SettingsPillBackground = Color(0xFF202636)
private val SettingsPillBorder = Color(0xFF323B52)

@Composable
fun StatusScreen(
    uiState: BackendUiState,
    loaded: Boolean,
    onSelectBackendMode: (BackendMode) -> Unit,
    onRequestPermission: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onQuit: () -> Unit,
    uhidCallbacks: UhidDebugCallbacks,
) {
    val connection = uiState.connection

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Farra",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Mode: ${uiState.mode.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SettingsPillBackground,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(1.dp, SettingsPillBorder, RoundedCornerShape(999.dp))
                            .clickable(role = Role.Button, onClick = onOpenSettings),
                    ) {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    QuitButton(onClick = onQuit)
                }
            }

            BackendSummaryCard(
                uiState = uiState,
                onSelectBackendMode = onSelectBackendMode,
                enabled = loaded,
            )

            StatusCard(
                mode = uiState.mode,
                state = connection,
                actionsEnabled = loaded,
                onRequestPermission = onRequestPermission,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onRefresh = onRefresh,
            )

            if (connection is ConnectionState.Connected) {
                UhidDebugPanel(
                    uhid = connection.uhid,
                    callbacks = uhidCallbacks,
                )
            }
        }
    }
}

@Composable
private fun StatusCard(
    mode: BackendMode,
    state: ConnectionState,
    actionsEnabled: Boolean,
    onRequestPermission: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
) {
    val presentation = state.toPresentation()

    Card(
        modifier = Modifier.fillMaxWidth(),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(presentation.indicatorColor),
                    )
                    Text(
                        text = presentation.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }

                if (state is ConnectionState.Connected) {
                    OutlinedButton(
                        onClick = onDisconnect,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 34.dp),
                    ) {
                        Text("Disconnect", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Text(
                text = presentation.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state is ConnectionState.Connected) {
                val hidStatusText = when {
                    state.uhid.uhidError != null -> "Error (${state.uhid.uhidError})"
                    state.uhid.uhidReady -> "Active"
                    else -> "Inactive"
                }
                val hidStatusColor = when {
                    state.uhid.uhidError != null -> StatusRed
                    state.uhid.uhidReady -> StatusGreen
                    else -> StatusAmber
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    CompactMetaItem(label = "Backend", value = state.backend.displayName)
                    CompactMetaItem(label = "Mode", value = mode.label)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    CompactMetaItem(label = "Identity", value = state.identityDisplayName())
                    CompactMetaItem(label = "UID / PID", value = "${state.uid} / ${state.pid}")
                    CompactMetaItem(
                        label = if (state.shizukuVersion != null) "Shizuku API" else "Transport",
                        value = state.shizukuVersion?.let { "v$it" } ?: "uinput",
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "HID",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = hidStatusText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = hidStatusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                StatusActionButton(
                    state = state,
                    enabled = actionsEnabled,
                    onRequestPermission = onRequestPermission,
                    onConnect = onConnect,
                    onRefresh = onRefresh,
                )
            }
        }
    }
}

@Composable
private fun CompactMetaItem(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun StatusActionButton(
    state: ConnectionState,
    enabled: Boolean,
    onRequestPermission: () -> Unit,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
) {
    when (state) {
        is ConnectionState.PermissionRequired -> {
            Button(
                onClick = onRequestPermission,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
            ) {
                Text("Grant Shizuku Permission")
            }
        }

        is ConnectionState.Disconnected -> {
            Button(
                onClick = onConnect,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
            ) {
                Text(if (state.backend == ActiveBackend.DIRECT_UINPUT) "Reconnect" else "Connect")
            }
        }

        ConnectionState.ProbingDirect -> {
            Button(
                onClick = {},
                enabled = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
            ) {
                Text("Starting /dev/uinput...")
            }
        }

        is ConnectionState.Binding -> {
            Button(
                onClick = {},
                enabled = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
            ) {
                Text("Binding...")
            }
        }

        is ConnectionState.Connected -> Unit

        is ConnectionState.DirectError,
        is ConnectionState.NotInstalled,
        is ConnectionState.WaitingForBinder,
        is ConnectionState.UnsupportedVersion,
        is ConnectionState.Error,
        -> {
            Button(
                onClick = onRefresh,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
            ) {
                Text("Retry")
            }
        }
    }
}

private data class StatusPresentation(
    val title: String,
    val summary: String,
    val indicatorColor: Color,
)

private fun ConnectionState.toPresentation(): StatusPresentation = when (this) {
    ConnectionState.ProbingDirect -> StatusPresentation(
        title = "Starting Direct /dev/uinput",
        summary = "Opening /dev/uinput and creating virtual mouse & keyboard devices...",
        indicatorColor = StatusBlue,
    )

    is ConnectionState.DirectError -> StatusPresentation(
        title = "Direct /dev/uinput unavailable",
        summary = message,
        indicatorColor = StatusRed,
    )

    ConnectionState.NotInstalled -> StatusPresentation(
        title = "Shizuku not installed",
        summary = "Install and start Shizuku to run Farra's shell-privileged UserService.",
        indicatorColor = StatusRed,
    )

    ConnectionState.WaitingForBinder -> StatusPresentation(
        title = "Waiting for Shizuku",
        summary = "Open Shizuku and make sure its service is running.",
        indicatorColor = StatusAmber,
    )

    is ConnectionState.UnsupportedVersion -> StatusPresentation(
        title = "Shizuku update required",
        summary = "Detected Shizuku API v$version. Farra requires Shizuku v11 or newer.",
        indicatorColor = StatusRed,
    )

    is ConnectionState.PermissionRequired -> StatusPresentation(
        title = "Permission required",
        summary = if (permanentlyDenied) {
            "Shizuku permission was denied. Enable Farra in Shizuku's authorized apps, then retry."
        } else {
            "Grant Shizuku access so Farra can start its shell UserService."
        },
        indicatorColor = StatusAmber,
    )

    is ConnectionState.Disconnected -> when (backend) {
        ActiveBackend.DIRECT_UINPUT -> StatusPresentation(
            title = "Disconnected",
            summary = "Direct /dev/uinput virtual devices were released. Tap Reconnect or switch backend.",
            indicatorColor = StatusAmber,
        )

        ActiveBackend.SHIZUKU -> StatusPresentation(
            title = "Disconnected",
            summary = "Shizuku is available. Tap Connect to bind the UserService.",
            indicatorColor = StatusAmber,
        )
    }

    ConnectionState.Binding -> StatusPresentation(
        title = "Binding UserService",
        summary = "Starting privileged process over Shizuku AIDL...",
        indicatorColor = StatusBlue,
    )

    is ConnectionState.Connected -> when (backend) {
        ActiveBackend.DIRECT_UINPUT -> StatusPresentation(
            title = "Connected",
            summary = "Virtual mouse & keyboard running directly on /dev/uinput.",
            indicatorColor = StatusGreen,
        )

        ActiveBackend.SHIZUKU -> StatusPresentation(
            title = "Connected",
            summary = when (identity) {
                UidIdentity.SHELL -> "UserService bound as shell (UID 2000)."
                UidIdentity.ROOT -> "UserService bound as root (UID 0)."
                UidIdentity.OTHER -> "UserService bound as unprivileged UID $uid."
            },
            indicatorColor = if (identity.isPrivilegedUid) StatusGreen else StatusAmber,
        )
    }

    is ConnectionState.Error -> StatusPresentation(
        title = "Connection error",
        summary = message,
        indicatorColor = StatusRed,
    )
}
