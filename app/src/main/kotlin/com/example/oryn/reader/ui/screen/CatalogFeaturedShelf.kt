package com.example.oryn.reader.ui.screen

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.oryn.reader.R
import com.example.oryn.reader.i18n.Text
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.components.OrynIcons
import com.example.oryn.reader.ui.components.inkSecondary
import com.example.oryn.reader.ui.theme.OrynShape
import com.example.oryn.reader.ui.theme.OrynSpace
import kotlinx.coroutines.launch

private data class FeaturedBook(
    val title: String,
    val author: String,
    val language: String,
    val source: String,
    val url: String,
    @DrawableRes val cover: Int
)

private val selections = listOf(
    FeaturedBook(
        "Le Tour du monde en quatre-vingts jours", "Jules Verne", "En français",
        "Project Gutenberg", "https://www.gutenberg.org/ebooks/46541", R.drawable.catalog_verne
    ),
    FeaturedBook(
        "Alice’s Adventures in Wonderland", "Lewis Carroll", "En anglais",
        "Standard Ebooks", "https://standardebooks.org/ebooks/lewis-carroll/alices-adventures-in-wonderland",
        R.drawable.catalog_alice
    ),
    FeaturedBook(
        "Little Women", "Louisa May Alcott", "En anglais",
        "Standard Ebooks", "https://standardebooks.org/ebooks/louisa-may-alcott/little-women",
        R.drawable.catalog_women
    )
)

private object FeaturedPageSize : PageSize {
    override fun Density.calculateMainAxisPageSize(availableSpace: Int, pageSpacing: Int): Int =
        minOf(availableSpace, 336.dp.roundToPx())
}

/** Local covers make the shelf browseable before any external page is opened. */
@Composable
internal fun CatalogFeaturedShelf(onOpen: (LibrarySource) -> Unit) {
    val state = rememberPagerState(pageCount = { selections.size })
    val scope = rememberCoroutineScope()
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val colors = MaterialTheme.colorScheme

    val arrowColors = IconButtonDefaults.iconButtonColors(
        contentColor = colors.onBackground,
        disabledContentColor = colors.onBackground.copy(alpha = 0.38f)
    )

    Column(Modifier.fillMaxWidth().padding(top = OrynSpace.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("À découvrir"),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                color = colors.onBackground
            )
            IconButton(
                colors = arrowColors,
                enabled = state.currentPage > 0 && !state.isScrollInProgress,
                onClick = { scope.launch { state.scrollToPage((state.currentPage - 1).coerceAtLeast(0)) } }
            ) {
                Icon(
                    OrynIcons.Chevron, tr("Livre précédent"),
                    modifier = Modifier.size(20.dp).scale(-forward, 1f)
                )
            }
            Text(
                "${state.currentPage + 1} / ${selections.size}",
                style = MaterialTheme.typography.labelSmall,
                color = inkSecondary()
            )
            IconButton(
                colors = arrowColors,
                enabled = state.currentPage < selections.lastIndex && !state.isScrollInProgress,
                onClick = { scope.launch { state.scrollToPage((state.currentPage + 1).coerceAtMost(selections.lastIndex)) } }
            ) {
                Icon(
                    OrynIcons.Chevron, tr("Livre suivant"),
                    modifier = Modifier.size(20.dp).scale(forward, 1f)
                )
            }
        }
        HorizontalPager(
            state = state,
            modifier = Modifier.fillMaxWidth().testTag("catalog-featured-shelf"),
            contentPadding = PaddingValues(end = OrynSpace.xxl),
            pageSpacing = OrynSpace.sm,
            pageSize = FeaturedPageSize,
            key = { selections[it].url }
        ) { index ->
            val book = selections[index]
            Surface(
                onClick = { onOpen(LibrarySource(book.title, book.source, book.url)) },
                modifier = Modifier.fillMaxWidth().testTag("catalog-featured-book-$index"),
                shape = RoundedCornerShape(OrynShape.medium),
                color = colors.surface
            ) {
                Row(
                    Modifier.padding(OrynSpace.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OrynSpace.sm)
                ) {
                    Image(
                        painterResource(book.cover),
                        contentDescription = null,
                        modifier = Modifier.size(width = 64.dp, height = 96.dp)
                            .clip(RoundedCornerShape(OrynSpace.xxs))
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrynSpace.xxs)) {
                        Text(book.title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                        Text(book.author, style = MaterialTheme.typography.bodySmall, color = inkSecondary())
                        Text(tr(book.language), style = MaterialTheme.typography.labelSmall, color = inkSecondary())
                    }
                    Icon(OrynIcons.External, null, tint = inkSecondary(), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
