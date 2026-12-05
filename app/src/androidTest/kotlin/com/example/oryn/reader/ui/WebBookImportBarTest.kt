package com.example.oryn.reader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.oryn.reader.WebImportPhase
import com.example.oryn.reader.i18n.Lang
import com.example.oryn.reader.ui.screen.WebBookImportBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WebBookImportBarTest {
    @get:Rule val ui = createComposeRule()

    @Test
    fun importStartsOnlyOnTapAndThenOffersReadingOrRetry() {
        val phase = mutableStateOf<WebImportPhase?>(null)
        val ready = mutableStateOf(false)
        var imports = 0
        var opened = 0
        ui.setContent {
            MaterialTheme {
                WebBookImportBar(phase.value, ready.value, { imports++ }, { opened++ })
            }
        }
        fun label(fr: String, en: String) = if (Lang.isEnglish) en else fr
        ui.onNodeWithText(label("Télécharger et ajouter", "Download and add")).assertHasClickAction()
        ui.runOnIdle { assertEquals(0, imports) }
        ui.onNodeWithText(label("Télécharger et ajouter", "Download and add")).performClick()
        ui.runOnIdle {
            assertEquals(1, imports)
            phase.value = WebImportPhase.DOWNLOADING
        }
        ui.onNodeWithText(label("Téléchargement du livre…", "Downloading book…")).assertIsNotEnabled()
        ui.runOnIdle { phase.value = WebImportPhase.IMPORTING }
        ui.onNodeWithText(label("Vérification et ajout à la bibliothèque…", "Verifying and adding to library…"))
            .assertIsNotEnabled()
        ui.runOnIdle { phase.value = WebImportPhase.FAILED }
        ui.onNodeWithText(label("Réessayer l’import", "Retry import")).performClick()
        ui.runOnIdle {
            assertEquals(2, imports)
            ready.value = true
            phase.value = WebImportPhase.SUCCEEDED
        }
        ui.onNodeWithText(label("Lire", "Read")).performClick()
        ui.runOnIdle { assertEquals(1, opened) }
    }
}
