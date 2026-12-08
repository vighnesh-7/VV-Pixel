package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = PixelCobalt80,
    onPrimary = PixelOnCobalt80,
    primaryContainer = PixelCobaltContainer80,
    onPrimaryContainer = PixelOnCobaltContainer80,
    secondary = PixelTeal80,
    onSecondary = PixelOnTeal80,
    secondaryContainer = PixelTealContainer80,
    onSecondaryContainer = PixelOnTealContainer80,
    tertiary = PixelAmber80,
    onTertiary = PixelOnAmber80,
    tertiaryContainer = PixelAmberContainer80,
    onTertiaryContainer = PixelOnAmberContainer80,
    background = PixelDarkBackground,
    onBackground = Color(0xFFE6EAF2),
    surface = PixelDarkSurface,
    onSurface = Color(0xFFE6EAF2),
    surfaceVariant = PixelDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB7C0D1),
    surfaceContainerLow = PixelDarkSurfaceContainerLow,
    surfaceContainer = PixelDarkSurfaceContainer,
    surfaceContainerHigh = PixelDarkSurfaceContainerHigh,
    outline = PixelDarkOutline,
    outlineVariant = PixelDarkOutlineVariant
)

private val LightColorScheme = lightColorScheme(
    primary = PixelCobalt40,
    onPrimary = PixelOnCobalt40,
    primaryContainer = PixelCobaltContainer40,
    onPrimaryContainer = PixelOnCobaltContainer40,
    secondary = PixelTeal40,
    onSecondary = PixelOnTeal40,
    secondaryContainer = PixelTealContainer40,
    onSecondaryContainer = PixelOnTealContainer40,
    tertiary = PixelAmber40,
    onTertiary = PixelOnAmber40,
    tertiaryContainer = PixelAmberContainer40,
    onTertiaryContainer = PixelOnAmberContainer40,
    background = PixelLightBackground,
    onBackground = Color(0xFF151922),
    surface = PixelLightSurface,
    onSurface = Color(0xFF151922),
    surfaceVariant = PixelLightSurfaceVariant,
    onSurfaceVariant = Color(0xFF495264),
    surfaceContainerLow = PixelLightSurfaceContainerLow,
    surfaceContainer = PixelLightSurfaceContainer,
    surfaceContainerHigh = PixelLightSurfaceContainerHigh,
    outline = PixelLightOutline,
    outlineVariant = PixelLightOutlineVariant
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
