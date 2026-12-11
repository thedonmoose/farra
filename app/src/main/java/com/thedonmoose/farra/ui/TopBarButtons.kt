package com.thedonmoose.farra.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.R

private val ButtonDiameter = 34.dp
private val SettingsTouchTarget = 46.dp
private val MinimizeTint = Color(0xFFE2E8F0)
private val MinimizeBackground = Color(0xFF202636)
private val MinimizeBorder = Color(0xFF323B52)
private val QuitTint = Color(0xFFF87171)
private val QuitBackground = Color(0x1FF87171)
private val QuitBorder = Color(0x59F87171)

@Composable
private fun TopBarIconButton(
    @DrawableRes iconRes: Int,
    description: String,
    tint: Color,
    background: Color,
    border: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(ButtonDiameter)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, border, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun SettingsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(SettingsTouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Settings" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ButtonDiameter)
                .clip(CircleShape)
                .background(MinimizeBackground)
                .border(1.dp, MinimizeBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = null,
                tint = MinimizeTint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun MinimizeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    TopBarIconButton(
        iconRes = R.drawable.ic_minimize,
        description = "Minimize Farra",
        tint = MinimizeTint,
        background = MinimizeBackground,
        border = MinimizeBorder,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
internal fun QuitButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    TopBarIconButton(
        iconRes = R.drawable.ic_close,
        description = "Quit Farra",
        tint = QuitTint,
        background = QuitBackground,
        border = QuitBorder,
        onClick = onClick,
        modifier = modifier,
    )
}
