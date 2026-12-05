package com.example.oryn.reader.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.i18n.trf
import com.example.oryn.reader.ui.screen.OrynReleaseSheet
import com.example.oryn.reader.ui.screen.PreviewCatalog
import com.example.oryn.reader.ui.screen.PreviewLookup
import com.example.oryn.reader.ui.screen.PreviewRelease
import com.example.oryn.reader.ui.screen.PreviewUpdate
import com.example.oryn.reader.ui.screen.ReleaseChange
import com.example.oryn.reader.ui.screen.ReleaseChangeKind
import com.example.oryn.reader.ui.screen.UpdateError
import com.example.oryn.reader.ui.screen.UpdatePhase
import com.example.oryn.reader.ui.screen.UpdateScreenState
import com.example.oryn.reader.ui.screen.UpdatesOverview
import com.example.oryn.reader.ui.screen.previewCatalog
import com.example.oryn.reader.ui.theme.OrynTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class OrynUpdateFlowUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun availabilityProgressInstallerAndRecoveryAreDistinct() {
        val candidate = PreviewUpdate(181, 123, "a".repeat(64))
        val catalog = PreviewCatalog(PreviewLookup.Available(candidate), emptyList())
        var state by mutableStateOf(UpdateScreenState(UpdatePhase.Ready, catalog))
        var primary = 0
        var cancelled = 0
        ui.setContent {
            OrynTheme(darkTheme = false) {
                UpdatesOverview("Oryn 1.2.15 · build 179", state, { primary++ }, { cancelled++ }, {}, {})
            }
        }
        ui.onNodeWithText(tr("Voir les nouveautés")).performClick()
        ui.runOnIdle {
            assertEquals(1, primary)
            state = state.copy(phase = UpdatePhase.Downloading, progress = 42)
        }
        ui.onNodeWithText(trf("Téléchargement · %s %", 42)).assertExists()
        ui.onNodeWithText(tr("Annuler le téléchargement")).performClick()
        ui.runOnIdle {
            assertEquals(1, cancelled)
            state = state.copy(phase = UpdatePhase.Verifying)
        }
        ui.onNodeWithText(tr("Vérification du fichier…")).assertExists()
        ui.onNodeWithText(tr("Installer via Android")).assertDoesNotExist()
        ui.runOnIdle { state = state.copy(phase = UpdatePhase.Verified) }
        ui.onNodeWithText(tr("Installer via Android")).assertExists()
        ui.runOnIdle { state = state.copy(phase = UpdatePhase.Installer) }
        ui.onNodeWithText(tr("Terminez dans l’installateur Android. Rien n’est installé avant votre confirmation.")).assertExists()
        ui.onNodeWithText(tr("Installé")).assertDoesNotExist()
        ui.runOnIdle { state = state.copy(phase = UpdatePhase.Verified, error = UpdateError.NotConfirmed) }
        ui.onNodeWithText(tr("Oryn n’a pas été mis à jour. Vous pouvez relancer l’installation.")).assertExists()
        ui.onNodeWithText(tr("Installer via Android")).performClick()
        ui.runOnIdle { assertEquals(2, primary) }
    }

    @Test
    fun chapterLinksToArchivesAndHistoryCannotInstallAnOlderBuild() {
        val changes = listOf(ReleaseChange("Edition search", "Compare catalogues", ReleaseChangeKind.Library))
        val releases = listOf(PreviewRelease(180, null, changes, changes), PreviewRelease(179, null, emptyList(), emptyList()))
        var selected by mutableStateOf(180)
        var fromHistory by mutableStateOf(false)
        var downloads = 0
        ui.setContent {
            OrynTheme(darkTheme = true) {
                OrynReleaseSheet(
                    releases = releases, release = releases.firstOrNull { it.build == selected },
                    selectedBuild = 179, history = selected == 0, onHistory = { selected = 0 },
                    onPick = { fromHistory = true; selected = it }, onDismiss = {},
                    fromHistory = fromHistory, primary = "Télécharger", onPrimary = { downloads++ }
                )
            }
        }
        ui.onNodeWithText(trf("Nouveautés du build %s", 180)).assertExists()
        ui.onNodeWithText("Edition search").assertExists()
        ui.onNodeWithText("Compare catalogues").assertExists()
        ui.onNodeWithText(tr("Télécharger")).performClick()
        ui.runOnIdle { assertEquals(1, downloads) }
        ui.onNodeWithText(tr("Historique des versions")).performClick()
        ui.onNodeWithText(tr("Installé")).assertExists()
        ui.onNodeWithText(trf("Build %s", 179)).performClick()
        ui.onNodeWithText(tr("Aucune note n’a été publiée pour cette version.")).assertExists()
        ui.onNodeWithText(tr("Télécharger")).assertDoesNotExist()
    }

    @Test fun captureReleaseChapterLight() = captureReleaseChapter(dark = false)
    @Test fun captureReleaseChapterDark() = captureReleaseChapter(dark = true)

    private fun captureReleaseChapter(dark: Boolean) {
        val catalog = previewCatalog(JSONArray().put(
            JSONObject().put("tag_name", "oryn-preview-179")
                .put("target_commitish", "5ff5b83eb141657d16b3077a2e098996b0bd06b6")
                .put("prerelease", true).put("draft", false)
                .put("published_at", "2026-12-05T14:22:00Z")
                .put("assets", JSONArray().put(JSONObject()
                    .put("name", "oryn-preview.apk").put("state", "uploaded")
                    .put("size", 27_864_801).put("digest", "sha256:" + "a".repeat(64))))
        ), 175)
        val release = catalog.releases.single()
        ui.setContent {
            OrynTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    UpdatesOverview("Oryn 1.2.14 · build 175",
                        UpdateScreenState(UpdatePhase.Ready, catalog), {}, {}, {}, {})
                    OrynReleaseSheet(
                        releases = catalog.releases, release = release, selectedBuild = 175, history = false,
                        onHistory = {}, onPick = {}, onDismiss = {}, primary = "Télécharger"
                    )
                }
            }
        }
        ui.onNodeWithText(trf("Nouveautés d’Oryn %s", "1.2.15")).assertIsDisplayed()
        val instrument = InstrumentationRegistry.getInstrumentation()
        val automation = instrument.uiAutomation
        automation.waitForIdle(500, 5_000)
        val screenshot = checkNotNull(automation.takeScreenshot())
        try {
            val suffix = if (dark) "dark" else "light"
            File(instrument.targetContext.filesDir, "oryn-update-sheet-$suffix.png").outputStream().use {
                check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            screenshot.recycle()
        }
    }

}
