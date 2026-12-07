package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Immutable
data class SmartDocExtendedColors(
    val isDark: Boolean,
    val headerGradientStart: Color,
    val headerGradientMid: Color,
    val headerGradientEnd: Color,
    val inputFill: Color,
    val cardBorder: Color,
    val chipFill: Color,
) {
    val headerGradientBrush: Brush
        get() = Brush.verticalGradient(
            colors = listOf(headerGradientStart, headerGradientMid, headerGradientEnd),
        )

    val softHeaderBrush: Brush
        get() = Brush.verticalGradient(
            colors = listOf(headerGradientStart, headerGradientMid),
        )
}

val LocalSmartDocColors = staticCompositionLocalOf {
    SmartDocExtendedColors(
        isDark = false,
        headerGradientStart = SmartGradientLightTop,
        headerGradientMid = SmartGradientLightMid,
        headerGradientEnd = SmartGradientLightBottom,
        inputFill = SmartSurfaceLightInput,
        cardBorder = SmartBorderLight,
        chipFill = SmartSurfaceLightSoft,
    )
}

private val SmartDocDarkColorScheme = darkColorScheme(
    primary = SmartGreen,
    onPrimary = SmartWhite,
    primaryContainer = SmartGreenDarkContainer,
    onPrimaryContainer = SmartGreen,
    secondary = SmartGreen,
    onSecondary = SmartWhite,
    secondaryContainer = SmartSurfaceDarkElevated,
    onSecondaryContainer = SmartWhite,
    tertiary = SmartWarningDark,
    onTertiary = SmartBlack,
    background = SmartBlack,
    onBackground = SmartWhite,
    surface = SmartBlack,
    onSurface = SmartWhite,
    surfaceVariant = SmartSurfaceDarkCard,
    onSurfaceVariant = SmartWhite60,
    surfaceContainerLowest = SmartBlack,
    surfaceContainerLow = SmartSurfaceDarkLowest,
    surfaceContainer = SmartSurfaceDarkCard,
    surfaceContainerHigh = SmartSurfaceDarkElevated,
    surfaceContainerHighest = SmartBorderDark,
    outline = SmartBorderDark,
    outlineVariant = SmartSurfaceDarkElevated,
    error = SmartErrorDark,
    onError = SmartWhite,
)

private val SmartDocLightColorScheme = lightColorScheme(
    primary = SmartGreen,
    onPrimary = SmartWhite,
    primaryContainer = SmartGreenLightContainer,
    onPrimaryContainer = SmartGreenOnLightText,
    secondary = SmartGreenOnLightText,
    onSecondary = SmartWhite,
    secondaryContainer = SmartSurfaceLightElevated,
    onSecondaryContainer = SmartBlack,
    tertiary = SmartWarningLight,
    onTertiary = SmartWhite,
    background = SmartWhite,
    onBackground = SmartBlack87,
    surface = SmartWhite,
    onSurface = SmartBlack87,
    surfaceVariant = SmartSurfaceLightSoft,
    onSurfaceVariant = SmartBlack60,
    surfaceContainerLowest = SmartWhite,
    surfaceContainerLow = SmartWhite,
    surfaceContainer = SmartWhite,
    surfaceContainerHigh = SmartSurfaceLightSoft,
    surfaceContainerHighest = SmartSurfaceLightElevated,
    outline = SmartBorderLight,
    outlineVariant = SmartSurfaceLightElevated,
    error = SmartErrorLight,
    onError = SmartWhite,
)

private val SmartDocLightExtended = SmartDocExtendedColors(
    isDark = false,
    headerGradientStart = SmartGradientLightTop,
    headerGradientMid = SmartGradientLightMid,
    headerGradientEnd = SmartGradientLightBottom,
    inputFill = SmartSurfaceLightInput,
    cardBorder = SmartBorderLight,
    chipFill = SmartSurfaceLightSoft,
)

private val SmartDocDarkExtended = SmartDocExtendedColors(
    isDark = true,
    headerGradientStart = SmartGradientDarkTop,
    headerGradientMid = SmartGradientDarkMid,
    headerGradientEnd = SmartGradientDarkBottom,
    inputFill = SmartSurfaceDarkElevated,
    cardBorder = SmartBorderDark,
    chipFill = SmartSurfaceDarkElevated,
)

@Composable
fun SmartDocTheme(
    darkTheme: Boolean = false,
    isHindi: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) SmartDocDarkColorScheme else SmartDocLightColorScheme
    val extendedColors = if (darkTheme) SmartDocDarkExtended else SmartDocLightExtended
    val typography = smartDocTypography(isHindi = isHindi)

    CompositionLocalProvider(LocalSmartDocColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}

// Preserved wrapper to maintain compatibility with template references/tests
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    SmartDocTheme(darkTheme = darkTheme, content = content)
}
