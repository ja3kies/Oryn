package com.example.oryn.reader.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.oryn.reader.WebImportPhase
import com.example.oryn.reader.data.local.entity.BookEntity
import com.example.oryn.reader.data.remote.CatalogEdition
import com.example.oryn.reader.data.remote.CatalogProvider
import com.example.oryn.reader.data.remote.CatalogSearchSession
import com.example.oryn.reader.data.remote.CatalogSourceReply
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
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import java.util.Locale

private val searchLanguages = listOf("" to "Toutes", "fr" to "Français", "en" to "English", "es" to "Español")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FederatedCatalogueScreen(
    modifier: Modifier,
    header: @Composable () -> Unit,
    onSite: (LibrarySource) -> Unit,
    onReadBook: (Long) -> Unit,
    searchSource: suspend (CatalogProvider, String, String?) -> CatalogSourceReply = FederatedCatalog::searchSource
) {
    val focus = LocalFocusManager.current
    val viewModel = rememberMainViewModel()
    val books by viewModel.books.collectAsState()
    val phases by viewModel.webImportPhases.collectAsState()
    val booksByFile = remember(books) { books.orEmpty().associateBy { it.filePath.substringAfterLast('/') } }

    var draft by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var draftLanguage by rememberSaveable { mutableStateOf("") }
    var submittedLanguage by rememberSaveable { mutableStateOf("") }
    var request by rememberSaveable { mutableIntStateOf(0) }
    val providers = remember { FederatedCatalog.providers }
    var session by remember(submitted, submittedLanguage, request) {
        mutableStateOf(CatalogSearchSession(submitted, providers))
    }
    var attempts by remember(submitted, submittedLanguage, request) { mutableStateOf(emptyMap<CatalogProvider, Int>()) }
    var sourcesExpanded by remember(submitted, submittedLanguage, request) { mutableStateOf(false) }
    val searching = submitted.isNotBlank() && session.isSearching

    val canSubmit = draft.trim().length >= 2 &&
        (!searching || draft.trim() != submitted || draftLanguage != submittedLanguage)

    fun submit() {
        if (!canSubmit) return
        focus.clearFocus()
        submitted = draft.trim()
        submittedLanguage = draftLanguage
        request++
    }

    val activeQuery = submitted
    val activeLanguage = submittedLanguage.ifBlank { null }
    if (activeQuery.isNotBlank()) providers.forEach { provider ->
        key(provider) {
            LaunchedEffect(activeQuery, activeLanguage, request, attempts[provider]) {
                val reply = try {
                    searchSource(provider, activeQuery, activeLanguage)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    CatalogSourceReply.Failed
                }
                coroutineContext.ensureActive()
                session = session.withReply(provider, reply)
            }
        }
    }

    LazyColumn(
        modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp).testTag("oryn-catalog-list"),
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
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(OrynSpace.xs),
                        verticalArrangement = Arrangement.spacedBy(OrynSpace.xs)
                    ) {
                        CatalogLanguageMenu(draftLanguage) { draftLanguage = it }
                        Button(
                            onClick = ::submit, enabled = canSubmit,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("oryn-catalog-submit"),
                            contentPadding = PaddingValues(horizontal = OrynSpace.md, vertical = OrynSpace.xs)
                        ) {
                            Text(tr("Rechercher"))
                        }
                    }
                    Text(tr("La recherche est envoyée aux catalogues compatibles."), color = inkSecondary(),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (submitted.isNotBlank()) {
            item(key = "catalog-results-heading") {
                Column(verticalArrangement = Arrangement.spacedBy(OrynSpace.xxs)) {
                    Text(trf("Résultats pour « %s »", submitted), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                    if (submittedLanguage.isNotEmpty()) {
                        Text(trf("Langue : %s", catalogLanguageLabel(submittedLanguage)),
                            style = MaterialTheme.typography.bodySmall, color = inkSecondary())
                    }
                }
            }
            item(key = "catalog-source-status") {
                CatalogSourceStatus(
                    session.replies,
                    expanded = sourcesExpanded,
                    onExpand = { sourcesExpanded = !sourcesExpanded },
                    onRetry = { provider ->
                        val retry = session.retry(provider)
                        if (retry !== session) {
                            session = retry
                            attempts = attempts + (provider to ((attempts[provider] ?: 0) + 1))
                        }
                    }
                )
            }
            if (session.groups.isEmpty() && !searching) item(key = "catalog-empty") {
                val message = when {
                    session.replies.values.all { it == CatalogSourceReply.Failed } ->
                        "Impossible de joindre les catalogues."
                    session.hasFailures -> "Aucun résultat dans les sources qui ont répondu."
                    else -> "Aucun livre trouvé."
                }
                SearchStatus(tr(message))
            }
            items(session.groups, key = { it.key }) { work ->
                CatalogWorkCard(work, booksByFile, phases,
                    onDownload = { url, format -> viewModel.addCatalogueBook(url, format) },
                    onSite = onSite, onReadBook = onReadBook)
            }
        }
    }
}

private fun catalogLanguageLabel(language: String): String =
    searchLanguages.first { it.first == language }.second

@Composable
private fun CatalogLanguageMenu(language: String, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag("oryn-catalog-language"),
            contentPadding = PaddingValues(horizontal = OrynSpace.sm, vertical = OrynSpace.xs)
        ) {
            Text(trf("Langue : %s", tr(catalogLanguageLabel(language))))
            Icon(OrynIcons.Chevron, null,
                modifier = Modifier.padding(start = OrynSpace.xxs).size(16.dp).rotate(90f))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            searchLanguages.forEach { (code, label) ->
                DropdownMenuItem(
                    text = { Text(tr(label)) },
                    onClick = { onChange(code); expanded = false },
                    modifier = Modifier.testTag("oryn-catalog-language-$code").semantics {
                        selected = language == code
                    },
                    trailingIcon = if (language == code) ({ Icon(OrynIcons.Check, null) }) else null
                )
            }
        }
    }
}

@Composable
private fun CatalogSourceStatus(
    replies: Map<CatalogProvider, CatalogSourceReply>,
    expanded: Boolean,
    onExpand: () -> Unit,
    onRetry: (CatalogProvider) -> Unit
) {
    val finished = replies.values.count { it != CatalogSourceReply.Searching }
    val failures = replies.values.count { it == CatalogSourceReply.Failed }
    val summary = if (failures == 0) trf("Catalogues : %s/%s terminés", finished, replies.size)
        else trf("Catalogues : %s/%s terminés · Échecs : %s", finished, replies.size, failures)
    val disclosureState = tr(if (expanded) "Détails affichés" else "Détails masqués")
    Column {
        Surface(
            onClick = onExpand,
            shape = RoundedCornerShape(OrynShape.control),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("oryn-catalog-sources")
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    stateDescription = disclosureState
                }
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = OrynSpace.sm, vertical = OrynSpace.xs),
                horizontalArrangement = Arrangement.spacedBy(OrynSpace.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(summary, Modifier.weight(1f), color = inkSecondary(), style = MaterialTheme.typography.bodyMedium)
                Icon(OrynIcons.Chevron, null, modifier = Modifier.size(20.dp).rotate(if (expanded) 90f else 0f))
            }
        }
        if (expanded) replies.forEach { (provider, reply) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = OrynSpace.sm),
                horizontalArrangement = Arrangement.spacedBy(OrynSpace.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(provider.displayName, style = MaterialTheme.typography.labelLarge)
                    val status = when (reply) {
                        CatalogSourceReply.Searching -> tr("Recherche en cours")
                        CatalogSourceReply.Failed -> tr("Indisponible")
                        is CatalogSourceReply.Found -> if (reply.editions.isEmpty()) tr("Aucun résultat")
                            else if (reply.editions.size == 1) tr("1 édition trouvée")
                            else trf("%s éditions trouvées", reply.editions.size)
                    }
                    Text(status, style = MaterialTheme.typography.bodySmall, color = inkSecondary())
                }
                if (reply == CatalogSourceReply.Failed) {
                    IconButton(onClick = { onRetry(provider) },
                        modifier = Modifier.testTag("oryn-catalog-retry-${provider.name}")) {
                        Icon(OrynIcons.Refresh, trf("Relancer la recherche dans %s", provider.displayName))
                    }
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
            val first = work.editions.firstOrNull()
            val firstDownload = work.editions.firstOrNull { edition ->
                val url = edition.downloadUrl
                val format = edition.format
                url != null && format != null && catalogueImportName(url, format) != null
            }
            // Do not hide a new verified import or move the original action when a source joins.
            val preview = listOfNotNull(first, firstDownload).distinctBy { it.key }
            val extra = work.editions.filterNot { edition -> preview.any { it.key == edition.key } }
            val visible = if (expanded) preview + extra else preview
            visible.forEachIndexed { index, edition ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val url = edition.downloadUrl
                val format = edition.format
                val saved = if (url != null && format != null) {
                    catalogueImportName(url, format)?.let(booksByFile::get)
                } else null
                CatalogEditionRow(edition, saved, url?.let(phases::get), onDownload, onSite, onReadBook)
            }
            if (extra.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(when {
                        expanded -> tr("Masquer les autres éditions")
                        extra.size == 1 -> tr("Voir l’autre édition")
                        else -> trf("Voir les %s autres éditions", extra.size)
                    })
                }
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
