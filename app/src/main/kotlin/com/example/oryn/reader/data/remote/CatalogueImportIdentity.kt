package com.example.oryn.reader.data.remote

import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale

private val gutenbergHosts = setOf("www.gutenberg.org", "gutenberg.org")
private const val wikisourceExport = "ws-export.wmcloud.org"

internal fun catalogueDownloadHosts(url: String): Set<String> {
    val host = runCatching { URI(url).host?.lowercase(Locale.ROOT) }.getOrNull()
    return when (host) {
        in gutenbergHosts -> gutenbergHosts
        wikisourceExport -> setOf(wikisourceExport)
        else -> emptySet()
    }
}

/** Edition identity for public downloads; not based on filename hints or partial file hashes. */
internal fun catalogueImportName(url: String, format: String): String? {
    if (!format.equals("EPUB", true)) return null
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    if (!uri.scheme.equals("https", true) || uri.userInfo != null || uri.port !in setOf(-1, 443)) return null
    if (host in gutenbergHosts) {
        // Keep compatibility with EPUBs added from the old Gutenberg-only search.
        gutenbergBookIds.firstNotNullOfOrNull { pattern ->
            pattern.matchEntire(uri.path)?.groupValues?.get(1)
        }?.let { return "gutenberg-$it.epub" }
        return null
    }
    if (host != wikisourceExport || uri.path != "/" || uri.fragment != null) return null
    val query = runCatching {
        uri.rawQuery.orEmpty().split('&').map {
            val parts = it.split('=', limit = 2)
            require(parts.size == 2)
            parts[0] to URLDecoder.decode(parts[1], Charsets.UTF_8.name())
        }.also { require(it.size == 3) }.toMap()
    }.getOrNull() ?: return null
    val lang = query["lang"]?.takeIf { it == "fr" } ?: return null
    val page = query["page"]?.replace(' ', '_')?.takeIf {
        it.isNotBlank() && it.length <= 250 && '/' !in it && ':' !in it && it.none(Char::isISOControl)
    } ?: return null
    if (query["format"] != "epub-3") return null
    val key = MessageDigest.getInstance("SHA-256").digest("wikisource:$lang:$page".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    return "catalogue-$key.epub"
}

private val gutenbergBookIds = listOf(
    Regex("/ebooks/([1-9][0-9]*)\\.epub[23]?(?:\\.images|\\.noimages)?"),
    Regex("/cache/epub/([1-9][0-9]*)/pg\\1(?:-images(?:-[23])?)?\\.epub")
)
