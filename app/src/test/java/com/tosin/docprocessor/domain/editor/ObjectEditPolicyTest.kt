package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.ChartSeries
import com.tosin.docprocessor.domain.document.model.ChartType
import com.tosin.docprocessor.domain.document.model.DiagramConnector
import com.tosin.docprocessor.domain.document.model.DiagramNode
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ObjectEditPolicyTest {

    private val shape = DocumentElement.Shape(
        id = "shape-1",
        shapeType = ShapeType.RECTANGLE,
        frameStyle = FrameStyle()
    )

    @Test
    fun `insert adds element after index`() {
        val result = ObjectEditPolicy.insertAfter(listOf(shape), 0, shape.copy(id = "shape-2"))
        assertEquals(2, result.size)
        assertEquals("shape-2", result[1].id)
    }

    @Test
    fun `update text handles shapes text boxes and word art`() {
        val elements = listOf(
            shape,
            DocumentElement.TextBox(id = "text-1", spans = listOf(com.tosin.docprocessor.data.parser.internal.models.TextSpan("old"))),
            DocumentElement.WordArt(id = "art-1", text = "old")
        )
        val updated = listOf("shape-1", "text-1", "art-1").fold(elements) { acc, id ->
            ObjectEditPolicy.updateText(acc, id, "new")
        }
        assertEquals("new", (updated[0] as DocumentElement.Shape).text)
        assertEquals("new", (updated[1] as DocumentElement.TextBox).spans.single().text)
        assertEquals("new", (updated[2] as DocumentElement.WordArt).text)
    }

    @Test
    fun `update frame applies to every framed object`() {
        val frame = FrameStyle(
            anchor = FrameAnchor.ANCHORED,
            widthPoints = 200.0,
            wrapStyle = PictureWrapKind.SQUARE.asString()
        )
        val elements = listOf(
            shape,
            DocumentElement.Chart(id = "chart-1", chartType = ChartType.BAR),
            DocumentElement.Media(id = "media-1", sourceUri = "media://x")
        )
        val updated = elements.map { ObjectEditPolicy.updateFrame(listOf(it), it.id, frame).single() }
        assertTrue(updated.all { (it as DocumentElement).let { el ->
            when (el) {
                is DocumentElement.Shape -> el.frameStyle == frame
                is DocumentElement.Chart -> el.frameStyle == frame
                is DocumentElement.Media -> el.frameStyle == frame
                else -> false
            }
        } })
    }

    @Test
    fun `chart and diagram edits replace structured payloads`() {
        val chart = DocumentElement.Chart(id = "chart-1", chartType = ChartType.BAR)
        val updatedChart = ObjectEditPolicy.updateChart(
            listOf(chart), "chart-1", ChartType.LINE, " Trends ", listOf("Jan", "Feb"),
            listOf(ChartSeries("Sales", listOf(1.0, 2.0)))
        ).single() as DocumentElement.Chart
        assertEquals(ChartType.LINE, updatedChart.chartType)
        assertEquals("Trends", updatedChart.title)
        assertEquals(2, updatedChart.series.single().values.size)

        val diagram = DocumentElement.SmartArt(id = "smart-1")
        val updatedDiagram = ObjectEditPolicy.updateSmartArt(
            listOf(diagram), "smart-1", "cycle",
            listOf(DiagramNode("a", "A")),
            listOf(DiagramConnector("a", "a"))
        ).single() as DocumentElement.SmartArt
        assertEquals("cycle", updatedDiagram.layout)
        assertEquals("A", updatedDiagram.nodes.single().text)
    }

    @Test
    fun `unknown target returns original list instance`() {
        val original = elements()
        assertSame(original, ObjectEditPolicy.updateText(original, "missing", "x"))
    }

    private fun elements() = listOf(shape)
}
