package com.codeoxy.kicktv.core.theme

import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

private val KickColorScheme = darkColorScheme(
    background = KickColors.Background,
    surface = KickColors.Surface,
    primary = KickColors.Accent,
    onPrimary = KickColors.AccentText,
    onSurface = KickColors.TextPrimary,
)

@Composable
fun KickTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KickColorScheme,
        typography = KickTypography,
        content = content,
    )
}
