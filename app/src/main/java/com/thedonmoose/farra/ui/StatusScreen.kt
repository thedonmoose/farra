package com.thedonmoose.farra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.shizuku.ShizukuState
import com.thedonmoose.farra.shizuku.UidIdentity

private val StatusGreen = Color(0xFF4ADE80)
private val StatusAmber = Color(0xFFFBBF24)
private val StatusRed = Color(0xFFF87171)
private val StatusBlue = Color(0xFF60A5FA)

@Composable
fun StatusScreen(
    state: ShizukuState,
    onRequestPermission: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Farra",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Shizuku UserService Status",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            StatusCard(state = state)

            Spacer(modifier = Modifier.weight(1f))

            ActionRow(
                state = state,
                onRequestPermission = onRequestPermission,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onRefresh = onRefresh,
            )
        }
    }
}

@Composable
private fun StatusCard(state: ShizukuState) {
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
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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

            Text(
                text = presentation.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state is ShizukuState.Connected) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DetailRow(label = "Identity", value = state.identity.displayName)
                DetailRow(label = "UID", value = state.uid.toString())
                DetailRow(label = "PID", value = state.pid.toString())
                DetailRow(label = "Shizuku API", value = "v${state.shizukuVersion}")
                DetailRow(
                    label = "UHID Access",
                    value = if (state.identity.isPrivilegedUid) {
                        "Expected (UID ${state.uid})"
                    } else {
                        "Not expected"
                    },
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ActionRow(
    state: ShizukuState,
    onRequestPermission: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state) {
            is ShizukuState.PermissionRequired -> {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Grant Shizuku Permission")
                }
            }

            is ShizukuState.Connected -> {
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Disconnect")
                }
            }

            is ShizukuState.Disconnected -> {
                Button(
                    onClick = onConnect,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Connect")
                }
            }

            is ShizukuState.Binding -> {
                Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Binding...")
                }
            }

            is ShizukuState.NotInstalled,
            is ShizukuState.WaitingForBinder,
            is ShizukuState.UnsupportedVersion,
            is ShizukuState.Error,
            -> {
                Button(
                    onClick = onRefresh,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Retry")
                }
            }
        }
    }
}

private data class StatusPresentation(
    val title: String,
    val summary: String,
    val indicatorColor: Color,
)

private fun ShizukuState.toPresentation(): StatusPresentation = when (this) {
    ShizukuState.NotInstalled -> StatusPresentation(
        title = "Shizuku not installed",
        summary = "Install and start Shizuku to run Farra's shell-privileged UserService.",
        indicatorColor = StatusRed,
    )

    ShizukuState.WaitingForBinder -> StatusPresentation(
        title = "Waiting for Shizuku",
        summary = "Open Shizuku and make sure its service is running.",
        indicatorColor = StatusAmber,
    )

    is ShizukuState.UnsupportedVersion -> StatusPresentation(
        title = "Shizuku update required",
        summary = "Detected Shizuku API v$version. Farra requires Shizuku v11 or newer.",
        indicatorColor = StatusRed,
    )

    is ShizukuState.PermissionRequired -> StatusPresentation(
        title = "Permission required",
        summary = if (permanentlyDenied) {
            "Shizuku permission was denied. Enable Farra in Shizuku's authorized apps, then retry."
        } else {
            "Grant Shizuku access so Farra can start its shell UserService."
        },
        indicatorColor = StatusAmber,
    )

    ShizukuState.Disconnected -> StatusPresentation(
        title = "Disconnected",
        summary = "Shizuku is available. Tap Connect to bind the UserService.",
        indicatorColor = StatusAmber,
    )

    ShizukuState.Binding -> StatusPresentation(
        title = "Binding UserService",
        summary = "Starting privileged process over Shizuku AIDL...",
        indicatorColor = StatusBlue,
    )

    is ShizukuState.Connected -> StatusPresentation(
        title = "Connected",
        summary = when (identity) {
            UidIdentity.SHELL -> "UserService bound as shell (UID 2000). /dev/uhid is not probed in M0."
            UidIdentity.ROOT -> "UserService bound as root (UID 0). /dev/uhid is not probed in M0."
            UidIdentity.OTHER -> "UserService bound as unprivileged UID $uid."
        },
        indicatorColor = if (identity.isPrivilegedUid) StatusGreen else StatusAmber,
    )

    is ShizukuState.Error -> StatusPresentation(
        title = "Connection error",
        summary = message,
        indicatorColor = StatusRed,
    )
}
