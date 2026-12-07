package com.example.campusregistration.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AppColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = IndigoLight,
    onPrimaryContainer = IndigoPrimary,
    secondary = TealAccent,
    onSecondary = Color.White,
    secondaryContainer = TealLight,
    onSecondaryContainer = TealAccent,
    background = SlateBackground,
    onBackground = SlateText,
    surface = SlateSurface,
    onSurface = SlateText,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = SlateMuted,
    error = CancelledFg,
    errorContainer = CancelledBg,
    onErrorContainer = CancelledFg
)

@Composable
fun CAMPUSREGISTRATIONTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = Typography,
        content = content
    )
}
