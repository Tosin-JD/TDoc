package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.rendering.CanvasBlockPainter
import com.tosin.docprocessor.core.rendering.DocumentImageLoaders
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.ui.editor.input.DocumentAccessibilityAnchor
import com.tosin.docprocessor.ui.editor.input.PrintAccessibilityActions
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.input.mergeNativeBlock
import com.tosin.docprocessor.ui.editor.input.splitNativeBlock
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun PrintLayout(
    viewModel: EditorViewModel,
    focusRequester: FocusRequester,
    isEditable: Boolean,
    isDarkMode: Boolean = false,
    showObjectHandles: Boolean = false,
    showRuler: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val unitConverter = remember(context) { UnitConverter(context) }
    val imageLoader = remember(context) { DocumentImageLoaders.forContext(context) }
    val painter = remember(viewModel, unitConverter, imageLoader) {
        CanvasBlockPainter.create(
            context = context,
            unitConverter = unitConverter,
            imageLoader = imageLoader,
            onDiagnostic = viewModel::recordRendererDiagnostic
        )
    }
    val listState = rememberLazyListState()
    val tokens = if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light
    val canvasColor by animateColorAsState(
        targetValue = Color(tokens.canvasBackground),
        label = "print-canvas"
    )

    val uiState by viewModel.uiState.collectAsState()
    val pages by viewModel.layoutPages.collectAsState()
    val selectionState by viewModel.selectionState.collectAsState()
    val anchoredPage by viewModel.layoutAnchoredPage.collectAsState()

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val coroutineScope = rememberCoroutineScope()
    val zoomAnimatable = remember { Animatable(1f) }

    // Pagination is owned by EditorViewModel + LayoutEngine (WF-U4/U5).
    // The composable only reports theme changes and visible ranges.
    LaunchedEffect(isDarkMode) {
        viewModel.onLayoutThemeChanged(isDarkMode)
        viewModel.requestLayout(force = true)
    }

    val totalPages = maxOf(
        uiState.pageLayout.pageCount,
        pages.maxOfOrNull { it.index + 1 } ?: 0
    ).coerceAtLeast(1)
    val pageDimensions = pages.firstOrNull()?.dimensions ?: PageDimensions.Default

    // P4-T12: follow the content the reader was on across a reflow.
    LaunchedEffect(anchoredPage, totalPages) {
        if (anchoredPage in 0 until totalPages) listState.scrollToItem(anchoredPage)
    }

    LaunchedEffect(listState, totalPages) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            val mostVisibleItem = visible.maxByOrNull { item ->
                (minOf(item.offset + item.size, layoutInfo.viewportEndOffset) -
                        maxOf(item.offset, layoutInfo.viewportStartOffset)).coerceAtLeast(0)
            }
            val range = if (visible.isEmpty()) {
                0..-1
            } else {
                visible.minOf { it.index }..visible.maxOf { it.index }
            }
            Triple(mostVisibleItem?.index?.plus(1), visible.size, range)
        }
            .distinctUntilChanged()
            .collect { (currentPage, _, visibleRange) ->
                viewModel.onVisiblePagesChanged(visibleRange.first, visibleRange.last)
                viewModel.onPrintPageChanged(currentPage ?: 1, totalPages)
            }
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (zoomScale * zoomChange).coerceIn(0.5f, 2.5f)
        zoomScale = newScale
        viewModel.setZoomScale(newScale)
        panOffset = if (newScale > 1f) {
            val maxPan = 400f * (newScale - 1f)
            Offset(
                x = (panOffset.x + panChange.x).coerceIn(-maxPan, maxPan),
                y = (panOffset.y + panChange.y).coerceIn(-maxPan, maxPan)
            )
        } else {
            Offset.Zero
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasColor)
            .pointerInput(isEditable) {
                detectTapGestures(
                    onDoubleTap = {
                        if (!isEditable) {
                            viewModel.enterEditMode()
                            return@detectTapGestures
                        }
                        val target = if (zoomScale > 1.2f) 1f else 1.25f
                        coroutineScope.launch {
                            zoomAnimatable.snapTo(zoomScale)
                            zoomAnimatable.animateTo(target, animationSpec = tween(250)) {
                                zoomScale = value
                            }
                            panOffset = Offset.Zero
                            viewModel.setZoomScale(target)
                        }
                    }
                )
            }
            .transformable(state = transformState),
        contentAlignment = Alignment.TopCenter
    ) {
        // WF-B26: ruler strip above the pages, sized to the first page's width.
        pages.firstOrNull()?.let { first ->
            if (showRuler) {
                PrintRuler(
                    pageWidthPt = first.dimensions.width,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                )
            }
        }
        val pagesByIndex = remember(pages) { pages.associateBy { it.index } }
        val textPositions = remember(pages) {
            pages.flatMap { page ->
                page.elements.filter {
                    it.element is DocumentElement.Paragraph ||
                            it.element is DocumentElement.SectionHeader
                }
            }
        }
        val activeId = uiState.activeEditingElementId
        val selectedLogicalRange = when (val selection = uiState.activeSelection) {
            is DocumentSelection.Range ->
                selection.takeIf { it.elementId == activeId }

            is DocumentSelection.Parts -> activeId?.let(selection::sliceFor)
            null -> null
        }
        val activeOffset = selectedLogicalRange?.end
            ?: uiState.pendingFocusOffset.takeIf {
                uiState.pendingFocusElementId == activeId
            }
        val activePosition = if (isEditable && activeId != null) {
            val candidates = textPositions.filter { it.logicalElementId == activeId }
            candidates.firstOrNull { it.elementId == activeId }
                ?: activeOffset?.let { offset ->
                    candidates.firstOrNull { positioned ->
                        val logical = viewModel.documentElements.firstOrNull {
                            it.id == positioned.logicalElementId
                        }
                        val labelOffset = if (
                            positioned.element is DocumentElement.Paragraph &&
                            positioned.element.listLabel == null &&
                            logical is DocumentElement.Paragraph &&
                            logical.listLabel != null
                        ) "${logical.listLabel} ".length else 0
                        val start = positioned.charStart - labelOffset
                        val end = positioned.charEnd - labelOffset
                        offset >= start && (offset < end ||
                                offset == end && positioned == candidates.lastOrNull())
                    }
                }
                ?: candidates.firstOrNull()
        } else null
        // P5-T08: page content is painted on a canvas, not composed as views.
        // This zero-size anchor view publishes a virtual accessibility
        // hierarchy for the visible pages (blocks, cells, copy/cut/paste and
        // page navigation) so TalkBack can walk the document.
        // The adapter reads the live element projection on demand, so the
        // hierarchy never holds a stale copy of the document.
        val accessibilityActions = remember(viewModel) { PrintAccessibilityActions(viewModel) }
        DocumentAccessibilityAnchor(
            actions = accessibilityActions,
            label = "Document, ${pages.size} pages, ${uiState.pageLayout.currentPage}"
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                },
            state = listState,
            contentPadding = PaddingValues(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items(count = totalPages, key = { index -> "page-$index" }) { index ->
                val page = pagesByIndex[index]
                if (page != null) {
                    val pageActivePosition = activePosition?.takeIf { it.pageIndex == index }
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val availableWidth = maxWidth
                        val pageWidth = minOf(availableWidth - 48.dp, 760.dp).coerceAtLeast(1.dp)
                        val pageHeight = pageWidth / (page.dimensions.width / page.dimensions.height)
                        val pageWidthPx = with(density) { pageWidth.toPx() }
                        val pageHeightPx = with(density) { pageHeight.toPx() }
                        val baseWidthPx = unitConverter.ptToPx(page.dimensions.width)
                        val baseHeightPx = unitConverter.ptToPx(page.dimensions.height)
                        val displayScale = minOf(pageWidthPx / baseWidthPx, pageHeightPx / baseHeightPx) *
                                ((viewModel.printScalePercent ?: 100) / 100f)

                        Box(modifier = Modifier.fillMaxWidth()) {
                            CanvasPageView(
                                pageModel = page,
                                pageCount = totalPages,
                                painter = painter,
                                selectionState = selectionState,
                                unitConverter = unitConverter,
                                viewModel = viewModel,
                                isEditable = isEditable && pageActivePosition == null,
                                isDarkMode = isDarkMode,
                                showObjectHandles = showObjectHandles,
                                printScalePercent = viewModel.printScalePercent,
                                activeEditingElementId = pageActivePosition?.elementId,
                                pendingObjectKind = uiState.pendingObjectKind,
                                pendingFocusElementId = uiState.pendingFocusElementId,
                                pendingFocusOffset = uiState.pendingFocusOffset,
                                pendingSelectAllElementId = uiState.pendingSelectAllElementId,
                                activeSelection = uiState.activeSelection
                            )
                            pageActivePosition?.let { positioned ->
                                val textElement = positioned.element
                                val logicalElement = viewModel.documentElements.firstOrNull {
                                    it.id == positioned.logicalElementId
                                }
                                val labelOffset = if (
                                    textElement is DocumentElement.Paragraph &&
                                    textElement.listLabel == null &&
                                    logicalElement is DocumentElement.Paragraph &&
                                    logicalElement.listLabel != null
                                ) "${logicalElement.listLabel} ".length else 0
                                val baseOffset = positioned.charStart - labelOffset
                                val activeSelection = when (val selected = uiState.activeSelection) {
                                    is DocumentSelection.Range ->
                                        selected.takeIf { it.elementId == positioned.logicalElementId }

                                    is DocumentSelection.Parts ->
                                        selected.sliceFor(positioned.logicalElementId)

                                    null -> null
                                }
                                val caretOffset = activeSelection?.end
                                    ?: uiState.pendingFocusOffset.takeIf {
                                        uiState.pendingFocusElementId == positioned.logicalElementId ||
                                                uiState.pendingFocusElementId == positioned.elementId
                                    }
                                val kind = if (textElement is DocumentElement.SectionHeader) {
                                    DocumentSelection.Kind.HEADING_TEXT
                                } else {
                                    DocumentSelection.Kind.PARAGRAPH_TEXT
                                }
                                val logicalTextLength = when (logicalElement) {
                                    is DocumentElement.Paragraph -> TextSpanPolicy.length(logicalElement.spans)
                                    is DocumentElement.SectionHeader -> logicalElement.text.length
                                    else -> 0
                                }
                                val markerLabel = when {
                                    textElement is DocumentElement.Paragraph &&
                                            textElement.listLabel != null -> textElement.listLabel

                                    labelOffset > 0 && logicalElement is DocumentElement.Paragraph ->
                                        logicalElement.listLabel

                                    else -> null
                                }
                                val pageOriginX =
                                    24.dp + (availableWidth - 48.dp - pageWidth) / 2
                                ActivePrintElementEditor(
                                    positionedElement = positioned,
                                    pageScale = displayScale,
                                    unitConverter = unitConverter,
                                    tokens = tokens,
                                    isDarkMode = isDarkMode,
                                    onCommitParagraph = { value ->
                                        viewModel.updateParagraphFragment(
                                            logicalId = positioned.logicalElementId,
                                            fragmentIndex = positioned.fragmentIndex,
                                            isFragment = positioned.isFragment,
                                            charStart = positioned.charStart,
                                            charEnd = positioned.charEnd,
                                            updatedFragmentContent = value.annotatedString,
                                            caretOffset = value.selection.end,
                                            isComposing = value.composition != null,
                                            labelOffset = labelOffset
                                        )
                                        if (value.composition == null) {
                                            viewModel.setActiveSelection(
                                                DocumentSelection(
                                                    positioned.logicalElementId,
                                                    baseOffset + value.selection.min,
                                                    baseOffset + value.selection.max,
                                                    kind
                                                )
                                            )
                                        }
                                    },
                                    onCommitHeader = { value ->
                                        viewModel.updateSectionHeaderById(
                                            positioned.logicalElementId,
                                            value.annotatedString,
                                            value.selection.end,
                                            value.composition != null,
                                            showHiddenText = false
                                        )
                                        if (value.composition == null) {
                                            viewModel.setActiveSelection(
                                                DocumentSelection(
                                                    positioned.logicalElementId,
                                                    value.selection.min,
                                                    value.selection.max,
                                                    kind
                                                )
                                            )
                                        }
                                    },
                                    onSelectionChange = viewModel::setActiveSelection,
                                    onEnterKey = { caret ->
                                        val offset = baseOffset + caret
                                        if (!viewModel.splitNativeBlock(
                                                positioned.logicalElementId,
                                                offset,
                                                kind
                                            )
                                        ) {
                                            viewModel.splitBlockAtCaret(
                                                positioned.logicalElementId,
                                                offset
                                            )
                                        }
                                    },
                                    onBoundaryDelete = { backward ->
                                        val atBoundary = if (backward) {
                                            baseOffset == 0
                                        } else {
                                            !positioned.isFragment ||
                                                    positioned.charEnd - labelOffset >= logicalTextLength
                                        }
                                        if (atBoundary && !viewModel.mergeNativeBlock(
                                                positioned.logicalElementId,
                                                backward,
                                                kind
                                            )
                                        ) {
                                            if (backward) viewModel.mergeBlockBackward(positioned.logicalElementId)
                                            else viewModel.mergeBlockForward(positioned.logicalElementId)
                                        }
                                    },
                                    caretOffset = caretOffset,
                                    canMergeBackward = baseOffset == 0,
                                    canMergeForward = !positioned.isFragment ||
                                            positioned.charEnd - labelOffset >= logicalTextLength,
                                    selectAllRequested =
                                        uiState.pendingSelectAllElementId == positioned.logicalElementId ||
                                                uiState.pendingSelectAllElementId == positioned.elementId,
                                    onSelectAllConsumed = viewModel::consumeSelectAllRequest,
                                    onPendingFocusConsumed = viewModel::consumePendingFocus,
                                    activeSelection = uiState.activeSelection,
                                    selectionOffsetBase = baseOffset,
                                    markerLabel = markerLabel,
                                    modifier = Modifier.offset(x = pageOriginX, y = 12.dp)
                                )
                            }
                        }
                    }
                } else {
                    // Fixed-size placeholder keeps scroll geometry stable while
                    // the ViewModel generates or evicts this page window.
                    Box(
                        modifier = Modifier
                            .testTag("page-placeholder-$index")
                            .fillMaxWidth()
                            .aspectRatio(pageDimensions.width / pageDimensions.height)
                            .background(Color(tokens.canvasBackground))
                    )
                }
            }
        }
    }
}
