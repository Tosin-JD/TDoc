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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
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
    pendingSelectAllElementId: String? = null,
    activeSelection: DocumentSelection? = null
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
                                onEditElement = viewModel::setActiveEditingElement,
                                onInsertObject = { kind, left, top, width, height ->
                                    viewModel.insertObjectFromDrag(kind, left, top, width, height)
                                }
                            )
                    ) {
                        val stateSelectionRects = pageModel.elements
                            .filter {
                                selectionState.intersects(it.elementId) ||
                                        selectionState.intersects(it.logicalElementId)
                            }
                            .map { Rect(it.bounds.left, it.bounds.top, it.bounds.right, it.bounds.bottom) }
                        val selectionRects = if (!isEditable) {
                            (selectionEngine.highlightRects() + stateSelectionRects).distinct()
                        } else {
                            stateSelectionRects
                        }
                        // TODO2 Phase 4: the flattened SelectionState drives the
                        // caret in the same canvas pass as highlights/content.
                        val cursorElement = if (isEditable && selectionState.cursorPosition != null) {
                            pageModel.elements.firstOrNull {
                                it.elementId == selectionState.anchorElementId ||
                                        it.logicalElementId == selectionState.anchorElementId
                            }
                        } else null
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
                                if (cursorElement != null) {
                                    val measured = cursorElement.layout
                                    val offset =
                                        selectionState.cursorPosition!!.coerceIn(0, measured?.text?.length ?: 0)
                                    if (measured != null && measured.lineCount > 0) {
                                        val line = measured.getLineForOffset(offset)
                                        drawTextCursor(
                                            x = unitConverter.ptToPx(cursorElement.bounds.left) + measured.getLineLeft(
                                                line
                                            ),
                                            y = unitConverter.ptToPx(cursorElement.bounds.top) + measured.getLineTop(
                                                line
                                            ),
                                            height = (measured.getLineBottom(line) - measured.getLineTop(line))
                                                .toFloat().coerceAtLeast(1f),
                                            color = selectionHighlightColor
                                        )
                                    }
                                }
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

                        if (isEditable && activeEditingElementId != null) {
                            val activeElement = pageModel.elements.find {
                                it.elementId == activeEditingElementId || it.logicalElementId == activeEditingElementId
                            }
                            if (activeElement != null) {
                                val logicalElement = viewModel.documentElements.firstOrNull {
                                    it.id == activeElement.logicalElementId
                                }
                                val logicalTextLength = when (logicalElement) {
                                    is DocumentElement.Paragraph -> TextSpanPolicy.length(logicalElement.spans)
                                    is DocumentElement.SectionHeader -> logicalElement.text.length
                                    else -> 0
                                }
                                val pendingCaret = if (
                                    pendingFocusElementId == activeElement.elementId ||
                                    pendingFocusElementId == activeElement.logicalElementId
                                ) pendingFocusOffset else null
                                val selectAllRequested =
                                    pendingSelectAllElementId == activeElement.elementId ||
                                            pendingSelectAllElementId == activeElement.logicalElementId
                                PageActiveEditorHost(
                                    activeElement = activeElement,
                                    logicalTextLength = logicalTextLength,
                                    pageScale = displayScale,
                                    unitConverter = unitConverter,
                                    tokens = tokens,
                                    isDarkMode = isDarkMode,
                                    caretOffset = pendingCaret,
                                    selectAllRequested = selectAllRequested,
                                    activeSelection = activeSelection,
                                    onCommitParagraph = { fieldValue ->
                                        // Split list paragraphs materialize the
                                        // label into fragment span offsets;
                                        // convert charStart/charEnd back to
                                        // master-span coordinates.
                                        val fragmentParagraph =
                                            activeElement.element as? DocumentElement.Paragraph
                                        val labelOffset = if (
                                            fragmentParagraph != null &&
                                            fragmentParagraph.listLabel == null &&
                                            logicalElement is DocumentElement.Paragraph &&
                                            logicalElement.listLabel != null
                                        ) {
                                            "${logicalElement.listLabel} ".length
                                        } else {
                                            0
                                        }
                                        viewModel.updateParagraphFragment(
                                            logicalId = activeElement.logicalElementId,
                                            fragmentIndex = activeElement.fragmentIndex,
                                            isFragment = activeElement.isFragment,
                                            charStart = activeElement.charStart,
                                            charEnd = activeElement.charEnd,
                                            updatedFragmentContent = fieldValue.annotatedString,
                                            caretOffset = fieldValue.selection.end,
                                            isComposing = fieldValue.composition != null,
                                            labelOffset = labelOffset
                                        )
                                    },
                                    onCommitHeader = { value ->
                                        // The heading field carries the full
                                        // text (hidden runs included), so the
                                        // commit maps against all spans.
                                        viewModel.updateSectionHeaderById(
                                            activeElement.elementId,
                                            value.annotatedString,
                                            caretOffset = value.selection.end,
                                            isComposing = value.composition != null,
                                            showHiddenText = true
                                        )
                                    },
                                    onSelectionChange = viewModel::setActiveSelection,
                                    onEnterKey = { caret ->
                                        viewModel.splitBlockAtCaret(activeElement.logicalElementId, caret)
                                    },
                                    onBoundaryDelete = { backward ->
                                        if (backward) {
                                            viewModel.mergeBlockBackward(activeElement.logicalElementId)
                                        } else {
                                            viewModel.mergeBlockForward(activeElement.logicalElementId)
                                        }
                                    },
                                    onSelectAllConsumed = viewModel::consumeSelectAllRequest,
                                    onPendingFocusConsumed = viewModel::consumePendingFocus
                                )
                            }
                        }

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
