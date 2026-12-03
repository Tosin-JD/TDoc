package com.tosin.docprocessor.ui.editor

import android.net.Uri
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.ListFormatPolicy
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.testing.FakeSharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WF-F6–F17 coverage at the MVVM boundary. Document state is seeded directly
 * so the pure command handlers can be verified without a device or a
 * coroutine test dispatcher; every assertion still observes the ViewModel's
 * public elements and UI state.
 */
class EditorViewModelListTest {

    private fun paragraphs() = listOf(
        DocumentElement.Paragraph(id = "a", spans = listOf(TextSpan("one"))),
        DocumentElement.Paragraph(id = "b", spans = listOf(TextSpan("two"))),
        DocumentElement.Paragraph(id = "c", spans = listOf(TextSpan("three")))
    )

    private fun viewModel(): EditorViewModel = EditorViewModel(
        FakeRepository(), FakeRecentFileDao(), LegacyDocumentExportAdapter(),
        FakeTemplateProvider(), HomePreferences(FakeSharedPreferences())
    )

    private fun seed(
        viewModel: EditorViewModel,
        elements: List<DocumentElement>,
        selection: DocumentSelection? = null
    ) {
        setField(viewModel, "documentElements", elements)
        viewModel.session.replaceRichDocument(LegacyDocumentExportAdapter().adapt(elements))
        @Suppress("UNCHECKED_CAST")
        val flow = declaredField(viewModel, "_uiState").get(viewModel) as MutableStateFlow<EditorUiState>
        flow.value = flow.value.copy(
            editorMode = EditorMode.EDIT,
            hasUnsavedChanges = false,
            activeSelection = null,
            activeEditingElementId = null,
            listFormat = null
        )
        when (selection) {
            is DocumentSelection.Range -> viewModel.setActiveSelection(selection)
            is DocumentSelection.Parts -> viewModel.setActiveSelection(selection)
            null -> Unit
        }
    }

    private fun labels(viewModel: EditorViewModel) =
        viewModel.documentElements.map { (it as DocumentElement.Paragraph).listLabel }

    private fun setField(target: Any, name: String, value: Any?) {
        if (name == "documentElements") {
            @Suppress("UNCHECKED_CAST")
            val delegate = declaredField(target, "documentElements\$delegate")
                .get(target) as androidx.compose.runtime.MutableState<List<DocumentElement>>
            delegate.value = value as List<DocumentElement>
            return
        }
        declaredField(target, name).set(target, value)
    }

    private fun declaredField(target: Any, name: String) =
        target::class.java.getDeclaredField(name).apply { setAccessible(true) }

    @Test
    fun `WF-F6 createList from the ViewModel records history and dirty state`() {
        val viewModel = viewModel()
        val original = paragraphs()
        seed(viewModel, original, selectAll(original))

        viewModel.createList(ListFormatKind.NUMBERED)

        assertEquals(listOf("1.", "2.", "3."), labels(viewModel))
        assertEquals(ListFormatKind.NUMBERED, viewModel.uiState.value.listFormat?.kind)
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        assertTrue(viewModel.uiState.value.canUndo)

        viewModel.undo()
        assertEquals(listOf(null, null, null), labels(viewModel))
        assertTrue(viewModel.uiState.value.canRedo)

        viewModel.redo()
        assertEquals(listOf("1.", "2.", "3."), labels(viewModel))
    }

    @Test
    fun `WF-F10 F12 start and restart handlers re-render the whole list`() {
        val viewModel = viewModel()
        val original = paragraphs()
        val list = ListFormatPolicy.apply(
            original, original.indices.toSet(),
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                kind = ListFormatKind.NUMBERED,
                template = com.tosin.docprocessor.domain.formatting.ListTemplate.NUMBERS
            )
        )
        seed(viewModel, list, DocumentSelection.Range("b", 0, 0))

        viewModel.restartListNumbering()
        assertEquals(listOf("1.", "1.", "2."), labels(viewModel))

        viewModel.setListStartValue(7)
        assertEquals(listOf("1.", "7.", "8."), labels(viewModel))
    }

    @Test
    fun `WF-F8 number format handler updates state and labels`() {
        val viewModel = viewModel()
        val original = paragraphs()
        val list = ListFormatPolicy.createList(original, 0, ListFormatKind.NUMBERED)
        seed(viewModel, list, DocumentSelection.Range("a", 0, 0))

        viewModel.applyListFormat(
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                kind = ListFormatKind.NUMBERED,
                numberFormat = ListNumberFormat.LOWER_LETTER
            )
        )

        assertEquals("a.", labels(viewModel).first())
        assertEquals(ListNumberFormat.LOWER_LETTER, viewModel.uiState.value.listFormat?.numberFormat)
    }

    @Test
    fun `WF-F14 checkbox toggle handler changes only the marker state`() {
        val viewModel = viewModel()
        val original = paragraphs()
        val checklist = ListFormatPolicy.createList(original, 0, ListFormatKind.CHECKBOX)
        seed(viewModel, checklist, DocumentSelection.Range("a", 0, 0))

        assertTrue(viewModel.uiState.value.listFormat?.isCheckbox == true)
        viewModel.toggleListCheckbox()
        assertEquals("☑", labels(viewModel).first())
        assertTrue(viewModel.uiState.value.listFormat?.isChecked == true)
        assertEquals("one", TextSpanPolicy.text((viewModel.documentElements[0] as DocumentElement.Paragraph).spans))
    }

    @Test
    fun `WF-F15 F16 indent and demote handlers update list metadata`() {
        val viewModel = viewModel()
        val original = paragraphs()
        val list = ListFormatPolicy.createList(original, 0, ListFormatKind.NUMBERED)
        seed(viewModel, list, DocumentSelection.Range("a", 0, 0))

        viewModel.changeListIndent(18f)
        viewModel.demoteListItems()

        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        assertEquals(1, paragraph.listInfo?.level)
        assertTrue(paragraph.style.indentation.left!! > 0)
    }

    @Test
    fun `WF-F17 remove handler keeps text and clears list state`() {
        val viewModel = viewModel()
        val original = paragraphs()
        val list = ListFormatPolicy.apply(
            original, original.indices.toSet(),
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                kind = ListFormatKind.NUMBERED,
                template = com.tosin.docprocessor.domain.formatting.ListTemplate.NUMBERS
            )
        )
        seed(viewModel, list, DocumentSelection.Range("b", 0, 0))

        viewModel.removeListFormatting()

        val paragraph = viewModel.documentElements[1] as DocumentElement.Paragraph
        assertNull(paragraph.listLabel)
        assertNull(paragraph.listInfo)
        assertEquals("two", TextSpanPolicy.text(paragraph.spans))
        assertEquals(listOf("1.", null, "3."), labels(viewModel))
    }

    @Test
    fun `WF-F6 splitBlockAtCaret advances the marker of the new item`() {
        val viewModel = viewModel()
        val original = paragraphs()
        val list = ListFormatPolicy.apply(
            original, original.indices.toSet(),
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                kind = ListFormatKind.NUMBERED,
                template = com.tosin.docprocessor.domain.formatting.ListTemplate.NUMBERS
            )
        )
        seed(viewModel, list)

        viewModel.splitBlockAtCaret("a", 3)

        assertEquals(4, viewModel.documentElements.size)
        assertEquals(listOf("1.", "2.", "3.", "4."), labels(viewModel))
    }

    private fun selectAll(elements: List<DocumentElement>) = DocumentSelection.Parts(
        elements.map { DocumentSelection.Range(it.id, 0, 1) }
    )

    private class FakeRepository : DocumentRepository {
        override suspend fun readDocumentFromUri(uri: Uri): ParseResult = ParseResult()
        override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) = Unit
        override suspend fun getFileName(uri: Uri): String = "test.docx"
        override fun loadDocument(filePath: String): Flow<DocumentData> = emptyFlow()
        override fun saveDocument(document: DocumentData): Flow<Unit> = emptyFlow()
        override suspend fun parseDocument(filePath: String): DocumentData = DocumentData()
        override suspend fun createNewDocument(uri: Uri) = Unit
        override suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) = Unit
    }

    private class FakeRecentFileDao : RecentFileDao {
        override fun getRecentFiles(): Flow<List<RecentFile>> = emptyFlow()
        override suspend fun insertFile(file: RecentFile) = Unit
        override suspend fun updateFile(oldUri: String, file: RecentFile) = Unit
        override suspend fun deleteFile(uri: String) = Unit
        override suspend fun pruneOldFiles(): Int = 0
    }

    private class FakeTemplateProvider : TemplateProvider {
        override fun listTemplates(): List<DocumentTemplate> = emptyList()
    }
}
