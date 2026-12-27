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

private val LightColors = lightColorScheme(
    primary = ForgeEmerald,
    onPrimary = Color.White,
    primaryContainer = ForgeMintContainer,
    onPrimaryContainer = ForgeEmeraldDeep,
    secondary = BlueprintIndigo,
    onSecondary = Color.White,
    secondaryContainer = BlueprintIndigoContainer,
    onSecondaryContainer = Color(0xFF10216B),
    tertiary = SignalAmber,
    onTertiary = Color.White,
    tertiaryContainer = SignalAmberContainer,
    onTertiaryContainer = Color(0xFF5A3402),
    error = AlertCrimson,
    onError = Color.White,
    errorContainer = AlertCrimsonContainer,
    onErrorContainer = Color(0xFF691215),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = Color(0xFFDCE5E1)
)

private val DarkColors = darkColorScheme(
    primary = ForgeEmeraldLight,
    onPrimary = Color(0xFF003824),
    primaryContainer = ForgeMintContainerDark,
    onPrimaryContainer = Color(0xFF9DF2CA),
    secondary = Color(0xFF91A7FF),
    onSecondary = Color(0xFF0D2068),
    secondaryContainer = BlueprintIndigoContainerDark,
    onSecondaryContainer = Color(0xFFD7E0FF),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF422600),
    tertiaryContainer = SignalAmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    error = Color(0xFFFF8787),
    onError = Color(0xFF5C0A0C),
    errorContainer = AlertCrimsonContainerDark,
    onErrorContainer = Color(0xFFFFD8D8),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1F302A)
)

val ZipForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZipForgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ZipForgeTypography,
        shapes = ZipForgeShapes,
        content = content
    )
}
