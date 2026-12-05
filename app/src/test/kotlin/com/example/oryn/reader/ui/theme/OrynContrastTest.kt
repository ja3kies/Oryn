package com.example.oryn.reader.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.oryn.reader.data.local.preferences.ReaderThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrynContrastTest {
    private fun ratio(a: Color, b: Color): Float {
        val light = maxOf(a.luminance(), b.luminance())
        val dark = minOf(a.luminance(), b.luminance())
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun surfaces(scheme: ColorScheme) = listOf(
        scheme.background, scheme.surface, scheme.surfaceVariant,
        scheme.surfaceBright, scheme.surfaceDim, scheme.surfaceContainerLowest,
        scheme.surfaceContainerLow, scheme.surfaceContainer, scheme.surfaceContainerHigh,
        scheme.surfaceContainerHighest, scheme.secondaryContainer, scheme.tertiaryContainer
    )

    @Test fun readerTextAndLinksMeetAaOnEveryPagePreset() {
        for (preset in ReaderThemePreset.entries) {
            assertTrue("Text on $preset", ratio(preset.textColor, preset.pageColor) >= 4.5f)
            assertTrue("Link on $preset", ratio(preset.linkColor, preset.pageColor) >= 4.5f)
        }
    }

    @Test fun nightRemainsAnEditorialReadingPresetNotTheAppDarkPalette() {
        assertEquals(Color(0xFF081C1C), ReaderThemePreset.NUIT.pageColor)
        assertEquals(Color(0xFFFEFFDE), ReaderThemePreset.NUIT.textColor)
        assertEquals(Color(0xFFD0E86E), ReaderThemePreset.NUIT.linkColor)
        assertEquals(Color.Black, ReaderThemePreset.OLED.pageColor)
        assertEquals(Color(0xFFF4ECD8), ReaderThemePreset.BEIGE.pageColor)
    }

    @Test fun chromeIsNeutralAndDoesNotDriftWithTheSelectedAccent() {
        for (dark in listOf(false, true)) {
            fun neutrals(scheme: ColorScheme) = surfaces(scheme) + listOf(
                scheme.onBackground, scheme.onSurface, scheme.onSurfaceVariant,
                scheme.secondary, scheme.onSecondary, scheme.onSecondaryContainer,
                scheme.tertiary, scheme.onTertiary, scheme.onTertiaryContainer,
                scheme.inverseSurface, scheme.inverseOnSurface, scheme.outline,
                scheme.outlineVariant, scheme.surfaceTint, scheme.scrim
            )
            val default = orynColorScheme(dark, AppAccentTheme.ORANGE)
            val baseline = neutrals(default)
            for (accent in AppAccentTheme.entries) {
                val scheme = orynColorScheme(dark, accent)
                assertEquals(baseline, neutrals(scheme))
                assertEquals(Color.Transparent, scheme.surfaceTint)
                for (color in baseline) {
                    assertEquals(color.red, color.green, 0f)
                    assertEquals(color.red, color.blue, 0f)
                }
                assertEquals(if (dark) accent.accentDark else accent.accentLight, scheme.primary)
            }
        }
    }

    @Test fun savedAccentIdsAndChoicesRetainTheirMeaning() {
        assertEquals(listOf("DYNAMIC", "ORANGE", "FUCHSIA", "GREEN", "BLUE"),
            AppAccentTheme.entries.map { it.name })
        assertEquals(listOf("ORANGE", "FUCHSIA", "GREEN"), AppAccentTheme.choices.map { it.name })
        for (dark in listOf(false, true)) {
            for ((old, canonical) in listOf(AppAccentTheme.DYNAMIC to AppAccentTheme.ORANGE,
                AppAccentTheme.BLUE to AppAccentTheme.GREEN)) {
                assertEquals(canonical, old.visibleChoice)
                val regular = orynColorScheme(dark, canonical)
                val restored = orynColorScheme(dark, old)
                assertEquals(regular.primary, restored.primary)
                assertEquals(regular.primaryContainer, restored.primaryContainer)
            }
            assertEquals(3, AppAccentTheme.choices.map { orynColorScheme(dark, it).primary }.toSet().size)
            assertEquals(3, AppAccentTheme.choices.map { orynColorScheme(dark, it).primaryContainer }.toSet().size)
        }
    }

    @Test fun normalTextAndInteractiveIndicatorsMeetAaForEveryAccent() {
        for (dark in listOf(false, true)) {
            for (accent in AppAccentTheme.entries) {
                val scheme = orynColorScheme(dark, accent)
                fun assertContrast(label: String, ink: Color, panel: Color, minimum: Float) {
                    val contrast = ratio(ink, panel)
                    assertTrue("$label has $contrast contrast (dark=$dark accent=$accent); expected $minimum",
                        contrast >= minimum)
                }
                val textPairs = listOf(
                    "background" to (scheme.onBackground to scheme.background),
                    "surface" to (scheme.onSurface to scheme.surface),
                    "surface variant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
                    "primary action" to (scheme.onPrimary to scheme.primary),
                    "selected accent" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                    "secondary" to (scheme.onSecondary to scheme.secondary),
                    "secondary container" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                    "tertiary" to (scheme.onTertiary to scheme.tertiary),
                    "tertiary container" to (scheme.onTertiaryContainer to scheme.tertiaryContainer),
                    "inverse surface" to (scheme.inverseOnSurface to scheme.inverseSurface),
                    "inverse action" to (scheme.inversePrimary to scheme.inverseSurface),
                    "error action" to (scheme.onError to scheme.error),
                    "error message" to (scheme.onErrorContainer to scheme.errorContainer)
                )
                for ((name, pair) in textPairs) assertContrast(name, pair.first, pair.second, 4.5f)
                for (surface in surfaces(scheme)) {
                    assertContrast("body ink", scheme.onSurface, surface, 4.5f)
                    assertContrast("secondary ink", scheme.onSurfaceVariant, surface, 4.5f)
                    assertContrast("primary link / progress colour", scheme.primary, surface, 4.5f)
                    assertContrast("selection boundary", scheme.primaryContainer, surface, 3f)
                    assertContrast("control outline", scheme.outline, surface, 3f)
                    assertContrast("error on surface", scheme.error, surface, 4.5f)
                }
            }
        }
    }
}
