package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = BrandPlum,
    onPrimary = Color.White,
    primaryContainer = BrandPlumSoft,
    onPrimaryContainer = BrandPlumDeep,
    secondary = BrandMagenta,
    onSecondary = Color.White,
    secondaryContainer = BrandMagentaSoft,
    onSecondaryContainer = BrandMagentaDeep,
    tertiary = BrandBerry,
    onTertiary = Color.White,
    tertiaryContainer = BrandBerrySoft,
    onTertiaryContainer = BrandPlumDeep,
    background = MilkyPinkCanvas,
    onBackground = InkCharcoal,
    surface = MilkyPinkCanvas,
    onSurface = InkCharcoal,
    surfaceVariant = MilkyBlushSurface,
    onSurfaceVariant = MutedPlumGray,
    surfaceContainerLowest = MilkyWhiteCard,
    surfaceContainerLow = MilkyBlushSurface,
    surfaceContainer = MilkyBlushSurface,
    surfaceContainerHigh = MilkyRoseTintSurface,
    outline = SoftOutline,
    outlineVariant = HairlinePlum,
    error = AlertCrimson,
    onError = Color.White,
    errorContainer = AlertCrimsonSoft,
    onErrorContainer = AlertCrimsonInk
)

private val DarkColorScheme = darkColorScheme(
    primary = LightOrchidPrimary,
    onPrimary = BrandPlumDeep,
    primaryContainer = BrandPlum,
    onPrimaryContainer = BrandPlumSoft,
    secondary = LightRoseSecondary,
    onSecondary = BrandMagentaDeep,
    secondaryContainer = BrandMagentaDeep,
    onSecondaryContainer = BrandMagentaSoft,
    tertiary = LightBerryTertiary,
    onTertiary = BrandPlumDeep,
    tertiaryContainer = BrandBerry,
    onTertiaryContainer = BrandBerrySoft,
    background = NightPlumBackground,
    onBackground = NightTextPrimary,
    surface = NightPlumBackground,
    onSurface = NightTextPrimary,
    surfaceVariant = NightPlumSurface,
    onSurfaceVariant = NightTextSecondary,
    surfaceContainerLowest = NightPlumElevated,
    surfaceContainerLow = NightPlumSurface,
    surfaceContainer = NightPlumSurface,
    surfaceContainerHigh = NightPlumElevated,
    outline = NightOutline,
    outlineVariant = NightOutline,
    error = LightRoseSecondary,
    onError = AlertCrimsonInk,
    errorContainer = AlertCrimsonInk,
    onErrorContainer = AlertCrimsonSoft
)

val MatchLockShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MatchLockTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MatchLockTypography,
        shapes = MatchLockShapes,
        content = content
    )
}
