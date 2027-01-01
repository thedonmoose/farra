package com.thedonmoose.farra.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.shizuku.ActiveBackend
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.shizuku.UidIdentity
import com.thedonmoose.farra.ui.DeckDivider
import com.thedonmoose.farra.ui.DeckMetaCell
import com.thedonmoose.farra.ui.DeckPanel
import com.thedonmoose.farra.ui.StatusLed
import com.thedonmoose.farra.ui.theme.FarraTheme

internal data class ConnectCopy(val title: String, val body: String)

internal fun connectCopy(connection: ConnectionState): ConnectCopy = when (connection) {
    ConnectionState.ProbingDirect -> ConnectCopy("Connecting", "Checking how this device can connect.")
    ConnectionState.Binding -> ConnectCopy("Connecting", "Starting Farra’s service through Shizuku.")
    is ConnectionState.Connected -> ConnectCopy(
        "Connected",
        if (connection.backend == ActiveBackend.SHIZUKU) {
            "Farra is running through Shizuku."
        } else {
            "This device lets Farra in directly. Nothing else to install."
        },
    )
    is ConnectionState.PermissionRequired -> if (connection.permanentlyDenied) {
        ConnectCopy(
            "Shizuku permission was denied",
            "Enable Farra in Shizuku’s authorized apps, then retry.",
        )
    } else {
        ConnectCopy(
            "Shizuku needs permission",
            "This device blocks direct access, so Farra connects through Shizuku.",
        )
    }
    ConnectionState.NotInstalled -> ConnectCopy(
        "Can’t connect on this device",
        "Direct access is blocked and Shizuku isn’t installed. Install and start Shizuku, then retry.",
    )
    ConnectionState.WaitingForBinder -> ConnectCopy(
        "Shizuku isn’t running",
        "Direct access is blocked. Start Shizuku, then retry.",
    )
    is ConnectionState.UnsupportedVersion -> ConnectCopy(
        "Update Shizuku",
        "Farra needs Shizuku v11 or newer. Update it, then retry.",
    )
    is ConnectionState.Disconnected -> ConnectCopy("Disconnected", "Connect to continue setup.")
    is ConnectionState.DirectError -> ConnectCopy("Can’t connect", connection.message)
    is ConnectionState.Error -> ConnectCopy("Can’t connect", connection.message)
}

internal enum class ChannelTone { OK, BUSY, WARN, BAD, IDLE }

internal data class Channel(val name: String, val path: String, val status: String, val tone: ChannelTone)

internal fun backendChannels(ui: BackendUiState): List<Channel> {
    val (directStatus, directTone) = directChannel(ui)
    val (shizukuStatus, shizukuTone) = shizukuChannel(ui.connection)
    return listOf(
        Channel("Direct", "/dev/uinput", directStatus, directTone),
        Channel("Shizuku", "/dev/uhid", shizukuStatus, shizukuTone),
    )
}

private fun directChannel(ui: BackendUiState): Pair<String, ChannelTone> {
    val connection = ui.connection
    return when {
        connection is ConnectionState.Connected && connection.backend == ActiveBackend.DIRECT_UINPUT ->
            "Connected" to ChannelTone.OK
        connection == ConnectionState.ProbingDirect -> "Opening…" to ChannelTone.BUSY
        connection is ConnectionState.DirectError -> "Unavailable" to ChannelTone.BAD
        connection is ConnectionState.Disconnected && connection.backend == ActiveBackend.DIRECT_UINPUT ->
            "Disconnected" to ChannelTone.IDLE
        ui.mode == BackendMode.SHIZUKU -> "Not used" to ChannelTone.IDLE
        ui.fallbackDiagnostic?.contains("denied", ignoreCase = true) == true -> "Permission denied" to ChannelTone.BAD
        else -> "Unavailable" to ChannelTone.BAD
    }
}

private fun shizukuChannel(connection: ConnectionState): Pair<String, ChannelTone> = when (connection) {
    is ConnectionState.Connected -> when {
        connection.backend != ActiveBackend.SHIZUKU -> "Not needed" to ChannelTone.IDLE
        connection.identity == UidIdentity.SHELL -> "Connected as shell" to ChannelTone.OK
        else -> "Connected" to ChannelTone.OK
    }
    ConnectionState.ProbingDirect -> "Standby" to ChannelTone.IDLE
    is ConnectionState.DirectError -> "Not used" to ChannelTone.IDLE
    ConnectionState.NotInstalled -> "Not installed" to ChannelTone.BAD
    ConnectionState.WaitingForBinder -> "Not running" to ChannelTone.WARN
    is ConnectionState.PermissionRequired ->
        (if (connection.permanentlyDenied) "Denied" else "Permission required") to ChannelTone.WARN
    ConnectionState.Binding -> "Binding…" to ChannelTone.BUSY
    is ConnectionState.UnsupportedVersion -> "Update required" to ChannelTone.BAD
    is ConnectionState.Error -> "Error" to ChannelTone.BAD
    is ConnectionState.Disconnected ->
        (if (connection.backend == ActiveBackend.SHIZUKU) "Disconnected" else "Standby") to ChannelTone.IDLE
}

@Composable
internal fun ConnectPanel(backend: BackendUiState, retried: Boolean) {
    DeckPanel(title = "Input backend", tag = backend.mode.label) {
        for (channel in backendChannels(backend)) {
            ChannelRow(channel)
            DeckDivider()
        }
        val active = if (backend.connection.isReady) "Active" else "Inactive"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DeckMetaCell(label = "Mouse", value = active, modifier = Modifier.weight(1f))
            DeckMetaCell(label = "Keyboard", value = active, modifier = Modifier.weight(1f))
        }
        if (retried && backend.connection == ConnectionState.NotInstalled) {
            Text(
                text = "Checked again. No change.",
                style = FarraTheme.typography.body,
                color = FarraTheme.colors.warning,
            )
        }
    }
}

@Composable
private fun ChannelRow(channel: Channel) {
    val colors = FarraTheme.colors
    val tone = when (channel.tone) {
        ChannelTone.OK -> colors.success
        ChannelTone.BUSY -> colors.accent
        ChannelTone.WARN -> colors.warning
        ChannelTone.BAD -> colors.danger
        ChannelTone.IDLE -> colors.ledOff
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusLed(color = tone, lit = channel.tone != ChannelTone.IDLE)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                style = FarraTheme.typography.heading.copy(fontSize = 16.sp),
                color = colors.ink,
            )
            Text(text = channel.path, style = FarraTheme.typography.note, color = colors.inkDim)
        }
        Text(text = channel.status, style = FarraTheme.typography.value, color = colors.inkMod)
    }
}
