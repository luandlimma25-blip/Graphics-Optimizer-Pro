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
data class GameForgeSemanticColors(
    val confirmed: Color,
    val confirmedBg: Color,
    val estimated: Color,
    val estimatedBg: Color,
    val hypothesis: Color,
    val hypothesisBg: Color,
    val error: Color,
    val errorBg: Color,
    val unavailable: Color,
    val unavailableBg: Color,
    val cardBorder: Color,
    val isDark: Boolean
)

val LocalGameForgeColors = staticCompositionLocalOf {
    GameForgeSemanticColors(
        confirmed = EvidenceConfirmed,
        confirmedBg = EvidenceConfirmedBg,
        estimated = EvidenceEstimated,
        estimatedBg = EvidenceEstimatedBg,
        hypothesis = EvidenceHypothesis,
        hypothesisBg = EvidenceHypothesisBg,
        error = EvidenceError,
        errorBg = EvidenceErrorBg,
        unavailable = EvidenceUnavailable,
        unavailableBg = EvidenceUnavailableBg,
        cardBorder = GraphiteBorder,
        isDark = true
    )
}

private val GameForgeDarkScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = ElectricBlueBright,
    secondary = CyanAccent,
    onSecondary = Color(0xFF04222A),
    secondaryContainer = CyanContainer,
    onSecondaryContainer = CyanAccent,
    tertiary = VioletMuted,
    onTertiary = Color(0xFF0B0E24),
    background = ObsidianBg,
    onBackground = GraphiteTextPrimary,
    surface = GraphiteSurface,
    onSurface = GraphiteTextPrimary,
    surfaceVariant = GraphiteSurfaceElevated,
    onSurfaceVariant = GraphiteTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = GraphiteSurface,
    surfaceContainer = GraphiteSurfaceElevated,
    surfaceContainerHigh = GraphiteSurfaceHigh,
    surfaceContainerHighest = Color(0xFF222E42),
    outline = GraphiteBorder,
    outlineVariant = Color(0xFF1A2536),
    error = EvidenceError,
    onError = Color.White,
    errorContainer = EvidenceErrorBg,
    onErrorContainer = Color(0xFFFDA4AF)
)

private val GameForgeLightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF155E75),
    tertiary = Color(0xFF4F46E5),
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceElevated,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD9E4F2),
    outline = LightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF9F1239)
)

private val GameForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun GameForgeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) GameForgeDarkScheme else GameForgeLightScheme
    val semanticColors = if (darkTheme) {
        GameForgeSemanticColors(
            confirmed = EvidenceConfirmed,
            confirmedBg = EvidenceConfirmedBg,
            estimated = EvidenceEstimated,
            estimatedBg = EvidenceEstimatedBg,
            hypothesis = EvidenceHypothesis,
            hypothesisBg = EvidenceHypothesisBg,
            error = EvidenceError,
            errorBg = EvidenceErrorBg,
            unavailable = EvidenceUnavailable,
            unavailableBg = EvidenceUnavailableBg,
            cardBorder = GraphiteBorder,
            isDark = true
        )
    } else {
        GameForgeSemanticColors(
            confirmed = Color(0xFF047857),
            confirmedBg = Color(0xFFD1FAE5),
            estimated = Color(0xFFB45309),
            estimatedBg = Color(0xFFFEF3C7),
            hypothesis = Color(0xFF0369A1),
            hypothesisBg = Color(0xFFE0F2FE),
            error = Color(0xFFBE123C),
            errorBg = Color(0xFFFFE4E6),
            unavailable = Color(0xFF475569),
            unavailableBg = Color(0xFFE2E8F0),
            cardBorder = LightBorder,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalGameForgeColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GameForgeTypography,
            shapes = GameForgeShapes,
            content = content
        )
    }
}
