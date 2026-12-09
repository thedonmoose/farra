package com.thedonmoose.farra.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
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

private val MinimizeTint = Color(0xFFCBD5E1)
private val QuitTint = Color(0xFFF08A8A)
private val QuitBackground = Color(0x1FF87171)

@Composable
private fun TopBarIconButton(
    @DrawableRes iconRes: Int,
    description: String,
    tint: Color,
    background: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(background)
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
internal fun MinimizeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    TopBarIconButton(
        iconRes = R.drawable.ic_minimize,
        description = "Minimize Farra",
        tint = MinimizeTint,
        background = Color.Transparent,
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
        onClick = onClick,
        modifier = modifier,
    )
}
