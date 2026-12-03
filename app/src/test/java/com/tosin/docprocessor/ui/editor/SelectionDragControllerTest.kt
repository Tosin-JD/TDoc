package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.geometry.Offset
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.editor.CaretDirection
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.selection.SelectionSurfaceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gesture state machine tests using registered geometry, without Compose UI. */
class SelectionDragControllerTest {

    private val elements = listOf(
        DocumentElement.Paragraph("a", listOf(TextSpan("Hello world"))),
        DocumentElement.SectionHeader("h", "Heading", level = 3)
    )

    private data class Fixture(
        val controller: SelectionDragController,
        val selections: MutableList<DocumentSelection>,
        val focus: MutableList<Triple<String, Int, DocumentSelection.Kind>>
    )

    private fun fixture(): Fixture {
        val selections = mutableListOf<DocumentSelection>()
        val focus = mutableListOf<Triple<String, Int, DocumentSelection.Kind>>()
        val controller = SelectionDragController(
            onSelection = { selections += it },
            catalog = { com.tosin.docprocessor.domain.editor.SelectionCatalog.fromElements(elements) },
            registry = SelectionSurfaceRegistry(),
            onFocusCaret = { id, offset, kind -> focus += Triple(id, offset, kind) }
        )
        controller.registry.registerBounds(
            surfaceKey = "a", elementId = "a", elementIndex = 0,
            kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
            bounds = com.tosin.docprocessor.domain.editor.SelectionRect(0f, 0f, 100f, 20f),
            fieldLength = 11, contentStart = 0, contentEnd = 11, offsetBase = 0
        )
        controller.registry.registerBounds(
            surfaceKey = "h", elementId = "h", elementIndex = 1,
            kind = DocumentSelection.Kind.HEADING_TEXT,
            bounds = com.tosin.docprocessor.domain.editor.SelectionRect(0f, 40f, 100f, 60f),
            fieldLength = 7, contentStart = 0, contentEnd = 7, offsetBase = 0
        )
        return Fixture(controller, selections, focus)
    }

    @Test
    fun `long press selects the word under the pointer`() {
        val (controller, selections, _) = fixture()
        assertTrue(controller.beginWordSelection(Offset(15f, 10f)))
        assertEquals(DocumentSelection.Range("a", 0, 5), selections.last())
    }

    @Test
    fun `drag extends a word selection across blocks`() {
        val (controller, selections, _) = fixture()
        assertTrue(controller.beginWordSelection(Offset(15f, 10f)))
        controller.drag(Offset(50f, 50f))
        val selection = selections.last()
        assertTrue(selection is DocumentSelection.Parts)
        assertEquals(2, (selection as DocumentSelection.Parts).parts.size)
        controller.end()
    }

    @Test
    fun `collapsed cross-block drag focuses destination on release`() {
        val (controller, _, focus) = fixture()
        controller.drag(
            position = Offset(0f, 50f),
            anchor = CrossSelectionPolicy.Anchor("a", 11),
            endpoint = 1,
            anchorSurfaceKey = "a"
        )
        controller.end()
        assertEquals(listOf(Triple("h", 0, DocumentSelection.Kind.HEADING_TEXT)), focus)
    }

    @Test
    fun `range drag does not steal focus on release`() {
        val (controller, selections, focus) = fixture()
        assertTrue(controller.beginWordSelection(Offset(15f, 10f)))
        controller.drag(Offset(50f, 50f))
        assertTrue((selections.last() as DocumentSelection.Parts).parts.size == 2)
        controller.end()
        assertTrue(focus.isEmpty())
    }

    @Test
    fun `caret navigation crosses the block boundary`() {
        val (controller, _, focus) = fixture()
        assertTrue(controller.moveCaret("a", 11, CaretDirection.RIGHT))
        assertEquals(listOf(Triple("h", 0, DocumentSelection.Kind.HEADING_TEXT)), focus)
        assertFalse(controller.moveCaret("h", 0, CaretDirection.RIGHT))
    }

    @Test
    fun `reversed drag is normalized into document order`() {
        val (controller, selections, _) = fixture()
        controller.drag(
            position = Offset(15f, 10f),
            anchor = CrossSelectionPolicy.Anchor("h", 7),
            endpoint = -1,
            anchorSurfaceKey = "h"
        )
        val selection = selections.last() as DocumentSelection.Parts
        assertEquals(listOf("a", "h"), selection.parts.map { it.elementId })
    }

    @Test
    fun `unknown surfaces are ignored`() {
        val (controller, selections, focus) = fixture()
        assertFalse(controller.moveCaret("missing", 0, CaretDirection.LEFT))
        controller.drag(
            position = Offset(2_000f, 2_000f),
            anchor = CrossSelectionPolicy.Anchor("a", 0),
            endpoint = 1,
            anchorSurfaceKey = "a"
        )
        controller.end()
        assertTrue(selections.isEmpty())
        assertTrue(focus.isEmpty())
    }

    @Test
    fun `drag through paragraph gap maps to nearest measured text line`() {
        val (controller, selections, _) = fixture()
        controller.drag(
            position = Offset(50f, 30f),
            anchor = CrossSelectionPolicy.Anchor("a", 0),
            endpoint = 1,
            anchorSurfaceKey = "a"
        )
        val selection = selections.last()
        assertEquals("a", selection.elementId)
        assertTrue(selection.max in 0..11)
    }

    @Test
    fun `legacy registrations use unique surface keys`() {
        val (controller, selections, _) = fixture()
        controller.register(
            elementId = "a",
            surfaceKey = "print:fragment:0",
            bounds = androidx.compose.ui.geometry.Rect(0f, 100f, 100f, 120f),
            startOffset = 2,
            endOffset = 5
        )
        controller.beginWordSelection(Offset(15f, 110f))
        assertEquals(DocumentSelection.Range("a", 0, 5), selections.last())
        controller.unregister("print:fragment:0")
    }
}
