package com.example.oryn.reader.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.oryn.reader.data.local.entity.AnnotationEntity
import com.example.oryn.reader.i18n.tr
import com.example.oryn.reader.ui.screen.AnnotationsDialog
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderAnnotationsActionsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun passageAndRemovalAreDistinctAndRemovalRequiresConfirmation() {
        val annotation = AnnotationEntity(1, 1, 12, 19, "HIGHLIGHT", 0, "My note", "Book passage")
        val annotations = mutableStateOf(listOf(annotation))
        var jumpedTo: Int? = null
        var removed: AnnotationEntity? = null
        rule.setContent {
            MaterialTheme {
                AnnotationsDialog("Book", "Author", annotations.value, { jumpedTo = it }, {
                    removed = it
                    annotations.value = emptyList()
                }, {})
            }
        }
        val passage = rule.onNodeWithText(annotation.quote)
        val delete = rule.onNodeWithContentDescription(tr("Supprimer l’annotation"))
        val jumpAction = passage.fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals(tr("Aller au passage"), jumpAction.label)
        delete.assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        passage.performClick()
        rule.runOnIdle { assertEquals(12, jumpedTo); assertNull(removed) }

        delete.performClick()
        rule.onNodeWithText(tr("Supprimer cette annotation ?")).assertIsDisplayed()
        rule.runOnIdle { assertNull(removed) }
        rule.onNodeWithText(tr("Annuler")).performClick()
        passage.assertIsDisplayed()
        rule.runOnIdle { assertNull(removed) }
        delete.performClick()
        rule.onNodeWithText(tr("Supprimer")).performClick()
        passage.assertDoesNotExist()
        rule.runOnIdle { assertEquals(annotation, removed); assertEquals(12, jumpedTo) }
    }
}
