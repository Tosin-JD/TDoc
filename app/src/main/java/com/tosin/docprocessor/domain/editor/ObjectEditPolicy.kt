package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.model.DocumentElement

/** Kinds of object that can be inserted from the editor toolbar (WF-I15–I24). */
enum class InsertObjectKind {
    SHAPE_RECTANGLE,
    SHAPE_ELLIPSE,
    SHAPE_LINE,
    SHAPE_ARROW,
    SHAPE_FREEFORM,
    TEXT_BOX,
    WORD_ART,
    CHART,
    SMART_ART,
    ICON,
    EQUATION,
    MEDIA
}

/** Immutable edits for shapes and other framed objects (WF-I15–I24). */
object ObjectEditPolicy {

    fun insertAfter(
        elements: List<DocumentElement>,
        afterIndex: Int,
        element: DocumentElement
    ): List<DocumentElement> {
        val index = afterIndex.coerceIn(-1, elements.lastIndex + 1) + 1
        return elements.toMutableList().also { it.add(index, element) }
    }

    /** Replaces the text payload of shapes, text boxes and WordArt. */
    fun updateText(
        elements: List<DocumentElement>,
        targetId: String,
        text: String
    ): List<DocumentElement> {
        var changed = false
        val updated = elements.map { element ->
            when (element) {
                is DocumentElement.Shape -> if (element.id == targetId) {
                    changed = true
                    element.copy(text = text)
                } else element

                is DocumentElement.TextBox -> if (element.id == targetId) {
                    changed = true
                    element.copy(spans = listOf(com.tosin.docprocessor.data.parser.internal.models.TextSpan(text)))
                } else element

                is DocumentElement.WordArt -> if (element.id == targetId) {
                    changed = true
                    element.copy(text = text)
                } else element

                else -> element
            }
        }
        return if (changed) updated else elements
    }

    /** Applies a complete authored frame to any framed object, including pictures. */
    fun updateFrame(
        elements: List<DocumentElement>,
        targetId: String,
        frameStyle: FrameStyle
    ): List<DocumentElement> = elements.map { element ->
        when (element) {
            is DocumentElement.Image -> if (element.id == targetId) {
                element.copy(frameStyle = frameStyle, wrapKind = frameStyle.wrapKind)
            } else element

            is DocumentElement.Drawing -> if (element.id == targetId) {
                element.copy(info = element.info.copy(frameStyle = frameStyle))
            } else element

            is DocumentElement.Shape -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            is DocumentElement.TextBox -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            is DocumentElement.WordArt -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            is DocumentElement.Chart -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            is DocumentElement.SmartArt -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            is DocumentElement.Icon -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            is DocumentElement.Equation -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            is DocumentElement.Media -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            is DocumentElement.EmbeddedObject -> if (element.id == targetId) element.copy(frameStyle = frameStyle) else element
            else -> element
        }
    }

    fun updateChart(
        elements: List<DocumentElement>,
        targetId: String,
        chartType: com.tosin.docprocessor.domain.document.model.ChartType,
        title: String?,
        categories: List<String>,
        series: List<com.tosin.docprocessor.domain.document.model.ChartSeries>
    ): List<DocumentElement> = elements.map { element ->
        if (element is DocumentElement.Chart && element.id == targetId) {
            element.copy(
                chartType = chartType,
                title = title?.trim()?.ifEmpty { null },
                categories = categories,
                series = series
            )
        } else element
    }

    /** Updates WordArt fill/outline styling (WF-O9). */
    fun updateWordArtStyle(
        elements: List<DocumentElement>,
        targetId: String,
        textStyle: com.tosin.docprocessor.domain.document.model.style.TextStyle
    ): List<DocumentElement> = elements.map { element ->
        if (element is DocumentElement.WordArt && element.id == targetId) {
            element.copy(textStyle = element.textStyle.mergedWith(textStyle))
        } else element
    }

    fun updateSmartArt(
        elements: List<DocumentElement>,
        targetId: String,
        layout: String?,
        nodes: List<com.tosin.docprocessor.domain.document.model.DiagramNode>,
        connectors: List<com.tosin.docprocessor.domain.document.model.DiagramConnector>
    ): List<DocumentElement> = elements.map { element ->
        if (element is DocumentElement.SmartArt && element.id == targetId) {
            element.copy(
                layout = layout?.trim()?.ifEmpty { null },
                nodes = nodes,
                connectors = connectors
            )
        } else element
    }

    fun updateEquation(
        elements: List<DocumentElement>,
        targetId: String,
        latex: String?,
        omml: String?,
        linear: String? = latex
    ): List<DocumentElement> = elements.map { element ->
        if (element is DocumentElement.Equation && element.id == targetId) {
            element.copy(
                latex = latex?.trim()?.ifEmpty { null },
                linear = linear?.trim()?.ifEmpty { null },
                omml = omml?.trim()?.ifEmpty { null }
            )
        } else element
    }

    /** WF-P6: toggles equation numbering and ensures a stable anchor name. */
    fun setEquationNumbering(
        elements: List<DocumentElement>,
        targetId: String,
        numbered: Boolean,
        anchorName: String? = null
    ): List<DocumentElement> = elements.map { element ->
        if (element is DocumentElement.Equation && element.id == targetId) {
            element.copy(
                numbered = numbered,
                anchorName = if (numbered) {
                    anchorName?.takeIf { it.isNotBlank() }
                        ?: element.anchorName?.takeIf { it.isNotBlank() }
                        ?: com.tosin.docprocessor.domain.equation.EquationNumberingPolicy.anchorFor(targetId, null)
                } else element.anchorName
            )
        } else element
    }

    /** WF-P6: writes recomputed display numbers onto numbered equations. */
    fun updateEquationNumbers(
        elements: List<DocumentElement>,
        numbers: Map<String, String>
    ): List<DocumentElement> = elements.map { element ->
        if (element is DocumentElement.Equation) {
            element.copy(number = numbers[element.id])
        } else element
    }

    fun updateMedia(
        elements: List<DocumentElement>,
        targetId: String,
        sourceUri: String,
        mimeType: String?,
        caption: String?
    ): List<DocumentElement> = elements.map { element ->
        if (element is DocumentElement.Media && element.id == targetId) {
            element.copy(
                sourceUri = sourceUri,
                mimeType = mimeType?.trim()?.ifEmpty { null },
                caption = caption?.trim()?.ifEmpty { null }
            )
        } else element
    }

    fun updateIcon(
        elements: List<DocumentElement>,
        targetId: String,
        iconName: String,
        sourceUri: String?
    ): List<DocumentElement> = elements.map { element ->
        if (element is DocumentElement.Icon && element.id == targetId) {
            element.copy(
                iconName = iconName.trim().ifEmpty { "Icon" },
                sourceUri = sourceUri?.trim()?.ifEmpty { null }
            )
        } else element
    }

    /** Replaces an image source while preserving its authored frame and metadata. */
    fun replaceImageSource(
        elements: List<DocumentElement>,
        targetId: String,
        sourceUri: String
    ): List<DocumentElement> = elements.map { element ->
        when (element) {
            is DocumentElement.Image -> if (element.id == targetId) {
                element.copy(sourceUri = sourceUri)
            } else element

            is DocumentElement.Icon -> if (element.id == targetId) {
                element.copy(sourceUri = sourceUri)
            } else element

            is DocumentElement.Media -> if (element.id == targetId) {
                element.copy(sourceUri = sourceUri)
            } else element

            else -> element
        }
    }

    fun label(kind: InsertObjectKind): String = when (kind) {
        InsertObjectKind.SHAPE_RECTANGLE -> "Rectangle"
        InsertObjectKind.SHAPE_ELLIPSE -> "Ellipse"
        InsertObjectKind.SHAPE_LINE -> "Line"
        InsertObjectKind.SHAPE_ARROW -> "Arrow"
        InsertObjectKind.SHAPE_FREEFORM -> "Freeform"
        InsertObjectKind.TEXT_BOX -> "Text box"
        InsertObjectKind.WORD_ART -> "WordArt"
        InsertObjectKind.CHART -> "Chart"
        InsertObjectKind.SMART_ART -> "SmartArt"
        InsertObjectKind.ICON -> "Icon"
        InsertObjectKind.EQUATION -> "Equation"
        InsertObjectKind.MEDIA -> "Media"
    }
}
