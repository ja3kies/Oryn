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

internal fun findPreview(releases: JSONArray, installedBuild: Int): PreviewLookup {
    val latest = (0 until releases.length()).mapNotNull { releases.optJSONObject(it) }
        .filter { it.optBoolean("prerelease") && !it.optBoolean("draft", true) }
        .mapNotNull { release ->
            previewTag.matchEntire(release.optString("tag_name"))?.groupValues?.get(1)
                ?.toIntOrNull()?.let { it to release }
        }.maxByOrNull { it.first } ?: return PreviewLookup.NotPublished
    val (build, release) = latest
    if (build <= installedBuild) return PreviewLookup.Current

    val assets = release.optJSONArray("assets") ?: return PreviewLookup.Unavailable
    val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
        .singleOrNull { it.optString("name") == UPDATE_ASSET } ?: return PreviewLookup.Unavailable
    val bytes = apk.optLong("size")
    val digest = sha256.matchEntire(apk.optString("digest"))?.groupValues?.get(1)
    if (apk.optString("state") != "uploaded" || bytes !in 1..MAX_UPDATE_BYTES || digest == null) {
        return PreviewLookup.Unavailable
    }
    return PreviewLookup.Available(PreviewUpdate(build, bytes, digest))
}

internal suspend fun copyVerifiedPreview(
    source: InputStream,
    target: OutputStream,
    update: PreviewUpdate,
    onProgress: suspend (Int) -> Unit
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
            onProgress(percent)
        }
    }
    check(total == update.bytes)
    check(hash.digest().joinToString("") { "%02x".format(it) } == update.digest)
}
