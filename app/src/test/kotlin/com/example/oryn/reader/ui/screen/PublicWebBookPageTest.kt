package com.example.oryn.reader.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PublicWebBookPageTest {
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
    fun standardEbooksUsesCompatibleEditionAndNotOtherFormatsOrEditions() {
        val title = "lewis-carroll/alices-adventures-in-wonderland/john-tenniel"
        val prefix = "/ebooks/$title/downloads/${title.replace('/', '_')}"
        val page = PublicWebBookPage.fromUrl("https://standardebooks.org/ebooks/$title")!!
        assertEquals(
            "https://standardebooks.org$prefix.epub",
            page.resolveFile(listOf("${prefix}_advanced.epub", "$prefix.kepub.epub", "$prefix.epub"))?.url
        )
        assertNull(page.resolveFile(listOf(
            "${prefix}_advanced.epub", "$prefix.kepub.epub",
            "/ebooks/lewis-carroll/alices-adventures-in-wonderland/downloads/lewis-carroll_alices-adventures-in-wonderland.epub"
        )))
    }

    @Test
    fun siteHomesSearchAndReadingRoutesDoNotOfferProactiveImport() {
        listOf(
            "https://www.gutenberg.org",
            "https://www.gutenberg.org/ebooks/search/?query=verne",
            "https://www.gutenberg.org/cache/epub/46541/pg46541-images.html",
            "https://www.gutenberg.org/ebooks/46541.epub3.images",
            "https://standardebooks.org/ebooks",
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
