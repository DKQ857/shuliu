package com.apichat.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.apichat.app.data.SettingsStore

val BrandPrimary = Color(0xFF5B5BF0)
val BrandGradientStart = Color(0xFF6C63FF)
val BrandGradientEnd = Color(0xFF9B6BFF)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0D9488),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF5B7C78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3F4F0),
    onSecondaryContainer = Color(0xFF23423E),
    background = Color(0xFFF0FDFA),
    onBackground = Color(0xFF123A36),
    surface = Color.White,
    onSurface = Color(0xFF123A36),
    surfaceVariant = Color(0xFFE7F7F3),
    onSurfaceVariant = Color(0xFF56736F),
    surfaceContainerLow = Color(0xFFF7FEFC),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEDF9F6),
    outline = Color(0xFFCFE7E2),
    outlineVariant = Color(0xFFE2F2EE),
    error = Color(0xFFD93A3F),
    onError = Color.White,
    errorContainer = Color(0xFFFFE9E9),
    onErrorContainer = Color(0xFF6B1216)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF04332F),
    primaryContainer = Color(0xFF115E58),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF9FC9C3),
    onSecondary = Color(0xFF0A2E2B),
    secondaryContainer = Color(0xFF114943),
    onSecondaryContainer = Color(0xFFD8F5EE),
    background = Color(0xFF063D38),
    onBackground = Color(0xFFE8FBF6),
    surface = Color(0xFF0B4A45),
    onSurface = Color(0xFFE8FBF6),
    surfaceVariant = Color(0xFF12534C),
    onSurfaceVariant = Color(0xFFA9CCC5),
    surfaceContainerLow = Color(0xFF0A443F),
    surfaceContainer = Color(0xFF0C4C46),
    surfaceContainerHigh = Color(0xFF12534C),
    outline = Color(0xFF226B63),
    outlineVariant = Color(0xFF18574F),
    error = Color(0xFFFF8A8E),
    onError = Color(0xFF3A0A0D),
    errorContainer = Color(0xFF4A1114),
    onErrorContainer = Color(0xFFFFDAD9)
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun ApiChatTheme(
    settings: SettingsStore,
    content: @Composable () -> Unit
) {
    val dark = when (settings.themeMode) {
        SettingsStore.THEME_LIGHT -> false
        SettingsStore.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    val colors = if (dark) DarkColors else LightColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content
    )
}
