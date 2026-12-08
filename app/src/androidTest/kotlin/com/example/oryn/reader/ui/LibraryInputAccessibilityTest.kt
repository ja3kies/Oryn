package com.example.oryn.reader.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.oryn.reader.data.local.entity.BookEntity
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.i18n.trf
import com.example.oryn.reader.ui.screen.LibraryContent
import com.example.oryn.reader.ui.screen.HomeScreen
import com.example.oryn.reader.ui.components.FavoriteButton
import com.example.oryn.reader.ui.components.GlassSearchField
import com.example.oryn.reader.ui.components.FloatingActionNavBar
import com.example.oryn.reader.ui.components.HomeSection
import com.example.oryn.reader.ui.components.OrynNav
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryInputAccessibilityTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun searchFieldRetainsItsAccessibleLabelAndHasAnAccessibleClearTarget() {
        val query = mutableStateOf("")
        rule.setContent { MaterialTheme { GlassSearchField(query.value, { query.value = it }, "Library search") } }
        val field = rule.onNode(hasContentDescription("Library search") and hasSetTextAction())
        field.performTextInput("Unicode résumé")
        field.assertTextEquals("Unicode résumé")
        rule.onNodeWithContentDescription(tr("Effacer")).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        rule.runOnIdle { assertEquals("", query.value) }
        field.assertExists()
    }

    @Test fun searchImeActionInvokesSearchAndReleasesKeyboardFocus() {
        var searches = 0
        rule.setContent { MaterialTheme { GlassSearchField("query", {}, "Library search", onSearch = { searches++ }) } }
        val field = rule.onNode(hasContentDescription("Library search") and hasSetTextAction())
        field.performClick().assertIsFocused().performImeAction()
        field.assertIsNotFocused()
        rule.runOnIdle { assertEquals(1, searches) }
    }

    @Test fun homeSettingsAndImportEachTakeOneAction() {
        val previousSection = OrynNav.section
        val previousGo = OrynNav.go
        var route: String? = null
        var imports = 0
        val book = BookEntity(1, "Fixture", "Author", "fixture.epub", "EPUB", coverPath = "")
        try {
            rule.runOnUiThread {
                OrynNav.section = HomeSection.HOME
            }
            rule.setContent {
                MaterialTheme {
                    Box(Modifier.fillMaxSize()) {
                        HomeScreen(listOf(book), false, {}, {}, { imports++ })
                        FloatingActionNavBar("home", { route = it }, { imports++ }, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }

            rule.onNodeWithContentDescription(tr("Réglages")).assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
            rule.runOnIdle { assertEquals("settings", route); assertEquals(0, imports) }
            rule.onNodeWithContentDescription(tr("Ajouter un document")).assertIsDisplayed().performClick()
            rule.runOnIdle { assertEquals(1, imports) }
            rule.onNodeWithContentDescription(tr("Menu")).assertDoesNotExist()
        } finally {
            rule.runOnUiThread { OrynNav.go = previousGo; OrynNav.section = previousSection }
        }
    }

    @Test fun smallFavoriteGlyphStillProvides48DpToggleTarget() {
        val favorite = mutableStateOf(false)
        rule.setContent { MaterialTheme { FavoriteButton(favorite.value, { favorite.value = !favorite.value }, size = 28.dp) } }
        rule.onNodeWithContentDescription(tr("Ajouter aux favoris"))
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).assertIsOff().performClick()
        rule.onNodeWithContentDescription(tr("Retirer des favoris")).assertIsOn()
    }
    @Test fun trulyEmptyLibraryHasOnlyAReachableImportAndNoInactiveSearchTools() {
        var imports = 0
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                MaterialTheme {
                    Box(Modifier.size(300.dp, 440.dp)) {
                        LibraryContent(emptyList(), false, {}, {}, { imports++ })
                    }
                }
            }
        }
        rule.onNodeWithContentDescription(tr("Filtrer et trier les livres")).assertDoesNotExist()
        rule.onNodeWithContentDescription(tr("Rechercher dans ta bibliothèque")).assertDoesNotExist()
        rule.onNodeWithText(tr("Importer un livre")).performScrollTo().assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp).performClick()
        rule.runOnIdle { assertEquals(1, imports) }
    }

    @Test fun libraryIncludesOlderReadingAndCanRestoreAnEmptyFilteredSearch() {
        val fixtures = (1L..4L).map { id ->
            BookEntity(id, "Reading $id", "Author", "fixture-$id.epub", "EPUB",
                progress = .20f, lastReadTimestamp = 1L, coverPath = "")
        } + BookEntity(5, "Not started", "Author", "unread.epub", "EPUB",
            progress = 0f, coverPath = "")
        rule.setContent {
            MaterialTheme { LibraryContent(fixtures, false, {}, {}, {}) }
        }

        val filters = rule.onNodeWithContentDescription(tr("Filtrer et trier les livres"))
        val search = rule.onNode(hasContentDescription(tr("Rechercher dans ta bibliothèque")) and hasSetTextAction())
        filters.assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        assertTrue(search.fetchSemanticsNode().boundsInRoot.right < filters.fetchSemanticsNode().boundsInRoot.left)
        rule.onNodeWithText(tr("Affichage : tous les livres")).assertIsDisplayed()
        filters.performClick()
        rule.onNodeWithText("${tr("En cours")} · 4").assertIsDisplayed().performClick()
        rule.onNodeWithText("${tr("En cours")} · ${trf("%s livres", 4)}").assertIsDisplayed()
        rule.onNodeWithText("Reading 1").assertExists()
        rule.onNodeWithText("Not started").assertDoesNotExist()
        rule.onNode(hasContentDescription(tr("Rechercher dans ta bibliothèque")) and hasSetTextAction())
            .performTextInput("No title with this query")
        rule.onNode(hasContentDescription(tr("Rechercher dans ta bibliothèque")) and hasSetTextAction()).performImeAction()
        rule.onNodeWithText(tr("Afficher tous les livres"))
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        rule.onNodeWithText("Reading 1").assertExists()
        rule.onNodeWithText(tr("Affichage : tous les livres")).assertIsDisplayed()
        filters.performClick()
        rule.onNodeWithText("${tr("En cours")} · 4").assertIsNotSelected()
    }
    @Test fun librarySearchSurvivesAVisitToHome() {
        val previousSection = OrynNav.section
        val fixtures = listOf(
            BookEntity(1, "Élan", "André", "elan.epub", "EPUB", coverPath = ""),
            BookEntity(2, "Banquise", "Zoé", "banquise.epub", "EPUB", coverPath = "")
        )
        try {
            rule.runOnUiThread { OrynNav.section = HomeSection.LIBRARY }
            rule.setContent { MaterialTheme { HomeScreen(fixtures, false, {}, {}, {}) } }
            val field = rule.onNode(hasContentDescription(tr("Rechercher dans ta bibliothèque")) and hasSetTextAction())
            field.performTextInput("elan")
            field.performImeAction()
            rule.onNodeWithText("Élan").assertExists()
            rule.onNodeWithText("Banquise").assertDoesNotExist()
            rule.runOnIdle { OrynNav.section = HomeSection.HOME }
            field.assertDoesNotExist()
            rule.runOnIdle { OrynNav.section = HomeSection.LIBRARY }
            field.assertTextEquals("elan")
            rule.onNodeWithText("Élan").assertExists()
            rule.onNodeWithText("Banquise").assertDoesNotExist()
        } finally {
            rule.runOnUiThread { OrynNav.section = previousSection }
        }
    }

}
