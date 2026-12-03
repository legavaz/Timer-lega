package ru.timer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TimerDarkColorScheme = darkColorScheme(
    primary = TimerOrange,
    onPrimary = TimerOnAccent,
    primaryContainer = TimerOrangeContainer,
    onPrimaryContainer = TimerOrange,
    secondary = TimerBlue,
    onSecondary = TimerOnAccent,
    secondaryContainer = TimerBlueContainer,
    onSecondaryContainer = TimerBlue,
    tertiary = TimerBlue,
    onTertiary = TimerOnAccent,
    background = TimerBackground,
    onBackground = TimerTextPrimary,
    surface = TimerSurface,
    onSurface = TimerTextPrimary,
    surfaceVariant = TimerSurfaceVariant,
    onSurfaceVariant = TimerTextSecondary,
    outline = TimerOutline,
    outlineVariant = TimerOutline,
    error = TimerError,
    onError = TimerBackground,
)

/**
 * Тёмная тема приложения. Светлая тема не предусмотрена продуктовым планом.
 */
@Composable
fun TimerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TimerDarkColorScheme,
        typography = TimerTypography,
        content = content,
    )
}
