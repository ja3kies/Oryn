package com.example.oryn.reader.data.remote

import java.net.URI
import java.net.URL
import java.util.Locale

/** Direct, top-level downloads the reader selected; never activates for page scripts or frames. */
internal object BdeBooksDownloadPolicy {
    private const val HOST = "bdebooks.com"
    private const val START = "/fr/french/"
    private val bookPage = Regex("/fr/books/[^/]+/?")

    fun formatFromTap(
        start: String,
        page: String?,
        download: String,
        mainFrame: Boolean,
        method: String,
        gesture: Boolean,
        redirect: Boolean
    ): String? {
        if (!mainFrame || !gesture || redirect || !method.equals("GET", true)) return null
        val startUri = trustedUri(start) ?: return null
        if (startUri.rawPath != START) return null
        val pageUri = trustedUri(page ?: return null) ?: return null
        if (!bookPage.matches(pageUri.rawPath.orEmpty())) return null
        val target = trustedUri(download) ?: return null
        return when (target.rawPath.orEmpty().substringAfterLast('.').lowercase(Locale.ROOT)) {
            "epub" -> "EPUB"
            "pdf" -> "PDF"
            else -> null
        }
    }

    private fun trustedUri(value: String): URI? = runCatching { URI(value) }.getOrNull()?.takeIf {
        it.scheme.equals("https", true) && it.host.equals(HOST, true) &&
            it.userInfo == null && (it.port == -1 || it.port == 443)
    }

    fun allowsDownloadHop(url: URL): Boolean = trustedUri(url.toExternalForm()) != null
}
