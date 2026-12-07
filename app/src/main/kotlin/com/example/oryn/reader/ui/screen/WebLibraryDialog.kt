package com.example.oryn.reader.ui.screen

import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.i18n.trf
import com.example.oryn.reader.ui.components.OrynIcons
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.oryn.reader.WebImportPhase
import com.example.oryn.reader.i18n.Lang
import com.example.oryn.reader.i18n.Text
import com.example.oryn.reader.data.remote.BdeBooksDownloadPolicy
import com.example.oryn.reader.data.remote.catalogueImportName
import com.example.oryn.reader.rememberMainViewModel
import com.example.oryn.reader.ui.components.OrynNav
import kotlinx.coroutines.delay
import org.json.JSONArray

private data class DetectedFile(
    val url: String,
    val name: String,
    val userAgent: String?,
    val fromCatalogue: Boolean = false,
    val directBdeBooksFormat: String? = null
)

// Read only anchors on the current document. The Kotlin resolver independently checks provider,
// publication identity and format; no arbitrary script, cookies, or WebView bridge is used.
private const val FIND_EPUB_ANCHORS = """
    Array.prototype.slice.call(document.querySelectorAll(
        'a[href$=".epub"], a[href$=".epub3.images"], a[href$=".epub.images"], a[href$=".epub.noimages"]'
    ), 0, 80).map(a => a.getAttribute('href')).filter(a => a && a.length <= 1024);
"""

private const val FIND_WIKISOURCE_EPUB = """
    (() => {
        const type = document.querySelector('#ws-data .ws-type');
        const link = document.querySelector('#wikisource-download-epub a');
        if (type?.textContent.trim().toLowerCase() !== 'book' || !link) return [];
        const href = link.getAttribute('href');
        return href && href.length <= 1024 ? [href] : [];
    })();
"""

private fun sameDocument(first: String?, second: String?) =
    first?.substringBefore('#') == second?.substringBefore('#')

/** Android 9+ refuse le HTTP en clair : on passe toujours par HTTPS. */
private fun String.toHttps(): String =
    if (startsWith("http://", ignoreCase = true)) "https://" + substring(7) else this

private val bookUrlPattern = Regex("""\.(epub\d?|pdf)(\.\w+)?$""")

private fun looksLikeBook(url: String): Boolean =
    bookUrlPattern.containsMatchIn(Uri.parse(url).path.orEmpty().lowercase())

// Standard Ebooks first shows a public download page. Leave this link to the
// site rather than treating its HTML interstitial as a downloadable book.
private fun isStandardEbooksDownloadLanding(url: String): Boolean {
    val uri = Uri.parse(url)
    return uri.host in setOf("standardebooks.org", "www.standardebooks.org") &&
        uri.query == null && uri.path.orEmpty().contains("/downloads/")
}

private fun isSupportedDownload(name: String, mime: String?): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".epub") || lower.endsWith(".pdf") || lower.endsWith(".txt") ||
        mime == "application/epub+zip" || mime == "application/pdf"
}

/**
 * Public book pages can reveal a fixed native import bar as soon as a supported file is verified.
 * Other sources retain the existing explicit web download action.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLibraryDialog(
    title: String,
    startUrl: String,
    onReadBook: (Long) -> Unit = { OrynNav.openLibrary() },
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val viewModel = rememberMainViewModel()
    val importPhases by viewModel.webImportPhases.collectAsState()
    val books by viewModel.books.collectAsState()
    val colors = MaterialTheme.colorScheme

    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(100) }
    var currentUrl by remember { mutableStateOf(startUrl.toHttps()) }
    var explicitFile by remember { mutableStateOf<DetectedFile?>(null) }
    var publicFile by remember { mutableStateOf<DetectedFile?>(null) }
    var documentGeneration by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }

    // Site qui limite les requêtes : on laisse passer ~30 s avant de proposer de réessayer
    LaunchedEffect(errorMessage) {
        while (cooldown > 0) {
            delay(1_000)
            cooldown--
        }
    }

    Dialog(
        onDismissRequest = {
            // Retour système : d'abord l'historique du site, puis la fermeture
            if (canGoBack) webView?.goBack() else onClose()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val darkSurface = colors.surfaceContainerHighest.luminance() < 0.5f
        SideEffect {
            dialogWindow?.let { w ->
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                WindowCompat.setDecorFitsSystemWindows(w, false)
                w.statusBarColor = android.graphics.Color.TRANSPARENT
                w.navigationBarColor = android.graphics.Color.TRANSPARENT
                WindowCompat.getInsetsController(w, w.decorView).apply {
                    isAppearanceLightStatusBars = !darkSurface
                    isAppearanceLightNavigationBars = !darkSurface
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = colors.surfaceContainerHighest) {
            Column(Modifier.fillMaxSize()) {
                Surface(color = colors.surfaceContainerHighest, shadowElevation = 4.dp) {
                    Column(Modifier.statusBarsPadding()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onClose) {
                                Icon(OrynIcons.Close, contentDescription = tr("Fermer"))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    Uri.parse(currentUrl).host.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { webView?.goBack() }, enabled = canGoBack) {
                                Icon(OrynIcons.ArrowLeft, contentDescription = tr("Page précédente"))
                            }
                            IconButton(onClick = { webView?.reload() }) {
                                Icon(OrynIcons.Refresh, contentDescription = tr("Recharger"))
                            }
                            IconButton(onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                                } catch (_: ActivityNotFoundException) {
                                }
                            }) {
                                Icon(OrynIcons.External, contentDescription = tr("Ouvrir dans le navigateur"))
                            }
                        }
                        if (progress < 100) {
                            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                Box(Modifier.weight(1f).fillMaxWidth().background(colors.background)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.setSupportMultipleWindows(false)
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.allowFileAccessFromFileURLs = false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                settings.safeBrowsingEnabled = true
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val url = request.url.toString()
                                    val scheme = request.url.scheme?.lowercase()
                                    // Pas d'applications externes (intent://, market://…)
                                    if (scheme != "http" && scheme != "https") return true
                                    if (scheme == "http") {
                                        errorMessage = null
                                        view.loadUrl(url.toHttps())
                                        return true
                                    }
                                    val originPage = view.url
                                    val verifiedTap = originPage?.let { PublicWebBookPage.fromUrl(it) }?.resolveTappedFile(
                                        url, publicFile?.url.takeIf { sameDocument(currentUrl, originPage) },
                                        request.isForMainFrame, request.method, request.hasGesture(), request.isRedirect
                                    )
                                    if (verifiedTap != null) {
                                        explicitFile = DetectedFile(verifiedTap.url, verifiedTap.name,
                                            userAgent = null, fromCatalogue = true)
                                        if (importPhases[verifiedTap.url] != WebImportPhase.SUCCEEDED) {
                                            viewModel.addCatalogueBook(verifiedTap.url, "EPUB")
                                        }
                                        return true
                                    }
                                    // Only a top-level GET link is an intentional book
                                    // selection; an iframe or resource must not trigger UI.
                                    if (request.isForMainFrame && request.method.equals("GET", ignoreCase = true) &&
                                        looksLikeBook(url) && !isStandardEbooksDownloadLanding(url)) {
                                        val detected = publicFile?.takeIf { it.url == url } ?: DetectedFile(
                                            url = url,
                                            name = URLUtil.guessFileName(url, null, null),
                                            userAgent = view.settings.userAgentString
                                        )
                                        val format = BdeBooksDownloadPolicy.formatFromTap(
                                            startUrl, originPage, url, request.isForMainFrame,
                                            request.method, request.hasGesture(), request.isRedirect
                                        )
                                        explicitFile = detected.copy(directBdeBooksFormat = format)
                                        if (format != null && importPhases[url] != WebImportPhase.SUCCEEDED) {
                                            viewModel.addBdeBooksDownload(url, detected.name, format)
                                        }
                                        return true
                                    }
                                    return false
                                }

                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: android.webkit.RenderProcessGoneDetail
                                ): Boolean {
                                    // A crashed WebView must be removed, not reloaded in place.
                                    Toast.makeText(context, tr("Le navigateur intégré s’est arrêté. Rouvre ce catalogue."), Toast.LENGTH_LONG).show()
                                    onClose()
                                    return true
                                }

                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                    if (!request.isForMainFrame) return
                                    val failing = request.url.toString()
                                    // Filet de sécurité : une page « http » refusée est retentée en « https »
                                    if (failing.startsWith("http://", ignoreCase = true)) {
                                        view.loadUrl(failing.toHttps())
                                        return
                                    }
                                    errorMessage = tr("Impossible de charger cette page. Vérifie ta connexion, puis réessaie.")
                                }

                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                                    if (!request.isForMainFrame) return
                                    if (errorResponse.statusCode == 429 || errorResponse.statusCode == 503) cooldown = 30
                                    errorMessage = when (errorResponse.statusCode) {
                                        429, 503 -> tr("Le site limite temporairement les requêtes (trop d'accès en peu de temps). Attends environ 30 secondes, puis réessaie.")
                                        403 -> tr("Le site refuse l'accès dans l'application. Essaie de l'ouvrir dans ton navigateur.")
                                        404 -> tr("Cette page n'existe plus.")
                                        else -> null
                                    }
                                }

                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                    errorMessage = null
                                    documentGeneration++
                                    explicitFile = null
                                    publicFile = null
                                    currentUrl = url
                                    canGoBack = view.canGoBack()
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    if (!sameDocument(view.url, url)) return
                                    currentUrl = url
                                    canGoBack = view.canGoBack()
                                    val page = PublicWebBookPage.fromUrl(url) ?: return
                                    val generation = documentGeneration
                                    view.evaluateJavascript(if (page.isWikisource) FIND_WIKISOURCE_EPUB else FIND_EPUB_ANCHORS) { response ->
                                        if (errorMessage != null || generation != documentGeneration ||
                                            webView !== view || !sameDocument(view.url, url) ||
                                            !sameDocument(currentUrl, url)) return@evaluateJavascript
                                        val links = runCatching {
                                            val array = JSONArray(response)
                                            (0 until minOf(array.length(), 80)).map { array.optString(it) }
                                        }.getOrNull() ?: return@evaluateJavascript
                                        publicFile = page.resolveFile(links)
                                            ?.takeIf { catalogueImportName(it.url, "EPUB") != null }
                                            ?.let { DetectedFile(it.url, it.name, userAgent = null, fromCatalogue = true) }
                                    }
                                }

                                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                                    if (!sameDocument(currentUrl, url)) {
                                        documentGeneration++
                                        explicitFile = null
                                        publicFile = null
                                        currentUrl = url
                                    }
                                    canGoBack = view.canGoBack()
                                }
                            }
                            // Le site déclenche un vrai téléchargement (en-têtes « attachment »)
                            setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                                val name = URLUtil.guessFileName(url, contentDisposition, mimetype)
                                if (url.startsWith("https://", ignoreCase = true) &&
                                    isSupportedDownload(name, mimetype)) {
                                    explicitFile = publicFile?.takeIf { it.url == url } ?: DetectedFile(url, name, userAgent)
                                } else {
                                    Toast.makeText(
                                        context,
                                        tr("Format non pris en charge. Cherche un EPUB ou un PDF."),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                            loadUrl(startUrl.toHttps())
                            webView = this
                        }
                    },
                    onRelease = {
                        if (webView === it) webView = null
                        it.destroy()
                    }
                )

                errorMessage?.let { message ->
                    Column(
                        Modifier.fillMaxSize().background(colors.background).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.CloudOff, null, tint = colors.primary, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                                } catch (_: ActivityNotFoundException) {
                                }
                            }) { Text(tr("Ouvrir dans le navigateur")) }
                            Button(
                                enabled = cooldown == 0,
                                onClick = { errorMessage = null; webView?.reload() }
                            ) { Text(if (cooldown > 0) trf("Réessayer (%s s)", cooldown) else tr("Réessayer")) }
                        }
                    }
                }
                }

                val file = (explicitFile ?: publicFile).takeIf { errorMessage == null }
                if (file != null) {
                    val bookId = if (file.fromCatalogue) catalogueImportName(file.url, "EPUB")?.let { name ->
                        books.orEmpty().firstOrNull { it.filePath.endsWith("/$name") }?.id
                    } else null
                    WebBookImportBar(
                        phase = if (bookId != null) WebImportPhase.SUCCEEDED else importPhases[file.url],
                        readyToRead = bookId != null,
                        onImport = {
                            if (file.fromCatalogue) {
                                viewModel.addCatalogueBook(file.url, "EPUB")
                            } else if (file.directBdeBooksFormat != null) {
                                viewModel.addBdeBooksDownload(file.url, file.name, file.directBdeBooksFormat)
                            } else {
                                val sameHost = runCatching {
                                    Uri.parse(currentUrl).host?.equals(Uri.parse(file.url).host, ignoreCase = true) == true
                                }.getOrDefault(false)
                                viewModel.addFromWeb(
                                    url = file.url,
                                    fileName = file.name,
                                    userAgent = file.userAgent,
                                    cookie = CookieManager.getInstance().getCookie(file.url),
                                    referer = currentUrl.takeIf { sameHost }
                                )
                            }
                        },
                        onOpen = {
                            onClose()
                            if (bookId != null) onReadBook(bookId) else OrynNav.openLibrary()
                        }
                    )
                } else {
                    Spacer(Modifier.navigationBarsPadding())
                }
            }
        }
    }
}

@Composable
internal fun WebBookImportBar(
    phase: WebImportPhase?,
    readyToRead: Boolean,
    onImport: () -> Unit,
    onOpen: () -> Unit
) {
    val busy = phase?.inProgress == true
    val succeeded = phase == WebImportPhase.SUCCEEDED
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().testTag("web-book-import-bar")) {
            HorizontalDivider(color = colors.outlineVariant)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (phase == WebImportPhase.FAILED || succeeded) {
                    Text(
                        tr(if (succeeded) "Livre ajouté à la bibliothèque"
                            else "Échec de l’import. Réessaie ou choisis un autre lien."),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (succeeded) colors.onSurfaceVariant else colors.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    enabled = !busy,
                    onClick = if (succeeded) onOpen else onImport
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(
                        when (phase) {
                            WebImportPhase.DOWNLOADING -> tr("Téléchargement du livre…")
                            WebImportPhase.IMPORTING -> tr("Vérification et ajout à la bibliothèque…")
                            WebImportPhase.SUCCEEDED -> if (readyToRead) {
                                if (Lang.isEnglish) "Read" else "Lire"
                            } else tr("  Voir la bibliothèque").trimStart()
                            WebImportPhase.FAILED -> tr("  Réessayer l’import").trimStart()
                            null -> tr("  Télécharger et ajouter").trimStart()
                        },
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
