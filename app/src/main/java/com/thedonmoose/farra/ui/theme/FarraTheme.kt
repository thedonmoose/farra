package com.thedonmoose.farra.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

@Immutable
data class FarraThemeTokens(
    val colors: FarraColors,
    val typography: FarraTypography,
)

val FieldDeckTheme = FarraThemeTokens(
    colors = FieldDeckColors,
    typography = FieldDeckTypography,
)

private val LocalFarraTokens = staticCompositionLocalOf { FieldDeckTheme }

object FarraTheme {
    val colors: FarraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalFarraTokens.current.colors

    val typography: FarraTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalFarraTokens.current.typography
}

@Composable
fun FarraTheme(
    tokens: FarraThemeTokens = FieldDeckTheme,
    content: @Composable () -> Unit,
) {
    val colors = tokens.colors
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.chassis,
            onBackground = colors.ink,
            surface = colors.chassis,
            onSurface = colors.ink,
            surfaceVariant = colors.panel,
            onSurfaceVariant = colors.inkDim,
            outlineVariant = colors.hairline,
            error = colors.danger,
        ),
    ) {
        CompositionLocalProvider(
            LocalFarraTokens provides tokens,
            LocalContentColor provides colors.ink,
            LocalTextStyle provides tokens.typography.label,
            content = content,
        )
    }
}
