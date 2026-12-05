package com.example.oryn.reader.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.oryn.reader.WebImportPhase
import com.example.oryn.reader.data.local.entity.BookEntity
import com.example.oryn.reader.data.remote.CatalogEdition
import com.example.oryn.reader.data.remote.CatalogSearchResult
import com.example.oryn.reader.data.remote.CatalogWork
import com.example.oryn.reader.data.remote.FederatedCatalog
import com.example.oryn.reader.data.remote.catalogueImportName
import com.example.oryn.reader.i18n.Lang
import com.example.oryn.reader.i18n.Text
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.i18n.trf
import com.example.oryn.reader.rememberMainViewModel
import com.example.oryn.reader.ui.components.OrynIcons
import com.example.oryn.reader.ui.components.inkSecondary
import com.example.oryn.reader.ui.components.navBarClearance
import com.example.oryn.reader.ui.theme.OrynShape
import com.example.oryn.reader.ui.theme.OrynSpace
import kotlinx.coroutines.CancellationException
import java.util.Locale

private val searchLanguages = listOf("" to "Toutes", "fr" to "Français", "en" to "English", "es" to "Español")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FederatedCatalogueScreen(
    modifier: Modifier,
    header: @Composable () -> Unit,
    onSite: (LibrarySource) -> Unit,
    onReadBook: (Long) -> Unit,
    searchCatalogues: suspend (String, String?) -> CatalogSearchResult = FederatedCatalog::search
) {
    val focus = LocalFocusManager.current
    val viewModel = rememberMainViewModel()
    val books by viewModel.books.collectAsState()
    val phases by viewModel.webImportPhases.collectAsState()
    val booksByFile = remember(books) { books.orEmpty().associateBy { it.filePath.substringAfterLast('/') } }

    var draft by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf("") }
    var request by rememberSaveable { mutableIntStateOf(0) }
    var result by remember(submitted, language, request) { mutableStateOf<CatalogSearchResult?>(null) }
    var failed by remember(submitted, language, request) { mutableStateOf(false) }
    val searching = submitted.isNotBlank() && result == null && !failed

    fun submit() {
        val query = draft.trim()
        if (query.length < 2 || searching && query == submitted) return
        focus.clearFocus()
        submitted = query
        request++
    }
    LaunchedEffect(submitted, language, request) {
        if (submitted.isBlank()) return@LaunchedEffect
        try {
            result = searchCatalogues(submitted, language.ifBlank { null })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }

    LazyColumn(
        modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = navBarClearance),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { header() }
        item {
            Surface(shape = RoundedCornerShape(OrynShape.card), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(OrynSpace.md), verticalArrangement = Arrangement.spacedBy(OrynSpace.sm)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(160) },
                        modifier = Modifier.fillMaxWidth().testTag("oryn-catalog-query"),
                        singleLine = true,
                        shape = RoundedCornerShape(OrynShape.control),
                        label = { Text(tr("Titre ou auteur…")) },
                        leadingIcon = { Icon(OrynIcons.Search, null) },
                        trailingIcon = {
                            if (draft.isNotEmpty()) IconButton(onClick = { draft = ""; submitted = "" }) {
                                Icon(OrynIcons.Close, tr("Effacer"))
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() })
                    )
                    Button(onClick = ::submit, enabled = draft.trim().length >= 2 && (!searching || draft.trim() != submitted),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(tr("Rechercher"))
                    }
                    Text(tr("Langue"), style = MaterialTheme.typography.labelLarge)
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(OrynSpace.xs)) {
                        searchLanguages.forEach { (code, label) ->
                            FilterChip(selected = code == language, onClick = { language = code },
                                label = { Text(tr(label)) }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                    Text(tr("La recherche est envoyée aux catalogues compatibles."), color = inkSecondary(),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        val found = result
        when {
            searching -> item { SearchStatus(tr("Recherche dans les catalogues…")) }
            failed -> item {
                SearchStatus(tr("Impossible de joindre les catalogues."))
                OutlinedButton(onClick = { request++ }) { Text(tr("Réessayer")) }
            }
            found != null -> {
                item {
                    Text(trf("Résultats pour « %s »", submitted), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                }
                if (found.failedSources.isNotEmpty()) item {
                    val names = found.failedSources.joinToString { it.displayName }
                    SearchStatus(trf("Sources indisponibles : %s", names))
                    OutlinedButton(onClick = { request++ }) { Text(tr("Réessayer")) }
                }
                if (found.groups.isEmpty()) item {
                    SearchStatus(tr(if (found.failedSources.isEmpty()) "Aucun livre trouvé."
                        else "Aucun résultat dans les sources qui ont répondu."))
                }
                items(found.groups, key = { it.key }) { work ->
                    CatalogWorkCard(work, booksByFile, phases,
                        onDownload = { url, format -> viewModel.addCatalogueBook(url, format) },
                        onSite = onSite, onReadBook = onReadBook)
                }
            }
        }
    }
}

@Composable
private fun SearchStatus(text: String) {
    Text(text, color = inkSecondary(), style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
internal fun CatalogWorkCard(
    work: CatalogWork,
    booksByFile: Map<String, BookEntity>,
    phases: Map<String, WebImportPhase>,
    onDownload: (String, String) -> Unit,
    onSite: (LibrarySource) -> Unit,
    onReadBook: (Long) -> Unit
) {
    var expanded by rememberSaveable(work.key) { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(OrynShape.card), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(OrynSpace.md), verticalArrangement = Arrangement.spacedBy(OrynSpace.sm)) {
            Column(verticalArrangement = Arrangement.spacedBy(OrynSpace.xxs)) {
                Text(work.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                if (work.author.isNotBlank()) Text(work.author, color = inkSecondary(), style = MaterialTheme.typography.bodySmall)
            }
            if (work.editions.size > 1) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (expanded) tr("Masquer les éditions") else trf("Voir les %s éditions", work.editions.size))
                }
            }
            if (expanded || work.editions.size == 1) work.editions.forEachIndexed { index, edition ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val url = edition.downloadUrl
                val format = edition.format
                val saved = if (url != null && format != null) {
                    catalogueImportName(url, format)?.let(booksByFile::get)
                } else null
                CatalogEditionRow(edition, saved, url?.let(phases::get), onDownload, onSite, onReadBook)
            }
        }
    }
}

@Composable
private fun CatalogEditionRow(
    edition: CatalogEdition,
    saved: BookEntity?,
    phase: WebImportPhase?,
    onDownload: (String, String) -> Unit,
    onSite: (LibrarySource) -> Unit,
    onReadBook: (Long) -> Unit
) {
    val info = listOfNotNull(edition.provider.displayName, edition.editionLabel,
        edition.language?.let { code ->
            Locale.forLanguageTag(code).getDisplayLanguage(Lang.locale).ifBlank { code }
        }, edition.format).filter(String::isNotBlank).distinct()
    Text(info.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = inkSecondary())
    val url = edition.downloadUrl
    val format = edition.format
    when {
        saved != null -> OutlinedButton(onClick = { onReadBook(saved.id) },
            modifier = Modifier.testTag("oryn-catalog-read-${edition.key}")) { Text(tr("Lire")) }
        phase?.inProgress == true -> SearchStatus(
            tr(if (phase == WebImportPhase.IMPORTING) "Vérification et ajout à la bibliothèque…" else "Téléchargement du livre…")
        )
        url != null && format != null && catalogueImportName(url, format) != null -> {
            if (phase == WebImportPhase.FAILED) SearchStatus(tr("Échec du téléchargement. Tu peux réessayer."))
            Button(onClick = { onDownload(url, format) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("oryn-catalog-download-${edition.key}")) {
                Text(tr(if (phase == WebImportPhase.FAILED) "Réessayer" else "Télécharger et ajouter"))
            }
        }
        else -> {
            Text(tr("Pas de fichier à ajouter directement."), style = MaterialTheme.typography.bodySmall, color = inkSecondary())
            OutlinedButton(onClick = {
                onSite(LibrarySource(edition.provider.displayName, "", edition.detailUrl))
            }, modifier = Modifier.heightIn(min = 48.dp).testTag("oryn-catalog-site-${edition.key}")) {
                Text(tr("Ouvrir la fiche"))
            }
        }
    }
}
