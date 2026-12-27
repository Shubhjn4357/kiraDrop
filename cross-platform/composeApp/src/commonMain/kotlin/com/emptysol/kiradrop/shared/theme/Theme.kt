package com.emptysol.kiradrop.shared.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emptysol.kiradrop.shared.model.AccentPalette
import com.emptysol.kiradrop.shared.model.ThemePreference

// Exact Espresso Dark & Champagne Amber-Gold Palette matching Android app
val EspressoBackground = Color(0xFF1C1914)
val EspressoSurface = Color(0xFF231F18)
val EspressoSurfaceHigh = Color(0xFF2D271E)
val EspressoControl = Color(0xFF4A3F2B)
val EspressoControlMuted = Color(0xFF362E20)
val EspressoOutline = Color(0xFF5C503C)
val EspressoTextPrimary = Color(0xFFEDE7DC)
val EspressoTextSecondary = Color(0xFFABA294)

val AmberGold = Color(0xFFE5C384)
val AmberGoldOnPrimary = Color(0xFF3A2D11)
val AmberGoldContainer = Color(0xFF4A3F2B)
val AmberGoldOnContainer = Color(0xFFF6E2BA)

// Light Warm Ivory & Bronze Palette
val IvoryBackground = Color(0xFFFCF8F0)
val IvorySurface = Color(0xFFF4EFE4)
val IvorySurfaceHigh = Color(0xFFEBE4D6)
val IvoryControl = Color(0xFFE2D7C3)
val IvoryOutline = Color(0xFFC5B79E)
val IvoryTextPrimary = Color(0xFF201C16)
val IvoryTextSecondary = Color(0xFF5C5346)
val LightAmberPrimary = Color(0xFF7B5A18)

val StatusError = Color(0xFFF28B82)
val StatusSuccess = Color(0xFF81C995)

private fun amberDarkScheme() = darkColorScheme(
    primary = AmberGold,
    onPrimary = AmberGoldOnPrimary,
    primaryContainer = AmberGoldContainer,
    onPrimaryContainer = AmberGoldOnContainer,
    secondary = AmberGold,
    onSecondary = AmberGoldOnPrimary,
    secondaryContainer = EspressoControl,
    onSecondaryContainer = EspressoTextPrimary,
    tertiary = AmberGold,
    onTertiary = AmberGoldOnPrimary,
    background = EspressoBackground,
    onBackground = EspressoTextPrimary,
    surface = EspressoBackground,
    onSurface = EspressoTextPrimary,
    surfaceVariant = EspressoControlMuted,
    onSurfaceVariant = EspressoTextSecondary,
    surfaceContainerLowest = Color(0xFF15120E),
    surfaceContainerLow = EspressoSurface,
    surfaceContainer = EspressoSurfaceHigh,
    surfaceContainerHigh = EspressoControlMuted,
    surfaceContainerHighest = EspressoControl,
    outline = EspressoOutline,
    outlineVariant = Color(0xFF3A3224),
    error = StatusError,
    onError = Color(0xFF3D0C08),
)

private fun amberLightScheme() = lightColorScheme(
    primary = LightAmberPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3DFAF),
    onPrimaryContainer = Color(0xFF281B00),
    secondary = Color(0xFF6B5C3F),
    onSecondary = Color.White,
    secondaryContainer = IvoryControl,
    onSecondaryContainer = IvoryTextPrimary,
    background = IvoryBackground,
    onBackground = IvoryTextPrimary,
    surface = IvoryBackground,
    onSurface = IvoryTextPrimary,
    surfaceVariant = IvorySurfaceHigh,
    onSurfaceVariant = IvoryTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = IvorySurface,
    surfaceContainer = IvorySurfaceHigh,
    surfaceContainerHigh = Color(0xFFE7DEC9),
    surfaceContainerHighest = IvoryControl,
    outline = IvoryOutline,
    outlineVariant = Color(0xFFD9CDB8),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private fun customDarkScheme(primary: Color, bg: Color, card: Color, control: Color): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = Color(0xFF0E1A18),
    primaryContainer = control,
    onPrimaryContainer = Color(0xFFECF3F1),
    secondary = primary,
    onSecondary = Color(0xFF0E1A18),
    secondaryContainer = control,
    onSecondaryContainer = Color(0xFFECEAE6),
    background = bg,
    onBackground = Color(0xFFECEAE6),
    surface = bg,
    onSurface = Color(0xFFECEAE6),
    surfaceVariant = card,
    onSurfaceVariant = Color(0xFFA8AFAF),
    surfaceContainerLowest = bg,
    surfaceContainerLow = card,
    surfaceContainer = card,
    surfaceContainerHigh = control,
    surfaceContainerHighest = control,
    outline = control.copy(alpha = 0.9f),
    outlineVariant = card,
    error = StatusError,
    onError = Color(0xFF3D0C08),
)

private fun customLightScheme(primary: Color): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = primary.copy(alpha = 0.16f),
    onPrimaryContainer = Color(0xFF15191A),
    secondary = primary,
    secondaryContainer = primary.copy(alpha = 0.14f),
    onSecondaryContainer = Color(0xFF1A1E1F),
    background = Color(0xFFF8F9FA),
    onBackground = Color(0xFF191C1E),
    surface = Color(0xFFF8F9FA),
    onSurface = Color(0xFF191C1E),
    surfaceContainerLow = Color(0xFFF0F2F5),
    surfaceContainer = Color(0xFFE9EDF1),
    surfaceContainerHighest = Color(0xFFE0E5EB),
)

val FluxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

val FluxTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
    ),
)

@Composable
fun KiraDropTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    accentPalette: AccentPalette = AccentPalette.AMBER,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when (accentPalette) {
        AccentPalette.AMBER -> if (darkTheme) amberDarkScheme() else amberLightScheme()
        AccentPalette.TEAL -> if (darkTheme) {
            customDarkScheme(Color(0xFF78D7D3), Color(0xFF111B1B), Color(0xFF182525), Color(0xFF253C3B))
        } else customLightScheme(Color(0xFF006A67))
        AccentPalette.OCEAN -> if (darkTheme) {
            customDarkScheme(Color(0xFF91C5FF), Color(0xFF121821), Color(0xFF19222E), Color(0xFF27384D))
        } else customLightScheme(Color(0xFF1A5FB4))
        AccentPalette.EMERALD -> if (darkTheme) {
            customDarkScheme(Color(0xFF88D9A8), Color(0xFF121B15), Color(0xFF18261D), Color(0xFF263F30))
        } else customLightScheme(Color(0xFF1B7A46))
        AccentPalette.VIOLET -> if (darkTheme) {
            customDarkScheme(Color(0xFFCDB9FF), Color(0xFF181421), Color(0xFF211C2D), Color(0xFF372D4B))
        } else customLightScheme(Color(0xFF6345A8))
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FluxTypography,
        shapes = FluxShapes,
        content = content,
    )
}
