package com.example.oryn.reader.ui.screen

import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.components.inkSecondary
import androidx.compose.ui.graphics.Color
import com.example.oryn.reader.ui.components.GlassChip
import com.example.oryn.reader.ui.components.GlassIconButton
import com.example.oryn.reader.ui.components.OrynIcons
import com.example.oryn.reader.ui.components.solidSurface
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import com.example.oryn.reader.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.oryn.reader.data.remote.GutendexClient
import com.example.oryn.reader.data.remote.OnlineBook
import com.example.oryn.reader.rememberMainViewModel
import com.example.oryn.reader.ui.components.CoverCache
import com.example.oryn.reader.ui.components.navBarClearance
import com.example.oryn.reader.ui.theme.OrynShape
import com.example.oryn.reader.ui.theme.OrynSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class LibrarySource(
    val name: String,
    val description: String,
    val url: String
)

/** Livres récents : accès ouvert, licences libres, ou prêt en ligne. */
internal val recentSources = listOf(
    LibrarySource("DOAB", "Plus de 88 000 livres académiques en accès ouvert", "https://www.doabooks.org"),
    LibrarySource("OAPEN", "Livres scientifiques récents, PDF libres", "https://library.oapen.org"),
    LibrarySource("Des livres en communs", "Essais, BD et fictions sous licence libre (Framasoft)", "https://deslivresencommuns.org"),
    LibrarySource("Open Library", "Millions de titres ; seuls les livres du domaine public sont téléchargeables", "https://openlibrary.org")
)

// Distinct from openly licensed catalogues. Opens in the SAME hardened
// embedded browser as every other source; search and downloads are not guaranteed
// on sites with anti-bot protections or changing domains.
internal val externalIndexes = listOf(
    LibrarySource(
        "Anna’s Archive",
        "Index externe : vérifier les droits des ouvrages",
        "https://annas-archive.gl"
    )
)

/** Classiques du domaine public, mis à jour régulièrement. */
internal val classicSources = listOf(
    LibrarySource("Standard Ebooks", "Classiques soigneusement relus et mis en forme", "https://standardebooks.org/ebooks"),
    LibrarySource("Gallica (BnF)", "La bibliothèque numérique de la BnF", "https://gallica.bnf.fr"),
    LibrarySource("Wikisource", "Textes du domaine public en français", "https://fr.wikisource.org"),
    LibrarySource("Bibebook", "Classiques français gratuits", "https://www.bibebook.com"),
    LibrarySource("Feedbooks", "Domaine public, EPUB prêts à lire", "https://www.feedbooks.com/publicdomain"),
    LibrarySource("Ebooks libres et gratuits", "Des milliers de classiques francophones", "https://www.ebooksgratuits.com"),
    LibrarySource("Bibliothèque électronique du Québec", "Littérature francophone du domaine public", "https://beq.ebooksgratuits.com"),
    LibrarySource("Internet Archive", "Livres, revues et documents numérisés", "https://archive.org"),
    LibrarySource("Project Gutenberg", "Le site officiel, plus de 70 000 titres", "https://www.gutenberg.org")
)

private val languages = listOf("fr" to "Français", "en" to "English", "es" to "Español", "" to "Toutes")

private val gutenbergFile = Regex("gutenberg-(\\d+)\\.epub$")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val viewModel = rememberMainViewModel()
    val library by viewModel.books.collectAsState()
    val downloading by viewModel.downloadingIds.collectAsState()
    val colors = MaterialTheme.colorScheme

    var query by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf("fr") }
    var results by remember { mutableStateOf<List<OnlineBook>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadMoreError by remember { mutableStateOf(false) }
    var pageRequest by remember { mutableStateOf<Job?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openSource by remember { mutableStateOf<LibrarySource?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    // Livres Gutenberg déjà présents dans la bibliothèque
    val addedIds = remember(library) {
        library.orEmpty().mapNotNull {
            gutenbergFile.find(it.filePath)?.groupValues?.get(1)?.toLongOrNull()
        }.toSet()
    }

    // Recherche avec délai : on attend que l'utilisateur arrête de taper
    LaunchedEffect(query, language, retry, tab) {
        pageRequest?.cancel()
        pageRequest = null
        loadingMore = false
        loadMoreError = false
        if (tab != 1) return@LaunchedEffect
        loading = true
        error = null
        try {
            if (query.isNotBlank()) delay(450)
            val result = GutendexClient.search(query, language.ifBlank { null }, 1)
            results = result.books
            page = 1
            hasMore = result.hasMore
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            results = emptyList()
            hasMore = false
            error = tr("Impossible de joindre la bibliothèque. Vérifie ta connexion.")
        } finally {
            loading = false
        }
    }

    fun loadNextPage() {
        if (loadingMore) return
        val requestedQuery = query
        val requestedLanguage = language
        fun isCurrentSearch() = tab == 1 && query == requestedQuery && language == requestedLanguage
        loadingMore = true
        loadMoreError = false
        pageRequest = scope.launch {
            try {
                val next = GutendexClient.search(requestedQuery, requestedLanguage.ifBlank { null }, page + 1)
                if (isCurrentSearch()) {
                    results = (results + next.books).distinctBy { it.id }
                    page += 1
                    hasMore = next.hasMore
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (isCurrentSearch()) loadMoreError = true
            } finally {
                if (isCurrentSearch()) loadingMore = false
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = navBarClearance),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = OrynSpace.md, bottom = OrynSpace.xxs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("Découvrir"),
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                GlassIconButton(OrynIcons.Plus, tr("Importer depuis l'appareil"), onClick = onImportClick)
            }
        }

        item { DiscoverTabs(selectedTab = tab, onTabSelected = { tab = it }) }

        if (tab == 2) {
            item { CommunityCatalogSection() }
        }

        if (tab == 0) {
            item(key = "catalog-featured") {
                CatalogFeaturedShelf { openSource = it }
            }
            item {
                CatalogSourceGroup(tr("Récents · accès ouvert et licences libres"), recentSources) { openSource = it }
            }
            item {
                Text(
                    tr("Les romans récents du commerce sont protégés (DRM) : ils ne peuvent pas être ajoutés à l'app."),
                    style = MaterialTheme.typography.bodySmall,
                    color = inkSecondary()
                )
            }
            item {
                CatalogSourceGroup(tr("Classiques · domaine public"), classicSources) { openSource = it }
            }
            item {
                CatalogSourceGroup(tr("Index externes · droits à vérifier"), externalIndexes) { openSource = it }
            }
        }

        if (tab == 1) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(OrynShape.card),
                    color = colors.surface
                ) {
                    Column(Modifier.padding(OrynSpace.md), verticalArrangement = Arrangement.spacedBy(OrynSpace.sm)) {
                        Column(verticalArrangement = Arrangement.spacedBy(OrynSpace.xxs)) {
                            Text(
                                tr("Classiques libres de droits"),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                tr("Project Gutenberg · domaine public"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = inkSecondary()
                            )
                        }
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(OrynShape.control),
                            label = { Text(tr("Titre ou auteur…")) },
                            leadingIcon = { Icon(OrynIcons.Search, null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(OrynIcons.Close, contentDescription = tr("Effacer"))
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.onSurface,
                                focusedLabelColor = colors.onSurface
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(OrynSpace.xxs)) {
                            Text(tr("Langue"), style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                modifier = Modifier.selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(OrynSpace.xs),
                                verticalArrangement = Arrangement.spacedBy(OrynSpace.xxs)
                            ) {
                                languages.forEach { (code, label) ->
                                    FilterChip(
                                        selected = language == code,
                                        onClick = { language = code },
                                        label = { Text(tr(label)) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    if (query.isBlank()) tr("Les plus populaires") else tr("Résultats"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                    modifier = Modifier.padding(top = OrynSpace.xs).semantics { heading() }
                )
            }

            if (loading) {
                item {
                    Text(
                        tr("Chargement…"),
                        color = inkSecondary(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                items(3) { CatalogueSkeletonRow() }
            } else if (error != null) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = OrynSpace.xs),
                        verticalArrangement = Arrangement.spacedBy(OrynSpace.xs)
                    ) {
                        Text(
                            error.orEmpty(),
                            color = colors.onSurface,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(OrynSpace.xs)) {
                            Button(onClick = { retry++ }) { Text(tr("Réessayer")) }
                            OutlinedButton(onClick = {
                                openSource = LibrarySource(
                                    "Project Gutenberg", "",
                                    "https://www.gutenberg.org/ebooks/search/?sort_order=downloads"
                                )
                            }) { Text(tr("Parcourir Gutenberg")) }
                        }
                    }
                }
            } else if (results.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(OrynSpace.xs)) {
                        Text(
                            tr("Aucun livre trouvé."),
                            color = inkSecondary(),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        if (query.isNotBlank()) {
                            OutlinedButton(onClick = { query = "" }) { Text(tr("Effacer la recherche")) }
                        } else if (language.isNotEmpty()) {
                            OutlinedButton(onClick = { language = "" }) { Text(tr("Afficher toutes les langues")) }
                        }
                    }
                }
            } else {
                items(results, key = { it.id }) { book ->
                    OnlineBookRow(
                        book = book,
                        added = book.id in addedIds,
                        downloading = book.id in downloading,
                        onDownload = { viewModel.addOnlineBook(book) }
                    )
                }
                if (hasMore) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(OrynSpace.xs)) {
                            if (loadMoreError) {
                                Text(
                                    tr("Impossible de charger la suite."),
                                    color = inkSecondary(),
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                )
                            }
                            OutlinedButton(
                                onClick = { loadNextPage() },
                                enabled = !loadingMore,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(tr(when {
                                    loadingMore -> "Chargement…"
                                    loadMoreError -> "Réessayer"
                                    else -> "Voir plus"
                                }))
                            }
                        }
                    }
                }
            }
        }
    }

    openSource?.let { source ->
        WebLibraryDialog(title = source.name, startUrl = source.url, onClose = { openSource = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiscoverTabs(selectedTab: Int, onTabSelected: (Int) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(OrynSpace.xs),
        verticalArrangement = Arrangement.spacedBy(OrynSpace.xs)
    ) {
        GlassChip(tr("Catalogues"), selectedTab == 0, { onTabSelected(0) }, Modifier.testTag("oryn-discover-catalog"))
        GlassChip(tr("Rechercher un classique"), selectedTab == 1, { onTabSelected(1) }, Modifier.testTag("oryn-discover-search"))
        GlassChip(tr("Communauté"), selectedTab == 2, { onTabSelected(2) }, Modifier.testTag("oryn-discover-community"))
    }
}

@Composable
private fun OnlineBookRow(
    book: OnlineBook,
    added: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(OrynShape.medium),
        color = colors.surface
    ) {
        Row(
            Modifier.padding(OrynSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OrynSpace.sm)
        ) {
            RemoteCover(
                url = book.coverUrl,
                modifier = Modifier
                    .width(48.dp)
                    .height(68.dp)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrynSpace.xxs)) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    book.author,
                    style = MaterialTheme.typography.bodyMedium,
                    color = inkSecondary(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (book.language.isNotBlank()) {
                    Text(
                        book.language.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = inkSecondary()
                    )
                }
            }
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                when {
                    added -> Icon(
                        OrynIcons.Check,
                        contentDescription = tr("Déjà dans ta bibliothèque"),
                        tint = colors.onSurface
                    )
                    downloading -> {
                        val label = tr("Téléchargement du livre…")
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp).semantics { contentDescription = label },
                            color = colors.onSurface,
                            strokeWidth = 2.dp
                        )
                    }
                    else -> FilledTonalIconButton(
                        onClick = onDownload,
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.surfaceContainerHigh,
                            contentColor = colors.onSurface
                        )
                    ) {
                        Icon(OrynIcons.Download, contentDescription = tr("Ajouter à ma bibliothèque"))
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteCover(url: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val bitmap by produceState<Bitmap?>(initialValue = url?.let { CoverCache.get(it) }, url) {
        if (url != null && value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching { CoverCache.decodeBytes(GutendexClient.fetchBytes(url)) }.getOrNull()
            }?.also { CoverCache.put(url, it) }
        }
    }
    // Keep remote previews faithful to the same neutral, uncropped cover policy as local books.
    Surface(modifier = modifier, shape = RoundedCornerShape(OrynShape.control), color = colors.surfaceContainerLowest) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    OrynIcons.BookOpen,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}


/** Loading placeholder mirrors a book row: cover, title, author and secondary metadata. */
@Composable
private fun CatalogueSkeletonRow() {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().height(92.dp),
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerLow
    ) {
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                modifier = Modifier.width(48.dp).height(68.dp),
                shape = RoundedCornerShape(10.dp),
                color = colors.surfaceContainerHighest
            ) {}
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(0.85f).height(14.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = colors.surfaceContainerHigh
                ) {}
                Surface(
                    modifier = Modifier.fillMaxWidth(0.55f).height(12.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = colors.surfaceContainerHigh
                ) {}
                Surface(
                    modifier = Modifier.fillMaxWidth(0.28f).height(10.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = colors.surfaceContainerHigh
                ) {}
            }
        }
    }
}
