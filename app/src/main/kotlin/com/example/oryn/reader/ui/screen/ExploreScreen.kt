package com.example.oryn.reader.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.oryn.reader.i18n.Text
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.components.GlassChip
import com.example.oryn.reader.ui.components.GlassIconButton
import com.example.oryn.reader.ui.components.OrynIcons
import com.example.oryn.reader.ui.components.inkSecondary
import com.example.oryn.reader.ui.components.navBarClearance
import com.example.oryn.reader.ui.theme.OrynSpace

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
    onReadBook: (Long) -> Unit = {}
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openSource by remember { mutableStateOf<LibrarySource?>(null) }

    val searchState = rememberSaveableStateHolder()
    if (tab == 1) {
        searchState.SaveableStateProvider("federated-catalogue") {
            FederatedCatalogueScreen(
                modifier = modifier,
                header = { DiscoverHeader(tab, { tab = it }, onImportClick) },
                onSite = { edition -> openSource = edition },
                onReadBook = onReadBook
            )
        }
    } else {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = navBarClearance),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { DiscoverHeader(tab, { tab = it }, onImportClick) }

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

        }
    }

    openSource?.let { source ->
        WebLibraryDialog(title = source.name, startUrl = source.url, onReadBook = onReadBook,
            onClose = { openSource = null })
    }
}

@Composable
private fun DiscoverHeader(tab: Int, onTabSelected: (Int) -> Unit, onImportClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = OrynSpace.md, bottom = OrynSpace.xxs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr("Découvrir"), style = MaterialTheme.typography.headlineLarge, color = colors.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() })
            GlassIconButton(OrynIcons.Plus, tr("Importer depuis l'appareil"), onClick = onImportClick)
        }
        DiscoverTabs(tab, onTabSelected)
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
        GlassChip(tr("Rechercher un livre"), selectedTab == 1, { onTabSelected(1) }, Modifier.testTag("oryn-discover-search"))
        GlassChip(tr("Communauté"), selectedTab == 2, { onTabSelected(2) }, Modifier.testTag("oryn-discover-community"))
    }
}
