package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SharePizzaExtendedColors(
    val glassFill: Color,
    val glassBorder: Color,
    val accentPurple: Color,
    val accentBlue: Color,
    val accentOrange: Color,
    val verifiedGreen: Color,
    val warningAmber: Color,
    val dangerRose: Color,
    val isDark: Boolean
)

val LocalSharePizzaColors = staticCompositionLocalOf {
    SharePizzaExtendedColors(
        glassFill = ObsidianGlassFill,
        glassBorder = ObsidianGlassBorder,
        accentPurple = ElectricPurple,
        accentBlue = ElectricBlue,
        accentOrange = PizzaOrange,
        verifiedGreen = VerifiedEmerald,
        warningAmber = WarningAmber,
        dangerRose = AlertRose,
        isDark = true
    )
}

private val SharePizzaDarkScheme = darkColorScheme(
    primary = ElectricPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2B1F4E),
    onPrimaryContainer = ElectricPurpleLight,
    secondary = ElectricBlue,
    onSecondary = ObsidianBg,
    secondaryContainer = Color(0xFF0E2B3E),
    onSecondaryContainer = ElectricBlue,
    tertiary = PizzaOrange,
    onTertiary = ObsidianBg,
    tertiaryContainer = Color(0xFF3E220D),
    onTertiaryContainer = PizzaOrange,
    background = ObsidianBg,
    onBackground = InkLightPrimary,
    surface = ObsidianSurface,
    onSurface = InkLightPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = InkLightSecondary,
    outline = Color(0xFF32344A),
    outlineVariant = ObsidianGlassBorder,
    error = AlertRose,
    onError = Color.White
)

private val SharePizzaLightScheme = lightColorScheme(
    primary = ElectricPurpleDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = ElectricPurpleDeep,
    secondary = ElectricBlueDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = ElectricBlueDeep,
    tertiary = PizzaOrangeDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEDD5),
    onTertiaryContainer = PizzaOrangeDeep,
    background = DaylightBg,
    onBackground = InkDarkPrimary,
    surface = DaylightSurface,
    onSurface = InkDarkPrimary,
    surfaceVariant = DaylightSurfaceElevated,
    onSurfaceVariant = InkDarkSecondary,
    outline = Color(0xFFD0D5E4),
    outlineVariant = DaylightGlassBorder,
    error = AlertRose,
    onError = Color.White
)

private val SharePizzaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun SharePizzaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SharePizzaDarkScheme else SharePizzaLightScheme
    val extended = if (darkTheme) {
        SharePizzaExtendedColors(
            glassFill = ObsidianGlassFill,
            glassBorder = ObsidianGlassBorder,
            accentPurple = ElectricPurple,
            accentBlue = ElectricBlue,
            accentOrange = PizzaOrange,
            verifiedGreen = VerifiedEmerald,
            warningAmber = WarningAmber,
            dangerRose = AlertRose,
            isDark = true
        )
    } else {
        SharePizzaExtendedColors(
            glassFill = DaylightGlassFill,
            glassBorder = DaylightGlassBorder,
            accentPurple = ElectricPurpleDeep,
            accentBlue = ElectricBlueDeep,
            accentOrange = PizzaOrangeDeep,
            verifiedGreen = VerifiedEmeraldDark,
            warningAmber = WarningAmber,
            dangerRose = AlertRose,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalSharePizzaColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SharePizzaTypography,
            shapes = SharePizzaShapes,
            content = content
        )
    }
}
