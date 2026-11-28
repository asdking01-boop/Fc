package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val KrasDarkColorScheme = darkColorScheme(
    primary = ElectricEmerald,
    onPrimary = ObsidianBg,
    primaryContainer = DeepEmerald,
    onPrimaryContainer = TextPrimary,
    secondary = ChampionshipGold,
    onSecondary = ObsidianBg,
    secondaryContainer = WarmGold,
    onSecondaryContainer = ObsidianBg,
    tertiary = VelocityCyan,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = StadiumDark,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    error = CrimsonRed,
    onError = TextPrimary
)

val KrasShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KrasFcTheme(
    isArabic: Boolean = false,
    content: @Composable () -> Unit
) {
    val direction = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = KrasDarkColorScheme,
            typography = krasTypography(isArabic),
            shapes = KrasShapes,
            content = content
        )
    }
}
