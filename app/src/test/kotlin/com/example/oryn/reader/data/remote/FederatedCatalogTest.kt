package com.example.oryn.reader.data.remote

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class FederatedCatalogTest {
    private val gutenbergSearch = """
        <feed><entry><id>https://www.gutenberg.org/ebooks/1342.opds</id>
        <title>Pride and Prejudice</title><content>Jane Austen</content>
        <link rel="subsection" href="/ebooks/1342.opds"/></entry></feed>
    """.trimIndent()
    private val gutenbergDetail = """
        <feed xmlns:dcterms="http://purl.org/dc/terms/">
        <entry><id>urn:gutenberg:1342:2</id><dcterms:language>en</dcterms:language>
        <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/ebooks/1342.epub.noimages"/></entry>
        <entry><id>urn:gutenberg:1342:3</id><dcterms:language>en</dcterms:language>
        <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/ebooks/1342.epub3.images"/>
        <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="https://example.net/ebooks/1342.epub3.images"/></entry></feed>
    """.trimIndent()
    private val standardPath = "/ebooks/jane-austen/pride-and-prejudice"
    private val standardSearch = """
        <ol class="ebooks-list"><li typeof="schema:Book" about="$standardPath">
        <p><a property="schema:url"><span property="schema:name">Pride and Prejudice</span></a></p>
        <p class="author" property="schema:author"><span property="schema:name">Jane Austen</span></p>
        </li></ol>
    """.trimIndent()

    @Test fun gutenbergFollowsSameBookIdAndPrefersEpub3() = runTest {
        val choices = gutenbergEditions("Pride and Prejudice", "en") { url ->
            when (url.encodedPath) {
                "/ebooks/search.opds/" -> gutenbergSearch
                "/ebooks/1342.opds" -> gutenbergDetail
                else -> error("Unexpected route $url")
            }
        }
        val choice = choices.single()
        assertEquals("https://www.gutenberg.org/ebooks/1342.epub3.images", choice.downloadUrl)
        assertEquals("https://www.gutenberg.org/ebooks/1342", choice.detailUrl)
        assertEquals("en", choice.language)
        assertEquals("EPUB", choice.format)
    }

    @Test fun gutenbergRejectsDifferentLanguageAndUnverifiedLinks() = runTest {
        val wrongLanguage = gutenbergEditions("Pride", "fr") { url ->
            if (url.encodedPath == "/ebooks/search.opds/") gutenbergSearch else gutenbergDetail
        }
        assertTrue(wrongLanguage.isEmpty())
        val external = gutenbergDetail.replace("href=\"/ebooks/1342.epub", "href=\"https://example.net/ebooks/1342.epub")
        val metadataOnly = gutenbergEditions("Pride", "en") { url ->
            if (url.encodedPath == "/ebooks/search.opds/") gutenbergSearch else external
        }
        assertNull(metadataOnly.single().downloadUrl)
    }

    @Test fun standardExposesLanguageButDoesNotOfferItsHtmlDownloadPage() = runTest {
        val edition = standardEditions("Pride", "en") {
            if (it.encodedPath == "/ebooks") standardSearch
            else """<meta property="schema:inLanguage" content="en-GB">
                <a property="schema:contentUrl" href="$standardPath/downloads/jane-austen_pride-and-prejudice.epub">Compatible epub</a>"""
        }.single()
        assertEquals("https://standardebooks.org$standardPath", edition.detailUrl)
        assertEquals("en", edition.language)
        assertEquals("Jane Austen", edition.author)
        assertNull(edition.downloadUrl)
    }

    @Test fun standardRecognizesEmptyButRejectsUnrelatedHtml() = runTest {
        assertTrue(standardEditions("missing", null) { "<main><p class='no-results'>No books</p></main>" }.isEmpty())
        try {
            standardEditions("Pride", null) { "<html><title>Login</title></html>" }
            fail("Invalid search payload reported as empty")
        } catch (_: IOException) {
            // Different to a valid empty result.
        }
    }

    @Test fun openLibraryExposesCanonicalDetailsWithoutInventingAFile() = runTest {
        val body = """
            {"docs":[{"key":"/works/OL66554W","title":"Pride and Prejudice","author_name":["Jane Austen"],"language":["eng","fre"],"ebook_access":"public"},
            {"key":"https://other.example/works/OL8654W","title":"Unverified","language":["fre"]}]}
        """
        val result = openLibraryEditions("Pride", "fr") { request ->
            assertEquals("openlibrary.org", request.host)
            assertEquals("Pride language:fre", request.queryParameter("q"))
            body
        }.single()
        assertNull(result.downloadUrl)
        assertNull(result.language) // A work has many editions; do not claim one was matched.
        assertEquals("https://openlibrary.org/works/OL66554W", result.detailUrl)
    }

    @Test fun wikisourceOffersOnlyAWholeBookWithAnOfficialExportAnchor() = runTest {
        val title = "Le Tour du monde en quatre-vingts jours"
        val detail = "https://fr.wikisource.org/wiki/Le_Tour_du_monde_en_quatre-vingts_jours"
        val search = """{"query":{"search":[{"ns":0,"pageid":3428,"title":"$title"},
            {"ns":0,"pageid":4063,"title":"$title/Chapitre 7"},{"ns":102,"pageid":51,"title":"Jules Verne"}]}}"""
        val html = """<html><head><link rel="canonical" href="$detail"></head><body>
            <div id="ws-data"><span class="ws-type">book</span><span class="ws-title">$title</span>
            <span class="ws-author">Jules Verne</span><span class="ws-year">1873</span></div>
            <a href="https://ws-export.wmcloud.org/?format=epub&amp;lang=fr&amp;page=Le_Tour_du_monde_en_quatre-vingts_jours">EPUB</a>
            </body></html>"""
        val requests = mutableListOf<String>()
        val editions = wikisourceEditions(title, "fr") { url ->
            requests += url.toString()
            if (url.encodedPath == "/w/api.php") {
                assertEquals("0", url.queryParameter("srnamespace"))
                assertEquals("intitle:\"$title\"", url.queryParameter("srsearch"))
                search
            } else {
                assertEquals(detail, url.toString())
                html
            }
        }
        val book = editions.single()
        assertEquals(2, requests.size) // No chapter request and no binary transfer while searching.
        assertEquals(CatalogProvider.WIKISOURCE, book.provider)
        assertEquals("Jules Verne", book.author)
        assertEquals("1873", book.editionLabel)
        assertEquals("https://ws-export.wmcloud.org/?format=epub-3&lang=fr&page=Le_Tour_du_monde_en_quatre-vingts_jours", book.downloadUrl)
        val sameBookWithInvalidAnchor = wikisourceEditions(title, null) { url ->
            if (url.encodedPath == "/w/api.php") search
            else html.replace("page=Le_Tour_du_monde_en_quatre-vingts_jours", "page=Un_autre_livre")
        }.single()
        assertNull(sameBookWithInvalidAnchor.downloadUrl)
        assertTrue(wikisourceEditions(title, "en") { throw AssertionError("French source should be skipped") }.isEmpty())
    }

    @Test fun providerTimeoutAndMalformedResponseAreNotEmptyResults() = runTest {
        val delayThenReply: CatalogSearch = { _, _ -> delay(10_000); emptyList() }
        assertEquals(CatalogSourceReply.Failed, catalogSourceReply("Test", null, delayThenReply, timeoutMillis = 100))
        val badJson: CatalogSearch = { _, _ -> throw org.json.JSONException("invalid") }
        assertEquals(CatalogSourceReply.Failed, catalogSourceReply("Test", null, badJson))
        val goodEmpty: CatalogSearch = { query, lang ->
            assertEquals("Test", query)
            assertEquals("fr", lang)
            emptyList()
        }
        assertEquals(CatalogSourceReply.Found(emptyList()), catalogSourceReply(" Test ", "fr-FR", goodEmpty))
        assertEquals(CatalogSourceReply.Found(emptyList()), catalogSourceReply(" ", null, badJson))
    }

    @Test fun cancellationIsNotReportedAsAnUnavailableSource() = runTest {
        val cancelled: CatalogSearch = { _, _ -> throw kotlinx.coroutines.CancellationException("new query") }
        try {
            catalogSourceReply("Pride", null, cancelled)
            fail("Cancellation should propagate")
        } catch (_: kotlinx.coroutines.CancellationException) { }
    }

    @Test fun slowAndRetriedSourcesDoNotReplaceVisibleWorksOrTheirFirstEditions() {
        val early = CatalogEdition("open:1", CatalogProvider.OPEN_LIBRARY, "Pride and Prejudice", "Jane Austen", "en",
            null, null, null, "https://openlibrary.org/works/OL66554W")
        val alternate = early.copy(key = "gutenberg:1342", provider = CatalogProvider.GUTENBERG,
            downloadUrl = "https://www.gutenberg.org/ebooks/1342.epub3.images", format = "EPUB")
        val strongerMatch = alternate.copy(key = "gutenberg:42", title = "Pride")
        val providerSet = listOf(CatalogProvider.OPEN_LIBRARY, CatalogProvider.WIKISOURCE, CatalogProvider.GUTENBERG)
        val session = CatalogSearchSession("Pride", providerSet)
            .withReply(CatalogProvider.OPEN_LIBRARY, CatalogSourceReply.Found(listOf(early)))
        assertTrue(session.isSearching)
        assertSame(early, session.groups.single().editions.single())
        assertSame(session, session.retry(CatalogProvider.OPEN_LIBRARY))
        val failed = session.withReply(CatalogProvider.GUTENBERG, CatalogSourceReply.Failed)
        assertTrue(failed.hasFailures)
        val retry = failed.retry(CatalogProvider.GUTENBERG)
        assertFalse(retry.hasFailures)
        assertSame(failed.groups, retry.groups)
        assertSame(retry, retry.retry(CatalogProvider.GUTENBERG))
        val result = retry.withReply(CatalogProvider.GUTENBERG, CatalogSourceReply.Found(listOf(alternate, strongerMatch)))
            .withReply(CatalogProvider.WIKISOURCE, CatalogSourceReply.Found(emptyList()))
        assertEquals(listOf(early.title, "Pride"), result.groups.map { it.title })
        assertEquals(listOf(early, alternate), result.groups.first().editions)
        assertFalse(result.isSearching)
        assertSame(result, result.withReply(CatalogProvider.GUTENBERG, CatalogSourceReply.Failed))
    }

    @Test fun groupingPreservesEditionsAndDoesNotGuessTranslatedTitles() {
        val book = CatalogEdition("gutenberg:1342", CatalogProvider.GUTENBERG, "Pride and Prejudice", "Jane Austen",
            "en", "#1342", "EPUB", "https://www.gutenberg.org/ebooks/1342.epub3.images", "https://www.gutenberg.org/ebooks/1342")
        val same = book.copy(key = "standard:1", provider = CatalogProvider.STANDARD_EBOOKS, title = "Pride  and prejudice")
        val translated = book.copy(key = "gutenberg:2", title = "Orgueil et Préjugés", language = "fr")
        val anonymousA = book.copy(key = "gutenberg:3", author = "")
        val anonymousB = book.copy(key = "gutenberg:4", author = "")
        val result = groupCatalogEditions(listOf(book, same, translated, anonymousA, anonymousB, book), "Pride and Prejudice")
        assertEquals(4, result.size)
        assertEquals(listOf(book, same), result.first().editions)
    }
}
