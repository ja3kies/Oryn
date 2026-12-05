package com.example.oryn.reader.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.components.FloatingActionNavBar
import com.example.oryn.reader.ui.components.HomeSection
import com.example.oryn.reader.ui.components.OrynNav
import com.example.oryn.reader.ui.screen.DiscoverTabs
import com.example.oryn.reader.ui.theme.OrynTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/** Compiled in CI; real navigation and touch behavior still need a device run. */
@RunWith(AndroidJUnit4::class)
class DiscoverNavigationAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun discoverRoutesIndependentlyAndKeepsLibraryAndImport() {
        val route = mutableStateOf("home")
        val imports = AtomicInteger(0)
        rule.setContent {
            OrynTheme(darkTheme = false) {
                FloatingActionNavBar(
                    selectedRoute = route.value,
                    onRouteSelected = { route.value = it },
                    onAddClick = { imports.incrementAndGet() }
                )
            }
        }
        rule.onNodeWithContentDescription(tr("Découvrir")).assertExists().performClick()
        rule.runOnIdle { assertEquals("discover", route.value) }

        rule.onNodeWithContentDescription(tr("Bibliothèque")).assertExists().performClick()
        rule.runOnIdle {
            assertEquals("home", route.value)
            assertEquals(HomeSection.LIBRARY, OrynNav.section)
        }

        rule.onNodeWithContentDescription(tr("Ajouter un document")).assertExists().performClick()
        rule.runOnIdle { assertEquals(1, imports.get()) }
    }

    @Test fun discoverTabsStayVisibleAndAnnounceSelectionAtLargeFontSize() {
        val tab = mutableStateOf(0)
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.8f)) {
                OrynTheme(darkTheme = true) {
                    Box(Modifier.width(300.dp)) {
                        DiscoverTabs(selectedTab = tab.value, onTabSelected = { tab.value = it })
                    }
                }
            }
        }

        val catalog = rule.onNodeWithTag("oryn-discover-catalog")
        val classics = rule.onNodeWithTag("oryn-discover-search")
        val community = rule.onNodeWithTag("oryn-discover-community")
        catalog.assertIsDisplayed().assertIsSelected()
        classics.assertIsDisplayed().assertIsNotSelected().performClick()
        classics.assertIsSelected()
        catalog.assertIsNotSelected()
        community.assertIsDisplayed().assertIsNotSelected().performClick()
        community.assertIsSelected()
        classics.assertIsNotSelected()
    }
}
