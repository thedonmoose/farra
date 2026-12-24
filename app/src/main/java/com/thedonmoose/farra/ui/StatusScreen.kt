package com.thedonmoose.farra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UidIdentity
import com.thedonmoose.farra.ui.theme.FarraColors
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckBar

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
    val presentation = connection.toPresentation(FarraTheme.colors)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = FarraTheme.colors.chassis,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .deckBar()
                    .padding(start = 14.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandCluster(ledColor = presentation.indicatorColor)
                TopBarActions(onOpenSettings = onOpenSettings, onQuit = onQuit)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BackendSummaryCard(
                    uiState = uiState,
                    onSelectBackendMode = onSelectBackendMode,
                    enabled = loaded,
                )

                StatusCard(
                    presentation = presentation,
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
}

@Composable
private fun StatusCard(
    presentation: StatusPresentation,
    mode: BackendMode,
    state: ConnectionState,
    actionsEnabled: Boolean,
    onRequestPermission: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = FarraTheme.colors
    DeckPanel(title = "Connection") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatusLed(color = presentation.indicatorColor, size = 10.dp)
            Text(
                text = presentation.title,
                style = FarraTheme.typography.heading,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            if (state is ConnectionState.Connected) {
                DeckButton(label = "Disconnect", onClick = onDisconnect, minHeight = 36.dp)
            }
        }

        Text(
            text = presentation.summary,
            style = FarraTheme.typography.body,
            color = colors.inkMod,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.chassis, MessageShape)
                .drawBehind {
                    drawRect(presentation.indicatorColor, size = Size(2.dp.toPx(), size.height))
                }
                .padding(horizontal = 12.dp, vertical = 9.dp),
        )

        if (state is ConnectionState.Connected) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DeckMetaCell(
                    label = "Backend",
                    value = state.backend.displayName,
                    modifier = Modifier.weight(2f),
                )
                DeckMetaCell(label = "Mode", value = mode.label, modifier = Modifier.weight(1f))
            }
            ConnectionIdentityRow(connected = state)
            DeckMetaCell(
                label = "HID",
                value = when {
                    state.uhid.uhidError != null -> "Error (${state.uhid.uhidError})"
                    state.uhid.uhidReady -> "Active"
                    else -> "Inactive"
                },
                valueColor = when {
                    state.uhid.uhidError != null -> colors.danger
                    state.uhid.uhidReady -> colors.success
                    else -> colors.warning
                },
                modifier = Modifier.fillMaxWidth(),
            )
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

@Composable
private fun StatusActionButton(
    state: ConnectionState,
    enabled: Boolean,
    onRequestPermission: () -> Unit,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
) {
    val action = when (state) {
        is ConnectionState.PermissionRequired -> StatusAction("Grant Shizuku Permission", onRequestPermission)
        is ConnectionState.Disconnected -> StatusAction(
            label = if (state.backend == ActiveBackend.DIRECT_UINPUT) "Reconnect" else "Connect",
            onClick = onConnect,
        )
        ConnectionState.ProbingDirect -> StatusAction("Starting /dev/uinput...", onClick = null)
        ConnectionState.Binding -> StatusAction("Binding...", onClick = null)
        is ConnectionState.Connected -> return
        is ConnectionState.DirectError,
        ConnectionState.NotInstalled,
        ConnectionState.WaitingForBinder,
        is ConnectionState.UnsupportedVersion,
        is ConnectionState.Error,
        -> StatusAction("Retry", onRefresh)
    }
    DeckButton(
        label = action.label,
        onClick = action.onClick ?: {},
        enabled = enabled && action.onClick != null,
        style = DeckButtonStyle.PRIMARY,
        minHeight = 46.dp,
        modifier = Modifier.fillMaxWidth(),
    )
}

private val MessageShape = RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp)

private data class StatusAction(
    val label: String,
    val onClick: (() -> Unit)?,
)

private data class StatusPresentation(
    val title: String,
    val summary: String,
    val indicatorColor: Color,
)

private fun ConnectionState.toPresentation(colors: FarraColors): StatusPresentation = when (this) {
    ConnectionState.ProbingDirect -> StatusPresentation(
        title = "Starting Direct /dev/uinput",
        summary = "Opening /dev/uinput and creating virtual mouse & keyboard devices...",
        indicatorColor = colors.accent,
    )

    is ConnectionState.DirectError -> StatusPresentation(
        title = "Direct /dev/uinput unavailable",
        summary = message,
        indicatorColor = colors.danger,
    )

    ConnectionState.NotInstalled -> StatusPresentation(
        title = "Shizuku not installed",
        summary = "Install and start Shizuku to run Farra's shell-privileged UserService.",
        indicatorColor = colors.danger,
    )

    ConnectionState.WaitingForBinder -> StatusPresentation(
        title = "Waiting for Shizuku",
        summary = "Open Shizuku and make sure its service is running.",
        indicatorColor = colors.warning,
    )

    is ConnectionState.UnsupportedVersion -> StatusPresentation(
        title = "Shizuku update required",
        summary = "Detected Shizuku API v$version. Farra requires Shizuku v11 or newer.",
        indicatorColor = colors.danger,
    )

    is ConnectionState.PermissionRequired -> StatusPresentation(
        title = "Permission required",
        summary = if (permanentlyDenied) {
            "Shizuku permission was denied. Enable Farra in Shizuku's authorized apps, then retry."
        } else {
            "Grant Shizuku access so Farra can start its shell UserService."
        },
        indicatorColor = colors.warning,
    )

    is ConnectionState.Disconnected -> when (backend) {
        ActiveBackend.DIRECT_UINPUT -> StatusPresentation(
            title = "Disconnected",
            summary = "Direct /dev/uinput virtual devices were released. Tap Reconnect or switch backend.",
            indicatorColor = colors.warning,
        )

        ActiveBackend.SHIZUKU -> StatusPresentation(
            title = "Disconnected",
            summary = "Shizuku is available. Tap Connect to bind the UserService.",
            indicatorColor = colors.warning,
        )
    }

    ConnectionState.Binding -> StatusPresentation(
        title = "Binding UserService",
        summary = "Starting privileged process over Shizuku AIDL...",
        indicatorColor = colors.accent,
    )

    is ConnectionState.Connected -> when (backend) {
        ActiveBackend.DIRECT_UINPUT -> StatusPresentation(
            title = "Connected",
            summary = "Virtual mouse & keyboard running directly on /dev/uinput.",
            indicatorColor = colors.success,
        )

        ActiveBackend.SHIZUKU -> StatusPresentation(
            title = "Connected",
            summary = when (identity) {
                UidIdentity.SHELL -> "UserService bound as shell (UID 2000)."
                UidIdentity.ROOT -> "UserService bound as root (UID 0)."
                UidIdentity.OTHER -> "UserService bound as unprivileged UID $uid."
            },
            indicatorColor = if (identity.isPrivilegedUid) colors.success else colors.warning,
        )
    }

    is ConnectionState.Error -> StatusPresentation(
        title = "Connection error",
        summary = message,
        indicatorColor = colors.danger,
    )
}
