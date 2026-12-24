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
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.core.model.AccentPalette
import com.example.core.model.ThemePreference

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
    bg: Color,
    card: Color,
    control: Color,
): ColorScheme = darkColorScheme(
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
        AccentPalette.TEAL -> if (darkTheme) customDarkScheme(TealPrimaryDark, TealSurfaceDark, TealCardDark, TealControlDark) else customLightScheme(Color(0xFF006A67))
        AccentPalette.OCEAN -> if (darkTheme) customDarkScheme(OceanPrimaryDark, OceanSurfaceDark, OceanCardDark, OceanControlDark) else customLightScheme(Color(0xFF1A5FB4))
        AccentPalette.EMERALD -> if (darkTheme) customDarkScheme(EmeraldPrimaryDark, EmeraldSurfaceDark, EmeraldCardDark, EmeraldControlDark) else customLightScheme(Color(0xFF1B7A46))
        AccentPalette.VIOLET -> if (darkTheme) customDarkScheme(VioletPrimaryDark, VioletSurfaceDark, VioletCardDark, VioletControlDark) else customLightScheme(Color(0xFF6345A8))
    }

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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = FluxShapes,
        content = content,
    )
}
