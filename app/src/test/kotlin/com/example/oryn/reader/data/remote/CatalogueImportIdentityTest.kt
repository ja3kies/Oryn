package com.example.oryn.reader.data.remote

import org.junit.Assert.*
import org.junit.Test

class CatalogueImportIdentityTest {
    @Test fun gutenbergVariantsReferToTheExistingLocalEdition() {
        for (path in listOf("/ebooks/46541.epub3.images", "/ebooks/46541.epub.noimages",
            "/cache/epub/46541/pg46541-images.epub", "/cache/epub/46541/pg46541-images-3.epub")) {
            assertEquals("gutenberg-46541.epub", catalogueImportName("https://www.gutenberg.org$path", "EPUB"))
        }
        assertNotEquals("gutenberg-46541.epub",
            catalogueImportName("https://www.gutenberg.org/cache/epub/46541/pg700-images.epub", "EPUB"))
    }

    @Test fun differentGutenbergEditionsStayDistinctAndFragmentsAreIgnored() {
        val one = "https://www.gutenberg.org/ebooks/11.epub3.images"
        val two = "https://www.gutenberg.org/ebooks/928.epub3.images"
        val identity = catalogueImportName(one, "EPUB")
        assertEquals("gutenberg-11.epub", identity)
        assertEquals(identity, catalogueImportName("$one#offer", "epub"))
        assertNotEquals(identity, catalogueImportName(two, "EPUB"))
        assertNull(catalogueImportName("https://standardebooks.org/ebooks/a/b/downloads/a_b.epub", "EPUB"))
    }

    @Test fun wikisourceHasStableIdentityAcrossQueryOrderAndEncoding() {
        val export = "https://ws-export.wmcloud.org/"
        val primary = export + "?format=epub-3&lang=fr&page=Les_Mis%C3%A9rables"
        val same = export + "?page=Les+Mis%C3%A9rables&lang=fr&format=epub-3"
        val distinct = export + "?format=epub-3&lang=en&page=Les_Mis%C3%A9rables"
        val name = catalogueImportName(primary, "EPUB")
        assertTrue(name.orEmpty().matches(Regex("catalogue-[a-f0-9]{64}\\.epub")))
        assertEquals(name, catalogueImportName(same, "epub"))
        assertNotEquals(name, catalogueImportName(distinct, "EPUB"))
        assertEquals(setOf("ws-export.wmcloud.org"), catalogueDownloadHosts(primary))
        assertNull(catalogueImportName(export + "?format=epub-3&lang=fr&page=Auteur:Victor_Hugo", "EPUB"))
        assertNull(catalogueImportName(primary + "&download=extra", "EPUB"))
    }

    @Test fun refusesUnverifiedHostTransportAndFormat() {
        assertNull(catalogueImportName("https://example.org/book.epub", "EPUB"))
        assertNull(catalogueImportName("https://www.gutenberg.org@invalid.com/book.epub", "EPUB"))
        assertNull(catalogueImportName("http://www.gutenberg.org/book.epub", "EPUB"))
        assertNull(catalogueImportName("https://www.gutenberg.org:8443/book.epub", "EPUB"))
        assertNull(catalogueImportName("https://www.gutenberg.org/book.html", "HTML"))
    }
}
