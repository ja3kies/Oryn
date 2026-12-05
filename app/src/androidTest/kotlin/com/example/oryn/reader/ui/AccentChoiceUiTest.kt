package com.example.oryn.reader.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.oryn.reader.data.local.preferences.ReaderSettings
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.components.ReaderControlsSheet
import com.example.oryn.reader.ui.screen.SettingsScreen
import com.example.oryn.reader.ui.theme.AppAccentTheme
import com.example.oryn.reader.ui.theme.AppThemeMode
import com.example.oryn.reader.ui.theme.OrynTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccentChoiceUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun settingsShowsRestoredAccentAndCanSelectADifferentChoice() {
        var accent by mutableStateOf(AppAccentTheme.DYNAMIC)
        ui.setContent {
            OrynTheme(darkTheme = false, accentTheme = accent) {
                SettingsScreen(
                    themeMode = AppThemeMode.LIGHT,
                    onThemeModeChange = {},
                    currentAccent = accent,
                    onAccentChange = { accent = it },
                    onReplayOnboarding = {}
                )
            }
        }
        ui.onNodeWithText(tr("Apparence")).performScrollTo().performClick()
        ui.onNodeWithText("Lime Cream").performScrollTo().assertIsSelected()
        ui.onNodeWithText("Cherry Rose").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Lime Cream").assertIsNotSelected()
        ui.runOnIdle { assertEquals(AppAccentTheme.FUCHSIA, accent) }
    }

    @Test
    fun readerControlsShowRestoredAccentAndCanSelectADifferentChoice() {
        var accent by mutableStateOf(AppAccentTheme.BLUE)
        ui.setContent {
            OrynTheme(darkTheme = true, accentTheme = accent) {
                ReaderControlsSheet(
                    settings = ReaderSettings(),
                    onSettingsChange = {},
                    currentChapterTitle = "Chapter",
                    currentAccent = accent,
                    onAccentChange = { accent = it }
                )
            }
        }
        ui.onNodeWithText(tr("Apparence")).performClick()
        ui.onNodeWithText("Strong Cyan").assertIsSelected()
        ui.onNodeWithText("Lime Cream").performClick().assertIsSelected()
        ui.onNodeWithText("Strong Cyan").assertIsNotSelected()
        ui.runOnIdle { assertEquals(AppAccentTheme.ORANGE, accent) }
    }
}
