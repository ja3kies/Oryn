package com.example.oryn.reader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.oryn.reader.ui.screen.CatalogSourceGroup
import com.example.oryn.reader.ui.screen.classicSources
import com.example.oryn.reader.ui.theme.OrynTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogSourceGroupTest {
    @get:Rule val compose = createComposeRule()

    @Test fun longSourceRemainsDiscoverableAndOpensItsOwnUrlAtLargeTextSize() {
        val title = "Source group"
        val source = classicSources.first { it.name == "Bibliothèque électronique du Québec" }
        var openedUrl: String? = null
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.5f)) {
                OrynTheme(darkTheme = true) {
                    Box(Modifier.width(280.dp)) {
                        CatalogSourceGroup(title, listOf(source, classicSources.first())) { openedUrl = it.url }
                    }
                }
            }
        }

        compose.onNode(hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()
        compose.onNode(hasText(source.name) and hasClickAction()).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(source.url, openedUrl) }
    }
}
