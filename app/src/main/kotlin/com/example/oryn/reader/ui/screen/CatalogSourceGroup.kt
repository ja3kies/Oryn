package com.example.oryn.reader.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.oryn.reader.i18n.Text
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.components.OrynIcons
import com.example.oryn.reader.ui.components.inkSecondary
import com.example.oryn.reader.ui.theme.OrynShape
import com.example.oryn.reader.ui.theme.OrynSpace

@Composable
internal fun CatalogSourceGroup(
    title: String,
    sources: List<LibrarySource>,
    onOpen: (LibrarySource) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = OrynSpace.xs),
        verticalArrangement = Arrangement.spacedBy(OrynSpace.xs)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        Surface(shape = RoundedCornerShape(OrynShape.card), color = colors.surface) {
            Column {
                sources.forEachIndexed { index, source ->
                    if (index > 0) {
                        HorizontalDivider(Modifier.padding(horizontal = OrynSpace.md), color = colors.outlineVariant)
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClickLabel = tr("Ouvrir")) { onOpen(source) }
                            .padding(horizontal = OrynSpace.md, vertical = OrynSpace.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(OrynSpace.sm)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrynSpace.xxs)) {
                            Text(source.name, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                            Text(source.description, style = MaterialTheme.typography.bodySmall, color = inkSecondary())
                        }
                        Icon(OrynIcons.External, contentDescription = null, tint = inkSecondary(), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
