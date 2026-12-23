package com.whispercppdemo.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun QuranTrackerTheme(
    themeMode: AppThemeMode = AppThemeMode.PARCHMENT,
    content: @Composable () -> Unit,
) {
    val palette = paletteFor(themeMode)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.emerald,
            onPrimary = Color(0xFF072219),
            primaryContainer = palette.emeraldContainer,
            onPrimaryContainer = palette.emerald,
            secondary = palette.gold,
            onSecondary = Color(0xFF231906),
            secondaryContainer = palette.goldContainer,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            error = palette.crimson,
            errorContainer = palette.crimsonContainer,
        )
    } else {
        lightColorScheme(
            primary = palette.emerald,
            onPrimary = Color.White,
            primaryContainer = palette.emeraldContainer,
            onPrimaryContainer = palette.emerald,
            secondary = palette.gold,
            onSecondary = Color.White,
            secondaryContainer = palette.goldContainer,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            error = palette.crimson,
            errorContainer = palette.crimsonContainer,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = palette.bg.toArgb()
            window.navigationBarColor = palette.navBarBg.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !palette.isDark
            controller.isAppearanceLightNavigationBars = !palette.isDark
        }
    }

    CompositionLocalProvider(LocalQuranPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
