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

private val MayaDarkColorScheme = darkColorScheme(
    primary = MayaTeal400,
    onPrimary = Obsidian950,
    primaryContainer = MayaTealContainerDark,
    onPrimaryContainer = MayaTeal300,
    secondary = MayaAmber400,
    onSecondary = Obsidian950,
    secondaryContainer = MayaAmberContainerDark,
    onSecondaryContainer = MayaAmber200,
    tertiary = MayaSky400,
    onTertiary = Obsidian950,
    tertiaryContainer = MayaSkyContainerDark,
    onTertiaryContainer = Color(0xFFBAE6FD),
    error = MayaCrimson400,
    onError = Obsidian950,
    errorContainer = MayaCrimsonContainerDark,
    onErrorContainer = Color(0xFFFECACA),
    background = Obsidian900,
    onBackground = InkLightPrimary,
    surface = Obsidian900,
    onSurface = InkLightPrimary,
    surfaceVariant = Obsidian800,
    onSurfaceVariant = InkLightSecondary,
    surfaceContainerLowest = Obsidian950,
    surfaceContainerLow = Obsidian850,
    surfaceContainer = Obsidian800,
    surfaceContainerHigh = Obsidian750,
    surfaceContainerHighest = Color(0xFF263B59),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSoft,
)

private val MayaLightColorScheme = lightColorScheme(
    primary = MayaTeal700,
    onPrimary = Color.White,
    primaryContainer = MayaTealContainerLight,
    onPrimaryContainer = MayaTeal800,
    secondary = MayaAmber700,
    onSecondary = Color.White,
    secondaryContainer = MayaAmberContainerLight,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = MayaSky700,
    onTertiary = Color.White,
    tertiaryContainer = MayaSkyContainerLight,
    onTertiaryContainer = Color(0xFF0C4A6E),
    error = MayaCrimson700,
    onError = Color.White,
    errorContainer = MayaCrimsonContainerLight,
    onErrorContainer = Color(0xFF7F1D1D),
    background = Pearl50,
    onBackground = InkDarkPrimary,
    surface = Pearl50,
    onSurface = InkDarkPrimary,
    surfaceVariant = Pearl100,
    onSurfaceVariant = InkDarkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Pearl100,
    surfaceContainer = Pearl200,
    surfaceContainerHigh = Pearl300,
    surfaceContainerHighest = Color(0xFFC8D4E4),
    outline = PearlOutline,
    outlineVariant = Pearl200,
)

private val MayaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MayaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MayaDarkColorScheme else MayaLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = MayaTypography,
        shapes = MayaShapes,
        content = content,
    )
}
