package com.example.oryn.reader.ui.screen

import com.example.oryn.reader.data.remote.catalogueImportName
import java.net.URI
import java.net.URLDecoder

internal data class PublicWebBookFile(val url: String, val name: String)

/** Only documented, public catalogue detail routes may show a proactive import action. */
internal class PublicWebBookPage private constructor(
    private val page: URI,
    private val bookId: String,
    val isWikisource: Boolean
) {
    fun resolveFile(links: List<String>): PublicWebBookFile? {
        val link = links.asSequence().take(80).mapNotNull { raw ->
            if (raw.length > 1024) return@mapNotNull null
            val file = runCatching { page.resolve(raw) }.getOrNull() ?: return@mapNotNull null
            if (!file.isPublicHttps() || file.rawFragment != null) return@mapNotNull null
            if (isWikisource) return@mapNotNull wikiExportLink(file)?.let { 0 to it }
            if (file.host != page.host || file.rawQuery != null) return@mapNotNull null
            val priority = when (file.rawPath) {
                "/ebooks/$bookId.epub3.images" -> 0
                "/ebooks/$bookId.epub.images" -> 1
                "/ebooks/$bookId.epub.noimages" -> 2
                "/cache/epub/$bookId/pg$bookId-images.epub",
                "/cache/epub/$bookId/pg$bookId-images-3.epub" -> 3
                else -> return@mapNotNull null
            }
            priority to file.toASCIIString()
        }.minByOrNull { it.first }?.second ?: return null

        return catalogueImportName(link, "EPUB")?.let { PublicWebBookFile(link, it) }
    }

    /** Resolve the user's actual tap, not a redirect or a background navigation. */
    fun resolveTappedFile(
        url: String, displayedBookUrl: String?, mainFrame: Boolean, method: String,
        gesture: Boolean, redirect: Boolean
    ): PublicWebBookFile? {
        if (!mainFrame || !gesture || redirect || !method.equals("GET", true)) return null
        val file = resolveFile(listOf(url)) ?: return null
        // Wikisource main-namespace pages also include non-books; require the
        // page's previously verified book/export marker for this exact edition.
        if (isWikisource && file.url != displayedBookUrl) return null
        return file
    }

    private fun wikiExportLink(file: URI): String? {
        if (file.host != "ws-export.wmcloud.org" || file.rawPath != "/") return null
        val parts = file.rawQuery.orEmpty().split('&').takeIf { it.size == 3 } ?: return null
        val pageParam = parts.singleOrNull { it.startsWith("page=") } ?: return null
        val title = runCatching { URLDecoder.decode(pageParam.substringAfter('='), "UTF-8") }.getOrNull()
        if (title?.replace(' ', '_') != bookId || "lang=fr" !in parts ||
            parts.none { it in setOf("format=epub", "format=epub-3") }) return null
        return "https://ws-export.wmcloud.org/?format=epub-3&lang=fr&$pageParam"
    }

    companion object {
        private val gutenbergDetail = Regex("/ebooks/([1-9][0-9]{0,8})/?")

        fun fromUrl(url: String): PublicWebBookPage? {
            val page = runCatching { URI(url) }.getOrNull()?.takeIf { it.isPublicHttps() } ?: return null
            return when (page.host) {
                "www.gutenberg.org", "gutenberg.org" ->
                    gutenbergDetail.matchEntire(page.rawPath)?.groupValues?.get(1)
                        ?.let { PublicWebBookPage(page, it, false) }
                "fr.wikisource.org" -> page.path.takeIf { it.startsWith("/wiki/") }
                    ?.removePrefix("/wiki/")?.replace(' ', '_')
                    ?.takeIf { it.isNotBlank() && it.length <= 250 && '/' !in it && ':' !in it }
                    ?.let { PublicWebBookPage(page, it, true) }
                else -> null
            }
        }

        private fun URI.isPublicHttps(): Boolean =
            scheme == "https" && !host.isNullOrBlank() && rawUserInfo == null && port in setOf(-1, 443)
    }
}
