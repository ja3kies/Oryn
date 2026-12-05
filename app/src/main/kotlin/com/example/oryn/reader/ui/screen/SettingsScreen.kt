package com.example.oryn.reader.ui.screen

import com.example.oryn.reader.i18n.AppLanguage
import com.example.oryn.reader.i18n.Lang
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.components.OrynIcons
import com.example.oryn.reader.ui.components.inkSecondary
import androidx.compose.ui.graphics.Color
import com.example.oryn.reader.ui.components.solidSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import com.example.oryn.reader.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.oryn.reader.data.local.preferences.ReaderPreferencesRepository
import com.example.oryn.reader.data.local.preferences.ReaderSettings
import com.example.oryn.reader.ui.components.CloverAccentOption
import com.example.oryn.reader.ui.components.navBarClearance
import com.example.oryn.reader.ui.theme.AppAccentTheme
import com.example.oryn.reader.ui.theme.accent
import com.example.oryn.reader.ui.theme.onAccent
import com.example.oryn.reader.ui.theme.AppThemeMode
import kotlinx.coroutines.launch

private enum class SettingsSection { ROOT, APPEARANCE, LANGUAGE, READING, UPDATES, ABOUT }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    currentAccent: AppAccentTheme,
    onAccentChange: (AppAccentTheme) -> Unit,
    onReplayOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val readerPrefs = remember { ReaderPreferencesRepository(context) }
    val readerSettings by readerPrefs.readerSettingsFlow.collectAsState(initial = ReaderSettings())
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    var section by rememberSaveable { mutableStateOf(SettingsSection.ROOT) }
    BackHandler(section != SettingsSection.ROOT) { section = SettingsSection.ROOT }

    Column(
        modifier = modifier
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = navBarClearance),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = tr(when (section) {
                SettingsSection.ROOT -> "Réglages"
                SettingsSection.APPEARANCE -> "Apparence"
                SettingsSection.LANGUAGE -> "Langue"
                SettingsSection.READING -> "Lecture"
                SettingsSection.UPDATES -> "Mises à jour"
                SettingsSection.ABOUT -> "Découvrir Oryn"
            }),
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
            modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp)
        )

        if (section != SettingsSection.ROOT) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button, onClickLabel = tr("Retour")) { section = SettingsSection.ROOT }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(OrynIcons.ArrowLeft, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(tr("Retour"), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (section == SettingsSection.ROOT) {
            SettingsNavigationRow("Apparence", OrynIcons.Palette) { section = SettingsSection.APPEARANCE }
            SettingsNavigationRow("Langue", OrynIcons.Globe) { section = SettingsSection.LANGUAGE }
            SettingsNavigationRow("Lecture", OrynIcons.BookOpen) { section = SettingsSection.READING }
            if (com.example.oryn.reader.BuildConfig.DEBUG) {
                SettingsNavigationRow("Mises à jour", OrynIcons.Download) { section = SettingsSection.UPDATES }
            }
            SettingsNavigationRow("Découvrir Oryn", OrynIcons.Info) { section = SettingsSection.ABOUT }
        }
        if (section == SettingsSection.APPEARANCE) {
        // Thème : trois cartes-icônes
        SettingsCard(title = tr("Thème de l'application"), icon = OrynIcons.Palette) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 260.dp || LocalDensity.current.fontScale >= 1.5f) 1 else 3
            FlowRow(Modifier.fillMaxWidth().selectableGroup(),
                maxItemsInEachRow = columns,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    val icon = when (mode) {
                        AppThemeMode.SYSTEM -> OrynIcons.AutoTheme
                        AppThemeMode.LIGHT -> OrynIcons.Sun
                        AppThemeMode.DARK -> OrynIcons.Moon
                    }
                    ThemeModeChoice(
                        icon = icon,
                        label = mode.label,
                        selected = themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        }
        // Keep a minimum usable choice width, including large font scales.
        SettingsCard(title = tr("Couleur d'accentuation"), icon = OrynIcons.Palette) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth < 260.dp || LocalDensity.current.fontScale >= 1.3f) 3 else 5
                FlowRow(Modifier.fillMaxWidth().selectableGroup(),
                    maxItemsInEachRow = columns,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppAccentTheme.choices.forEach { accent ->
                        CloverAccentOption(
                            accent = accent,
                            selected = currentAccent.visibleChoice == accent,
                            dark = dark,
                            onClick = { onAccentChange(accent) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        }
        if (section == SettingsSection.LANGUAGE) {
        // Langue : suit le système, ou force le français / l'anglais
        SettingsCard(title = "Langue", icon = OrynIcons.Globe) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 260.dp || LocalDensity.current.fontScale >= 1.5f) 1 else 3
            FlowRow(Modifier.fillMaxWidth().selectableGroup(),
                maxItemsInEachRow = columns,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { language ->
                    LanguageChoice(
                        badge = when (language) {
                            AppLanguage.SYSTEM -> "Auto"
                            AppLanguage.FRENCH -> "FR"
                            AppLanguage.ENGLISH -> "EN"
                        },
                        label = when (language) {
                            AppLanguage.SYSTEM -> "Système"
                            AppLanguage.FRENCH -> "Français"
                            AppLanguage.ENGLISH -> "English"
                        },
                        selected = Lang.mode == language,
                        onClick = { Lang.set(context, language) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        }
        }
        if (section == SettingsSection.READING) {
        // Lecture : barre d'état
        SettingsCard(title = tr("Lecture"), icon = OrynIcons.BookOpen) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(OrynIcons.EyeOff, null, tint = colors.onSurface, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Masquer la barre d'état"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface
                    )
                    Text(
                        tr("Pendant la lecture, pour un affichage plein écran."),
                        style = MaterialTheme.typography.bodySmall,
                        color = inkSecondary()
                    )
                }
                Switch(
                    checked = readerSettings.hideStatusBar,
                    onCheckedChange = { hidden ->
                        scope.launch { readerPrefs.updateSettings { it.copy(hideStatusBar = hidden) } }
                    }
                )
            }
        }

        }
        if (section == SettingsSection.UPDATES) AppUpdates()
        if (section == SettingsSection.ABOUT) {
        SettingsCard(title = tr("Découvrir Oryn"), icon = OrynIcons.Info) {
            TextButton(onClick = onReplayOnboarding, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Revoir la présentation"), style = MaterialTheme.typography.labelLarge)
            }
        }
        }
    }
}

@Composable
private fun SettingsNavigationRow(title: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClickLabel = tr(title), onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerHigh
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(22.dp))
            Text(tr(title), style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface, modifier = Modifier.weight(1f))
            Icon(OrynIcons.Chevron, contentDescription = null,
                tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().solidSurface(RoundedCornerShape(30.dp)),
        shape = RoundedCornerShape(30.dp),
        color = Color.Transparent
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.labelSmall,
                    color = inkSecondary()
                )
            }
            content()
        }
    }
}

@Composable
private fun ThemeModeChoice(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) colors.accent else colors.onSurface.copy(alpha = 0.06f))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 76.dp)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) colors.onAccent else colors.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.onAccent else colors.onSurface
        )
    }
}

@Composable
private fun LanguageChoice(
    badge: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) colors.accent else colors.onSurface.copy(alpha = 0.06f))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 76.dp)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            badge,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) colors.onAccent else colors.onSurface
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.onAccent else colors.onSurface
        )
    }
}
