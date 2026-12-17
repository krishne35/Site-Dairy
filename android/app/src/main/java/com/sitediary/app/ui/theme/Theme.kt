package com.sitediary.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val SiteLightScheme = lightColorScheme(
    primary = SiteColors.Primary, onPrimary = SiteColors.OnPrimary,
    primaryContainer = SiteColors.PrimaryContainer, onPrimaryContainer = SiteColors.OnPrimaryContainer,
    secondary = SiteColors.Secondary, onSecondary = SiteColors.OnSecondary,
    secondaryContainer = SiteColors.SecondaryContainer, onSecondaryContainer = SiteColors.OnSecondaryContainer,
    tertiary = SiteColors.Tertiary, onTertiary = SiteColors.OnTertiary,
    tertiaryContainer = SiteColors.TertiaryContainer, onTertiaryContainer = SiteColors.OnTertiaryContainer,
    background = SiteColors.Background, onBackground = SiteColors.OnSurface,
    surface = SiteColors.Surface, onSurface = SiteColors.OnSurface,
    surfaceVariant = SiteColors.SurfaceHigh, onSurfaceVariant = SiteColors.OnSurfaceVariant,
    surfaceContainerLowest = SiteColors.SurfaceLowest,
    surfaceContainerLow = SiteColors.SurfaceLow,
    surfaceContainer = SiteColors.SurfaceContainer,
    surfaceContainerHigh = SiteColors.SurfaceHigh,
    surfaceContainerHighest = SiteColors.SurfaceHighest,
    outline = SiteColors.Outline, outlineVariant = SiteColors.OutlineVariant,
    error = SiteColors.Error
)

private val SiteDarkScheme = darkColorScheme(
    primary = SiteColors.DarkPrimary, onPrimary = SiteColors.DarkOnPrimary,
    primaryContainer = SiteColors.DarkPrimaryContainer, onPrimaryContainer = SiteColors.DarkOnPrimaryContainer,
    secondary = SiteColors.DarkSecondary, onSecondary = SiteColors.DarkOnSecondary,
    secondaryContainer = SiteColors.DarkSecondaryContainer, onSecondaryContainer = SiteColors.DarkOnSecondaryContainer,
    tertiary = SiteColors.DarkTertiary, onTertiary = SiteColors.DarkOnTertiary,
    tertiaryContainer = SiteColors.DarkTertiaryContainer, onTertiaryContainer = SiteColors.DarkOnTertiaryContainer,
    background = SiteColors.DarkBackground, onBackground = SiteColors.DarkOnSurface,
    surface = SiteColors.DarkSurface, onSurface = SiteColors.DarkOnSurface,
    surfaceVariant = SiteColors.DarkSurfaceHigh, onSurfaceVariant = SiteColors.DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF141A15),
    surfaceContainerLow = SiteColors.DarkSurfaceLow,
    surfaceContainer = SiteColors.DarkSurfaceContainer,
    surfaceContainerHigh = SiteColors.DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF394239),
    outline = SiteColors.DarkOutline, outlineVariant = SiteColors.DarkOutlineVariant,
    error = Color(0xFFFFB4AB)
)

private val SiteShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SiteDiaryTheme(
    darkTheme: Boolean = false,
    highVisibility: Boolean = false,
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) SiteDarkScheme else SiteLightScheme
    // High-visibility mode strengthens boundaries and text contrast without changing layout.
    val scheme = if (highVisibility && !darkTheme) base.copy(
        background = Color.White,
        surface = Color.White,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF4F6F1),
        surfaceContainer = Color(0xFFEAEFE7),
        surfaceContainerHigh = Color(0xFFE0E7DC),
        onSurface = Color(0xFF151B15),
        onSurfaceVariant = Color(0xFF303B30),
        outline = Color(0xFF4D594B),
        outlineVariant = Color(0xFF9AA696)
    ) else base

    MaterialTheme(
        colorScheme = scheme,
        typography = SiteTypography,
        shapes = SiteShapes,
        content = content
    )
}
