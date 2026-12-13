package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = TerracottaDarkPrimary,
    onPrimary = OnTerracottaDark,
    primaryContainer = TerracottaDarkContainer,
    onPrimaryContainer = OnTerracottaDarkContainer,
    secondary = BazaarTealDarkSecondary,
    onSecondary = OnBazaarTealDark,
    secondaryContainer = BazaarTealDarkContainer,
    onSecondaryContainer = OnBazaarTealDarkContainer,
    tertiary = MarigoldDarkTertiary,
    onTertiary = OnMarigoldDark,
    tertiaryContainer = MarigoldDarkContainer,
    onTertiaryContainer = OnMarigoldDarkContainer,
    background = EspressoDarkBackground,
    onBackground = CreamOnDarkBackground,
    surface = EspressoDarkSurface,
    onSurface = CreamOnDarkBackground,
    surfaceVariant = EspressoDarkSurfaceVariant,
    onSurfaceVariant = CreamOnDarkSurfaceVariant,
    outline = WarmOutline
)

private val LightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = OnTerracotta,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = BazaarTealSecondary,
    onSecondary = OnBazaarTeal,
    secondaryContainer = BazaarTealContainer,
    onSecondaryContainer = OnBazaarTealContainer,
    tertiary = MarigoldTertiary,
    onTertiary = OnMarigold,
    tertiaryContainer = MarigoldContainer,
    onTertiaryContainer = OnMarigoldContainer,
    background = WarmCreamBackground,
    onBackground = EspressoOnBackground,
    surface = WarmSurface,
    onSurface = EspressoOnBackground,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = OnWarmSurfaceVariant,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant
)

private val LocalMarketShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LocalMarketTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = LocalMarketShapes,
        content = content
    )
}
