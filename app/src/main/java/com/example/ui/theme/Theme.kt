package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
data class StatusColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val subtleCard: Color
)

private val LightStatusColors = StatusColors(
    success = EmeraldSuccessLight,
    successContainer = EmeraldContainerLight,
    onSuccessContainer = EmeraldOnContainerLight,
    warning = AmberDemoLight,
    warningContainer = AmberContainerLight,
    onWarningContainer = AmberOnContainerLight,
    heroStart = HeroNavyStart,
    heroEnd = HeroNavyEnd,
    subtleCard = LightSurfaceVariant
)

private val DarkStatusColors = StatusColors(
    success = EmeraldSuccessDark,
    successContainer = EmeraldContainerDark,
    onSuccessContainer = EmeraldOnContainerDark,
    warning = AmberDemoDark,
    warningContainer = AmberContainerDark,
    onWarningContainer = AmberOnContainerDark,
    heroStart = Color(0xFF0A1426),
    heroEnd = Color(0xFF17316B),
    subtleCard = DarkSurfaceVariant
)

val LocalStatusColors = staticCompositionLocalOf { LightStatusColors }

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = OnCobaltLight,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = OnCobaltContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = LightOnSurface,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = CrimsonErrorLight,
    onError = Color.White,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = CrimsonOnContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = OnCobaltDark,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = DarkBackground,
    secondaryContainer = SlateContainerDark,
    onSecondaryContainer = DarkOnSurface,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = CrimsonErrorDark,
    onError = DarkBackground,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = CrimsonOnContainerDark
)

val VeriGlobeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object VeriGlobeTheme {
    val statusColors: StatusColors
        @Composable get() = LocalStatusColors.current
}

@Composable
fun VeriGlobeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors

    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VeriGlobeTypography,
            shapes = VeriGlobeShapes,
            content = content
        )
    }
}
