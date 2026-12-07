package com.example.oryn.reader.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PublicWebBookPageTest {
    @Test
    fun onlyARealTapOnTheSameGutenbergEditionStartsImport() {
        val page = PublicWebBookPage.fromUrl("https://www.gutenberg.org/ebooks/46541")!!
        val url = "https://www.gutenberg.org/ebooks/46541.epub3.images"
        assertEquals(url, page.resolveTappedFile(url, null, true, "GET", true, false)?.url)
        assertNull(page.resolveTappedFile(url, null, false, "GET", true, false))
        assertNull(page.resolveTappedFile(url, null, true, "GET", false, false))
        assertNull(page.resolveTappedFile(url, null, true, "GET", true, true))
        assertNull(page.resolveTappedFile(url, null, true, "POST", true, false))
        assertNull(page.resolveTappedFile(url.replace("46541", "11"), null, true, "GET", true, false))
    }

    @Test
    fun tappedWikisourceLinkUsesTheVerifiedCanonicalEpub() {
        val title = "Le_Tour_du_monde_en_quatre-vingts_jours"
        val page = PublicWebBookPage.fromUrl("https://fr.wikisource.org/wiki/$title")!!
        val clicked = "https://ws-export.wmcloud.org/?lang=fr&page=$title&format=epub"
        val verified = "https://ws-export.wmcloud.org/?format=epub-3&lang=fr&page=$title"
        assertEquals(verified, page.resolveTappedFile(clicked, verified, true, "GET", true, false)?.url)
        assertNull(page.resolveTappedFile(clicked, null, true, "GET", true, false))
        assertNull(page.resolveTappedFile(clicked, verified.replace(title, "Autre"), true, "GET", true, false))
    }

    @Test
    fun gutenbergUsesVerifiedBestEpubOnCurrentBookPage() {
        val page = PublicWebBookPage.fromUrl("https://www.gutenberg.org/ebooks/46541?src=test")!!
        val result = page.resolveFile(listOf(
            "/ebooks/46541.epub.images", "/ebooks/11.epub3.images", "/ebooks/46541.epub3.images"
        ))
        assertEquals(
            PublicWebBookFile("https://www.gutenberg.org/ebooks/46541.epub3.images", "gutenberg-46541.epub"),
            result
        )
    }

    @Test
    fun wikisourceUsesSameBookPublicExportAndOfficialProvider() {
        val title = "Le_Tour_du_monde_en_quatre-vingts_jours"
        val prefix = "https://ws-export.wmcloud.org/?"
        val page = PublicWebBookPage.fromUrl("https://fr.wikisource.org/wiki/$title")!!
        assertNotNull(page.resolveFile(listOf(prefix + "format=epub&lang=fr&page=$title")))
        assertEquals(prefix + "format=epub-3&lang=fr&page=$title",
            page.resolveFile(listOf(prefix + "format=epub&lang=fr&page=$title"))?.url)
        assertNull(page.resolveFile(listOf(prefix + "format=epub&lang=fr&page=Autre")))
        assertNull(page.resolveFile(listOf(prefix + "format=pdf&lang=fr&page=$title")))
        assertNull(page.resolveFile(listOf(prefix + "format=epub&lang=fr&page=$title&token=x")))
    }

    @Test
    fun siteHomesSearchAndReadingRoutesDoNotOfferProactiveImport() {
        listOf(
            "https://www.gutenberg.org",
            "https://www.gutenberg.org/ebooks/search/?query=verne",
            "https://www.gutenberg.org/cache/epub/46541/pg46541-images.html",
            "https://www.gutenberg.org/ebooks/46541.epub3.images",
            "https://fr.wikisource.org/wiki/Auteur:Jules_Verne",
            "https://fr.wikisource.org/wiki/Le_Tour_du_monde_en_quatre-vingts_jours/Chapitre_I",
            "https://standardebooks.org/ebooks",
            "https://standardebooks.org/ebooks/lewis-carroll/alices-adventures-in-wonderland",
            "https://standardebooks.org/ebooks/lewis-carroll/downloads",
            "https://standardebooks.org/ebooks/lewis-carroll/alices-adventures-in-wonderland/text/chapter-1"
        ).forEach { assertNull(it, PublicWebBookPage.fromUrl(it)) }
    }

    @Test
    fun sameBookMetadataAndActualLinkAreBothRequired() {
        val page = PublicWebBookPage.fromUrl("https://www.gutenberg.org/ebooks/46541")!!
        assertNull(page.resolveFile(emptyList()))
        assertNull(page.resolveFile(listOf("/ebooks/11.epub3.images", "/ebooks/46541.html.images")))
        assertNotNull(page.resolveFile(listOf("/ebooks/46541.epub.noimages")))
    }

    @Test
    fun rejectsUntrustedHostsExpiredQueriesAndCredentialedLinks() {
        assertNull(PublicWebBookPage.fromUrl("http://www.gutenberg.org/ebooks/46541"))
        assertNull(PublicWebBookPage.fromUrl("https://www.gutenberg.org.example/ebooks/46541"))
        assertNull(PublicWebBookPage.fromUrl("https://someone@www.gutenberg.org/ebooks/46541"))
        val page = PublicWebBookPage.fromUrl("https://www.gutenberg.org/ebooks/46541")!!
        assertNull(page.resolveFile(listOf(
            "https://elsewhere.test/ebooks/46541.epub3.images",
            "https://someone@www.gutenberg.org/ebooks/46541.epub3.images",
            "https://www.gutenberg.org:8443/ebooks/46541.epub3.images",
            "http://www.gutenberg.org/ebooks/46541.epub3.images",
            "/ebooks/46541.epub3.images?token=private",
            "data:application/epub+zip,anything",
            "//www.gutenberg.org.example/ebooks/46541.epub3.images"
        )))
    }
}
