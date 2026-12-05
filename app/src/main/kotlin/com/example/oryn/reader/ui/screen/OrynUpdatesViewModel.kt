package com.example.oryn.reader.ui.screen

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.oryn.reader.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private val metadataClient = OkHttpClient.Builder()
    .callTimeout(15, TimeUnit.SECONDS).followRedirects(false).build()

private val downloadClient = OkHttpClient.Builder()
    .callTimeout(5, TimeUnit.MINUTES).readTimeout(20, TimeUnit.SECONDS)
    .followSslRedirects(false)
    .addNetworkInterceptor { chain ->
        val url = chain.request().url
        check(url.isHttps && url.port == 443 && url.host in setOf(
            "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"
        ))
        chain.proceed(chain.request())
    }.build()

private fun publishedPreviews(installedBuild: Int): PreviewCatalog {
    val releases = JSONArray()
    // Only traverse fixed GitHub API URLs; a Link header is a pagination signal, never a URL to follow.
    for (page in 1..3) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$ORYN_REPOSITORY/releases?per_page=100&page=$page")
            .header("Accept", "application/vnd.github+json")
            .header("Cache-Control", "no-cache")
            .build()
        val more = metadataClient.newCall(request).execute().use { response ->
            check(response.isSuccessful)
            val source = checkNotNull(response.body).source()
            check(!source.request(2L * 1024 * 1024 + 1))
            val records = JSONArray(source.readUtf8())
            check(records.length() <= 100)
            repeat(records.length()) { releases.put(records.get(it)) }
            response.headers("Link").any { "rel=\"next\"" in it }
        }
        if (!more) return previewCatalog(releases, installedBuild)
    }
    error("Too many release pages to confirm the latest version")
}

private val downloadLock = Mutex()

@Suppress("DEPRECATION")
private fun PackageInfo.currentSigners() = if (Build.VERSION.SDK_INT >= 28) {
    signingInfo?.apkContentsSigners.orEmpty().toSet()
} else {
    signatures.orEmpty().toSet()
}

@Suppress("DEPRECATION")
private suspend fun download(
    context: Context,
    update: PreviewUpdate,
    onProgress: suspend (Long, Int) -> Unit,
    onTransferComplete: suspend () -> Unit
): File = downloadLock.withLock {
    val dir = File(context.cacheDir, "verified-updates")
    check(dir.isDirectory || dir.mkdirs())
    val apk = File.createTempFile("oryn-", ".apk", dir)
    try {
        val request = Request.Builder().url(update.url).build()
        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Update download: HTTP ${response.code}")
            val body = checkNotNull(response.body)
            val size = body.contentLength()
            check(size == -1L || size == update.bytes)
            body.byteStream().use { source ->
                apk.outputStream().use { target -> copyVerifiedPreviewBytes(source, target, update, onProgress) }
            }
        }
        onTransferComplete()
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        val candidate = checkNotNull(pm.getPackageArchiveInfo(apk.absolutePath, flags))
        val installed = pm.getPackageInfo(context.packageName, flags)
        check(candidate.packageName == context.packageName)
        check(PackageInfoCompat.getLongVersionCode(candidate) >= PackageInfoCompat.getLongVersionCode(installed))
        val signers = candidate.currentSigners()
        check(signers.isNotEmpty() && signers == installed.currentSigners())
        // Keep only the most recent verified APK. A cancelled download never replaces it.
        dir.listFiles()?.filter { it != apk && it.name.startsWith("oryn-") && it.extension == "apk" }
            ?.forEach { it.delete() }
        apk
    } catch (e: Exception) {
        apk.delete()
        throw e
    }
}

internal enum class UpdatePhase { Idle, Checking, Ready, Downloading, Verifying, Verified, Installer }
internal enum class UpdateError { Network, TransferInterrupted, UnverifiedDownload, ClearedFile, AllowInstall, Installer, NotConfirmed }

internal data class UpdateScreenState(
    val phase: UpdatePhase = UpdatePhase.Idle,
    val catalog: PreviewCatalog? = null,
    val progress: Int = 0,
    val downloadedBytes: Long = 0L,
    val error: UpdateError? = null,
    val cachedReleases: List<PreviewRelease> = emptyList()
) {
    val candidate get() = (catalog?.latest as? PreviewLookup.Available)?.update
    val releases get() = catalog?.releases ?: cachedReleases
    val isWorking get() = phase in setOf(UpdatePhase.Checking, UpdatePhase.Downloading, UpdatePhase.Verifying)
    val canInstall get() = phase == UpdatePhase.Verified || phase == UpdatePhase.Installer
}

internal fun isOrynPreviewInstall() =
    BuildConfig.DEBUG && BuildConfig.APPLICATION_ID == "com.example.oryn.reader"

internal class OrynUpdatesViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val states = MutableStateFlow(UpdateScreenState(cachedReleases = context.cachedReleaseHistory()))
    val state = states.asStateFlow()
    private var verified: File? = null
    private var inFlight: Job? = null

    fun check() {
        if (state.value.isWorking || !isOrynPreviewInstall()) return
        val cached = state.value.releases
        states.value = UpdateScreenState(UpdatePhase.Checking, cachedReleases = cached)
        verified = null
        inFlight = viewModelScope.launch {
            try {
                states.value = UpdateScreenState(UpdatePhase.Ready, catalog = fetchPreviews())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                states.value = UpdateScreenState(UpdatePhase.Idle, error = UpdateError.Network, cachedReleases = cached)
            }
        }
    }

    fun download() {
        val state = state.value
        val candidate = state.candidate ?: return
        if (state.isWorking || state.canInstall) return
        states.value = state.copy(phase = UpdatePhase.Downloading, progress = 0, downloadedBytes = 0L, error = null)
        inFlight = viewModelScope.launch {
            try {
                verified = withContext(Dispatchers.IO) {
                    download(context, candidate, onProgress = { bytes, progress ->
                        withContext(Dispatchers.Main.immediate) {
                            states.value = states.value.copy(progress = progress, downloadedBytes = bytes)
                        }
                    }, onTransferComplete = {
                        withContext(Dispatchers.Main.immediate) {
                            states.value = states.value.copy(phase = UpdatePhase.Verifying)
                        }
                    })
                }
                state.catalog?.releases?.firstOrNull { it.build == candidate.build }?.let {
                    context.storeUpgradeNotes(it)
                }
                states.value = states.value.copy(phase = UpdatePhase.Verified, progress = 100, downloadedBytes = candidate.bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = if (e is IOException) UpdateError.TransferInterrupted else UpdateError.UnverifiedDownload
                states.value = states.value.copy(phase = UpdatePhase.Ready, error = error)
            }
        }
    }

    fun cancelDownload() {
        if (state.value.phase !in setOf(UpdatePhase.Downloading, UpdatePhase.Verifying)) return
        inFlight?.cancel()
        states.value = state.value.copy(phase = UpdatePhase.Ready, progress = 0, downloadedBytes = 0L, error = null)
    }

    fun install(activity: Context) {
        val state = state.value
        if (!state.canInstall) return
        val file = verified
        states.value = try {
            when {
                file?.isFile != true ->
                    state.copy(phase = UpdatePhase.Ready, error = UpdateError.ClearedFile)
                Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls() -> {
                    activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")))
                    state.copy(phase = UpdatePhase.Verified, error = UpdateError.AllowInstall)
                }
                else -> {
                    val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", file)
                    val installIntent = systemInstallIntent(activity.packageManager, uri)
                    if (installIntent == null) {
                        state.copy(phase = UpdatePhase.Verified, error = UpdateError.Installer)
                    } else {
                        activity.startActivity(installIntent)
                        state.copy(phase = UpdatePhase.Installer, error = null)
                    }
                }
            }
        } catch (_: Exception) {
            state.copy(phase = UpdatePhase.Verified, error = UpdateError.Installer)
        }
    }

    fun onResume() {
        val current = state.value
        if (current.phase == UpdatePhase.Installer) {
            states.value = current.copy(phase = UpdatePhase.Verified, error = UpdateError.NotConfirmed)
        }
    }

    suspend fun fetchPreviews(): PreviewCatalog = withContext(Dispatchers.IO) {
        publishedPreviews(BuildConfig.CI_RUN).also { context.storeReleaseHistory(it.releases) }
    }
}

private const val NOTICE_PREFS = "oryn_update_notices"
private const val NOTICE_SHOWN_BUILD = "shown_build"
private const val NOTICE_NOTES = "verified_notes"
private const val HISTORY_NOTES = "release_history"

private fun ReleaseChange.encode() =
    JSONObject().put("title", title).put("description", description).put("kind", kind.name)

private fun PreviewRelease.encode() = JSONObject().put("build", build).put("date", date).put("version", version)
    .put("fr", JSONArray().apply { french.forEach { put(it.encode()) } })
    .put("en", JSONArray().apply { english.forEach { put(it.encode()) } })

private fun JSONObject.decodeRelease(): PreviewRelease {
    fun decode(key: String): List<ReleaseChange> {
        val entries = getJSONArray(key)
        return (0 until minOf(3, entries.length())).map { i ->
            val node = entries.getJSONObject(i)
            ReleaseChange(node.getString("title").take(90),
                node.optString("description").take(180).takeIf(String::isNotBlank),
                ReleaseChangeKind.valueOf(node.getString("kind")))
        }
    }
    return PreviewRelease(getInt("build"), optString("date").take(10).takeIf(String::isNotBlank),
        decode("fr"), decode("en"), optString("version").take(11).takeIf(String::isNotBlank))
}

private fun Context.storeUpgradeNotes(release: PreviewRelease) {
    getSharedPreferences(NOTICE_PREFS, Context.MODE_PRIVATE).edit()
        .putString(NOTICE_NOTES, release.encode().toString()).apply()
}

internal fun Context.cachedUpgradeNotes(): PreviewRelease? {
    val raw = getSharedPreferences(NOTICE_PREFS, Context.MODE_PRIVATE)
        .getString(NOTICE_NOTES, null)?.takeIf { it.length <= 6_000 } ?: return null
    return runCatching { JSONObject(raw).decodeRelease() }.getOrNull()
        ?.takeIf { it.build == BuildConfig.CI_RUN }
}

private fun Context.storeReleaseHistory(releases: List<PreviewRelease>) {
    val stored = JSONArray().apply { releases.take(30).forEach { put(it.encode()) } }
    getSharedPreferences(NOTICE_PREFS, Context.MODE_PRIVATE).edit()
        .putString(HISTORY_NOTES, stored.toString()).apply()
}

internal fun Context.cachedReleaseHistory(): List<PreviewRelease> {
    val raw = getSharedPreferences(NOTICE_PREFS, Context.MODE_PRIVATE)
        .getString(HISTORY_NOTES, null)?.takeIf { it.length <= 80_000 } ?: return emptyList()
    return runCatching {
        val entries = JSONArray(raw)
        (0 until minOf(30, entries.length())).map { entries.getJSONObject(it).decodeRelease() }
    }.getOrDefault(emptyList())
}

// The package manager, not an installer intent or download result, attests that the app changed.
@Suppress("DEPRECATION")
internal fun Context.isUpgradeNoticeDue(): Boolean {
    if (!isOrynPreviewInstall()) return false
    val info = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull() ?: return false
    val shown = getSharedPreferences(NOTICE_PREFS, Context.MODE_PRIVATE).getInt(NOTICE_SHOWN_BUILD, 0)
    return isUpgradeNoticeEligible(BuildConfig.CI_RUN, info.firstInstallTime, info.lastUpdateTime, shown)
}

internal fun Context.markUpgradeNoticeShown() {
    getSharedPreferences(NOTICE_PREFS, Context.MODE_PRIVATE)
        .edit().putInt(NOTICE_SHOWN_BUILD, BuildConfig.CI_RUN).apply()
}
