package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val EditorialLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = SlateTealSecondary,
    onSecondary = Color.White,
    secondaryContainer = SlateTealContainer,
    onSecondaryContainer = OnSlateTealContainer,
    tertiary = OchreTertiary,
    onTertiary = Color.White,
    tertiaryContainer = OchreContainer,
    onTertiaryContainer = OnOchreContainer,
    background = EditorialAlabaster,
    onBackground = EditorialInk,
    surface = EditorialAlabaster,
    onSurface = EditorialInk,
    surfaceVariant = EditorialStoneCard,
    onSurfaceVariant = EditorialMutedInk,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = EditorialPaperLow,
    surfaceContainer = EditorialStoneCard,
    surfaceContainerHigh = EditorialStoneHigh,
    outline = EditorialOutline,
    outlineVariant = EditorialHairline,
    error = EditorialErrorLight,
    onError = Color.White,
    errorContainer = EditorialErrorContainerLight,
    onErrorContainer = OnEditorialErrorContainerLight
)

private val EditorialDarkColorScheme = darkColorScheme(
    primary = DarkTerracottaPrimary,
    onPrimary = OnDarkTerracotta,
    primaryContainer = DarkTerracottaContainer,
    onPrimaryContainer = OnDarkTerracottaContainer,
    secondary = DarkSlateTealSecondary,
    onSecondary = OnDarkSlateTeal,
    secondaryContainer = DarkSlateTealContainer,
    onSecondaryContainer = OnDarkSlateTealContainer,
    tertiary = DarkOchreTertiary,
    onTertiary = OnDarkOchre,
    tertiaryContainer = DarkOchreContainer,
    onTertiaryContainer = OnDarkOchreContainer,
    background = DarkInkBackground,
    onBackground = DarkIvoryText,
    surface = DarkInkBackground,
    onSurface = DarkIvoryText,
    surfaceVariant = DarkSurfaceCard,
    onSurfaceVariant = DarkMutedText,
    surfaceContainerLowest = Color(0xFF0E0F12),
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceCard,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkHairline,
    error = EditorialErrorDark,
    onError = Color(0xFF690005),
    errorContainer = EditorialErrorContainerDark,
    onErrorContainer = OnEditorialErrorContainerDark
)

val EditorialShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BlogInTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> EditorialDarkColorScheme
        else -> EditorialLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = EditorialTypography,
        shapes = EditorialShapes,
        content = content
    )
}
