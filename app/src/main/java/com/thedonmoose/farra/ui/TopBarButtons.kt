package com.thedonmoose.farra.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.R
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckCap

private val TouchTargetWidth = 40.dp
private val TouchTargetHeight = 46.dp
private val CapSize = 34.dp

@Composable
private fun TopBarIconButton(
    @DrawableRes iconRes: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = FarraTheme.colors.inkMod,
    borderColor: Color = FarraTheme.colors.border,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(width = TouchTargetWidth, height = TouchTargetHeight)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(CapSize)
                .deckCap(
                    tone = FarraTheme.colors.quietCap,
                    pressed = pressed,
                    borderColor = borderColor,
                    bevelColor = FarraTheme.colors.quietBevel,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun TopBarActions(
    onQuit: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    onMinimize: (() -> Unit)? = null,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (onMinimize != null) {
            TopBarIconButton(
                iconRes = R.drawable.ic_minimize,
                description = "Minimize Farra",
                onClick = onMinimize,
            )
        }
        if (onOpenSettings != null) {
            TopBarIconButton(
                iconRes = R.drawable.ic_settings,
                description = "Settings",
                onClick = onOpenSettings,
            )
        }
        TopBarIconButton(
            iconRes = R.drawable.ic_close,
            description = "Quit Farra",
            onClick = onQuit,
            tint = FarraTheme.colors.danger,
            borderColor = FarraTheme.colors.danger.copy(alpha = 0.35f),
        )
    }
}
