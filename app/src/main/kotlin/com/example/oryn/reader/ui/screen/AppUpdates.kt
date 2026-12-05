package com.example.oryn.reader.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.oryn.reader.BuildConfig
import com.example.oryn.reader.i18n.Lang
import com.example.oryn.reader.i18n.Text
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.i18n.trf
import com.example.oryn.reader.ui.components.OrynIcons
import com.example.oryn.reader.ui.components.systemAnimationsEnabled
import kotlinx.coroutines.CancellationException
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private const val HISTORY = 0

/**
 * Composed only at Home, never during onboarding or over a reader. A verified download alone
 * cannot open this sheet: the package's actual installed build must match the notes.
 */
@Composable
internal fun OrynUpgradeNotice(updates: OrynUpdatesViewModel = viewModel()) {
    val context = LocalContext.current
    var installed by remember { mutableStateOf<PreviewRelease?>(null) }
    var releases by remember { mutableStateOf<List<PreviewRelease>>(emptyList()) }
    var historyOffline by remember { mutableStateOf(true) }
    var route by rememberSaveable { mutableStateOf<Int?>(null) }
    var fromHistory by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(updates) {
        if (!context.isUpgradeNoticeDue() && route == null) return@LaunchedEffect
        releases = context.cachedReleaseHistory()
        val cached = context.cachedUpgradeNotes() ?: releases.firstOrNull { it.build == BuildConfig.CI_RUN }
        if (cached != null) {
            installed = cached
            releases = (listOf(cached) + releases).distinctBy { it.build }.sortedByDescending { it.build }
            if (route == null) route = cached.build
        }
        val published = try {
            updates.fetchPreviews().releases.also { historyOffline = false }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val publicInstalled = published.firstOrNull { it.build == BuildConfig.CI_RUN }
        if (published.isNotEmpty()) releases = (published + listOfNotNull(cached)).distinctBy { it.build }
        if (installed == null && publicInstalled != null) {
            installed = publicInstalled
            if (route == null) route = publicInstalled.build
        }
    }
    val current = installed
    if (current != null && route != null) {
        LaunchedEffect(current.build) { context.markUpgradeNoticeShown() }
        OrynReleaseSheet(
            releases = releases, release = releases.firstOrNull { it.build == route },
            selectedBuild = current.build, history = route == HISTORY, fromHistory = fromHistory,
            historyUnavailable = historyOffline,
            onHistory = { fromHistory = false; route = HISTORY },
            onPick = { fromHistory = true; route = it },
            onDismiss = { route = null }
        )
    }
}

@Composable
internal fun AppUpdates(updates: OrynUpdatesViewModel = viewModel()) {
    val context = LocalContext.current
    val current = trf("Oryn %s · build %s", BuildConfig.VERSION_NAME, BuildConfig.CI_RUN)
    if (!isOrynPreviewInstall()) {
        Text(current, style = MaterialTheme.typography.titleMedium)
        Text(tr("Installez les mises à jour depuis votre source d’installation."))
        return
    }

    val state by updates.state.collectAsState()
    var shownBuild by rememberSaveable { mutableStateOf<Int?>(null) }
    var fromHistory by rememberSaveable { mutableStateOf(false) }
    val releases = state.releases
    val shownRelease = releases.firstOrNull { it.build == shownBuild }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(updates, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) updates.onResume()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(updates) {
        if (state.phase == UpdatePhase.Idle && state.error == null) updates.check()
    }

    fun openHistory() {
        fromHistory = false
        shownBuild = HISTORY
        if (state.catalog == null && !state.isWorking) updates.check()
    }

    fun primary() {
        when {
            state.canInstall -> updates.install(context)
            state.candidate != null -> {
                fromHistory = false
                shownBuild = state.candidate?.build
            }
            else -> updates.check()
        }
    }

    UpdatesOverview(
        current = current,
        state = state,
        onPrimary = ::primary,
        onCancel = updates::cancelDownload,
        onHistory = ::openHistory,
        onCheck = updates::check
    )

    if (shownBuild != null) {
        val candidate = state.candidate?.build == shownBuild
        val action = when {
            !candidate || fromHistory -> null
            state.canInstall -> "Installer via Android"
            state.phase == UpdatePhase.Downloading || state.phase == UpdatePhase.Verifying -> "Annuler le téléchargement"
            else -> "Télécharger"
        }
        OrynReleaseSheet(
            releases = releases,
            release = shownRelease,
            history = shownBuild == HISTORY,
            historyUnavailable = state.error == UpdateError.Network,
            historyLoading = state.phase == UpdatePhase.Checking,
            fromHistory = fromHistory,
            selectedBuild = BuildConfig.CI_RUN,
            onHistory = ::openHistory,
            onPick = { fromHistory = true; shownBuild = it },
            onDismiss = { shownBuild = null },
            primary = action,
            onPrimary = {
                when {
                    state.canInstall -> updates.install(context)
                    state.isWorking -> updates.cancelDownload()
                    else -> updates.download()
                }
            },
            transfer = state.takeIf { candidate && !fromHistory && (it.isWorking || it.canInstall || it.error != null) }
        )
    }
}

@Composable
internal fun UpdatesOverview(
    current: String,
    state: UpdateScreenState,
    onPrimary: () -> Unit,
    onCancel: () -> Unit,
    onHistory: () -> Unit,
    onCheck: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UpdateGlyph(if (state.catalog?.latest == PreviewLookup.Current) OrynIcons.Check else OrynIcons.Download)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(tr("Canal de test"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(current, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            if (!state.isWorking && state.candidate != null) {
                IconButton(onClick = onCheck) { Icon(OrynIcons.Refresh, tr("Vérifier à nouveau")) }
            }
        }
        UpdateStatus(state)
        val primary = when {
            state.canInstall -> "Installer via Android"
            state.phase == UpdatePhase.Downloading || state.phase == UpdatePhase.Verifying -> "Annuler le téléchargement"
            state.candidate != null -> "Voir les nouveautés"
            state.error != null -> "Réessayer"
            else -> "Vérifier les mises à jour"
        }
        Button(
            enabled = state.phase != UpdatePhase.Checking,
            onClick = if (state.isWorking) onCancel else onPrimary,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text(tr(primary)) }
        HorizontalDivider(color = colors.outlineVariant)
        UpdateHistoryLink(onHistory)
    }
}

@Composable
private fun UpdateStatus(state: UpdateScreenState) {
    val colors = MaterialTheme.colorScheme
    val message = state.error?.let {
        tr(when (it) {
            UpdateError.Network -> "Vérification impossible. Vérifiez la connexion et réessayez."
            UpdateError.TransferInterrupted -> "Le téléchargement a été interrompu. Vérifiez la connexion et réessayez."
            UpdateError.UnverifiedDownload -> "Le fichier n’a pas pu être vérifié. Réessayez le téléchargement."
            UpdateError.ClearedFile -> "Le fichier a été effacé. Téléchargez-le à nouveau."
            UpdateError.AllowInstall -> "Autorisez les installations depuis Oryn, puis revenez ici."
            UpdateError.Installer -> "Android n’a pas ouvert l’installateur. Réessayez."
            UpdateError.NotConfirmed -> "Oryn n’a pas été mis à jour. Vous pouvez relancer l’installation."
        })
    } ?: when (state.phase) {
        UpdatePhase.Checking -> tr("Recherche d’une mise à jour…")
        UpdatePhase.Downloading -> trf("Téléchargement · %s %", state.progress)
        UpdatePhase.Verifying -> tr("Vérification du fichier…")
        UpdatePhase.Verified -> tr("Fichier vérifié. Android vous demandera de confirmer l’installation.")
        UpdatePhase.Installer -> tr("Terminez dans l’installateur Android. Rien n’est installé avant votre confirmation.")
        else -> when (val latest = state.catalog?.latest) {
            is PreviewLookup.Available -> {
                val date = state.releases.firstOrNull { it.build == latest.update.build }?.date
                if (date == null) trf("Build %s disponible", latest.update.build)
                else trf("Build %s disponible · %s", latest.update.build, localReleaseDate(date))
            }
            PreviewLookup.Current -> tr("Vous avez la dernière version de test.")
            PreviewLookup.NotPublished -> tr("Aucune version de test n’a encore été publiée.")
            PreviewLookup.Unavailable -> tr("La dernière version est publiée, mais le fichier est indisponible.")
            null -> tr("Vérifiez si une nouvelle version d’Oryn est disponible.")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(
            message,
            modifier = if (state.phase == UpdatePhase.Downloading) Modifier
            else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.error == null) colors.onSurfaceVariant else colors.error
        )
        when (state.phase) {
            UpdatePhase.Checking, UpdatePhase.Verifying -> LinearProgressIndicator(Modifier.fillMaxWidth())
            UpdatePhase.Downloading -> {
                LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth())
                state.candidate?.let {
                    Text(trf("%s / %s Mo", decimalMegabytes(state.downloadedBytes), decimalMegabytes(it.bytes)),
                        style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
            else -> Unit
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrynReleaseSheet(
    releases: List<PreviewRelease>,
    release: PreviewRelease?,
    selectedBuild: Int,
    history: Boolean,
    onHistory: () -> Unit,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    fromHistory: Boolean = false,
    historyLoading: Boolean = false,
    historyUnavailable: Boolean = false,
    primary: String? = null,
    onPrimary: () -> Unit = onDismiss,
    transfer: UpdateScreenState? = null
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val motion = systemAnimationsEnabled(LocalContext.current)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLowest,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        BackHandler(enabled = fromHistory, onBack = onHistory)
        Crossfade(history, animationSpec = tween(if (motion) 150 else 0), label = "oryn-release-page") { showHistory ->
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val title = if (showHistory) tr("Historique des versions")
                else release?.let {
                    if (it.version == null) trf("Nouveautés du build %s", it.build)
                    else trf("Nouveautés d’Oryn %s", it.version)
                } ?: tr("Nouveautés")
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!showHistory && fromHistory) {
                        IconButton(onClick = onHistory) { Icon(OrynIcons.ArrowLeft, tr("Retour")) }
                    }
                    Text(
                        title,
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif)
                    )
                    IconButton(onClick = onDismiss) { Icon(OrynIcons.Close, tr("Fermer")) }
                }

                if (showHistory) {
                    when {
                        historyLoading -> {
                            Text(tr("Recherche d’une mise à jour…"), color = colors.onSurfaceVariant)
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        historyUnavailable && releases.isEmpty() -> Text(
                            tr("Historique indisponible. Réessayez depuis Mises à jour."), color = colors.onSurfaceVariant
                        )
                        releases.isEmpty() -> Text(tr("Aucune version de test n’a encore été publiée."),
                            color = colors.onSurfaceVariant)
                        else -> {
                            if (historyUnavailable) Text(tr("Historique mémorisé sur cet appareil."),
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            else Text(tr("Jusqu’aux 30 dernières versions de test."),
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            ReleaseHistoryRows(releases, selectedBuild, onPick)
                        }
                    }
                } else {
                    if (release != null) ReleaseChapter(release)
                    transfer?.let { UpdateStatus(it) }
                    if (!fromHistory) {
                        Button(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            onClick = onPrimary
                        ) { Text(tr(primary ?: "Terminé")) }
                        UpdateHistoryLink(onHistory)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReleaseChapter(release: PreviewRelease) {
    val colors = MaterialTheme.colorScheme
    val changes = release.changes(Lang.isEnglish)
    val metadata = listOfNotNull(
        release.version?.let { trf("Build %s", release.build) }, release.date?.let(::localReleaseDate)
    )
    if (metadata.isNotEmpty()) Text(metadata.joinToString(" · "), style = MaterialTheme.typography.labelLarge,
        color = colors.onSurfaceVariant)
    if (changes.isEmpty()) {
        Text(tr("Aucune note n’a été publiée pour cette version."), style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant)
    }
    changes.forEach { change ->
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            UpdateGlyph(when (change.kind) {
                ReleaseChangeKind.Reading -> OrynIcons.BookOpen
                ReleaseChangeKind.Library -> OrynIcons.Library
                ReleaseChangeKind.Reliability -> OrynIcons.Check
                ReleaseChangeKind.General -> OrynIcons.Sparkle
            })
            Column(Modifier.weight(1f).padding(top = 1.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                MaterialText(change.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                change.description?.let {
                    MaterialText(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun UpdateGlyph(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Surface(Modifier.size(42.dp), shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp),
                tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun UpdateHistoryLink(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(OrynIcons.Clock, contentDescription = null, modifier = Modifier.size(19.dp))
        Text(tr("Historique des versions"), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        Icon(OrynIcons.Chevron, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ReleaseHistoryRows(releases: List<PreviewRelease>, selectedBuild: Int, onPick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        releases.forEachIndexed { index, release ->
            if (index > 0) HorizontalDivider(color = colors.outlineVariant)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    .clickable(role = Role.Button, onClick = { onPick(release.build) })
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        release.version?.let { trf("Oryn %s · build %s", it, release.build) } ?: trf("Build %s", release.build),
                        style = MaterialTheme.typography.titleSmall
                    )
                    release.date?.let {
                        Text(localReleaseDate(it), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                if (release.build == selectedBuild) Text(tr("Installé"), style = MaterialTheme.typography.labelMedium)
                Icon(OrynIcons.Chevron, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun localReleaseDate(iso: String): String = runCatching {
    val utc = TimeZone.getTimeZone("UTC")
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false; timeZone = utc }
    val date = checkNotNull(parser.parse(iso))
    DateFormat.getDateInstance(DateFormat.MEDIUM, Lang.locale).apply { timeZone = utc }.format(date)
}.getOrDefault(iso)

private fun decimalMegabytes(bytes: Long): String = NumberFormat.getNumberInstance(Lang.locale).apply {
    minimumFractionDigits = 1
    maximumFractionDigits = 1
}.format(bytes / 1_000_000.0)
