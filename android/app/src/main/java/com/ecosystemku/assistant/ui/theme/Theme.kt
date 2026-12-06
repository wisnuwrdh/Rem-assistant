package com.ecosystemku.assistant.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun EcosystemKuTheme(
    themeMode: String = "dark",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useLight = when (themeMode) {
        "light" -> true
        "system" -> !systemDark
        else -> false
    }
    isEcosystemLightTheme = useLight
    val view = LocalView.current
    SideEffect {
        isEcosystemLightTheme = useLight
        if (!view.isInEditMode) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = useLight
                controller.isAppearanceLightNavigationBars = useLight
            }
        }
    }

    val colorScheme = if (useLight) {
        lightColorScheme(
            primary = AccentBlue,
            onPrimary = Color.White,
            background = DominantBg,
            onBackground = TextPrimary,
            surface = SecondarySurface,
            onSurface = TextPrimary,
            surfaceVariant = ElevatedSurface,
            onSurfaceVariant = TextMuted,
            outline = BorderSubtle
        )
    } else {
        darkColorScheme(
            primary = AccentBlue,
            onPrimary = DominantBg,
            background = DominantBg,
            onBackground = TextPrimary,
            surface = SecondarySurface,
            onSurface = TextPrimary,
            surfaceVariant = ElevatedSurface,
            onSurfaceVariant = TextMuted,
            outline = BorderSubtle
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = EcosystemKuTypography,
        content = content
    )
}
