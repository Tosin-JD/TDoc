package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ParagraphFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.testing.EditorTestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** WF-U12: toolbar + command formatting applied to a selection and persisted. */
class EditorFormattingFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun selectionFormattingAppliesToSpansAndPersistsAfterSave() {
        val harness = EditorTestHarness()
        val uri = Uri.parse("content://test/format_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "format.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("format me"))))
        )
        val viewModel = harness.createViewModel()

        composeTestRule.setContent {
            MaterialTheme {
                EditorScreen(
                    openDocumentUri = uri,
                    viewModel = viewModel,
                    themeViewModel = harness.createThemeViewModel(),
                    onCloseRequest = {}
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.documentElements.isNotEmpty() && !viewModel.uiState.value.isLoading
        }
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        val paragraphId = viewModel.documentElements.first().id
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(DocumentSelection(paragraphId, 0, 5))
        }

        composeTestRule.onNodeWithContentDescription("Bold").performClick()
        composeTestRule.onNodeWithContentDescription("Italic").performClick()
        composeTestRule.onNodeWithContentDescription("Underline").performClick()
        composeTestRule.runOnIdle {
            viewModel.applyCharacterFormat(
                CharacterFormat(color = CharacterValue.Set("#FF0000"))
            )
            viewModel.applyParagraphFormat(
                ParagraphFormat.of(alignment = ParagraphAlignment.CENTER)
            )
            viewModel.createList(ListFormatKind.BULLET)
        }

        composeTestRule.runOnIdle {
            val paragraph = viewModel.documentElements.first() as DocumentElement.Paragraph
            val selected = paragraph.spans.first()
            assertTrue(selected.isBold)
            assertTrue(selected.isItalic)
            assertEquals(UnderlineKind.SINGLE, selected.effectiveUnderlineKind())
            assertEquals("#FF0000", selected.color)
            assertEquals(ParagraphAlignment.CENTER, paragraph.style.alignment)
            assertNotNull(paragraph.listInfo)
            assertEquals(ListFormatKind.BULLET.name, viewModel.uiState.value.listFormat?.kind?.name)
            assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        }

        composeTestRule.onNodeWithContentDescription("Finish Editing").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !viewModel.uiState.value.isSaving && !viewModel.uiState.value.hasUnsavedChanges
        }

        // The fake repository persists a byte snapshot; assert the exported
        // state carries every formatting property back out of those bytes.
        val persisted = harness.repository.decoded(uri)
            .filterIsInstance<DocumentElement.Paragraph>().first()
        assertTrue(persisted.spans.any { it.isBold && it.isItalic && it.isUnderline })
        assertTrue(persisted.spans.any { it.color == "#FF0000" })
        assertEquals(ParagraphAlignment.CENTER, persisted.style.alignment)
    }
}
