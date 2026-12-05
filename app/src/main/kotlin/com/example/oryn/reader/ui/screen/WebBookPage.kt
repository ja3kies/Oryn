package com.example.oryn.reader.ui.screen

import java.net.URI

internal data class PublicWebBookFile(val url: String, val name: String)

/** Only documented, public catalogue detail routes may show a proactive import action. */
internal class PublicWebBookPage private constructor(
    private val page: URI,
    private val bookId: String,
    private val standardEbooks: Boolean
) {
    fun resolveFile(links: List<String>): PublicWebBookFile? {
        val link = links.asSequence().take(80).mapNotNull { raw ->
            if (raw.length > 1024) return@mapNotNull null
            val file = runCatching { page.resolve(raw) }.getOrNull() ?: return@mapNotNull null
            if (!file.isPublicHttps() || file.host != page.host || file.rawQuery != null || file.rawFragment != null)
                return@mapNotNull null
            val path = file.rawPath
            val priority = if (standardEbooks) {
                val slug = bookId.replace('/', '_')
                // The plain EPUB is the compatibility edition, not Kobo/advanced EPUB or a sample.
                if (path == "/ebooks/$bookId/downloads/$slug.epub") 0 else return@mapNotNull null
            } else when (path) {
                "/ebooks/$bookId.epub3.images" -> 0
                "/ebooks/$bookId.epub.images" -> 1
                "/ebooks/$bookId.epub.noimages" -> 2
                "/cache/epub/$bookId/pg$bookId-images.epub" -> 3
                else -> return@mapNotNull null
            }
            priority to file
        }.minByOrNull { it.first }?.second ?: return null

        val name = if (standardEbooks) link.rawPath.substringAfterLast('/') else "gutenberg-$bookId.epub"
        return PublicWebBookFile(link.toASCIIString(), name)
    }

    companion object {
        private val gutenbergDetail = Regex("/ebooks/([1-9][0-9]{0,8})/?")
        private val slug = "[a-z0-9]+(?:[-_][a-z0-9]+)*"
        private val standardDetail = Regex("/ebooks/($slug/$slug(?:/$slug){0,4})/?")
        private val standardIndexSegments = setOf("downloads", "collections", "subjects", "search", "text", "images")

        fun fromUrl(url: String): PublicWebBookPage? {
            val page = runCatching { URI(url) }.getOrNull()?.takeIf { it.isPublicHttps() } ?: return null
            return when (page.host) {
                "www.gutenberg.org", "gutenberg.org" ->
                    gutenbergDetail.matchEntire(page.rawPath)?.groupValues?.get(1)
                        ?.let { PublicWebBookPage(page, it, false) }
                "standardebooks.org", "www.standardebooks.org" ->
                    standardDetail.matchEntire(page.rawPath)?.groupValues?.get(1)
                        ?.takeIf { id -> id.split('/').none { it in standardIndexSegments } }
                        ?.let { PublicWebBookPage(page, it, true) }
                else -> null
            }
        }

        private fun URI.isPublicHttps(): Boolean =
            scheme == "https" && !host.isNullOrBlank() && rawUserInfo == null && port in setOf(-1, 443)
    }
}
