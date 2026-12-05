package com.example.oryn.reader.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Enum names are persisted in DataStore. Keep the two legacy aliases as the
 * same choices; the tones are adjusted against the light and dark chrome.
 */
enum class AppAccentTheme(val label: String, val accentLight: Color, val accentDark: Color) {
    DYNAMIC("Lime Cream", Color(0xFF475900), Color(0xFFD0E86E)),
    ORANGE("Lime Cream", Color(0xFF475900), Color(0xFFD0E86E)),
    FUCHSIA("Cherry Rose", Color(0xFFB5185F), Color(0xFFFF8DB8)),
    GREEN("Strong Cyan", Color(0xFF075B5B), Color(0xFF35C1C2)),
    BLUE("Strong Cyan", Color(0xFF075B5B), Color(0xFF35C1C2));

    /** Display alias only; this never rewrites the saved enum ID. */
    internal val visibleChoice: AppAccentTheme
        get() = when (this) {
            DYNAMIC -> ORANGE
            BLUE -> GREEN
            else -> this
        }

    companion object { val choices: List<AppAccentTheme> get() = listOf(ORANGE, FUCHSIA, GREEN) }
}

enum class AppThemeMode(val label: String) { SYSTEM("Système"), LIGHT("Clair"), DARK("Sombre") }

private val LightScheme = lightColorScheme(
    secondary = Color(0xFF505050),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E6E6),
    onSecondaryContainer = Color(0xFF171717),
    tertiary = Color(0xFF575757),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEBEBEB),
    onTertiaryContainer = Color(0xFF171717),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF171717),
    surface = Color.White,
    onSurface = Color(0xFF171717),
    surfaceVariant = Color(0xFFF0F0F0),
    onSurfaceVariant = Color(0xFF505050),
    surfaceTint = Color.Transparent,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE3E3E3),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F8F8),
    surfaceContainer = Color(0xFFF1F1F1),
    surfaceContainerHigh = Color(0xFFEBEBEB),
    surfaceContainerHighest = Color(0xFFE3E3E3),
    outline = Color(0xFF747474),
    outlineVariant = Color(0xFFCBCBCB),
    inverseSurface = Color(0xFF252525),
    inverseOnSurface = Color(0xFFF5F5F5),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val DarkScheme = darkColorScheme(
    secondary = Color(0xFFD0D0D0),
    onSecondary = Color(0xFF1F1F1F),
    secondaryContainer = Color(0xFF363636),
    onSecondaryContainer = Color(0xFFF4F4F4),
    tertiary = Color(0xFFC7C7C7),
    onTertiary = Color(0xFF242424),
    tertiaryContainer = Color(0xFF303030),
    onTertiaryContainer = Color(0xFFF4F4F4),
    background = Color.Black,
    onBackground = Color(0xFFF4F4F4),
    surface = Color(0xFF131313),
    onSurface = Color(0xFFF4F4F4),
    surfaceVariant = Color(0xFF252525),
    onSurfaceVariant = Color(0xFFC0C0C0),
    surfaceTint = Color.Transparent,
    surfaceBright = Color(0xFF303030),
    surfaceDim = Color(0xFF101010),
    surfaceContainerLowest = Color(0xFF080808),
    surfaceContainerLow = Color(0xFF101010),
    surfaceContainer = Color(0xFF181818),
    surfaceContainerHigh = Color(0xFF212121),
    surfaceContainerHighest = Color(0xFF2C2C2C),
    outline = Color(0xFF929292),
    outlineVariant = Color(0xFF434343),
    inverseSurface = Color(0xFFECECEC),
    inverseOnSurface = Color(0xFF252525),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF6D201B),
    onErrorContainer = Color(0xFFFFDAD6)
)

/** App and reader controls share these tokens; page colours are independent. */
fun orynColorScheme(dark: Boolean, accentTheme: AppAccentTheme): ColorScheme {
    val accent = if (dark) accentTheme.accentDark else accentTheme.accentLight
    val accentInk = if (dark) Color(0xFF101010) else Color.White
    val selection = when (accentTheme) {
        AppAccentTheme.DYNAMIC, AppAccentTheme.ORANGE -> if (dark) Color(0xFFB8CE58) else Color(0xFF536900)
        AppAccentTheme.FUCHSIA -> if (dark) Color(0xFFF778A8) else Color(0xFFB52261)
        AppAccentTheme.GREEN, AppAccentTheme.BLUE -> if (dark) Color(0xFF30ABAD) else Color(0xFF126E6F)
    }
    val base = if (dark) DarkScheme else LightScheme
    return base.copy(
        primary = accent,
        onPrimary = accentInk,
        primaryContainer = selection,
        onPrimaryContainer = accentInk,
        inversePrimary = if (dark) accentTheme.accentLight else accentTheme.accentDark
    )
}

/** Accent sélectionné pour les états de progression et de sélection. */
val ColorScheme.accent: Color get() = primaryContainer
val ColorScheme.onAccent: Color get() = onPrimaryContainer

/**
 * Typographie système : lisible, native et compatible avec les réglages de taille Android.
 * Les polices de lecture restent indépendantes de l'interface.
 */
private val OrynTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-1.1).sp),
    displayMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.35).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.35.sp)
)

private val OrynShapes = Shapes(
    extraSmall = RoundedCornerShape(OrynSpace.xs),
    small = RoundedCornerShape(OrynShape.control),
    medium = RoundedCornerShape(OrynShape.medium),
    large = RoundedCornerShape(OrynShape.large),
    extraLarge = RoundedCornerShape(OrynShape.sheet)
)

@Composable
fun OrynTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentTheme: AppAccentTheme = AppAccentTheme.ORANGE,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as Activity).window
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val scheme = remember(darkTheme, accentTheme) { orynColorScheme(darkTheme, accentTheme) }
    val orynColors = rememberOrynColorScheme(darkTheme, scheme)
    CompositionLocalProvider(LocalOrynColors provides orynColors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = OrynTypography,
            shapes = OrynShapes,
            content = content
        )
    }
}

@Composable
fun AppAccentTheme.previewColor(dark: Boolean): Color =
    if (dark) accentDark else accentLight
