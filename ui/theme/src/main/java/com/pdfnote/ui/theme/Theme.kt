package com.pdfnote.ui.theme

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

private val LightColors = lightColorScheme(
    primary = Color(0xFF1A73E8), onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E3FD), onPrimaryContainer = Color(0xFF001D36),
    secondary = Color(0xFF5F6368), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8EAED), onSecondaryContainer = Color(0xFF1F1F1F),
    tertiary = Color(0xFF188038), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCEEA9B), onTertiaryContainer = Color(0xFF002204),
    background = Color(0xFFF8F9FA), onBackground = Color(0xFF1F1F1F),
    surface = Color.White, onSurface = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFFF1F3F4), onSurfaceVariant = Color(0xFF5F6368),
    outline = Color(0xFFDADCE0), outlineVariant = Color(0xFFE8EAED)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8AB4F8), onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF004A77), onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF9AA0A6), onSecondary = Color(0xFF2D2D2D),
    secondaryContainer = Color(0xFF3C4043), onSecondaryContainer = Color(0xFFE8EAED),
    tertiary = Color(0xFF81C995), onTertiary = Color(0xFF003910),
    tertiaryContainer = Color(0xFF005322), onTertiaryContainer = Color(0xFFCEEA9B),
    background = Color(0xFF1F1F1F), onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF2D2D2D), onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF3C4043), onSurfaceVariant = Color(0xFF9AA0A6),
    outline = Color(0xFF5F6368), outlineVariant = Color(0xFF3C4043)
)

private val AmoledColors = darkColorScheme(
    primary = Color(0xFF8AB4F8), onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF004A77), onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF9AA0A6), onSecondary = Color(0xFF2D2D2D),
    secondaryContainer = Color(0xFF3C4043), onSecondaryContainer = Color(0xFFE8EAED),
    tertiary = Color(0xFF81C995), onTertiary = Color(0xFF003910),
    background = Color.Black, onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF121212), onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF1E1E1E), onSurfaceVariant = Color(0xFF9AA0A6),
    outline = Color(0xFF333333), outlineVariant = Color(0xFF222222)
)

@Composable
fun PDFNoteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledTheme: Boolean = false,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme && amoledTheme -> AmoledColors
        darkTheme -> DarkColors
        else -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.surface.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(colorScheme = colorScheme, typography = PDFNoteTypography, content = content)
}
