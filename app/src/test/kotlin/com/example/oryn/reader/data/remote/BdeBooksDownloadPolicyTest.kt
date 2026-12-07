package com.example.oryn.reader.data.remote

import java.net.URL
import org.junit.Assert.*
import org.junit.Test

class BdeBooksDownloadPolicyTest {
    private val start = "https://bdebooks.com/fr/french/"
    private val page = "https://bdebooks.com/fr/books/madame-bovary-by-gustave-flaubert/"
    private val target = "https://bdebooks.com/download/madame-bovary.epub?ticket=sample"

    @Test fun recognizesOnlyAnExplicitDirectBookLink() {
        assertEquals("EPUB", BdeBooksDownloadPolicy.formatFromTap(start, page, target, true, "GET", true, false))
        assertEquals("PDF", BdeBooksDownloadPolicy.formatFromTap(start, page,
            target.replace(".epub", ".PDF"), true, "GET", true, false))
        assertNull(BdeBooksDownloadPolicy.formatFromTap(start, page, "$page#download", true, "GET", true, false))
        assertNull(BdeBooksDownloadPolicy.formatFromTap(start, start, target, true, "GET", true, false))
    }

    @Test fun noSilentImportForScriptsRedirectsFramesOrOtherSites() {
        assertNull(BdeBooksDownloadPolicy.formatFromTap(start, page, target, true, "GET", false, false))
        assertNull(BdeBooksDownloadPolicy.formatFromTap(start, page, target, true, "GET", true, true))
        assertNull(BdeBooksDownloadPolicy.formatFromTap(start, page, target, false, "GET", true, false))
        assertNull(BdeBooksDownloadPolicy.formatFromTap(start, page, target, true, "POST", true, false))
        assertNull(BdeBooksDownloadPolicy.formatFromTap(start, page, target.replace("bdebooks.com", "elsewhere.example"),
            true, "GET", true, false))
    }

    @Test fun automaticImportKeepsEveryHopOnTheOriginalHttpsHost() {
        assertTrue(BdeBooksDownloadPolicy.allowsDownloadHop(URL(target)))
        assertFalse(BdeBooksDownloadPolicy.allowsDownloadHop(URL("https://img.bdebooks.com/file.epub")))
        assertFalse(BdeBooksDownloadPolicy.allowsDownloadHop(URL("https://bdebooks.com:444/file.epub")))
        assertFalse(BdeBooksDownloadPolicy.allowsDownloadHop(URL("https://account@bdebooks.com/file.epub")))
        assertFalse(BdeBooksDownloadPolicy.allowsDownloadHop(URL("http://bdebooks.com/file.epub")))
    }
}
