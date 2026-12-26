package com.savestate.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private fun darkScheme(c: AppColors) = darkColorScheme(
    primary = c.accent,
    onPrimary = c.onAccent,
    primaryContainer = c.accentSoft,
    onPrimaryContainer = c.textPrimary,
    secondary = c.accent,
    onSecondary = c.onAccent,
    background = c.background,
    onBackground = c.textPrimary,
    surface = c.surface,
    onSurface = c.textPrimary,
    surfaceVariant = c.field,
    // Without this the menus would be tinted with the accent
    surfaceTint = c.surface,
    onSurfaceVariant = c.textSecondary,
    error = c.statusError,
    onError = c.onAccent,
)

private fun lightScheme(c: AppColors) = lightColorScheme(
    primary = c.accent,
    onPrimary = c.onAccent,
    primaryContainer = c.accentSoft,
    onPrimaryContainer = c.accent,
    secondary = c.accent,
    onSecondary = c.onAccent,
    background = c.background,
    onBackground = c.textPrimary,
    surface = c.surface,
    onSurface = c.textPrimary,
    surfaceVariant = c.field,
    // Without this the menus would be tinted with the accent
    surfaceTint = c.surface,
    onSurfaceVariant = c.textSecondary,
    error = c.statusError,
    onError = c.onAccent,
)

/** Gives the colors of [theme] to the whole app, through [LocalAppColors] and Material. */
@Composable
fun SaveStateTheme(
    theme: AppTheme = AppTheme.DARK,
    content: @Composable () -> Unit
) {
    val appColors = theme.colors
    val colorScheme = if (theme.isDark) darkScheme(appColors) else lightScheme(appColors)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            // The app draws behind the bars: only their icons have to follow the theme.
            window.decorView.setBackgroundColor(appColors.background.toArgb())
            WindowCompat.getInsetsController(window, view).run {
                isAppearanceLightStatusBars = !theme.isDark
                isAppearanceLightNavigationBars = !theme.isDark
            }
        }
    }

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
