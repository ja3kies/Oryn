package com.example.oryn.reader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.screen.CatalogFeaturedShelf
import com.example.oryn.reader.ui.theme.OrynTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogFeaturedShelfTest {
    @get:Rule val compose = createComposeRule()

    @Test fun narrowShelfScrollsAndOpensTheSelectedBookAtLargeTextSize() {
        var opened: String? = null
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.5f)) {
                OrynTheme(darkTheme = true) {
                    Box(Modifier.width(280.dp)) {
                        CatalogFeaturedShelf { opened = it.url }
                    }
                }
            }
        }

        compose.onNodeWithContentDescription(tr("Livre précédent")).assertIsNotEnabled()
        compose.onNodeWithTag("catalog-featured-book-0").assertIsDisplayed()
        compose.onNodeWithTag("catalog-featured-shelf").performTouchInput {
            // Start inside the current card, not at the clipped preview or system gesture edge.
            swipe(start = percentOffset(0.72f, 0.5f), end = percentOffset(0.08f, 0.5f), durationMillis = 350)
        }
        compose.onNodeWithText("2 / 3").assertIsDisplayed()
        compose.onNodeWithTag("catalog-featured-book-1").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(
                "https://standardebooks.org/ebooks/lewis-carroll/alices-adventures-in-wonderland",
                opened
            )
        }

        compose.onNodeWithContentDescription(tr("Livre suivant")).performClick()
        compose.onNodeWithTag("catalog-featured-book-2").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals("https://standardebooks.org/ebooks/louisa-may-alcott/little-women", opened)
        }
        compose.onNodeWithContentDescription(tr("Livre suivant")).assertIsNotEnabled()
    }
}
