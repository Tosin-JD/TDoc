package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.rAttr
import com.tosin.docprocessor.domain.document.model.ChartSeries
import com.tosin.docprocessor.domain.document.model.ChartType
import com.tosin.docprocessor.domain.document.model.DiagramConnector
import com.tosin.docprocessor.domain.document.model.DiagramNode
import org.w3c.dom.Element

/** Parses embedded chart and SmartArt diagram parts referenced from drawings. */
internal class DocxChartAndDiagramMapper(private val context: DocxMapContext) {

    internal data class ParsedChart(
        val chartType: ChartType,
        val title: String?,
        val categories: List<String>,
        val series: List<ChartSeries>
    )

    internal data class ParsedSmartArt(
        val layout: String?,
        val nodes: List<DiagramNode>,
        val connectors: List<DiagramConnector>
    )

    /** Resolves the `c:chart` relationship and parses the chart part. */
    fun parseChart(drawing: Element): ParsedChart? {
        val chartEl = drawing.descendantsNs(CHART_NS, "chart").firstOrNull() ?: return null
        val relId = chartEl.rAttr("id") ?: return null
        val target = context.relationships()[relId]?.target ?: return null
        val root = runCatching { context.opc.document(target)?.documentElement }.getOrNull() ?: return null

        val chartType = CHART_TYPE_ELEMENTS.firstNotNullOfOrNull { (type, local) ->
            if (root.descendantsNs(CHART_NS, local).isNotEmpty()) type else null
        } ?: return null

        val title = root.descendantsNs(CHART_NS, "title").firstOrNull()
            ?.let { titleEl ->
                titleEl.descendantsNs(Ns.A, "t").joinToString("") { it.textContent }
                    .ifBlank { titleEl.textContent }
            }?.trim()?.takeIf { it.isNotEmpty() }

        val sers = root.descendantsNs(CHART_NS, "ser")
        val categories = sers.firstNotNullOfOrNull { ser ->
            ser.firstNs(CHART_NS, "cat")
                ?.descendantsNs(CHART_NS, "v")
                ?.map { it.textContent.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
        }.orEmpty()
        val series = sers.mapNotNull { ser ->
            val name = ser.firstNs(CHART_NS, "tx")?.let { tx ->
                tx.descendantsNs(CHART_NS, "v").lastOrNull()?.textContent?.trim()
                    ?: tx.descendantsNs(Ns.A, "t").joinToString("") { it.textContent }.trim()
            }?.takeIf { it.isNotEmpty() } ?: "Series"
            val values = ser.firstNs(CHART_NS, "val")
                ?.descendantsNs(CHART_NS, "v")
                ?.mapNotNull { it.textContent.trim().toDoubleOrNull() }
                .orEmpty()
            if (values.isEmpty()) null else ChartSeries(name, values)
        }
        if (series.isEmpty()) return null
        return ParsedChart(chartType, title, categories, series)
    }

    /** Resolves the `dgm:relIds` data-model relationship and parses nodes/connectors. */
    fun parseSmartArt(drawing: Element): ParsedSmartArt? {
        val relIds = drawing.descendantsNs(DGM_NS, "relIds").firstOrNull() ?: return null
        val dmId = relIds.rAttr("dm") ?: return null
        val dmTarget = context.relationships()[dmId]?.target ?: return null
        val root = runCatching { context.opc.document(dmTarget)?.documentElement }.getOrNull() ?: return null
        val loTarget = relIds.rAttr("lo")?.let { context.relationships()[it]?.target }

        val nodes = root.descendantsNs(DGM_NS, "pt").mapIndexedNotNull { index, pt ->
            val id = pt.attrNs(DGM_NS, "modelId") ?: "n$index"
            val text = pt.descendantsNs(DGM_NS, "t")
                .flatMap { it.descendantsNs(Ns.A, "t") }
                .joinToString("") { it.textContent }
                .trim()
            DiagramNode(id = id, text = text)
        }
        if (nodes.isEmpty()) return null
        val connectors = root.descendantsNs(DGM_NS, "cxn").mapNotNull { cxn ->
            val from = cxn.attrNs(DGM_NS, "srcModelId") ?: cxn.attrNs(DGM_NS, "from") ?: return@mapNotNull null
            val to = cxn.attrNs(DGM_NS, "destModelId") ?: cxn.attrNs(DGM_NS, "to") ?: return@mapNotNull null
            DiagramConnector(from = from, to = to)
        }
        return ParsedSmartArt(
            layout = loTarget?.substringAfterLast('/'),
            nodes = nodes,
            connectors = connectors
        )
    }

    private companion object {
        const val CHART_NS = "http://schemas.openxmlformats.org/drawingml/2006/chart"
        const val DGM_NS = "http://schemas.openxmlformats.org/drawingml/2006/diagram"

        /** Plot-area child element → chart type, checked in order. */
        val CHART_TYPE_ELEMENTS = listOf(
            ChartType.BAR to "barChart",
            ChartType.BAR to "bar3DChart",
            ChartType.LINE to "lineChart",
            ChartType.LINE to "line3DChart",
            ChartType.PIE to "pieChart",
            ChartType.PIE to "pie3DChart",
            ChartType.AREA to "areaChart",
            ChartType.AREA to "area3DChart",
            ChartType.SCATTER to "scatterChart"
        )
    }
}
