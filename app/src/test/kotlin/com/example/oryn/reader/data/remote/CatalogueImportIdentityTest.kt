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

    @Test fun refusesUnverifiedHostTransportAndFormat() {
        assertNull(catalogueImportName("https://example.org/book.epub", "EPUB"))
        assertNull(catalogueImportName("https://www.gutenberg.org@invalid.com/book.epub", "EPUB"))
        assertNull(catalogueImportName("http://www.gutenberg.org/book.epub", "EPUB"))
        assertNull(catalogueImportName("https://www.gutenberg.org:8443/book.epub", "EPUB"))
        assertNull(catalogueImportName("https://www.gutenberg.org/book.html", "HTML"))
    }
}
