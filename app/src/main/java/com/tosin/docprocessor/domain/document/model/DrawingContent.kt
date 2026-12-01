package com.tosin.docprocessor.domain.document.model

/**
 * Pure content models for the object types introduced by WF-I19–I24.
 *
 * These live in the export/document layer (rather than the editor's legacy
 * model) so both parsers and writers can share one vocabulary.
 */

enum class ChartType { BAR, LINE, PIE, AREA, SCATTER }

data class ChartSeries(
    val name: String,
    val values: List<Double>
)

data class DiagramNode(val id: String, val text: String, val level: Int = 0)

data class DiagramConnector(val from: String, val to: String)

data class OleObjectInfo(
    val kind: String,
    val programId: String? = null,
    val shapeId: String? = null,
    val description: String? = null,
    val sourceUri: String? = null
)
