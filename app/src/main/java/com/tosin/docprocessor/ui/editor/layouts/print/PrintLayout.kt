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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.rendering.CanvasBlockPainter
import com.tosin.docprocessor.core.rendering.DocumentImageLoaders
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.ui.editor.EditorViewModel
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

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val coroutineScope = rememberCoroutineScope()
    val zoomAnimatable = remember { Animatable(1f) }

    // Auto-focus zoom to 1.25f when entering edit on an element
    LaunchedEffect(uiState.activeEditingElementId) {
        if (uiState.activeEditingElementId != null && zoomScale < 1.25f) {
            coroutineScope.launch {
                zoomAnimatable.snapTo(zoomScale)
                zoomAnimatable.animateTo(1.25f, animationSpec = tween(300)) {
                    zoomScale = value
                }
                viewModel.setZoomScale(zoomScale)
            }
        }
    }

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
                    CanvasPageView(
                        pageModel = page,
                        pageCount = totalPages,
                        painter = painter,
                        selectionState = selectionState,
                        unitConverter = unitConverter,
                        viewModel = viewModel,
                        isEditable = isEditable,
                        isDarkMode = isDarkMode,
                        showObjectHandles = showObjectHandles,
                        printScalePercent = viewModel.printScalePercent,
                        activeEditingElementId = uiState.activeEditingElementId,
                        pendingObjectKind = uiState.pendingObjectKind,
                        pendingFocusElementId = uiState.pendingFocusElementId,
                        pendingFocusOffset = uiState.pendingFocusOffset,
                        pendingSelectAllElementId = uiState.pendingSelectAllElementId,
                        activeSelection = uiState.activeSelection
                    )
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
