package com.nox.store.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.nox.store.data.model.AppThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = PlayDarkPrimary,
    onPrimary = PlayDarkOnPrimary,
    primaryContainer = PlayDarkSecondaryContainer,
    onPrimaryContainer = PlayDarkOnSecondaryContainer,
    secondary = PlayDarkPrimary,
    onSecondary = PlayDarkOnPrimary,
    secondaryContainer = PlayDarkSecondaryContainer,
    onSecondaryContainer = PlayDarkOnSecondaryContainer,
    tertiary = Color(0xFFA8C7FA),
    background = PlayDarkBackground,
    onBackground = PlayDarkOnSurface,
    surface = PlayDarkBackground,
    onSurface = PlayDarkOnSurface,
    surfaceVariant = PlayDarkContainer,
    onSurfaceVariant = PlayDarkOnSurfaceVariant,
    surfaceContainerLowest = PlayDarkContainerLowest,
    surfaceContainerLow = PlayDarkContainerLow,
    surfaceContainer = PlayDarkContainer,
    surfaceContainerHigh = PlayDarkContainerHigh,
    surfaceContainerHighest = PlayDarkContainerHighest,
    outline = PlayDarkOutline,
    outlineVariant = PlayDarkOutlineVariant,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410)
)

private val AmoledColorScheme = DarkColorScheme.copy(
    background = AmoledBackground,
    surface = AmoledBackground,
    surfaceVariant = Color(0xFF111112),
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = Color(0xFF0A0A0B),
    surfaceContainer = Color(0xFF111112),
    surfaceContainerHigh = Color(0xFF1A1B1C),
    surfaceContainerHighest = Color(0xFF242526)
)

private val LightColorScheme = lightColorScheme(
    primary = NoxPrimary,
    onPrimary = Color.White,
    primaryContainer = PlayLightSecondaryContainer,
    onPrimaryContainer = PlayLightOnSecondaryContainer,
    secondary = NoxPrimary,
    onSecondary = Color.White,
    secondaryContainer = PlayLightSecondaryContainer,
    onSecondaryContainer = PlayLightOnSecondaryContainer,
    tertiary = Color(0xFF0B57D0),
    background = PlayLightBackground,
    onBackground = PlayLightOnSurface,
    surface = PlayLightBackground,
    onSurface = PlayLightOnSurface,
    surfaceVariant = PlayLightContainer,
    onSurfaceVariant = PlayLightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = PlayLightContainerLow,
    surfaceContainer = PlayLightContainer,
    surfaceContainerHigh = PlayLightContainerHigh,
    surfaceContainerHighest = PlayLightContainerHighest,
    outline = PlayLightOutline,
    outlineVariant = PlayLightOutlineVariant,
    error = Color(0xFFB3261E),
    onError = Color.White
)

@Composable
fun NoxStoreTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.AMOLED -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) {
                val dynamicDark = dynamicDarkColorScheme(context)
                if (themeMode == AppThemeMode.AMOLED) {
                    dynamicDark.copy(
                        background = AmoledBackground,
                        surface = AmoledSurface,
                        surfaceVariant = AmoledCard,
                        surfaceContainer = AmoledCard,
                        outline = AmoledCardBorder,
                        outlineVariant = AmoledCardBorder
                    )
                } else {
                    dynamicDark
                }
            } else {
                dynamicLightColorScheme(context)
            }
        }
        themeMode == AppThemeMode.AMOLED -> AmoledColorScheme
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.decorView.setBackgroundColor(colorScheme.background.toArgb())
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}
