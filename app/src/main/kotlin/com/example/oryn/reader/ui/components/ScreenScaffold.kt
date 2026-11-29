package com.example.oryn.reader.ui.components

import com.example.oryn.reader.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.example.oryn.reader.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Reserve the whole floating bar plus its top fade and system-gesture clearance.
val navBarClearance: Dp = FloatingNavBarHeight + 48.dp

/** Écran vide : carte de verre, icône arrondie et bouton d'action. */
@Composable
fun LibraryEmptyState(
    title: String,
    subtitle: String,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
    showFennec: Boolean = false,
    onDiscoverClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .solidSurface(RoundedCornerShape(32.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                if (showFennec) androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.example.oryn.reader.R.drawable.oryn_pixel_fennec),
                    contentDescription = null, modifier = Modifier.size(54.dp)
                ) else Icon(OrynIcons.BookOpen, null, tint = colors.primary, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = inkSecondary(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val stretch = animateFloatAsState(if (pressed) 1.12f else 1f, label = "importIcon")
            Button(
                onClick = onImportClick,
                interactionSource = interaction,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(
                    OrynIcons.Plus, null,
                    modifier = Modifier.size(20.dp).graphicsLayer {
                        scaleX = stretch.value
                        scaleY = 1f / stretch.value
                    }
                )
                Spacer(Modifier.size(8.dp))
                Text(tr("Importer un livre"), style = MaterialTheme.typography.labelLarge)
            }
            if (onDiscoverClick != null) {
                TextButton(onClick = onDiscoverClick, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Catalogues en ligne"))
                }
            }
        }
    }
}
