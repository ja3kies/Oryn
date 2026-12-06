package com.example.oryn.reader.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import com.example.oryn.reader.WebImportPhase
import com.example.oryn.reader.data.local.entity.BookEntity
import com.example.oryn.reader.data.remote.CatalogEdition
import com.example.oryn.reader.data.remote.CatalogProvider
import com.example.oryn.reader.data.remote.CatalogSourceReply
import com.example.oryn.reader.data.remote.CatalogWork
import com.example.oryn.reader.data.remote.catalogueImportName
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.i18n.trf
import com.example.oryn.reader.ui.screen.CatalogWorkCard
import com.example.oryn.reader.ui.screen.FederatedCatalogueScreen
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FederatedCatalogueUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val gutenbergUrl = "https://www.gutenberg.org/ebooks/11.epub3.images"
    private val standardUrl = "https://standardebooks.org/ebooks/lewis-carroll/alices-adventures-in-wonderland"
    private val alice = CatalogWork("alice", "Alice’s Adventures in Wonderland", "Lewis Carroll", listOf(
        CatalogEdition("pg-11", CatalogProvider.GUTENBERG, "Alice’s Adventures in Wonderland", "Lewis Carroll",
            "en", null, "EPUB", gutenbergUrl, "https://www.gutenberg.org/ebooks/11"),
        CatalogEdition("se-alice", CatalogProvider.STANDARD_EBOOKS, "Alice’s Adventures in Wonderland", "Lewis Carroll",
            "en", null, null, null, standardUrl)
    ))

    @Test fun searchShowsFastResultsAndRetriesOnlyTheFailedSource() {
        val calls = mutableListOf<Pair<CatalogProvider, String>>()
        val slow = CompletableDeferred<CatalogSourceReply>()
        val retry = CompletableDeferred<CatalogSourceReply>()
        ui.setContent { MaterialTheme {
            FederatedCatalogueScreen(Modifier, header = {}, onSite = {}, onReadBook = {}, searchSource = { source, query, _ ->
                calls += source to query
                when (source) {
                    CatalogProvider.GUTENBERG -> CatalogSourceReply.Found(listOf(alice.editions.first()))
                    CatalogProvider.STANDARD_EBOOKS -> slow.await()
                    CatalogProvider.WIKISOURCE -> if (calls.count { it.first == source } == 1) CatalogSourceReply.Failed
                        else retry.await()
                    CatalogProvider.INTERNET_ARCHIVE ->
                        CatalogSourceReply.Found(emptyList())
                }
            })
        } }
        val field = ui.onNodeWithTag("oryn-catalog-query")
        val list = ui.onNodeWithTag("oryn-catalog-list")
        field.performTextInput("Alice")
        ui.runOnIdle { assertEquals(0, calls.size) }
        field.performImeAction()
        list.performScrollToNode(hasText(alice.title))
        ui.onNodeWithText(alice.title).assertExists()
        ui.runOnIdle {
            assertEquals(4, calls.size)
            assertEquals(setOf(CatalogProvider.GUTENBERG, CatalogProvider.STANDARD_EBOOKS,
                CatalogProvider.WIKISOURCE, CatalogProvider.INTERNET_ARCHIVE), calls.map { it.first }.toSet())
        }

        list.performScrollToNode(hasTestTag("oryn-catalog-sources"))
        ui.onNodeWithTag("oryn-catalog-sources").performClick()
        ui.onNodeWithText(tr("Recherche en cours")).assertExists()
        ui.onNodeWithText("Open Library").assertDoesNotExist()
        list.performScrollToNode(hasTestTag("oryn-catalog-retry-WIKISOURCE"))
        ui.onNodeWithTag("oryn-catalog-retry-WIKISOURCE").performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(CatalogProvider.entries.size + 1, calls.size)
            assertEquals(CatalogProvider.WIKISOURCE to "Alice", calls.last())
            slow.complete(CatalogSourceReply.Found(alice.editions.drop(1)))
        }
        list.performScrollToNode(hasText(alice.title))
        ui.onNodeWithTag("oryn-catalog-download-pg-11").assertExists()
        ui.onNodeWithText(tr("Voir l’autre édition")).assertExists()
        ui.runOnIdle { retry.complete(CatalogSourceReply.Found(emptyList())) }
    }

    @Test fun compactSearchControlsFitAt320DpAndStayTouchableWithLargeText() {
        val scale = mutableStateOf(1f)
        ui.setContent { MaterialTheme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                Box(Modifier.width(320.dp)) {
                    FederatedCatalogueScreen(Modifier, header = {}, onSite = {}, onReadBook = {},
                        searchSource = { _, _, _ -> error("Opening search should not send a request") })
                }
            }
        } }
        val language = ui.onNodeWithTag("oryn-catalog-language")
        val submit = ui.onNodeWithTag("oryn-catalog-submit")
        language.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        submit.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        val menuBounds = language.fetchSemanticsNode().boundsInRoot
        val submitBounds = submit.fetchSemanticsNode().boundsInRoot
        assertEquals(menuBounds.top, submitBounds.top, 1f)

        ui.runOnIdle { scale.value = 1.8f }
        language.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        submit.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        language.performClick()
        ui.onNodeWithTag("oryn-catalog-language-fr").assertIsDisplayed().performClick()
    }

    @Test fun changingDraftLanguageDoesNotSendThePreviousQueryAgain() {
        val calls = mutableListOf<Triple<CatalogProvider, String, String?>>()
        ui.setContent { MaterialTheme {
            FederatedCatalogueScreen(Modifier, header = {}, onSite = {}, onReadBook = {}, searchSource = { source, query, language ->
                calls += Triple(source, query, language)
                CatalogSourceReply.Found(emptyList())
            })
        } }
        val field = ui.onNodeWithTag("oryn-catalog-query")
        val menu = ui.onNodeWithTag("oryn-catalog-language")
        field.performTextInput("Alice")
        field.performImeAction()
        val searchCount = CatalogProvider.entries.size
        ui.runOnIdle {
            assertEquals(searchCount, calls.size)
            assertEquals(setOf("Alice" to null), calls.map { it.second to it.third }.toSet())
        }

        field.performTextReplacement("Jules Verne")
        menu.performClick()
        ui.onNodeWithTag("oryn-catalog-language-fr").performClick()
        ui.runOnIdle { assertEquals(searchCount, calls.size) }
        ui.onNodeWithText(trf("Résultats pour « %s »", "Alice")).assertExists()

        ui.onNodeWithTag("oryn-catalog-submit").performClick()
        ui.runOnIdle {
            assertEquals(searchCount * 2, calls.size)
            assertEquals(setOf("Jules Verne" to "fr"),
                calls.drop(searchCount).map { it.second to it.third }.toSet())
        }
    }

    @Test fun arrivingDownloadDoesNotReplaceTheExistingBookPage() {
        val work = mutableStateOf(alice.copy(editions = alice.editions.reversed().take(1)))
        ui.setContent { MaterialTheme {
            CatalogWorkCard(work.value, emptyMap(), emptyMap(), onDownload = { _, _ -> },
                onSite = {}, onReadBook = {})
        } }
        ui.onNodeWithTag("oryn-catalog-site-se-alice").assertExists()
        ui.onNodeWithTag("oryn-catalog-download-pg-11").assertDoesNotExist()
        ui.runOnIdle { work.value = alice.copy(editions = alice.editions.reversed()) }
        ui.onNodeWithTag("oryn-catalog-site-se-alice").assertExists()
        ui.onNodeWithTag("oryn-catalog-download-pg-11").assertExists()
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
        ui.onNodeWithText(tr("Voir l’autre édition")).performClick()
        ui.onNodeWithTag("oryn-catalog-site-se-alice").performClick()
        ui.onNodeWithTag("oryn-catalog-download-pg-11").performClick()
        ui.runOnIdle {
            assertEquals(standardUrl, site)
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
