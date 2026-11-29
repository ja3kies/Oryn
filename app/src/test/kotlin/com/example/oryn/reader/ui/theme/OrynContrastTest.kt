package com.example.oryn.reader.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class OrynContrastTest {
    private fun ratio(a: Color, b: Color): Float {
        val light = maxOf(a.luminance(), b.luminance())
        val dark = minOf(a.luminance(), b.luminance())
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test fun readerTextAndLinksMeetAaOnEveryPagePreset() {
        for (preset in com.example.oryn.reader.data.local.preferences.ReaderThemePreset.entries) {
            assertTrue("Text on $preset", ratio(preset.textColor, preset.pageColor) >= 4.5f)
            assertTrue("Link on $preset", ratio(preset.linkColor, preset.pageColor) >= 4.5f)
        }
    }

    @Test fun semanticTextAndSelectionColorsMeetWcagAa() {
        for (dark in listOf(false, true)) {
            for (accent in AppAccentTheme.entries) {
                val scheme: ColorScheme = orynColorScheme(dark, accent)
                val pairs = listOf(
                    "background" to (scheme.onBackground to scheme.background),
                    "surface" to (scheme.onSurface to scheme.surface),
                    "surface variant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
                    "primary action" to (scheme.onPrimary to scheme.primary),
                    "selected accent" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                    "secondary" to (scheme.onSecondary to scheme.secondary),
                    "tertiary" to (scheme.onTertiary to scheme.tertiary)
                )
                listOf(scheme.background, scheme.surface, scheme.surfaceContainerLowest, scheme.surfaceContainerLow,
                    scheme.surfaceContainer, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest).forEach { surface ->
                    assertTrue(ratio(scheme.primary, surface) >= 4.5f)
                    assertTrue(ratio(scheme.error, surface) >= 4.5f)
                    assertTrue(ratio(scheme.onSurface, surface) >= 4.5f)
                    assertTrue(ratio(scheme.onSurfaceVariant, surface) >= 4.5f)
                }
                pairs.forEach { (name, colors) ->
                    assertTrue("$name contrast too low (dark=$dark accent=$accent): ${ratio(colors.first, colors.second)}",
                        ratio(colors.first, colors.second) >= 4.5f)
                }
            }
        }
    }
}
