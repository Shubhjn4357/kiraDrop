package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.core.model.AccentPalette
import com.example.core.model.ThemePreference

@Immutable
data class KiraExtendedColors(
    val statusOnline: Color,
    val statusWarning: Color,
    val statusDanger: Color,
    val callBackground: Color,
    val callSurface: Color,
    val callAccept: Color,
    val callDecline: Color,
    val mediaScrim: Color,
    val codeSurface: Color,
)

private val DarkExtendedColors = KiraExtendedColors(
    statusOnline = StatusSuccess,
    statusWarning = Color(0xFFF2B866),
    statusDanger = StatusError,
    callBackground = Color(0xFF0E1014),
    callSurface = Color(0xFF1A1E24),
    callAccept = Color(0xFF22A06B),
    callDecline = Color(0xFFD93025),
    mediaScrim = Color(0xB8000000),
    codeSurface = Color(0xFF14110D),
)

private val LightExtendedColors = KiraExtendedColors(
    statusOnline = Color(0xFF1B7A46),
    statusWarning = Color(0xFFB26A00),
    statusDanger = Color(0xFFB3261E),
    callBackground = Color(0xFF14171D),
    callSurface = Color(0xFF20252E),
    callAccept = Color(0xFF1B7A46),
    callDecline = Color(0xFFB3261E),
    mediaScrim = Color(0xCC000000),
    codeSurface = Color(0xFFEAE2D3),
)

val LocalKiraExtendedColors = staticCompositionLocalOf { DarkExtendedColors }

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

private fun customDarkScheme(
    primary: Color,
    onPrimary: Color,
    bg: Color,
    card: Color,
    control: Color,
    outlineDivider: Color,
): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = control,
    onPrimaryContainer = Color(0xFFECF3F1),
    secondary = primary,
    onSecondary = onPrimary,
    secondaryContainer = control,
    onSecondaryContainer = Color(0xFFECEAE6),
    tertiary = primary,
    onTertiary = onPrimary,
    background = bg,
    onBackground = Color(0xFFECEAE6),
    surface = bg,
    onSurface = Color(0xFFECEAE6),
    surfaceVariant = card,
    onSurfaceVariant = Color(0xFFB0B6BA),
    surfaceContainerLowest = bg,
    surfaceContainerLow = card,
    surfaceContainer = card,
    surfaceContainerHigh = control,
    surfaceContainerHighest = control,
    outline = control.copy(alpha = 0.95f),
    outlineVariant = outlineDivider,
    error = StatusError,
    onError = Color(0xFF3D0C08),
)

private fun customLightScheme(primary: Color): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = primary.copy(alpha = 0.14f),
    onPrimaryContainer = Color(0xFF15191A),
    secondary = primary,
    onSecondary = Color.White,
    secondaryContainer = primary.copy(alpha = 0.12f),
    onSecondaryContainer = Color(0xFF1A1E1F),
    tertiary = primary,
    onTertiary = Color.White,
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF191C1E),
    surface = Color(0xFFF7F8FA),
    onSurface = Color(0xFF191C1E),
    surfaceVariant = Color(0xFFE7EAEE),
    onSurfaceVariant = Color(0xFF4D545C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F3F6),
    surfaceContainer = Color(0xFFEAECEF),
    surfaceContainerHigh = Color(0xFFE3E7EC),
    surfaceContainerHighest = Color(0xFFDCE1E8),
    outline = Color(0xFF7B838C),
    outlineVariant = Color(0xFFCFD5DD),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

val FluxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun FluxDropTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    accentPalette: AccentPalette = AccentPalette.AMBER,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val darkTheme = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when (accentPalette) {
        AccentPalette.SYSTEM -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) amberDarkScheme() else amberLightScheme()
            }
        }
        AccentPalette.AMBER -> if (darkTheme) amberDarkScheme() else amberLightScheme()
        AccentPalette.TEAL -> if (darkTheme) {
            customDarkScheme(TealPrimaryDark, Color(0xFF003735), TealSurfaceDark, TealCardDark, TealControlDark, Color(0xFF2B4342))
        } else {
            customLightScheme(Color(0xFF006A67))
        }
        AccentPalette.OCEAN -> if (darkTheme) {
            customDarkScheme(OceanPrimaryDark, Color(0xFF002D5C), OceanSurfaceDark, OceanCardDark, OceanControlDark, Color(0xFF2B3E54))
        } else {
            customLightScheme(Color(0xFF1A5FB4))
        }
        AccentPalette.EMERALD -> if (darkTheme) {
            customDarkScheme(EmeraldPrimaryDark, Color(0xFF06381D), EmeraldSurfaceDark, EmeraldCardDark, EmeraldControlDark, Color(0xFF294433))
        } else {
            customLightScheme(Color(0xFF1B7A46))
        }
        AccentPalette.VIOLET -> if (darkTheme) {
            customDarkScheme(VioletPrimaryDark, Color(0xFF321B6B), VioletSurfaceDark, VioletCardDark, VioletControlDark, Color(0xFF3E3255))
        } else {
            customLightScheme(Color(0xFF6345A8))
        }
    }

    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalKiraExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = FluxShapes,
            content = content,
        )
    }
}
