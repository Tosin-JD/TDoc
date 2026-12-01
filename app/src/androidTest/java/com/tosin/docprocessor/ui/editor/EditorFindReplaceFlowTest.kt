package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.testing.EditorTestHarness
import com.tosin.docprocessor.ui.components.EditorMoreMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * WF-U12: find/replace entry point.
 *
 * The production menu currently exposes "Find and replace" but the editor has
 * no search bar, match counter or replace commands yet (EditorViewModel
 * `updateSearchQuery` is a stub). These tests lock down what exists today;
 * match count / next-previous / replace-all assertions belong here once that
 * production UI lands.
 */
class EditorFindReplaceFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun overflowMenuExposesFindAndReplaceAndReportsClicks() {
        var invoked = 0
        composeTestRule.setContent {
            MaterialTheme {
                EditorMoreMenu(
                    expanded = true,
                    onDismissRequest = {},
                    uiState = EditorUiState(),
                    onViewModeChange = {},
                    onToggleSuggestChanges = {},
                    onToggleStarred = {},
                    onFindReplaceClick = { invoked++ }
                )
            }
        }

        composeTestRule.onNodeWithText("Find and replace").performClick()
        composeTestRule.runOnIdle { assertEquals(1, invoked) }
    }

    @Test
    fun searchQueryDoesNotMutateTheDocumentBeforeSearchIsImplemented() {
        val harness = EditorTestHarness()
        val uri = Uri.parse("content://test/find_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "find.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("needle in haystack"))))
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

        composeTestRule.runOnIdle {
            viewModel.updateSearchQuery("needle")
            assertEquals(
                "needle in haystack",
                (viewModel.documentElements.first() as DocumentElement.Paragraph)
                    .spans.joinToString("") { it.text }
            )
            assertFalse(viewModel.uiState.value.hasUnsavedChanges)
            assertTrue(viewModel.uiState.value.canUndo.not())
        }
    }
}
