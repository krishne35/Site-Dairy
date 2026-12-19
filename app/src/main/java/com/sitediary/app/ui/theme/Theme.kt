package com.sitediary.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SiteLightScheme = lightColorScheme(
    primary = SiteColors.Primary,
    onPrimary = SiteColors.OnPrimary,
    primaryContainer = SiteColors.PrimaryContainer,
    onPrimaryContainer = SiteColors.OnPrimaryContainer,
    secondary = SiteColors.Secondary,
    onSecondary = SiteColors.OnSecondary,
    secondaryContainer = SiteColors.SecondaryContainer,
    onSecondaryContainer = SiteColors.OnSecondaryContainer,
    tertiary = SiteColors.Tertiary,
    onTertiary = SiteColors.OnTertiary,
    tertiaryContainer = SiteColors.TertiaryContainer,
    onTertiaryContainer = SiteColors.OnTertiaryContainer,
    background = SiteColors.Background,
    onBackground = SiteColors.OnSurface,
    surface = SiteColors.Surface,
    onSurface = SiteColors.OnSurface,
    surfaceVariant = SiteColors.SurfaceHigh,
    onSurfaceVariant = SiteColors.OnSurfaceVariant,
    surfaceContainerLowest = SiteColors.SurfaceLowest,
    surfaceContainerLow = SiteColors.SurfaceLow,
    surfaceContainer = SiteColors.SurfaceContainer,
    surfaceContainerHigh = SiteColors.SurfaceHigh,
    surfaceContainerHighest = SiteColors.SurfaceHighest,
    outline = SiteColors.Outline,
    outlineVariant = SiteColors.OutlineVariant,
    error = SiteColors.Error,
    errorContainer = SiteColors.ErrorContainer,
    onErrorContainer = SiteColors.OnErrorContainer
)

private val SiteDarkScheme = darkColorScheme(
    primary = SiteColors.DarkPrimary,
    onPrimary = SiteColors.DarkOnPrimary,
    primaryContainer = SiteColors.DarkPrimaryContainer,
    onPrimaryContainer = SiteColors.DarkOnPrimaryContainer,
    secondary = SiteColors.DarkSecondary,
    onSecondary = SiteColors.DarkOnSecondary,
    secondaryContainer = SiteColors.DarkSecondaryContainer,
    onSecondaryContainer = SiteColors.DarkOnSecondaryContainer,
    tertiary = SiteColors.DarkTertiary,
    onTertiary = SiteColors.DarkOnTertiary,
    tertiaryContainer = SiteColors.DarkTertiaryContainer,
    onTertiaryContainer = SiteColors.DarkOnTertiaryContainer,
    background = SiteColors.DarkBackground,
    onBackground = SiteColors.DarkOnSurface,
    surface = SiteColors.DarkSurface,
    onSurface = SiteColors.DarkOnSurface,
    surfaceVariant = SiteColors.DarkSurfaceHigh,
    onSurfaceVariant = SiteColors.DarkOnSurfaceVariant,
    surfaceContainerLowest = SiteColors.DarkSurfaceLowest,
    surfaceContainerLow = SiteColors.DarkSurfaceLow,
    surfaceContainer = SiteColors.DarkSurfaceContainer,
    surfaceContainerHigh = SiteColors.DarkSurfaceHigh,
    surfaceContainerHighest = SiteColors.DarkSurfaceHighest,
    outline = SiteColors.DarkOutline,
    outlineVariant = SiteColors.DarkOutlineVariant,
    error = SiteColors.DarkError,
    errorContainer = SiteColors.DarkErrorContainer,
    onErrorContainer = SiteColors.DarkOnErrorContainer
)

private val SiteShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun subtleBorder(): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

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
        surfaceContainerLow = Color(0xFFF3F6F0),
        surfaceContainer = Color(0xFFE9EEE6),
        surfaceContainerHigh = Color(0xFFDFE6DC),
        onSurface = Color(0xFF121812),
        onSurfaceVariant = Color(0xFF2B352B),
        outline = Color(0xFF475445),
        outlineVariant = Color(0xFF919E8D)
    ) else base

    MaterialTheme(
        colorScheme = scheme,
        typography = SiteTypography,
        shapes = SiteShapes,
        content = content
    )
}
