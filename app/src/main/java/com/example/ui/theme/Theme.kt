package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NoorDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = DeepObsidianInk,
    primaryContainer = AmberGoldDark,
    onPrimaryContainer = WarmIvory,
    secondary = SacredEmerald,
    onSecondary = WarmIvory,
    secondaryContainer = SacredEmeraldContainer,
    onSecondaryContainer = SacredEmeraldLight,
    tertiary = InfoSky,
    onTertiary = MidnightObsidian,
    background = MidnightObsidian,
    onBackground = WarmIvory,
    surface = DeepSapphire,
    onSurface = WarmIvory,
    surfaceVariant = StudioSlate,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerLowest = MidnightObsidian,
    surfaceContainerLow = DeepSapphire,
    surfaceContainer = StudioSlate,
    surfaceContainerHigh = StudioElevated,
    outline = StudioBorder,
    outlineVariant = Color(0xFF22344F),
    error = CrimsonError,
    onError = WarmIvory,
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFFFFB4AB)
)

private val NoorLightColorScheme = lightColorScheme(
    primary = LightGoldPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE6B8),
    onPrimaryContainer = DeepObsidianInk,
    secondary = SacredEmerald,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0F2E9),
    onSecondaryContainer = SacredEmeraldContainer,
    tertiary = Color(0xFF1565C0),
    onTertiary = Color.White,
    background = LightPaper,
    onBackground = LightInk,
    surface = Color.White,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightSubInk,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFDFBF7),
    surfaceContainer = Color(0xFFF4EFE4),
    surfaceContainerHigh = Color(0xFFECE5D5),
    outline = Color(0xFFD3CBB8),
    outlineVariant = Color(0xFFE3DCCB),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

val NoorShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NoorStudioTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NoorDarkColorScheme else NoorLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = NoorTypography,
        shapes = NoorShapes,
        content = content
    )
}
