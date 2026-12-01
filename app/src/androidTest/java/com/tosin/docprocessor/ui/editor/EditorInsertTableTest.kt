package com.tosin.docprocessor.ui.editor

import android.content.Context
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.ui.components.InsertTableDialog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.test.platform.app.InstrumentationRegistry

/** WF-H11: insert-table dialog and ViewModel command. */
class EditorInsertTableTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun insertTableDialogOpensAndConfirmsDimensions() {
        var confirmed: Pair<Int, Int>? = null
        composeTestRule.setContent {
            MaterialTheme {
                InsertTableDialog(
                    onConfirm = { rows, columns, _ -> confirmed = rows to columns },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Insert table").assertIsDisplayed()
        val fields = composeTestRule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("2")
        fields[1].performTextInput("3")
        composeTestRule.onNodeWithText("Insert").performClick()

        composeTestRule.runOnIdle {
            assertEquals(2 to 3, confirmed)
        }
    }

    @Test
    fun insertTableDialogRejectsOutOfRangeInput() {
        var confirmed = false
        composeTestRule.setContent {
            MaterialTheme {
                InsertTableDialog(
                    onConfirm = { _, _, _ -> confirmed = true },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextInput("0")
        composeTestRule.onAllNodes(hasSetTextAction())[1].performTextInput("3")
        composeTestRule.onNodeWithText("Insert").performClick()

        composeTestRule.runOnIdle {
            assertTrue(!confirmed)
        }
    }

    @Test
    fun viewModelInsertTableCreatesEditableTable() {
        val viewModel = createEditorViewModel(
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("hello"))))
        )
        composeTestRule.runOnIdle {
            viewModel.enterEditMode()
            viewModel.setActiveEditingElement(viewModel.documentElements.first().id)
            viewModel.insertTable(rowCount = 2, columnCount = 3)
        }

        val table = viewModel.documentElements.filterIsInstance<DocumentElement.Table>().single()
        assertEquals(2, table.rows.size)
        assertTrue(table.rows.all { it.size == 3 })
        assertEquals(2, viewModel.documentElements.size)
    }

    @Test
    fun insertTableAtCaretTargetsSelectedElement() {
        val viewModel = createEditorViewModel(
            listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan("first"))),
                DocumentElement.Table(rows = listOf(listOf("x"))),
                DocumentElement.Paragraph(spans = listOf(TextSpan("last")))
            )
        )
        composeTestRule.runOnIdle {
            viewModel.enterEditMode()
            viewModel.setActiveEditingElement(viewModel.documentElements[1].id)
            viewModel.insertTable(rowCount = 1, columnCount = 1)
        }

        val tables = viewModel.documentElements.filterIsInstance<DocumentElement.Table>()
        assertEquals(2, tables.size)
        assertEquals("first", (viewModel.documentElements[0] as DocumentElement.Paragraph).spans.first().text)
        assertEquals("last", (viewModel.documentElements[3] as DocumentElement.Paragraph).spans.first().text)
    }

    private fun createEditorViewModel(
        documentContent: List<DocumentElement> = emptyList()
    ) = EditorViewModel(
        documentRepository = object : DocumentRepository {
            override suspend fun readDocumentFromUri(uri: Uri): ParseResult =
                ParseResult(content = documentContent)

            override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) {
                error("Not used in this test")
            }

            override suspend fun getFileName(uri: Uri): String = "document.docx"

            override fun loadDocument(filePath: String): Flow<DocumentData> = emptyFlow()

            override fun saveDocument(document: DocumentData): Flow<Unit> = emptyFlow()

            override suspend fun parseDocument(filePath: String): DocumentData =
                error("Not used in this test")

            override suspend fun createNewDocument(uri: Uri) {
                error("Not used in this test")
            }

            override suspend fun createDocumentFromTemplate(
                uri: Uri,
                template: com.tosin.docprocessor.domain.model.DocumentTemplate
            ) {
                error("Not used in this test")
            }
        },
        recentFileDao = object : RecentFileDao {
            override fun getRecentFiles(): Flow<List<RecentFile>> = emptyFlow()

            override suspend fun insertFile(file: RecentFile) {
            }

            override suspend fun updateFile(oldUri: String, file: RecentFile) {
            }

            override suspend fun deleteFile(uri: String) {
                error("Not used in this test")
            }

            override suspend fun pruneOldFiles(): Int = error("Not used in this test")
        },
        exportAdapter = LegacyDocumentExportAdapter(),
        templateProvider = object : com.tosin.docprocessor.data.templates.TemplateProvider {
            override fun listTemplates() = emptyList<com.tosin.docprocessor.domain.model.DocumentTemplate>()
        },
        homePreferences = HomePreferences(
            InstrumentationRegistry.getInstrumentation().targetContext
                .getSharedPreferences("test_home_prefs", Context.MODE_PRIVATE)
        )
    )
}
