package com.example.oryn.reader.data.remote

import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.URL

class InternetArchiveCatalogTest {
    private val id = "pride-and-prejudice"
    private val detail = "https://archive.org/details/$id"
    private val download = "https://archive.org/download/$id/Classic%20edition.epub"
    private val openLicense = "https://creativecommons.org/publicdomain/zero/1.0/"
    private val storage = "https://dn721907.ca.archive.org/0/items/$id/Classic%20edition.epub"

    @Test fun searchesTitleOrCreatorAndKeepsUnresolvedDetails() = runTest {
        val routes = mutableListOf<String>()
        val editions = internetArchiveEditions("Jane Austen", "en") { url ->
            assertEquals("archive.org", url.host)
            routes += url.encodedPath
            when (url.encodedPath) {
                "/advancedsearch.php" -> {
                    assertEquals("mediatype:texts AND (title:\"Jane Austen\" OR creator:\"Jane Austen\") AND (language:eng OR language:en)", url.queryParameter("q"))
                    assertEquals("12", url.queryParameter("rows"))
                    """{"response":{"docs":[
                        {"identifier":"$id","title":"Pride and Prejudice","creator":["Jane Austen"],"language":["eng","fre"],"year":"1813","licenseurl":"$openLicense"},
                        {"identifier":"borrowing-example","title":"Pride and Prejudice","creator":"Jane Austen","language":"eng","licenseurl":"$openLicense"},
                        {"identifier":"french-example","title":"Orgueil et Préjugés","language":"fre"},
                        {"identifier":"../unsafe-id","title":"Not a real route","language":"eng"}
                    ]}}"""
                }
                "/metadata/$id" -> metadata().toString()
                "/metadata/borrowing-example" -> throw IOException("Metadata temporary unavailable")
                else -> error("Unexpected route $url")
            }
        }
        assertEquals(3, routes.size)
        assertEquals(2, editions.size)
        val public = editions.first()
        assertEquals(CatalogProvider.INTERNET_ARCHIVE, public.provider)
        assertEquals(detail, public.detailUrl)
        assertEquals("Jane Austen", public.author)
        assertEquals("en", public.language)
        assertEquals("1813", public.editionLabel)
        assertEquals("EPUB", public.format)
        assertEquals(download, public.downloadUrl)
        assertEquals("https://archive.org/details/borrowing-example", editions.last().detailUrl)
        assertNull(editions.last().downloadUrl)
    }

    @Test fun boundsMetadataAndPrioritizesItemsWithAnIndexedLicense() = runTest {
        val ids = (1..14).map { if (it == 12) id else "book-$it" }
        val checked = mutableListOf<String>()
        val editions = internetArchiveEditions("Pride", null) { url ->
            if (url.encodedPath == "/advancedsearch.php") {
                val docs = ids.joinToString(",") { candidate ->
                    """{"identifier":"$candidate","title":"Pride","licenseurl":"${if (candidate == id || candidate in listOf("book-10", "book-11", "book-13")) openLicense else ""}"}"""
                }
                """{"response":{"docs":[$docs]}}"""
            } else {
                checked += url.pathSegments.last()
                if (url.pathSegments.last() == id) metadata().toString() else "{}"
            }
        }
        assertEquals(12, editions.size)
        assertEquals(listOf("book-10", "book-11", id), checked)
        assertTrue(id in checked)
        assertEquals(download, editions.last().downloadUrl)
    }

    @Test fun restrictedOrUnlicensedMetadataNeverCreatesAnAcquisitionLink() {
        assertNull(publicArchiveEpub(id, metadata().put("is_dark", true)))
        for (restriction in listOf("access-restricted-item", "no-download", "nodownload")) {
            assertNull(publicArchiveEpub(id, metadata().put(restriction, true)))
            assertNull(publicArchiveEpub(id, metadata().also {
                it.getJSONObject("metadata").put(restriction, "true")
            }))
        }
        for (license in listOf("", "https://example.net/publicdomain/zero/1.0/", "http://creativecommons.org/licenses/by-nc/4.0/")) {
            assertNull(publicArchiveEpub(id, metadata(license = license)))
        }
        assertNull(publicArchiveEpub(id, metadata().also {
            it.getJSONObject("metadata").put("licenseurl", org.json.JSONArray(listOf(openLicense, "all rights reserved")))
        }))
        assertNull(publicArchiveEpub("different-id", metadata()))
    }

    @Test fun privateEncryptedOrInvalidFilesNeverCreateAnAcquisitionLink() {
        assertNull(publicArchiveEpub(id, metadata(fileFields = """"private":true,""")))
        assertNull(publicArchiveEpub(id, metadata(fileFields = """"private":"true",""")))
        assertNull(publicArchiveEpub(id, metadata(format = "LCP Encrypted EPUB")))
        assertNull(publicArchiveEpub(id, metadata(format = "PDF")))
        assertNull(publicArchiveEpub(id, metadata(fileName = "folder/path.epub")))
        assertNull(publicArchiveEpub(id, metadata(fileName = "https://example.net/Classic.epub")))
        assertNull(publicArchiveEpub(id, metadata(size = 105_000_000L)))
        assertNull(publicArchiveEpub(id, metadata(size = 100L)))
        assertEquals(download, publicArchiveEpub(id, metadata(fileFields = """"private":false,"""))?.toString())
    }

    @Test fun importRecognizesOnlySameBookAndFileOnTheArchiveOrItsStorage() {
        val allow = catalogueDownloadPolicy(download)
        val identity = catalogueImportName(download, "EPUB")
        assertNotNull(identity)
        assertEquals(identity, catalogueImportName(download, "epub"))
        assertNotEquals(identity, catalogueImportName(download.replace("Classic", "Another"), "epub"))
        assertNull(catalogueImportName(storage, "EPUB"))
        assertNull(catalogueImportName("$download?token=bogus", "EPUB"))
        assertTrue(allow(URL(download)))
        assertTrue(allow(URL(storage)))
        assertTrue(allow(URL(storage.replace("dn721907.ca", "ia801801.us").replace("/0/items/", "/3/items/"))))
        listOf(
            storage.replace(id, "different"),
            storage.replace("Classic", "Another"),
            storage.replace("archive.org", "archive.org.example.net"),
            storage.replace("dn721907.ca", "other-service"),
            storage.replace("https:", "http:"),
            storage.replace("/0/items/", "/0/not-items/"),
            storage.replace("/0/items/", "/0/items/../items/"),
            "$storage?key=attachment"
        ).forEach { assertFalse(it, allow(URL(it))) }
    }

    @Test fun delayedArchiveReplyPreservesOtherSourcesAndKeepsItsVerifiedFile() = runTest {
        val early = CatalogEdition("standard:1", CatalogProvider.STANDARD_EBOOKS, "Pride and Prejudice",
            "Jane Austen", "en", null, null, null, "https://standardebooks.org/ebooks/jane-austen/pride-and-prejudice")
        val released = CatalogSearchSession("Pride", FederatedCatalog.providers)
            .withReply(CatalogProvider.STANDARD_EBOOKS, CatalogSourceReply.Found(listOf(early)))
        assertTrue(released.isSearching)
        assertSame(early, released.groups.single().editions.single())
        val reply = catalogSourceReply("Pride", "en", source = { query, lang ->
            internetArchiveEditions(query, lang) { url ->
                when (url.encodedPath) {
                    "/advancedsearch.php" -> """{"response":{"docs":[
                        {"identifier":"$id","title":"Pride and Prejudice","creator":"Jane Austen","language":"eng","licenseurl":"$openLicense"}
                    ]}}"""
                    "/metadata/$id" -> metadata().toString()
                    else -> error("Unexpected route $url")
                }
            }
        })
        val editions = released.withReply(CatalogProvider.INTERNET_ARCHIVE, reply).groups.single().editions
        assertSame(early, editions.first())
        assertEquals(CatalogProvider.INTERNET_ARCHIVE, editions.last().provider)
        assertEquals(download, editions.last().downloadUrl)
        assertNotNull(catalogueImportName(download, checkNotNull(editions.last().format)))
    }

    private fun metadata(
        license: String = openLicense,
        fileName: String = "Classic edition.epub",
        format: String = "EPUB",
        fileFields: String = "",
        size: Long = 798898
    ) = JSONObject("""
      {"metadata":{"identifier":"$id","mediatype":"texts","licenseurl":"$license"},
       "files":[{$fileFields"name":"$fileName","format":"$format","size":"$size"}]}
    """.trimIndent())
}
