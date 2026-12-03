package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end TODO6 coverage: caret typing inherits document run style,
 * pending toolbar format is consumed once, and fragment edits never
 * round-trip through scale-baked display values.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelCaretStyleTest : EditorViewModelTestSupport() {

    private fun replaceFirstParagraph(
        viewModel: EditorViewModel,
        spans: List<TextSpan>
    ): DocumentElement.Paragraph {
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        val styled = paragraph.copy(spans = spans)
        viewModel.session.replaceRichDocument(
            LegacyDocumentExportAdapter().adapt(listOf(styled))
        )
        return styled
    }

    @Test
    fun `updateParagraph preserves authored run style when typing mid-run`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        replaceFirstParagraph(
            viewModel,
            listOf(
                TextSpan("Hello "),
                TextSpan(
                    "World", isBold = true, isItalic = true,
                    fontFamily = "Times New Roman", fontSize = 12f, color = "C00000"
                )
            )
        )
        viewModel.enterEditMode()

        viewModel.updateParagraph(0, AnnotatedString("Hello Wor!ld"), caretOffset = 10)

        val updated = viewModel.documentElements[0] as DocumentElement.Paragraph
        assertEquals(listOf("Hello ", "Wor!ld"), updated.spans.map { it.text })
        val typed = updated.spans[1]
        assertTrue(typed.isBold)
        assertTrue(typed.isItalic)
        assertEquals("Times New Roman", typed.fontFamily)
        assertEquals(12f, typed.fontSize ?: 0f, 0.001f)
        assertEquals("C00000", typed.color)
        Unit
    }

    @Test
    fun `pending character format applies to next typed text then clears`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val paragraph = replaceFirstParagraph(viewModel, listOf(TextSpan("plain")))
        viewModel.enterEditMode()
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 5, 5))

        viewModel.applyCharacterFormat(CharacterFormat(bold = true))
        assertEquals(CharacterFormat(bold = true), viewModel.session.pendingCharacterFormat)

        viewModel.updateParagraph(0, AnnotatedString("plain!"), caretOffset = 6)

        var spans = (viewModel.documentElements[0] as DocumentElement.Paragraph).spans
        assertEquals(listOf("plain", "!"), spans.map { it.text })
        assertFalse(spans[0].isBold)
        assertTrue(spans[1].isBold)
        // Pending format is consumed by the commit.
        assertNull(viewModel.session.pendingCharacterFormat)
        assertFalse(viewModel.session.pendingClearFormatting)

        // A later edit elsewhere does not inherit the armed format.
        viewModel.updateParagraph(0, AnnotatedString("plXain!"), caretOffset = 3)
        spans = (viewModel.documentElements[0] as DocumentElement.Paragraph).spans
        assertEquals("plXain", spans[0].text)
        assertFalse(spans[0].isBold)
        Unit
    }

    @Test
    fun `pending format survives IME composition and clears on commit`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val paragraph = replaceFirstParagraph(viewModel, listOf(TextSpan("plain")))
        viewModel.enterEditMode()
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 5, 5))
        viewModel.applyCharacterFormat(CharacterFormat(bold = true))

        // Composition grows: "n" -> "nih" (each update isComposing = true).
        viewModel.updateParagraph(0, AnnotatedString("plainn"), caretOffset = 6, isComposing = true)
        assertEquals(CharacterFormat(bold = true), viewModel.session.pendingCharacterFormat)
        viewModel.updateParagraph(0, AnnotatedString("plainnih"), caretOffset = 8, isComposing = true)
        assertEquals(CharacterFormat(bold = true), viewModel.session.pendingCharacterFormat)

        // Final commit consumes the pending format.
        viewModel.updateParagraph(0, AnnotatedString("plainnih!"), caretOffset = 9)

        val spans = (viewModel.documentElements[0] as DocumentElement.Paragraph).spans
        assertEquals(listOf("plain", "nih!"), spans.map { it.text })
        assertFalse(spans[0].isBold)
        assertTrue(spans[1].isBold)
        assertNull(viewModel.session.pendingCharacterFormat)
        Unit
    }

    @Test
    fun `character format applies to every block in a multi block selection`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val first = DocumentElement.Paragraph("a", listOf(TextSpan("one")))
        val second = DocumentElement.Paragraph("b", listOf(TextSpan("two")))
        viewModel.session.commitRichTransform("test setup") { doc ->
            viewModel.session.exportAdapter.adapt(listOf(first, second), doc)
        }
        viewModel.setActiveSelection(
            DocumentSelection.Parts(
                listOf(
                    DocumentSelection.Range("a", 0, 3),
                    DocumentSelection.Range("b", 0, 3)
                )
            )
        )

        viewModel.applyCharacterFormat(CharacterFormat(bold = true))

        viewModel.documentElements.forEach { element ->
            val spans = (element as DocumentElement.Paragraph).spans
            assertEquals(1, spans.size)
            assertTrue(spans.single().isBold)
        }
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `caret move disarms pending character format`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val paragraph = replaceFirstParagraph(viewModel, listOf(TextSpan("plain")))
        viewModel.enterEditMode()
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 5, 5))
        viewModel.applyCharacterFormat(CharacterFormat(bold = true))

        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 2, 2))

        assertNull(viewModel.session.pendingCharacterFormat)
        Unit
    }

    @Test
    fun `clear formatting arms pending clear for collapsed caret`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val paragraph = replaceFirstParagraph(
            viewModel,
            listOf(TextSpan("styled", isBold = true, fontFamily = "Calibri", fontSize = 14f))
        )
        viewModel.enterEditMode()
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 6, 6))

        viewModel.clearCharacterFormatting()

        assertTrue(viewModel.session.pendingClearFormatting)

        viewModel.updateParagraph(0, AnnotatedString("styled!"), caretOffset = 7)

        val spans = (viewModel.documentElements[0] as DocumentElement.Paragraph).spans
        val typed = spans.last()
        assertEquals("!", typed.text)
        assertFalse(typed.isBold)
        assertNull(typed.fontFamily)
        assertNull(typed.fontSize)
        assertFalse(viewModel.session.pendingClearFormatting)
        Unit
    }

    @Test
    fun `fragment edit preserves authored font size without scale round-trip`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val paragraph = replaceFirstParagraph(
            viewModel,
            listOf(
                TextSpan("Hello "),
                TextSpan("World", isBold = true, fontSize = 20f)
            )
        )
        viewModel.enterEditMode()

        // Replace fragment chars 6..11 ("World") with "there".
        viewModel.updateParagraphFragment(
            logicalId = paragraph.id,
            fragmentIndex = 0,
            isFragment = true,
            charStart = 6,
            charEnd = 11,
            updatedFragmentContent = AnnotatedString("there")
        )

        val updated = viewModel.documentElements[0] as DocumentElement.Paragraph
        assertEquals("Hello there", paragraphText(updated))
        val merged = updated.spans[1]
        assertEquals("there", merged.text)
        assertTrue(merged.isBold)
        // Authored points survive verbatim — no page-scale bake/read-back.
        assertEquals(20f, merged.fontSize ?: 0f, 0.001f)
        Unit
    }
}
