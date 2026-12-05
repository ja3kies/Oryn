package com.example.oryn.reader.ui.screen

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.oryn.reader.BuildConfig
import com.example.oryn.reader.i18n.Lang
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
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

private fun latestPreview(): PreviewLookup {
    val request = Request.Builder()
        .url("https://api.github.com/repos/$ORYN_REPOSITORY/releases?per_page=30")
        .header("Accept", "application/vnd.github+json")
        .build()
    return metadataClient.newCall(request).execute().use { response ->
        check(response.isSuccessful)
        val source = checkNotNull(response.body).source()
        check(!source.request(2L * 1024 * 1024 + 1))
        findPreview(JSONArray(source.readUtf8()), BuildConfig.CI_RUN)
    }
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
    onProgress: suspend (Int) -> Unit
): File = downloadLock.withLock {
    val dir = File(context.cacheDir, "verified-updates")
    check(dir.isDirectory || dir.mkdirs())
    val apk = File.createTempFile("oryn-", ".apk", dir)
    try {
        val request = Request.Builder().url(update.url).build()
        downloadClient.newCall(request).execute().use { response ->
            check(response.isSuccessful)
            val body = checkNotNull(response.body)
            val size = body.contentLength()
            check(size == -1L || size == update.bytes)
            body.byteStream().use { source ->
                apk.outputStream().use { target -> copyVerifiedPreview(source, target, update, onProgress) }
            }
        }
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

private enum class UpdateWork { Check, Download }

@Composable
internal fun AppUpdates() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val english = Lang.isEnglish
    fun label(fr: String, en: String) = if (english) en else fr
    Text("Oryn ${BuildConfig.VERSION_NAME} · #${BuildConfig.CI_RUN}", style = MaterialTheme.typography.titleMedium)
    if (!BuildConfig.DEBUG || BuildConfig.APPLICATION_ID != "com.example.oryn.reader") {
        Text(label("Installez les mises à jour depuis votre source d’installation.", "Get updates from your installation source."))
        return
    }

    var work by remember { mutableStateOf<UpdateWork?>(null) }
    var result by remember { mutableStateOf<PreviewLookup?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0) }
    var file by remember { mutableStateOf<File?>(null) }
    val candidate = (result as? PreviewLookup.Available)?.update

    fun checkNow() {
        work = UpdateWork.Check
        error = null
        result = null
        file = null
        scope.launch {
            try {
                result = withContext(Dispatchers.IO) { latestPreview() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = label("Impossible de joindre le canal de test. Vérifiez la connexion et réessayez.",
                    "Couldn't reach the preview channel. Check your connection and try again.")
            } finally { work = null }
        }
    }

    Text(label("Canal de test", "Preview channel"), style = MaterialTheme.typography.labelLarge)
    Text(error ?: when {
        work == UpdateWork.Check -> label("Recherche d’une mise à jour…", "Checking for an update…")
        work == UpdateWork.Download -> label("Téléchargement et vérification… $progress %", "Downloading and verifying… $progress%")
        file != null -> label("Mise à jour vérifiée. Android vous demandera de confirmer l’installation.",
            "Update verified. Android will ask you to confirm installation.")
        candidate != null -> label("Version #${candidate.build} disponible", "Build #${candidate.build} available")
        result == PreviewLookup.Current -> label("Vous avez la dernière version de test.", "You have the latest preview.")
        result == PreviewLookup.NotPublished -> label("Aucune version n’a encore été publiée sur le canal de test.",
            "No releases have been published on the preview channel yet.")
        result == PreviewLookup.Unavailable -> label("La dernière version est temporairement indisponible.", "The latest preview is temporarily unavailable.")
        else -> label("Vérifiez si une nouvelle version d’Oryn est disponible.", "Check whether a new version of Oryn is available.")
    }, color = if (error == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)

    if (work == UpdateWork.Check) LinearProgressIndicator()
    if (work == UpdateWork.Download) LinearProgressIndicator(progress = { progress / 100f })
    Button(enabled = work == null, onClick = {
        val verified = file
        when {
            verified != null -> try {
                error = null
                if (!verified.isFile) {
                    file = null
                    error = label("Le fichier a été effacé. Téléchargez-le à nouveau.", "The file was cleared. Download it again.")
                } else if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                    error = label("Autorisez les installations depuis Oryn, puis revenez et appuyez sur Installer.",
                        "Allow installs from Oryn, then return and tap Install.")
                } else {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", verified)
                    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            } catch (_: Exception) {
                error = label("Android n’a pas pu ouvrir l’installateur. Réessayez.", "Android couldn't open the installer. Try again.")
            }
            candidate != null -> {
                error = null
                progress = 0
                work = UpdateWork.Download
                scope.launch {
                    try {
                        file = withContext(Dispatchers.IO) {
                            download(context, candidate) { percent ->
                                withContext(Dispatchers.Main.immediate) { progress = percent }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = label("Le téléchargement n’a pas abouti à un fichier vérifié. Réessayez.",
                            "The download did not produce a verified file. Try again.")
                    } finally { work = null }
                }
            }
            else -> checkNow()
        }
    }) {
        Text(when {
            file != null -> label("Installer", "Install")
            candidate != null -> label("Télécharger", "Download")
            else -> label("Vérifier les mises à jour", "Check for updates")
        })
    }
    if (candidate != null && work == null) {
        TextButton(onClick = ::checkNow) { Text(label("Vérifier à nouveau", "Check again")) }
    }
}
