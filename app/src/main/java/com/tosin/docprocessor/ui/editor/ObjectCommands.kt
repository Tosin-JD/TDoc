package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.ChartSeries
import com.tosin.docprocessor.domain.document.model.ChartType
import com.tosin.docprocessor.domain.document.model.DiagramConnector
import com.tosin.docprocessor.domain.document.model.DiagramNode
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.editor.InsertObjectKind
import com.tosin.docprocessor.domain.editor.ImageMetadataPolicy
import com.tosin.docprocessor.domain.editor.ObjectEditPolicy
import com.tosin.docprocessor.domain.editor.PictureEditPolicy
import com.tosin.docprocessor.domain.editor.PictureFormat
import com.tosin.docprocessor.domain.equation.EquationContent
import com.tosin.docprocessor.domain.equation.EquationContentDefaults
import com.tosin.docprocessor.domain.equation.EquationConversionService
import com.tosin.docprocessor.domain.equation.EquationNumberingPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Edits images, drawings, shapes, equations, charts, and media objects.
 */
class ObjectCommands(
    private val session: EditorSession,
    private val scope: CoroutineScope = session.scope
) {
    /** Sets [editingImageId] so the properties sheet knows which image it edits. */
    fun setEditingImage(imageId: String?) {
        session._uiState.value = session._uiState.value.copy(editingImageId = imageId)
    }

    /** Updates an image's alt text and caption (WF-C25). */
    fun updateImageMetadata(imageId: String, altText: String?, caption: String?) {
        if (!session.canEditBlocks()) return
        val updated = ImageMetadataPolicy.updateImage(session.documentElements, imageId, altText, caption)
        if (updated != session.documentElements) session.commitProjectedTransform("edit image", updated)
    }

    /** Applies the complete picture properties sheet (WF-I10–I14) in one undo step. */
    fun updatePictureFormat(targetId: String, format: PictureFormat) {
        if (!session.canEditBlocks()) return
        val pictureUpdate = PictureEditPolicy.update(session.documentElements, targetId, format)
        val updated = if (pictureUpdate === session.documentElements) {
            ObjectEditPolicy.updateFrame(session.documentElements, targetId, format.toFrameStyle())
        } else pictureUpdate
        if (updated != session.documentElements) session.commitProjectedTransform("edit picture", updated)
    }

    /** Convenience handler for the toolbar's wrap-mode menu (WF-I10). */
    fun setPictureWrap(targetId: String, wrapKind: PictureWrapKind) {
        if (!session.canEditBlocks()) return
        val updated = PictureEditPolicy.updateWrap(session.documentElements, targetId, wrapKind)
        if (updated != session.documentElements) session.commitProjectedTransform("change picture wrap", updated)
    }

    /** Reads the current sheet values for one picture (image or drawing). */
    fun pictureFormatFor(targetId: String): PictureFormat? = when (val el = session.documentElements.firstOrNull { it.id == targetId }) {
        is DocumentElement.Image -> PictureFormat.from(el.frameStyle, el.altText, el.caption)
        is DocumentElement.Drawing -> PictureFormat.from(el.info.frameStyle, el.info.altText, el.info.title)
        is DocumentElement.Shape -> PictureFormat.from(el.frameStyle, null, el.text)
        is DocumentElement.TextBox -> PictureFormat.from(el.frameStyle, null, el.spans.joinToString("") { it.text })
        is DocumentElement.WordArt -> PictureFormat.from(el.frameStyle, null, el.text)
        is DocumentElement.Chart -> PictureFormat.from(el.frameStyle, null, el.title)
        is DocumentElement.SmartArt -> PictureFormat.from(el.frameStyle, null, "SmartArt")
        is DocumentElement.Icon -> PictureFormat.from(el.frameStyle, null, el.iconName)
        is DocumentElement.Equation -> PictureFormat.from(el.frameStyle, null, el.latex)
        is DocumentElement.Media -> PictureFormat.from(el.frameStyle, null, el.caption)
        is DocumentElement.EmbeddedObject -> PictureFormat.from(el.frameStyle, null, el.info.description)
        else -> null
    }

    /** Inserts a new image at the active block (WF-I5). */
    fun insertImage(sourceUri: String, altText: String? = null) {
        if (!session.canEditBlocks()) return
        val index = activeInsertionIndex() ?: session.documentElements.lastIndex
        val element = DocumentElement.Image(sourceUri = sourceUri, altText = altText ?: "Picture", frameStyle = defaultFrame())
        session.commitProjectedTransform("insert image", ObjectEditPolicy.insertAfter(session.documentElements, index, element))
    }

    /** Replaces the source of the picture currently open in the properties sheet (WF-I6). */
    fun replaceImage(sourceUri: String, targetId: String? = session.uiState.value.editingImageId) {
        if (!session.canEditBlocks() || targetId == null) return
        val previousSource = (session.documentElements.firstOrNull { it.id == targetId } as? DocumentElement.Image)?.sourceUri
        val updated = ObjectEditPolicy.replaceImageSource(session.documentElements, targetId, sourceUri)
        if (updated == session.documentElements) return
        previousSource?.let { source -> session.imageLoader?.evictNow(source) }
        session.commitProjectedTransform("replace image", updated)
    }

    /** Applies a new display size in points to any framed object (WF-I7). */
    fun resizePicture(targetId: String, widthPoints: Double, heightPoints: Double) {
        if (!session.canEditBlocks()) return
        val current = frameFor(targetId) ?: return
        val updated = ObjectEditPolicy.updateFrame(
            session.documentElements, targetId,
            current.copy(
                widthPoints = widthPoints.takeIf { it.isFinite() && it > 0.0 },
                heightPoints = heightPoints.takeIf { it.isFinite() && it > 0.0 }
            )
        )
        if (updated != session.documentElements) session.commitProjectedTransform("resize picture", updated)
    }

    /** Updates crop insets or mirror flags through one mutation (WF-I8/I9). */
    fun setPictureGeometry(
        targetId: String, cropLeft: Double? = null, cropTop: Double? = null,
        cropRight: Double? = null, cropBottom: Double? = null,
        flipHorizontal: Boolean? = null, flipVertical: Boolean? = null
    ) {
        if (!session.canEditBlocks()) return
        val current = frameFor(targetId) ?: return
        val updated = ObjectEditPolicy.updateFrame(
            session.documentElements, targetId,
            current.copy(
                cropLeft = cropLeft ?: current.cropLeft, cropTop = cropTop ?: current.cropTop,
                cropRight = cropRight ?: current.cropRight, cropBottom = cropBottom ?: current.cropBottom,
                flipHorizontal = flipHorizontal ?: current.flipHorizontal, flipVertical = flipVertical ?: current.flipVertical
            )
        )
        if (updated != session.documentElements) session.commitProjectedTransform("edit picture geometry", updated)
    }

    /** Inserts one of the new object kinds at the active block. */
    fun insertObject(kind: InsertObjectKind) {
        if (!session.canEditBlocks()) return
        val index = activeInsertionIndex() ?: session.documentElements.lastIndex
        val element = createObject(kind, defaultFrame())
        session.commitProjectedTransform("insert ${ObjectEditPolicy.label(kind)}", ObjectEditPolicy.insertAfter(session.documentElements, index, element))
    }

    /** Edits rich text carried by shapes, text boxes and WordArt. */
    fun updateObjectText(targetId: String, text: String) {
        if (!session.canEditBlocks()) return
        val updated = ObjectEditPolicy.updateText(session.documentElements, targetId, text)
        if (updated != session.documentElements) session.commitProjectedTransform("edit object text", updated)
    }

    /** Applies an authored frame to any framed object. */
    fun updateObjectFrame(targetId: String, frameStyle: FrameStyle) {
        if (!session.canEditBlocks()) return
        val updated = ObjectEditPolicy.updateFrame(session.documentElements, targetId, frameStyle)
        if (updated != session.documentElements) session.commitProjectedTransform("edit object frame", updated)
    }

    /** Replaces chart data in one mutation / undo step. */
    fun updateChartData(
        targetId: String, chartType: ChartType, title: String?,
        categories: List<String>, series: List<ChartSeries>
    ) {
        if (!session.canEditBlocks()) return
        session.commitProjectedTransform("edit chart data", ObjectEditPolicy.updateChart(session.documentElements, targetId, chartType, title, categories, series))
    }

    /** Replaces SmartArt nodes/connectors in one mutation / undo step. */
    fun updateSmartArtData(
        targetId: String, layout: String?,
        nodes: List<DiagramNode>, connectors: List<DiagramConnector>
    ) {
        if (!session.canEditBlocks()) return
        session.commitProjectedTransform("edit diagram", ObjectEditPolicy.updateSmartArt(session.documentElements, targetId, layout, nodes, connectors))
    }

    fun updateEquationData(targetId: String, latex: String?, omml: String?) {
        updateEquationContent(targetId, linear = latex, latex = latex, omml = omml)
    }

    fun updateEquationContent(targetId: String, linear: String?, latex: String? = null, omml: String? = null) {
        if (!session.canEditBlocks()) return
        val normalizedLinear = linear?.trim()?.ifEmpty { null }
        val resolvedLatex = latex?.trim()?.ifEmpty { null } ?: normalizedLinear
        val resolvedOmml = omml?.trim()?.ifEmpty { null }
        val updated = ObjectEditPolicy.updateEquation(
            session.documentElements, targetId = targetId,
            latex = resolvedLatex, omml = resolvedOmml, linear = normalizedLinear ?: resolvedLatex
        )
        if (updated != session.documentElements) session.commitProjectedTransform("edit equation", updated)
    }

    fun convertEquation(targetId: String, target: EquationConversionService.Target) {
        val element = session.documentElements.filterIsInstance<DocumentElement.Equation>().firstOrNull { it.id == targetId } ?: return
        val content = EquationContent(linear = element.linear, latex = element.latex, omml = element.omml)
        val (converted, diagnostics) = EquationConversionService.convert(content, target)
        scope.launch { diagnostics.warnings.forEach { session.emit("Equation conversion: $it") } }
        updateEquationContent(targetId, linear = converted.linear, latex = converted.latex, omml = converted.omml)
    }

    fun syncEquationRepresentations(targetId: String) {
        val element = session.documentElements.filterIsInstance<DocumentElement.Equation>().firstOrNull { it.id == targetId } ?: return
        val content = EquationContent(linear = element.linear, latex = element.latex, omml = element.omml)
        val (synced, diagnostics) = EquationConversionService.sync(content)
        scope.launch { diagnostics.warnings.forEach { session.emit("Equation sync: $it") } }
        updateEquationContent(targetId, linear = synced.linear, latex = synced.latex, omml = synced.omml)
    }

    fun toggleEquationNumbering(targetId: String) {
        val element = session.documentElements.filterIsInstance<DocumentElement.Equation>().firstOrNull { it.id == targetId } ?: return
        session.commitProjectedTransform("toggle equation numbering", ObjectEditPolicy.setEquationNumbering(session.documentElements, targetId, numbered = !element.numbered))
        renumberEquations()
    }

    private fun renumberEquations() {
        val numbers = EquationNumberingPolicy.assign(session.documentElements)
        val updated = ObjectEditPolicy.updateEquationNumbers(session.documentElements, numbers)
        if (updated != session.documentElements) session.commitProjectedTransform("renumber equations", updated)
    }

    fun updateMediaData(targetId: String, sourceUri: String, mimeType: String?, caption: String?) {
        if (!session.canEditBlocks()) return
        session.commitProjectedTransform("edit media", ObjectEditPolicy.updateMedia(session.documentElements, targetId, sourceUri, mimeType, caption))
    }

    fun updateWordArtStyle(targetId: String, textStyle: TextStyle) {
        if (!session.canEditBlocks()) return
        session.commitProjectedTransform("edit wordart style", ObjectEditPolicy.updateWordArtStyle(session.documentElements, targetId, textStyle))
    }

    fun updateIconData(targetId: String, iconName: String, sourceUri: String?) {
        if (!session.canEditBlocks()) return
        session.commitProjectedTransform("edit icon", ObjectEditPolicy.updateIcon(session.documentElements, targetId, iconName, sourceUri))
    }

    fun prepareObjectInsertion(kind: InsertObjectKind) {
        session._uiState.value = session._uiState.value.copy(pendingObjectKind = kind)
    }

    fun cancelObjectInsertion() {
        if (session.uiState.value.pendingObjectKind != null) session._uiState.value = session._uiState.value.copy(pendingObjectKind = null)
    }

    fun insertObjectFromDrag(kind: InsertObjectKind, leftPoints: Double, topPoints: Double, widthPoints: Double, heightPoints: Double) {
        if (!session.canEditBlocks()) return
        val frame = defaultFrame().copy(
            anchor = FrameAnchor.ANCHORED,
            widthPoints = widthPoints.coerceAtLeast(12.0),
            heightPoints = heightPoints.coerceAtLeast(12.0),
            positionXPoints = leftPoints,
            positionYPoints = topPoints,
            wrapStyle = PictureWrapKind.SQUARE.asString()
        )
        val element = createObject(kind, frame)
        session.commitProjectedTransform("draw ${ObjectEditPolicy.label(kind)}", ObjectEditPolicy.insertAfter(session.documentElements, session.documentElements.lastIndex, element))
        session._uiState.value = session._uiState.value.copy(pendingObjectKind = null)
    }

    private fun createObject(kind: InsertObjectKind, frame: FrameStyle): DocumentElement = when (kind) {
        InsertObjectKind.SHAPE_RECTANGLE -> DocumentElement.Shape(shapeType = ShapeType.RECTANGLE, frameStyle = frame)
        InsertObjectKind.SHAPE_ELLIPSE -> DocumentElement.Shape(shapeType = ShapeType.ELLIPSE, frameStyle = frame)
        InsertObjectKind.SHAPE_LINE -> DocumentElement.Shape(shapeType = ShapeType.LINE, frameStyle = frame)
        InsertObjectKind.SHAPE_ARROW -> DocumentElement.Shape(shapeType = ShapeType.ARROW, frameStyle = frame)
        InsertObjectKind.SHAPE_FREEFORM -> DocumentElement.Shape(shapeType = ShapeType.FREEFORM, frameStyle = frame, points = listOf(0.5f to 0f, 1f to 0.4f, 0.85f to 1f, 0.15f to 1f, 0f to 0.4f))
        InsertObjectKind.TEXT_BOX -> DocumentElement.TextBox(spans = listOf(TextSpan("")), frameStyle = frame)
        InsertObjectKind.WORD_ART -> DocumentElement.WordArt(text = "WordArt", frameStyle = frame)
        InsertObjectKind.CHART -> DocumentElement.Chart(chartType = ChartType.BAR, title = "Chart", categories = listOf("A", "B", "C"), series = listOf(ChartSeries("Series 1", listOf(3.0, 5.0, 2.0))), frameStyle = frame)
        InsertObjectKind.SMART_ART -> DocumentElement.SmartArt(layout = "process", nodes = listOf(DiagramNode("n1", "Start"), DiagramNode("n2", "End")), connectors = listOf(DiagramConnector("n1", "n2")), frameStyle = frame)
        InsertObjectKind.ICON -> DocumentElement.Icon(iconName = "Star", frameStyle = frame)
        InsertObjectKind.EQUATION -> DocumentElement.Equation(linear = EquationContentDefaults.DEFAULT_LINEAR, latex = EquationContentDefaults.DEFAULT_LINEAR, frameStyle = frame)
        InsertObjectKind.MEDIA -> DocumentElement.Media(sourceUri = "media://placeholder", caption = "Media", frameStyle = frame)
    }

    private fun activeInsertionIndex(): Int? {
        val id = session.uiState.value.activeSelection?.elementId ?: session.uiState.value.activeEditingElementId
        return id?.let { targetId -> session.documentElements.indexOfFirst { it.id == targetId } }?.takeIf { it >= 0 }
    }

    private fun frameFor(targetId: String): FrameStyle? = when (val el = session.documentElements.firstOrNull { it.id == targetId }) {
        is DocumentElement.Image -> el.frameStyle
        is DocumentElement.Drawing -> el.info.frameStyle
        is DocumentElement.Shape -> el.frameStyle
        is DocumentElement.TextBox -> el.frameStyle
        is DocumentElement.WordArt -> el.frameStyle
        is DocumentElement.Chart -> el.frameStyle
        is DocumentElement.SmartArt -> el.frameStyle
        is DocumentElement.Icon -> el.frameStyle
        is DocumentElement.Equation -> el.frameStyle
        is DocumentElement.Media -> el.frameStyle
        is DocumentElement.EmbeddedObject -> el.frameStyle
        else -> null
    }

    private fun defaultFrame() = FrameStyle(
        anchor = FrameAnchor.INLINE,
        widthPoints = 144.0,
        heightPoints = 96.0,
        wrapStyle = PictureWrapKind.INLINE.asString()
    )
}
