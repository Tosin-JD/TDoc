package com.tosin.docprocessor.ui.editor

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** WF-H12: structural row/column edits through the ViewModel. */
class EditorTableStructuralTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun vm(elements: List<DocumentElement>) = EditorViewModel(
        documentRepository = object : DocumentRepository {
            override suspend fun readDocumentFromUri(uri: Uri): ParseResult =
                ParseResult(content = elements)

            override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) {
                error("Not used")
            }

            override suspend fun getFileName(uri: Uri): String = "doc.docx"
            override fun loadDocument(filePath: String): Flow<DocumentData> = emptyFlow()
            override fun saveDocument(document: DocumentData): Flow<Unit> = emptyFlow()
            override suspend fun parseDocument(filePath: String): DocumentData = error("Not used")
            override suspend fun createNewDocument(uri: Uri) = error("Not used")
            override suspend fun createDocumentFromTemplate(
                uri: Uri,
                template: com.tosin.docprocessor.domain.model.DocumentTemplate
            ) = error("Not used")
        },
        recentFileDao = object : RecentFileDao {
            override fun getRecentFiles(): Flow<List<RecentFile>> = emptyFlow()
            override suspend fun insertFile(file: RecentFile) {}
            override suspend fun updateFile(oldUri: String, file: RecentFile) {}
            override suspend fun deleteFile(uri: String) = error("Not used")
            override suspend fun pruneOldFiles(): Int = error("Not used")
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

    private fun table(rows: Int, cols: Int) = DocumentElement.Table(
        rows = List(rows) { r -> List(cols) { c -> "r${r}c$c" } }
    )

    private fun load(viewModel: EditorViewModel, count: Int) {
        composeTestRule.runOnIdle {
            viewModel.onFilePicked(Uri.parse("content://test/doc.docx"))
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.documentElements.size == count
        }
        composeTestRule.runOnIdle { viewModel.enterEditMode() }
    }

    @Test
    fun insertRowMenuAddsRow() {
        val viewModel = vm(listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("p"))), table(2, 2)))
        load(viewModel, 2)
        composeTestRule.runOnIdle {
            viewModel.setActiveTableCell(0, 0)
            viewModel.insertTableRow()
        }
        val t = viewModel.documentElements.filterIsInstance<DocumentElement.Table>().single()
        assertEquals(3, t.rows.size)
    }

    @Test
    fun deleteRowMenuRemovesRow() {
        val viewModel = vm(listOf(table(3, 2)))
        load(viewModel, 1)
        composeTestRule.runOnIdle {
            viewModel.setActiveTableCell(1, 0)
            viewModel.deleteTableRow()
        }
        val t = viewModel.documentElements.filterIsInstance<DocumentElement.Table>().single()
        assertEquals(2, t.rows.size)
    }

    @Test
    fun insertColumnMenuAddsColumn() {
        val viewModel = vm(listOf(table(2, 2)))
        load(viewModel, 1)
        composeTestRule.runOnIdle {
            viewModel.setActiveTableCell(0, 0)
            viewModel.insertTableColumn()
        }
        val t = viewModel.documentElements.filterIsInstance<DocumentElement.Table>().single()
        assertTrue(t.rows.all { it.size == 3 })
    }

    @Test
    fun deleteColumnMenuRemovesColumn() {
        val viewModel = vm(listOf(table(2, 3)))
        load(viewModel, 1)
        composeTestRule.runOnIdle {
            viewModel.setActiveTableCell(0, 1)
            viewModel.deleteTableColumn()
        }
        val t = viewModel.documentElements.filterIsInstance<DocumentElement.Table>().single()
        assertTrue(t.rows.all { it.size == 2 })
    }
}
