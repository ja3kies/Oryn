package com.example.oryn.reader.ui.screen

import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

internal const val ORYN_REPOSITORY = "ja3kies/Oryn"
internal const val UPDATE_ASSET = "oryn-preview.apk"
internal const val MAX_UPDATE_BYTES = 128L * 1024 * 1024
private val previewTag = Regex("oryn-preview-([1-9][0-9]{0,8})")
private val sha256 = Regex("sha256:([a-f0-9]{64})")

internal data class PreviewUpdate(val build: Int, val bytes: Long, val digest: String) {
    // No URLs or repository names from the metadata enter the downloader.
    val url get() = "https://github.com/$ORYN_REPOSITORY/releases/download/oryn-preview-$build/$UPDATE_ASSET"
}

internal sealed interface PreviewLookup {
    data object NotPublished : PreviewLookup
    data object Current : PreviewLookup
    data object Unavailable : PreviewLookup
    data class Available(val update: PreviewUpdate) : PreviewLookup
}

internal data class PreviewCatalog(val latest: PreviewLookup, val releases: List<PreviewRelease>)

internal data class PreviewRelease(
    val build: Int,
    val date: String?,
    val french: List<ReleaseChange>,
    val english: List<ReleaseChange>,
    val version: String? = null
) {
    fun changes(inEnglish: Boolean): List<ReleaseChange> =
        if (inEnglish) english.ifEmpty { french } else french.ifEmpty { english }
}

internal enum class ReleaseChangeKind { Reading, Library, Reliability, General }
internal data class ReleaseChange(val title: String, val description: String?, val kind: ReleaseChangeKind)

internal fun findPreview(releases: JSONArray, installedBuild: Int): PreviewLookup =
    previewCatalog(releases, installedBuild).latest

// GitHub controls draft / prerelease state. Asset labels and notes never give permission to download.
internal fun previewCatalog(releases: JSONArray, installedBuild: Int): PreviewCatalog {
    val published = (0 until releases.length()).mapNotNull { releases.optJSONObject(it) }
        .filter { it.optBoolean("prerelease") && !it.optBoolean("draft", true) }
        .mapNotNull { release ->
            previewTag.matchEntire(release.optString("tag_name"))?.groupValues?.get(1)
                ?.toIntOrNull()?.let { it to release }
        }.sortedByDescending { it.first }
    val latest = published.firstOrNull()?.let { (build, release) ->
        when {
            build <= installedBuild -> PreviewLookup.Current
            published.count { it.first == build } != 1 -> PreviewLookup.Unavailable
            else -> verifiedCandidate(build, release)?.let { PreviewLookup.Available(it) } ?: PreviewLookup.Unavailable
        }
    } ?: PreviewLookup.NotPublished

    val history = published.distinctBy { it.first }.take(30).map { (build, record) ->
        val body = record.optString("body")
        val french = parsePreviewChanges(body, inEnglish = false)
        val english = parsePreviewChanges(body, inEnglish = true)
        val combined = build == 179 && record.optString("target_commitish") ==
            "5ff5b83eb141657d16b3077a2e098996b0bd06b6"
        PreviewRelease(
            build, record.optString("published_at").take(10).takeIf { datePattern.matches(it) },
            if (combined) french.ifEmpty { combinedNotesFr } else french,
            if (combined) english.ifEmpty { combinedNotesEn } else english,
            if (combined) "1.2.15" else publicVersion(body)
        )
    }
    return PreviewCatalog(latest, history)
}

// Preview #179 predates the notes format. These facts apply only to its exact public release.
private val combinedNotesFr = listOf(
    ReleaseChange("Recherche multisite", "Comparez quatre catalogues et importez les EPUB vérifiés de Gutenberg et de Wikisource.", ReleaseChangeKind.Library),
    ReleaseChange("Interface monochrome", "Gardez une interface neutre et choisissez la couleur d’accent.", ReleaseChangeKind.Reading),
    ReleaseChange("Mises à jour signées", "Vérifiez et installez les versions de test depuis Oryn.", ReleaseChangeKind.Reliability)
)
private val combinedNotesEn = listOf(
    ReleaseChange("Search across catalogues", "Compare four catalogues and import verified EPUBs from Gutenberg and Wikisource.", ReleaseChangeKind.Library),
    ReleaseChange("Monochrome interface", "Keep a neutral interface and choose your accent colour.", ReleaseChangeKind.Reading),
    ReleaseChange("Signed updates", "Check for and install preview builds from within Oryn.", ReleaseChangeKind.Reliability)
)

private val versionLine = Regex("^Version:[ \t]+([0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3})$")
private fun publicVersion(body: String): String? =
    body.take(12_000).lineSequence().mapNotNull { versionLine.matchEntire(it.trim())?.groupValues?.get(1) }.firstOrNull()

private val datePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

private fun verifiedCandidate(build: Int, release: org.json.JSONObject): PreviewUpdate? {
    val assets = release.optJSONArray("assets") ?: return null
    val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
        .singleOrNull { it.optString("name") == UPDATE_ASSET } ?: return null
    val bytes = apk.optLong("size")
    val digest = sha256.matchEntire(apk.optString("digest"))?.groupValues?.get(1)
    if (apk.optString("state") != "uploaded" || bytes !in 1..MAX_UPDATE_BYTES || digest == null) return null
    return PreviewUpdate(build, bytes, digest)
}

private val releaseSection = Regex("^#{1,4}\\s+(.+)$")
private val releaseBullet = Regex(
    "^[-*]\\s+(?:\\[([a-z]+)])?\\s*(?:\\*\\*)?([^:*]{1,125}?)(?:\\*\\*)?(?:\\s*[:—]\\s*(.{1,300}))?$"
)
private val markdownLink = Regex("\\[([^]\\n]+)]\\([^ )\\n]+\\)")
private val formatMarks = Regex("[`*_]")
private val deceptions = Regex("[\\p{Cc}\\p{Cf}]")
private val plainSpaces = Regex("\\s+")

// No HTML or Markdown rendering and no inferred features: only a clearly published notes section.
internal fun parsePreviewChanges(body: String, inEnglish: Boolean): List<ReleaseChange> {
    val sections = if (inEnglish) setOf("what's new", "en") else setOf("nouveautés", "fr")
    return body.take(12_000).lineSequence()
        .dropWhile { line ->
            val header = releaseSection.matchEntire(line.trim())?.groupValues?.get(1)
            header?.trim()?.replace('’', '\'')?.lowercase(java.util.Locale.ROOT) !in sections
        }.drop(1).takeWhile { releaseSection.matchEntire(it.trim()) == null }
        .mapNotNull { line ->
            val match = releaseBullet.matchEntire(line.trim()) ?: return@mapNotNull null
            val (_, category, rawTitle, rawDescription) = match.groupValues
            val title = releasePlainText(rawTitle, 90).takeIf(String::isNotBlank) ?: return@mapNotNull null
            val kind = when (category) {
                "reading" -> ReleaseChangeKind.Reading
                "library" -> ReleaseChangeKind.Library
                "reliability" -> ReleaseChangeKind.Reliability
                else -> ReleaseChangeKind.General
            }
            ReleaseChange(title, releasePlainText(rawDescription, 180).takeIf(String::isNotBlank), kind)
        }.distinctBy { it.title }.take(3).toList()
}

private fun releasePlainText(value: String, maxLength: Int): String =
    value.replace(markdownLink, "$1").replace(formatMarks, "")
        .replace(deceptions, "").replace(plainSpaces, " ").trim().take(maxLength)

internal fun isUpgradeNoticeEligible(
    build: Int, firstInstallTime: Long, lastUpdateTime: Long, shownBuild: Int
): Boolean = build > 0 && build > shownBuild && firstInstallTime > 0 && lastUpdateTime > firstInstallTime

internal suspend fun copyVerifiedPreview(
    source: InputStream,
    target: OutputStream,
    update: PreviewUpdate,
    onProgress: suspend (Int) -> Unit
) = copyVerifiedPreviewBytes(source, target, update) { _, percent -> onProgress(percent) }

internal suspend fun copyVerifiedPreviewBytes(
    source: InputStream,
    target: OutputStream,
    update: PreviewUpdate,
    onProgress: suspend (Long, Int) -> Unit
) {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    var lastPercent = -1
    while (true) {
        coroutineContext.ensureActive()
        val count = source.read(buffer)
        if (count < 0) break
        total += count
        check(total <= update.bytes)
        hash.update(buffer, 0, count)
        target.write(buffer, 0, count)
        val percent = (100 * total / update.bytes).toInt().coerceAtMost(99)
        if (percent != lastPercent) {
            lastPercent = percent
            onProgress(total, percent)
        }
    }
    check(total == update.bytes)
    check(hash.digest().joinToString("") { "%02x".format(it) } == update.digest)
}
