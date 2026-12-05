package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.rendering.CanvasBlockPainter
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.InsertObjectKind
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.SelectionState
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.layout
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.selection.PrintSurfaceRegistry
import kotlin.math.min

/**
 * One printed page: canvas-rendered content, read-only selection and the
 * single active in-place editor host.
 *
 * Gestures, chrome and overlays live in dedicated siblings; this composable
 * only assembles them and forwards ViewModel intents.
 */
@Composable
fun CanvasPageView(
    pageModel: PageModel,
    pageCount: Int,
    painter: CanvasBlockPainter,
    selectionState: SelectionState = SelectionState.Empty,
    unitConverter: UnitConverter,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
    isEditable: Boolean = false,
    isDarkMode: Boolean = false,
    showObjectHandles: Boolean = false,
    printScalePercent: Int? = null,
    activeEditingElementId: String? = null,
    pendingObjectKind: InsertObjectKind? = null,
    pendingFocusElementId: String? = null,
    pendingFocusOffset: Int = 0,
    activeSelection: DocumentSelection? = null,
    selectionRegistry: PrintSurfaceRegistry? = null
) {
    val pageAspectRatio = remember(pageModel.dimensions.width, pageModel.dimensions.height) {
        pageModel.dimensions.width / pageModel.dimensions.height
    }
    val density = LocalDensity.current
    val basePageWidthPx = remember(pageModel.dimensions.width, unitConverter) {
        unitConverter.ptToPx(pageModel.dimensions.width)
    }
    val pxPerPt = remember(unitConverter) { unitConverter.ptToPx(1f) }

    val shapeDrag = remember { ShapeDragState() }

    // WF-C32: read-only selection over the canvas-rendered page text. The
    // engine re-hit-tests against the retained StaticLayouts on every drag.
    val selectionEngine = remember(pageModel, unitConverter) {
        PrintSelectionEngine(
            orderedElements = {
                pageModel.headerElements + pageModel.elements + pageModel.footerElements
            },
            unitConverter = unitConverter
        )
    }
    val clipboard = LocalClipboardManager.current
    // Page, label and edit-field colours come from the same resolved theme as
    // the chrome; no hardcoded black/white in the page surface.
    val chrome = rememberPageChromeColors(
        pageBackground = pageModel.dimensions.pageBackground,
        authoredBorderColor = pageModel.dimensions.pageBorderColor,
        isDarkMode = isDarkMode,
        highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    )
    val tokens = chrome.tokens
    val pageColor = chrome.pageColor
    val pageBorderColor = chrome.pageBorderColor
    val selectionHighlightColor = chrome.highlightColor

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        val pageWidth = minOf(maxWidth, 760.dp)
        val pageHeight = pageWidth / pageAspectRatio
        val pageWidthPx = with(density) { pageWidth.toPx() }
        val pageHeightPx = with(density) { pageHeight.toPx() }
        val basePageHeightPx = unitConverter.ptToPx(pageModel.dimensions.height)
        val displayScale = remember(pageWidthPx, pageHeightPx, basePageWidthPx, basePageHeightPx, printScalePercent) {
            val fit = min(pageWidthPx / basePageWidthPx, pageHeightPx / basePageHeightPx)
            // WF-J16: authored print scale multiplies the fit-to-page scale.
            fit * ((printScalePercent ?: 100) / 100f)
        }

        // TODO10C C.1: register this page's text fragments as selection
        // surfaces. The page surface's boundsInRoot supplies the
        // canvas-px → root-px frame; fragment records are re-projected per
        // layout pass and dropped when the page leaves the window.
        var pageRootBounds by remember(pageModel.index) {
            mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
        }
        val flatElements = viewModel.documentElements
        val surfaceSpecs = remember(pageModel, flatElements, unitConverter) {
            selectionRegistry?.let {
                PrintSurfaceProjector.forPage(
                    page = pageModel,
                    elements = flatElements,
                    ptToPx = unitConverter::ptToPx
                )
            } ?: emptyList()
        }
        LaunchedEffect(selectionRegistry, surfaceSpecs, pageModel.index) {
            val registry = selectionRegistry ?: return@LaunchedEffect
            surfaceSpecs.forEach { spec ->
                registry.registerFragment(
                    surfaceKey = spec.surfaceKey,
                    elementId = spec.elementId,
                    kind = spec.kind,
                    contentLength = spec.contentLength,
                    pageIndex = spec.pageIndex,
                    orderInPage = spec.orderInPage,
                    canvasBounds = spec.canvasBounds,
                    logicalStart = spec.logicalStart,
                    logicalEnd = spec.logicalEnd,
                    labelPrefixInLayout = spec.labelPrefixInLayout,
                    metrics = spec.metrics
                )
            }
            registry.retainPage(
                pageModel.index,
                surfaceSpecs.map { it.surfaceKey }.toSet()
            )
        }
        DisposableEffect(selectionRegistry, pageModel.index) {
            onDispose { selectionRegistry?.unregisterPage(pageModel.index) }
        }
        LaunchedEffect(selectionRegistry, pageRootBounds, displayScale, pageWidthPx, pageModel.index) {
            val registry = selectionRegistry ?: return@LaunchedEffect
            val bounds = pageRootBounds ?: return@LaunchedEffect
            if (pageWidthPx <= 0f) return@LaunchedEffect
            // ancestorScale covers the LazyColumn zoom graphicsLayer;
            // displayScale is the fit-to-page scale inside the surface.
            val ancestorScale = bounds.width / pageWidthPx
            registry.updatePageFrame(
                pageIndex = pageModel.index,
                rootLeft = bounds.left,
                rootTop = bounds.top,
                scale = ancestorScale * displayScale
            )
        }

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(pageWidth)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(pageAspectRatio)
                        .onGloballyPositioned { coordinates ->
                            pageRootBounds = coordinates.boundsInRoot()
                        }
                        .testTag("print-page-${pageModel.index}")
                        .then(
                            pageBorderColor?.let {
                                Modifier.border(1.dp, it, RectangleShape)
                            } ?: Modifier
                        ),
                    color = pageColor,
                    shape = RectangleShape,
                    shadowElevation = 6.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pageGestures(
                                isEditable = isEditable,
                                pageModel = pageModel,
                                displayScale = displayScale,
                                pxPerPt = pxPerPt,
                                pendingObjectKind = pendingObjectKind,
                                selectionEngine = selectionEngine,
                                shapeDrag = shapeDrag,
                                onEditElement = { target ->
                                    when {
                                        target == null ->
                                            viewModel.setActiveEditingElement(null)

                                        target.layoutTextOffset == null ->
                                            viewModel.setActiveEditingElement(
                                                target.positionedElement.logicalElementId
                                            )

                                        else -> {
                                            val positioned = target.positionedElement
                                            val logical = viewModel.documentElements
                                                .firstOrNull {
                                                    it.id == positioned.logicalElementId
                                                }
                                            val kind = if (
                                                positioned.element is
                                                        DocumentElement.SectionHeader
                                            ) {
                                                DocumentSelection.Kind.HEADING_TEXT
                                            } else {
                                                DocumentSelection.Kind.PARAGRAPH_TEXT
                                            }
                                            viewModel.focusCaretAt(
                                                positioned.logicalElementId,
                                                PrintFragmentResolver.layoutOffsetToDocument(
                                                    positioned,
                                                    logical,
                                                    target.layoutTextOffset
                                                ),
                                                kind
                                            )
                                        }
                                    }
                                },
                                onInsertObject = { kind, left, top, width, height ->
                                    viewModel.insertObjectFromDrag(kind, left, top, width, height)
                                }
                            )
                    ) {
                        // PositionedElement.bounds are page points; the canvas
                        // draws in renderer pixels (ptToPx), so convert each
                        // component exactly like the painters do (TODO10A A.3).
                        // TODO10C C.4: in edit mode, Paragraph/SectionHeader
                        // selections are painted per-line by the print
                        // selection overlay; block-bounds rects remain only
                        // for non-text elements (objects, tables).
                        val stateSelectionRects = pageModel.elements
                            .filter {
                                selectionState.intersects(it.elementId) ||
                                        selectionState.intersects(it.logicalElementId)
                            }
                            .filter {
                                !isEditable ||
                                        (it.element !is DocumentElement.Paragraph &&
                                                it.element !is DocumentElement.SectionHeader)
                            }
                            .map {
                                elementBoundsToPxRect(
                                    it.bounds.left,
                                    it.bounds.top,
                                    it.bounds.right,
                                    it.bounds.bottom,
                                    unitConverter::ptToPx
                                )
                            }
                        val selectionRects = if (!isEditable) {
                            (selectionEngine.highlightRects() + stateSelectionRects).distinct()
                        } else {
                            stateSelectionRects
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            withTransform({
                                scale(scaleX = displayScale, scaleY = displayScale, pivot = Offset.Zero)
                            }) {
                                pageModel.headerElements.forEach { positionedElement ->
                                    with(painter) {
                                        paint(
                                            element = positionedElement,
                                            activeEditingElementId = activeEditingElementId,
                                            isDarkMode = isDarkMode
                                        )
                                    }
                                }
                                clipRect(
                                    unitConverter.ptToPx(pageModel.dimensions.bodyRect.left),
                                    unitConverter.ptToPx(pageModel.dimensions.bodyRect.top),
                                    unitConverter.ptToPx(pageModel.dimensions.bodyRect.right),
                                    unitConverter.ptToPx(pageModel.dimensions.bodyRect.bottom)
                                ) {
                                    pageModel.elements.forEach { positionedElement ->
                                        with(painter) {
                                            paint(
                                                element = positionedElement,
                                                activeEditingElementId = activeEditingElementId,
                                                isDarkMode = isDarkMode
                                            )
                                        }
                                    }
                                }
                                pageModel.footerElements.forEach { positionedElement ->
                                    with(painter) {
                                        paint(
                                            element = positionedElement,
                                            activeEditingElementId = activeEditingElementId,
                                            isDarkMode = isDarkMode
                                        )
                                    }
                                }
                                drawSelectionHighlight(selectionRects, selectionHighlightColor)
                                if (showObjectHandles) {
                                    drawObjectHandles(pageModel.elements, unitConverter)
                                }
                                drawLineNumbers(
                                    marks = pageModel.lineNumbers,
                                    dimensions = pageModel.dimensions,
                                    unitConverter = unitConverter,
                                    pxPerPt = pxPerPt,
                                    tokens = tokens
                                )
                                drawPageBorders(
                                    dimensions = pageModel.dimensions,
                                    unitConverter = unitConverter,
                                    tokens = tokens,
                                    isDarkMode = isDarkMode,
                                    pageColorArgb = pageColor.toArgb()
                                )
                            }
                        }

                        PageInsertPreview(shapeDrag.start, shapeDrag.end)


                        PageReadOnlyAffordance(
                            modifier = Modifier.align(Alignment.TopCenter),
                            selectedText = if (!isEditable && selectionEngine.hasSelection) {
                                selectionEngine.selectedText()
                            } else {
                                null
                            },
                            onCopy = { selected ->
                                clipboard.setText(AnnotatedString(selected))
                                selectionEngine.clear()
                            }
                        )
                    }
                }

                Text(
                    text = "Page ${pageModel.displayPageNumber} of $pageCount",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(tokens.secondaryText)
                )
            }
        }
    }
}
