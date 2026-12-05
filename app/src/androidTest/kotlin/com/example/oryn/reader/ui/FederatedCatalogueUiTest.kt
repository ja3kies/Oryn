package com.example.oryn.reader.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.example.oryn.reader.WebImportPhase
import com.example.oryn.reader.data.local.entity.BookEntity
import com.example.oryn.reader.data.remote.CatalogEdition
import com.example.oryn.reader.data.remote.CatalogProvider
import com.example.oryn.reader.data.remote.CatalogSearchResult
import com.example.oryn.reader.data.remote.CatalogWork
import com.example.oryn.reader.data.remote.catalogueImportName
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.i18n.trf
import com.example.oryn.reader.ui.screen.CatalogWorkCard
import com.example.oryn.reader.ui.screen.FederatedCatalogueScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FederatedCatalogueUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val gutenbergUrl = "https://www.gutenberg.org/ebooks/11.epub3.images"
    private val openLibraryUrl = "https://openlibrary.org/works/OL8193421W"
    private val alice = CatalogWork("alice", "Alice’s Adventures in Wonderland", "Lewis Carroll", listOf(
        CatalogEdition("pg-11", CatalogProvider.GUTENBERG, "Alice’s Adventures in Wonderland", "Lewis Carroll",
            "en", null, "EPUB", gutenbergUrl, "https://www.gutenberg.org/ebooks/11"),
        CatalogEdition("ol-alice", CatalogProvider.OPEN_LIBRARY, "Alice’s Adventures in Wonderland", "Lewis Carroll",
            "en", null, null, null, openLibraryUrl)
    ))

    @Test fun searchOnlySendsSubmittedQueryAndShowsPartialResults() {
        var calls = 0
        var sent = ""
        ui.setContent { MaterialTheme {
            FederatedCatalogueScreen(Modifier, header = {}, onSite = {}, onReadBook = {}, searchCatalogues = { query, _ ->
                calls++
                sent = query
                CatalogSearchResult(listOf(alice), setOf(CatalogProvider.STANDARD_EBOOKS))
            })
        } }
        val field = ui.onNodeWithTag("oryn-catalog-query")
        field.performTextInput("Alice")
        ui.runOnIdle { assertEquals(0, calls) }
        field.performImeAction()
        ui.onNodeWithText(alice.title).assertExists()
        ui.onNodeWithText(trf("Sources indisponibles : %s", CatalogProvider.STANDARD_EBOOKS.displayName)).assertExists()
        ui.runOnIdle {
            assertEquals(1, calls)
            assertEquals("Alice", sent)
        }
    }

    @Test fun editionsKeepSourceSpecificActionsAndReadUsesSavedBook() {
        val phases = mutableStateOf<Map<String, WebImportPhase>>(emptyMap())
        val library = mutableStateOf<Map<String, BookEntity>>(emptyMap())
        var downloaded = ""
        var site = ""
        var read = 0L
        ui.setContent { MaterialTheme {
            CatalogWorkCard(alice, library.value, phases.value,
                onDownload = { url, _ -> downloaded = url }, onSite = { site = it.url },
                onReadBook = { read = it })
        } }
        ui.onNodeWithText(trf("Voir les %s éditions", 2)).performClick()
        ui.onNodeWithTag("oryn-catalog-site-ol-alice").performClick()
        ui.onNodeWithTag("oryn-catalog-download-pg-11").performClick()
        ui.runOnIdle {
            assertEquals(openLibraryUrl, site)
            assertEquals(gutenbergUrl, downloaded)
            phases.value = mapOf(gutenbergUrl to WebImportPhase.IMPORTING)
        }
        ui.onNodeWithTag("oryn-catalog-download-pg-11").assertDoesNotExist()
        ui.onNodeWithText(tr("Vérification et ajout à la bibliothèque…")).assertExists()
        ui.runOnIdle {
            val name = checkNotNull(catalogueImportName(gutenbergUrl, "EPUB"))
            library.value = mapOf(name to BookEntity(id = 42, title = alice.title, author = alice.author,
                filePath = "file:///books/$name", format = "EPUB"))
        }
        ui.onNodeWithTag("oryn-catalog-read-pg-11").performClick()
        ui.runOnIdle { assertEquals(42L, read) }
    }
}
