package com.example.oryn.reader.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal enum class CatalogProvider(val displayName: String) {
    GUTENBERG("Project Gutenberg"),
    STANDARD_EBOOKS("Standard Ebooks"),
    OPEN_LIBRARY("Open Library"),
    WIKISOURCE("Wikisource"),
    INTERNET_ARCHIVE("Internet Archive")
}

internal data class CatalogEdition(
    val key: String,
    val provider: CatalogProvider,
    val title: String,
    val author: String,
    val language: String?,
    val editionLabel: String?,
    val format: String?,
    val downloadUrl: String?,
    val detailUrl: String
)

internal data class CatalogWork(val key: String, val title: String, val author: String, val editions: List<CatalogEdition>)

internal typealias CatalogSearch = suspend (String, String?) -> List<CatalogEdition>
internal typealias CatalogFetch = suspend (HttpUrl) -> String

internal object FederatedCatalog {
    private val sources: Map<CatalogProvider, CatalogSearch> = linkedMapOf(
        CatalogProvider.GUTENBERG to { query, lang -> gutenbergEditions(query, lang, ::fetchPublicCatalog) },
        CatalogProvider.STANDARD_EBOOKS to { query, lang -> standardEditions(query, lang, ::fetchPublicCatalog) },
        CatalogProvider.OPEN_LIBRARY to { query, lang -> openLibraryEditions(query, lang, ::fetchPublicCatalog) },
        CatalogProvider.WIKISOURCE to { query, lang -> wikisourceEditions(query, lang, ::fetchPublicCatalog) },
        CatalogProvider.INTERNET_ARCHIVE to { query, lang -> internetArchiveEditions(query, lang, ::fetchPublicCatalog) }
    )

    val providers: List<CatalogProvider> get() = sources.keys.toList()

    suspend fun searchSource(provider: CatalogProvider, query: String, language: String?): CatalogSourceReply =
        catalogSourceReply(query, language, sources.getValue(provider))
}

internal sealed interface CatalogSourceReply {
    data object Searching : CatalogSourceReply
    data object Failed : CatalogSourceReply
    data class Found(val editions: List<CatalogEdition>) : CatalogSourceReply
}

internal suspend fun catalogSourceReply(
    query: String,
    language: String?,
    source: CatalogSearch,
    timeoutMillis: Long = 15_000
): CatalogSourceReply {
    val term = query.trim().take(180)
    if (term.isBlank()) return CatalogSourceReply.Found(emptyList())
    val lang = language?.takeIf { it.isNotBlank() }?.let(::languageCode)
    return try {
        withTimeoutOrNull(timeoutMillis) { CatalogSourceReply.Found(source(term, lang)) }
            ?: CatalogSourceReply.Failed
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IOException) {
        CatalogSourceReply.Failed
    } catch (_: org.json.JSONException) {
        CatalogSourceReply.Failed
    }
}

/** Incorporates each reply as it arrives, without moving already displayed results. */
internal class CatalogSearchSession private constructor(
    private val query: String,
    val replies: Map<CatalogProvider, CatalogSourceReply>,
    val groups: List<CatalogWork>
) {
    constructor(query: String, providers: List<CatalogProvider>) :
        this(query, providers.associateWith { CatalogSourceReply.Searching }, emptyList())

    val isSearching: Boolean get() = CatalogSourceReply.Searching in replies.values
    val hasFailures: Boolean get() = CatalogSourceReply.Failed in replies.values

    fun withReply(provider: CatalogProvider, reply: CatalogSourceReply): CatalogSearchSession {
        if (replies[provider] != CatalogSourceReply.Searching || reply == CatalogSourceReply.Searching) return this
        val updated = replies + (provider to reply)
        val editions = updated.values.filterIsInstance<CatalogSourceReply.Found>().flatMap { it.editions }
        val byKey = groupCatalogEditions(editions, query).associateBy { it.key }.toMutableMap()
        val retained = groups.mapNotNull { current ->
            val next = byKey.remove(current.key) ?: return@mapNotNull null
            val editionKeys = current.editions.map { it.key }.toSet()
            // Keep the displayed edition (and its import/reading controls) in place.
            current.copy(editions = current.editions + next.editions.filterNot { it.key in editionKeys })
        }
        return CatalogSearchSession(query, updated, retained + byKey.values)
    }

    fun retry(provider: CatalogProvider): CatalogSearchSession =
        if (replies[provider] != CatalogSourceReply.Failed) this
        else CatalogSearchSession(query, replies + (provider to CatalogSourceReply.Searching), groups)
}

private val spaces = Regex("\\s+")
private fun identity(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC)
    .replace('’', '\'').trim().lowercase(Locale.ROOT).replace(spaces, " ")

internal fun groupCatalogEditions(editions: List<CatalogEdition>, query: String): List<CatalogWork> {
    val term = identity(query)
    return editions.distinctBy { it.key }.groupBy { edition ->
        if (edition.author.isBlank()) "edition:${edition.key}"
        else "work:${identity(edition.title)}\u001f${identity(edition.author)}"
    }.map { (key, matches) ->
        val versions = matches.sortedBy { it.downloadUrl == null }
        CatalogWork(key, versions.first().title, versions.first().author, versions)
    }.sortedWith(compareBy<CatalogWork> {
        val title = identity(it.title)
        when {
            title == term -> 0
            title.startsWith(term) -> 1
            term in title -> 2
            identity(it.author) == term -> 3
            else -> 4
        }
    }.thenBy { work -> work.editions.none { it.downloadUrl != null } })
}

private const val responseLimit = 1024L * 1024
private val catalogHttp = OkHttpClient.Builder()
    .followRedirects(false)
    .followSslRedirects(false)
    .callTimeout(5, TimeUnit.SECONDS)
    .build()

private val archiveSearchHttp = catalogHttp.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()

// Endpoints and detail routes are constructed/allowlisted below. No cookies, tokens, or arbitrary feeds.
private suspend fun fetchPublicCatalog(url: HttpUrl): String = suspendCancellableCoroutine { continuation ->
    val request = Request.Builder().url(url)
        .header("User-Agent", "OrynReader/1.0 (Android; https://github.com/ja3kies/Oryn)")
        .build()
    val client = if (url.host == INTERNET_ARCHIVE_HOST && url.encodedPath == "/advancedsearch.php") {
        archiveSearchHttp
    } else catalogHttp
    val call = client.newCall(request)
    continuation.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWithException(e)
        }
        override fun onResponse(call: Call, response: Response) {
            val contents = try {
                response.use {
                    if (!it.isSuccessful) throw IOException("Catalogue HTTP ${it.code}")
                    val source = it.body?.source() ?: throw IOException("Empty catalogue response")
                    if (source.request(responseLimit + 1)) throw IOException("Catalogue response too large")
                    source.readUtf8()
                }
            } catch (e: IOException) {
                continuation.resumeWithException(e)
                return
            }
            continuation.resume(contents)
        }
    })
}

private val gutenbergBase = "https://www.gutenberg.org".toHttpUrl()
private val standardBase = "https://standardebooks.org".toHttpUrl()
private val openBase = "https://openlibrary.org".toHttpUrl()
private val gutenbergId = Regex("/ebooks/([1-9][0-9]{0,8})\\.opds")
private val gutenbergHosts = setOf("www.gutenberg.org", "gutenberg.org")
private val standardHosts = setOf("standardebooks.org", "www.standardebooks.org")
private val openWorkId = Regex("(?:/works/)?(OL[1-9][0-9]{0,14}W)")
private val standardBookPath = Regex("/ebooks/[a-z0-9]+(?:[-_][a-z0-9]+)*/[a-z0-9]+(?:[-_][a-z0-9]+)*(?:/[a-z0-9]+(?:[-_][a-z0-9]+)*)?")
private val downloadCounters = Regex("\\d[\\d,]* downloads?", RegexOption.IGNORE_CASE)

private fun elementText(text: String?): String = text?.trim()?.take(300).orEmpty()

internal fun languageCode(value: String): String? {
    val tag = value.trim().lowercase(Locale.ROOT).substringBefore('-')
    return when (tag) {
        "fre", "fra" -> "fr"
        "eng" -> "en"
        "spa" -> "es"
        "ger", "deu" -> "de"
        "por" -> "pt"
        "ita" -> "it"
        "dut", "nld" -> "nl"
        else -> tag.takeIf { it.matches(Regex("[a-z]{2,3}")) }
    }
}

private fun publicLink(base: HttpUrl, href: String, hosts: Set<String>): HttpUrl? =
    base.resolve(href)?.takeIf {
        it.isHttps && it.port == 443 && it.host in hosts &&
            it.username.isEmpty() && it.password.isEmpty() && it.query == null && it.fragment == null
    }

internal suspend fun <T, R> limitedDetails(
    items: List<T>,
    timeoutMillis: Long = 3_500,
    fetch: suspend (T) -> R?
): List<R?> = supervisorScope {
    val slots = Semaphore(3)
    items.map { item ->
        async {
            slots.withPermit {
                try {
                    withTimeoutOrNull(timeoutMillis) { fetch(item) }
                } catch (_: IOException) {
                    null
                }
            }
        }
    }.awaitAll()
}

private data class GutenbergHit(val id: String, val title: String, val author: String)
private data class FileMetadata(val language: String?, val url: String?)

internal suspend fun gutenbergEditions(query: String, language: String?, fetch: CatalogFetch): List<CatalogEdition> {
    val search = gutenbergBase.newBuilder().encodedPath("/ebooks/search.opds/")
        .addQueryParameter("query", listOfNotNull(query, language?.let { "l.$it" }).joinToString(" "))
        .build()
    val feed = Jsoup.parse(fetch(search), "", Parser.xmlParser()).selectFirst("feed")
        ?: throw IOException("Invalid Gutenberg feed")
    val hits = feed.children().filter { it.tagName() == "entry" }.mapNotNull { item ->
        val href = item.selectFirst("link[rel=subsection]")?.attr("href")
            ?: item.selectFirst("id")?.text().orEmpty()
        val id = publicLink(gutenbergBase, href, gutenbergHosts)
            ?.encodedPath?.let(gutenbergId::matchEntire)?.groupValues?.get(1) ?: return@mapNotNull null
        val title = elementText(item.selectFirst("title")?.text()).ifBlank { return@mapNotNull null }
        val author = elementText(item.selectFirst("content")?.text()).takeUnless { downloadCounters.matches(it) }.orEmpty()
        GutenbergHit(id, title, author)
    }.distinctBy { it.id }.take(6)
    val files = limitedDetails(hits) { hit ->
        val detail = gutenbergBase.newBuilder().encodedPath("/ebooks/${hit.id}.opds").build()
        val document = Jsoup.parse(fetch(detail), "", Parser.xmlParser())
        val entries = document.select("feed > entry").filter { entry ->
            entry.selectFirst("id")?.text()?.let { it == "urn:gutenberg:${hit.id}" || it.startsWith("urn:gutenberg:${hit.id}:") } == true
        }
        if (entries.isEmpty()) return@limitedDetails null
        val lang = entries.firstNotNullOfOrNull { it.getElementsByTag("dcterms:language").first()?.text()?.let(::languageCode) }
        val link = entries.flatMap { it.select("link").toList() }.mapNotNull { item ->
            if (item.attr("rel") !in setOf("http://opds-spec.org/acquisition", "http://opds-spec.org/acquisition/open-access") ||
                item.attr("type").substringBefore(';') != "application/epub+zip") return@mapNotNull null
            publicLink(gutenbergBase, item.attr("href"), gutenbergHosts)?.takeIf {
                val path = it.encodedPath
                path.startsWith("/ebooks/${hit.id}.epub") ||
                    (path.startsWith("/cache/epub/${hit.id}/") && path.endsWith(".epub"))
            }
        }.minByOrNull { url -> if (url.encodedPath.endsWith(".epub3.images")) 0 else 1 }
        FileMetadata(lang, link?.toString())
    }
    if (hits.isNotEmpty() && files.all { it == null }) throw IOException("Book details unavailable")
    return hits.zip(files).mapNotNull { (hit, file) ->
        if (language != null && file?.language != language) return@mapNotNull null
        CatalogEdition("gutenberg:${hit.id}", CatalogProvider.GUTENBERG, hit.title, hit.author,
            file?.language, "#${hit.id}", "EPUB".takeIf { file?.url != null }, file?.url,
            gutenbergBase.newBuilder().encodedPath("/ebooks/${hit.id}").build().toString())
    }
}

internal suspend fun standardEditions(query: String, language: String?, fetch: CatalogFetch): List<CatalogEdition> {
    val search = standardBase.newBuilder().encodedPath("/ebooks").addQueryParameter("query", query)
        .addQueryParameter("per-page", "12").build()
    val document = Jsoup.parse(fetch(search))
    val list = document.selectFirst("ol.ebooks-list")
        ?: if (document.selectFirst("main .no-results") != null) return emptyList()
        else throw IOException("Invalid Standard Ebooks catalogue")
    val hits = list.select("li[typeof=schema:Book]").mapNotNull { item ->
        val path = publicLink(standardBase, item.attr("about"), standardHosts)
            ?.encodedPath?.takeIf { standardBookPath.matches(it) } ?: return@mapNotNull null
        val title = elementText(item.selectFirst("p:not(.author) [property=schema:name]")?.text())
            .ifBlank { return@mapNotNull null }
        val author = item.select("[property=schema:author] [property=schema:name]")
            .joinToString(", ") { elementText(it.text()) }
        Triple(path, title, author)
    }.distinctBy { it.first }.take(6)
    val files = limitedDetails(hits) { (path, _, _) ->
        val detail = standardBase.newBuilder().encodedPath(path).build()
        val page = Jsoup.parse(fetch(detail))
        val lang = page.selectFirst("meta[property=schema:inLanguage]")?.attr("content")?.let(::languageCode)
        // Public links currently serve an HTML download page, not direct EPUB bytes.
        // Do not turn that page or its transient token into an import URI.
        FileMetadata(lang, null)
    }
    if (hits.isNotEmpty() && files.all { it == null }) throw IOException("Book details unavailable")
    return hits.zip(files).mapNotNull { (hit, file) ->
        if (language != null && file?.language != language) return@mapNotNull null
        val (path, title, author) = hit
        CatalogEdition("standard:$path", CatalogProvider.STANDARD_EBOOKS, title, author,
            file?.language, null, null, null,
            standardBase.newBuilder().encodedPath(path).build().toString())
    }
}

internal suspend fun openLibraryEditions(query: String, language: String?, fetch: CatalogFetch): List<CatalogEdition> {
    val words = query.replace(Regex("""[+\-!(){}\[\]^"~*?:\\/|&]"""), " ")
    val languageToken = when (language) {
        "fr" -> "fre"
        "en" -> "eng"
        "es" -> "spa"
        else -> null
    }
    val term = languageToken?.let { "$words language:$it" } ?: words
    val search = openBase.newBuilder().encodedPath("/search.json")
        .addQueryParameter("q", term)
        .addQueryParameter("fields", "key,title,author_name,language")
        .addQueryParameter("limit", "20").build()
    val docs = JSONObject(fetch(search)).getJSONArray("docs")
    return (0 until minOf(docs.length(), 20)).mapNotNull { index ->
        val item = docs.optJSONObject(index) ?: return@mapNotNull null
        val id = openWorkId.matchEntire(item.optString("key"))?.groupValues?.get(1) ?: return@mapNotNull null
        val title = elementText(item.optString("title")).ifBlank { return@mapNotNull null }
        val names = item.optJSONArray("author_name")
        val author = (0 until minOf(names?.length() ?: 0, 5))
            .map { elementText(names?.optString(it)) }.filter { it.isNotBlank() }.joinToString(", ")
        val kinds = item.optJSONArray("language")
        val languages = (0 until minOf(kinds?.length() ?: 0, 100))
            .mapNotNull { kinds?.optString(it)?.let(::languageCode) }.distinct()
        if (language != null && language !in languages) return@mapNotNull null
        CatalogEdition("open:$id", CatalogProvider.OPEN_LIBRARY, title, author,
            languages.singleOrNull(), null, null, null, openBase.newBuilder().encodedPath("/works/$id").build().toString())
    }
}

private val wikiFr = "https://fr.wikisource.org".toHttpUrl()
private val exportFr = "https://ws-export.wmcloud.org/".toHttpUrl()

private data class WikiHit(val pageId: Long, val pageTitle: String) {
    val pageName: String get() = pageTitle.replace(' ', '_')
    val detail: HttpUrl get() = wikiFr.newBuilder().addPathSegment("wiki").addPathSegment(pageName).build()
}

/** French Wikisource titles. Export is requested only when the user chooses the edition. */
internal suspend fun wikisourceEditions(query: String, language: String?, fetch: CatalogFetch): List<CatalogEdition> {
    if (language != null && language != "fr") return emptyList()
    val searchText = query.map {
        if (it == '"' || it == '\\' || it.isISOControl()) ' ' else it
    }.joinToString("").trim()
    if (searchText.isBlank()) return emptyList()
    val endpoint = wikiFr.newBuilder().encodedPath("/w/api.php")
        .addQueryParameter("action", "query").addQueryParameter("list", "search")
        .addQueryParameter("srnamespace", "0").addQueryParameter("srlimit", "18")
        .addQueryParameter("srprop", "").addQueryParameter("format", "json").addQueryParameter("formatversion", "2")
        .addQueryParameter("srsearch", "intitle:\"$searchText\"").build()
    val results = JSONObject(fetch(endpoint)).getJSONObject("query").getJSONArray("search")
    val hits = (0 until minOf(results.length(), 18)).mapNotNull { index ->
        val item = results.optJSONObject(index) ?: return@mapNotNull null
        val title = item.optString("title").trim()
        val pageId = item.optLong("pageid")
        if (pageId <= 0 || item.optInt("ns", -1) != 0 || title.isBlank() || title.length > 255 ||
            '/' in title || ':' in title || title.any { it.isISOControl() }) return@mapNotNull null
        WikiHit(pageId, title)
    }.distinctBy { it.pageId }.take(6)
    val inspected = limitedDetails(hits) { hit -> listOfNotNull(wikiEdition(hit, fetch(hit.detail))) }
    if (hits.isNotEmpty() && inspected.all { it == null }) throw IOException("Wikisource book pages unavailable")
    return inspected.filterNotNull().flatten()
}

private fun wikiEdition(hit: WikiHit, html: String): CatalogEdition? {
    val document = Jsoup.parse(html)
    val canonical = document.selectFirst("head link[rel=canonical]")?.attr("href")?.toHttpUrlOrNull()
    if (canonical != hit.detail) return null
    val metadata = document.selectFirst("#ws-data")
    val exportTitle = elementText(metadata?.selectFirst(".ws-title")?.text())
    val bookHeader = metadata?.selectFirst(".ws-type")?.text()?.trim() == "book" && exportTitle.isNotBlank()
    if (!bookHeader && document.selectFirst("[itemtype$=/Book]") == null) return null

    val anchor = document.select("a[href]").firstOrNull { element ->
        val url = element.attr("href").toHttpUrlOrNull() ?: return@firstOrNull false
        url.isHttps && url.host == exportFr.host && url.port == 443 && url.encodedPath == "/" &&
            url.username.isEmpty() && url.password.isEmpty() && url.fragment == null && url.querySize == 3 &&
            url.queryParameter("lang") == "fr" && url.queryParameter("page")?.replace(' ', '_') == hit.pageName &&
            url.queryParameter("format") in setOf("epub", "epub-3")
    }
    val direct = if (bookHeader && anchor != null) {
        exportFr.newBuilder().addQueryParameter("format", "epub-3")
            .addQueryParameter("lang", "fr").addQueryParameter("page", hit.pageName).build().toString()
    } else null
    return CatalogEdition(
        key = "wikisource:fr:${hit.pageId}",
        provider = CatalogProvider.WIKISOURCE,
        title = exportTitle.ifBlank { hit.pageTitle },
        author = elementText(metadata?.selectFirst(".ws-author")?.text()),
        language = "fr",
        editionLabel = metadata?.selectFirst(".ws-year")?.text()?.takeIf { it.matches(Regex("[0-9]{4}")) },
        format = "EPUB".takeIf { direct != null },
        downloadUrl = direct,
        detailUrl = hit.detail.toString()
    )
}
