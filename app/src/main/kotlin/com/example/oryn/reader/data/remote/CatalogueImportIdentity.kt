package com.example.oryn.reader.data.remote

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

internal val catalogueDownloadHosts = setOf("www.gutenberg.org", "gutenberg.org")

/** Edition identity for public downloads; not based on filename hints or partial file hashes. */
internal fun catalogueImportName(url: String, format: String): String? {
    val type = format.lowercase(Locale.ROOT).takeIf { it == "epub" || it == "pdf" } ?: return null
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    if (host !in catalogueDownloadHosts || !uri.scheme.equals("https", true) ||
        uri.userInfo != null || uri.port !in setOf(-1, 443) || uri.rawPath.isNullOrBlank()) return null
    // Keep compatibility with EPUBs added from the old Gutenberg-only search.
    if (type == "epub" && host in setOf("www.gutenberg.org", "gutenberg.org")) {
        gutenbergBookIds.firstNotNullOfOrNull { pattern ->
            pattern.matchEntire(uri.path)?.groupValues?.get(1)
        }?.let { return "gutenberg-$it.epub" }
    }
    val canonical = "https://$host${uri.rawPath}" + (uri.rawQuery?.let { "?$it" } ?: "")
    val key = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    return "catalogue-$key.$type"
}

private val gutenbergBookIds = listOf(
    Regex("/ebooks/([1-9][0-9]*)\\.epub[23]?(?:\\.images|\\.noimages)?"),
    Regex("/cache/epub/([1-9][0-9]*)/pg\\1(?:-images(?:-[23])?)?\\.epub")
)
