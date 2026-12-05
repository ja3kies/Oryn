package com.example.oryn.reader.data.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI
import java.net.URL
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

private val archiveStorageHost = Regex("(?:ia|dn)[0-9]{5,8}(?:\\.(?:us|ca|eu))?\\.archive\\.org")
private val archiveStorageShard = Regex("[0-9]{1,3}")

private val HttpUrl.isPublicHttps: Boolean
    get() = isHttps && port == 443 && username.isEmpty() && password.isEmpty()

private fun archiveDownloadParts(url: String): List<String>? = url.toHttpUrlOrNull()
    ?.takeIf { it.isPublicHttps && it.host == INTERNET_ARCHIVE_HOST && it.query == null && it.fragment == null }
    ?.pathSegments?.takeIf {
        it.size == 3 && it[0] == "download" && isArchiveIdentifier(it[1]) && isArchiveEpubName(it[2])
    }?.drop(1)

/** Internet Archive may redirect to its storage hosts, but only for the same item and file. */
internal fun catalogueDownloadPolicy(url: String): (URL) -> Boolean {
    val archiveEdition = archiveDownloadParts(url)
    if (archiveEdition == null) {
        val hosts = catalogueDownloadHosts(url)
        return { current -> current.host.lowercase(Locale.ROOT) in hosts }
    }
    return policy@{ candidate ->
        val rawPath = runCatching { candidate.toURI().rawPath }.getOrNull() ?: return@policy false
        val current = candidate.toString().toHttpUrlOrNull()
            ?.takeIf { it.isPublicHttps && it.query == null && it.fragment == null && rawPath == it.encodedPath }
            ?: return@policy false
        if (current.host == INTERNET_ARCHIVE_HOST) {
            archiveDownloadParts(current.toString()) == archiveEdition
        } else {
            val path = current.pathSegments
            val start = if (path.size == 4 && archiveStorageShard.matches(path[0])) 1 else 0
            archiveStorageHost.matches(current.host) && path.drop(start) == listOf("items") + archiveEdition
        }
    }
}

/** Edition identity for public downloads; not based on filename hints or partial file hashes. */
internal fun catalogueImportName(url: String, format: String): String? {
    if (!format.equals("EPUB", true)) return null
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    if (!uri.scheme.equals("https", true) || uri.userInfo != null || uri.port !in setOf(-1, 443)) return null
    if (host == INTERNET_ARCHIVE_HOST) {
        val (id, file) = archiveDownloadParts(url) ?: return null
        return hashedCatalogueName("archive:$id:$file")
    }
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
    return hashedCatalogueName("wikisource:$lang:$page")
}

private fun hashedCatalogueName(identity: String): String {
    val key = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    return "catalogue-$key.epub"
}

private val gutenbergBookIds = listOf(
    Regex("/ebooks/([1-9][0-9]*)\\.epub[23]?(?:\\.images|\\.noimages)?"),
    Regex("/cache/epub/([1-9][0-9]*)/pg\\1(?:-images(?:-[23])?)?\\.epub")
)
