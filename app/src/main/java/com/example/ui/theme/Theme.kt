package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ZiiLightColors = lightColorScheme(
    primary = ZiiPurple,
    onPrimary = Color.White,
    primaryContainer = ZiiPurpleSoft,
    onPrimaryContainer = ZiiPurpleDark,
    secondary = ZiiTeal,
    onSecondary = Color.White,
    secondaryContainer = ZiiTealSoft,
    onSecondaryContainer = ZiiTealDark,
    tertiary = ZiiEmerald,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceMuted,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = ZiiRed,
    onError = Color.White,
    errorContainer = ZiiRedSoftLight,
    onErrorContainer = ZiiRed,
)

private val ZiiDarkColors = darkColorScheme(
    primary = ZiiPurpleLight,
    onPrimary = DarkBg,
    primaryContainer = Color(0xFF2E1065),
    onPrimaryContainer = Color(0xFFDDD6FE),
    secondary = ZiiTealLight,
    onSecondary = DarkBg,
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFF99F6E4),
    tertiary = ZiiMint,
    onTertiary = DarkBg,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = ZiiRedBright,
    onError = Color.White,
    errorContainer = ZiiRedSoftDark,
    onErrorContainer = Color(0xFFFCA5A5),
)

@Composable
fun ZiiYouTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) ZiiDarkColors else ZiiLightColors,
        typography = ZiiYouTypography,
        content = content,
    )
}
