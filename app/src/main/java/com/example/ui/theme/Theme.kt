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

private val PulseDarkColorScheme = darkColorScheme(
    primary = DarkCoralPrimary,
    onPrimary = OnDarkCoralPrimary,
    primaryContainer = DarkCrimsonContainer,
    onPrimaryContainer = OnDarkCrimsonContainer,
    secondary = DarkVitalTeal,
    onSecondary = Color(0xFF00201A),
    secondaryContainer = DarkVitalTealContainer,
    onSecondaryContainer = OnDarkVitalTealContainer,
    tertiary = DarkUrgentEmber,
    onTertiary = Color(0xFF3E1600),
    tertiaryContainer = DarkUrgentEmberContainer,
    onTertiaryContainer = OnDarkUrgentEmberContainer,
    background = DarkBg,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkInkSecondary,
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF3B3033),
    outline = DarkOutline,
    outlineVariant = Color(0xFF33282B),
    error = Color(0xFFFF897D),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF7D231C),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val PulseLightColorScheme = lightColorScheme(
    primary = PulseCrimson,
    onPrimary = Color.White,
    primaryContainer = PulseCrimsonContainer,
    onPrimaryContainer = OnPulseCrimsonContainer,
    secondary = VitalTeal,
    onSecondary = Color.White,
    secondaryContainer = VitalTealContainer,
    onSecondaryContainer = OnVitalTealContainer,
    tertiary = UrgentEmber,
    onTertiary = Color.White,
    tertiaryContainer = UrgentEmberContainer,
    onTertiaryContainer = OnUrgentEmberContainer,
    background = AlabasterBg,
    onBackground = InkPrimary,
    surface = PureSurface,
    onSurface = InkPrimary,
    surfaceVariant = SoftBlushSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PureSurface,
    surfaceContainerLow = AlabasterBg,
    surfaceContainer = SoftBlushSurface,
    surfaceContainerHigh = SubtleSurfaceHigh,
    surfaceContainerHighest = Color(0xFFE9DCDA),
    outline = HairlineOutline,
    outlineVariant = SubtleDivider,
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

val PulseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PulseDropTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) PulseDarkColorScheme else PulseLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = PulseShapes,
        content = content,
    )
}
