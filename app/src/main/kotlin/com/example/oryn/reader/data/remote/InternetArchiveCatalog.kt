package com.example.oryn.reader.data.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

internal const val INTERNET_ARCHIVE_HOST = "archive.org"
private val archiveBase = "https://$INTERNET_ARCHIVE_HOST".toHttpUrl()
private val archiveIdentifier = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}")
private val archiveEpubName = Regex("[A-Za-z0-9][A-Za-z0-9._ -]{0,179}\\.epub", RegexOption.IGNORE_CASE)
private val publicationYear = Regex("[0-9]{4}")
private const val archiveSearchLimit = 12

internal fun isArchiveIdentifier(value: String) = archiveIdentifier.matches(value)
internal fun isArchiveEpubName(value: String) = archiveEpubName.matches(value)

private data class ArchiveHit(
    val id: String,
    val title: String,
    val author: String,
    val language: String?,
    val year: String?,
    val publicDomainClaim: Boolean
)

internal suspend fun internetArchiveEditions(query: String, language: String?, fetch: CatalogFetch): List<CatalogEdition> {
    val term = query.map { if (it == '"' || it == '\\' || it.isISOControl()) ' ' else it }.joinToString("").trim()
    if (term.isBlank()) return emptyList()
    val languageFilter = when (language) {
        "fr" -> " AND (language:fre OR language:fra OR language:fr)"
        "en" -> " AND (language:eng OR language:en)"
        "es" -> " AND (language:spa OR language:es)"
        else -> ""
    }
    val endpoint = archiveBase.newBuilder().addPathSegment("advancedsearch.php")
        .addQueryParameter("q", "mediatype:texts AND (title:\"$term\" OR creator:\"$term\")$languageFilter")
        .addQueryParameter("rows", archiveSearchLimit.toString())
        .addQueryParameter("output", "json").apply {
            listOf("identifier", "title", "creator", "language", "year", "licenseurl").forEach { addQueryParameter("fl[]", it) }
        }.build()
    val docs = JSONObject(fetch(endpoint)).getJSONObject("response").getJSONArray("docs")
    val hits = (0 until minOf(docs.length(), archiveSearchLimit)).mapNotNull { index ->
        val item = docs.optJSONObject(index) ?: return@mapNotNull null
        val id = item.texts("identifier").singleOrNull()?.takeIf(::isArchiveIdentifier) ?: return@mapNotNull null
        val title = item.texts("title").firstOrNull() ?: return@mapNotNull null
        val languages = item.texts("language").mapNotNull(::languageCode).distinct()
        if (language != null && language !in languages) return@mapNotNull null
        ArchiveHit(id, title, item.texts("creator").distinct().joinToString("; "),
            language ?: languages.singleOrNull(), item.texts("year").singleOrNull()?.takeIf(publicationYear::matches),
            item.explicitPublicDomain())
    }.distinctBy { it.id }

    // Only recheck search hits with a public-domain claim. A slow metadata service cannot stall the search.
    val candidates = hits.filter(ArchiveHit::publicDomainClaim).take(3)
    val files = candidates.map(ArchiveHit::id).zip(limitedDetails(candidates, timeoutMillis = 5_000) { hit ->
        val metadata = fetch(archiveRoute("metadata", hit.id))
        try {
            publicArchiveEpub(hit.id, JSONObject(metadata))
        } catch (_: JSONException) {
            null
        }
    }).toMap()
    return hits.map { hit ->
        val file = files[hit.id]
        CatalogEdition("internet-archive:${hit.id}", CatalogProvider.INTERNET_ARCHIVE,
            hit.title, hit.author, hit.language, hit.year, "EPUB".takeIf { file != null },
            file?.toString(), archiveRoute("details", hit.id).toString())
    }
}

private fun archiveRoute(route: String, id: String): HttpUrl =
    archiveBase.newBuilder().addPathSegment(route).addPathSegment(id).build()

private val publicDomainLicenseUrls = setOf(
    "http://creativecommons.org/publicdomain/zero/1.0",
    "https://creativecommons.org/publicdomain/zero/1.0",
    "http://creativecommons.org/publicdomain/mark/1.0",
    "https://creativecommons.org/publicdomain/mark/1.0"
)

internal fun publicArchiveEpub(id: String, item: JSONObject): HttpUrl? {
    if (!isArchiveIdentifier(id) || item.flag("is_dark")) return null
    val metadata = item.optJSONObject("metadata") ?: return null
    if (metadata.opt("identifier") != id || metadata.opt("mediatype") != "texts") return null
    if (listOf("access-restricted-item", "no-download", "nodownload").any { item.flag(it) || metadata.flag(it) }) return null
    if (!metadata.explicitPublicDomain()) return null

    val files = item.optJSONArray("files") ?: return null
    for (index in 0 until minOf(files.length(), 100)) {
        val file = files.optJSONObject(index) ?: continue
        val name = file.optString("name")
        if (file.opt("format") != "EPUB" || file.flag("private") || !isArchiveEpubName(name) ||
            file.optLong("size", -1) !in 1024L..GutendexClient.MAX_BOOK_DOWNLOAD_BYTES) continue
        return archiveRoute("download", id).newBuilder().addPathSegment(name).build()
    }
    return null
}

private fun JSONObject.explicitPublicDomain(): Boolean {
    val licenses = when (val value = opt("licenseurl")) {
        is String -> listOf(value)
        is JSONArray -> {
            if (value.length() !in 1..5) return false
            List(value.length()) { value.opt(it) as? String ?: return false }
        }
        else -> return false
    }
    return licenses.all { it.trim().removeSuffix("/") in publicDomainLicenseUrls }

}

private fun JSONObject.flag(key: String): Boolean =
    !isNull(key) && optString(key).trim().lowercase(Locale.ROOT) !in setOf("", "false", "0", "no")

private fun JSONObject.texts(key: String): List<String> {
    val values = when (val raw = opt(key)) {
        is String -> listOf(raw)
        is JSONArray -> (0 until minOf(raw.length(), 5)).mapNotNull { raw.opt(it) as? String }
        else -> emptyList()
    }
    return values.map { it.trim().take(300) }.filter(String::isNotBlank)
}
