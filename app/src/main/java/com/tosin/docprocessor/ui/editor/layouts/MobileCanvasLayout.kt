package com.tosin.docprocessor.ui.editor.layouts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.LocalSelectionDragController
import com.tosin.docprocessor.ui.editor.SelectionDragController
import com.tosin.docprocessor.ui.editor.input.mergeNativeBlock
import com.tosin.docprocessor.ui.editor.input.splitNativeBlock
import com.tosin.docprocessor.ui.editor.renderer.DocumentElementRenderer
import com.tosin.docprocessor.ui.editor.renderer.DocumentTextStyleMapper
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField
import com.tosin.docprocessor.ui.editor.selection.SelectionHandleOverlay
import com.tosin.docprocessor.ui.editor.selection.SelectionHighlightOverlay
import com.tosin.docprocessor.ui.editor.selection.crossSelectionDrag
import com.tosin.docprocessor.ui.editor.selection.toSelectionRect

@Composable
fun MobileCanvasLayout(
    viewModel: EditorViewModel,
    showGridlines: Boolean,
    modifier: Modifier = Modifier
) {
    val elements = viewModel.documentElements
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val textStyleMapper = remember { DocumentTextStyleMapper() }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val selectionController = LocalSelectionDragController.current
    val scope = rememberCoroutineScope()
    val listBounds = remember { mutableStateOf(Rect.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                listBounds.value = coordinates.boundsInRoot()
            }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .crossSelectionDrag(
                    controller = selectionController,
                    enabled = true,
                    listBounds = listBounds,
                    scope = scope,
                    onAutoScroll = { delta -> listState.scrollBy(delta) }
                ),
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp)
        ) {
            items(
                items = elements.withIndex()
                    .filter { MobileContentPolicy.isBodyContent(it.value) }
                    .map { it.index to it.value },
                key = { (_, element) -> element.id },
                contentType = { (_, element) -> element::class }
            ) { (index, element) ->
                when (element) {
                    is DocumentElement.Paragraph -> MobileParagraphSurface(
                        index = index,
                        element = element,
                        viewModel = viewModel,
                        uiState = uiState,
                        textStyleMapper = textStyleMapper,
                        textMeasurer = textMeasurer,
                        selectionController = selectionController
                    )

                    else -> DocumentElementRenderer(
                        element = element,
                        viewModel = viewModel,
                        isEditable = true,
                        showGridlines = showGridlines,
                        showHiddenText = uiState.showHiddenText,
                        styleCatalogue = uiState.styleCatalogue,
                        textStyleMapper = textStyleMapper
                    )
                }
            }
        }

        selectionController?.let { controller ->
            val origin = Offset(listBounds.value.left, listBounds.value.top)
            SelectionHighlightOverlay(
                registry = controller.registry,
                selection = uiState.activeSelection,
                origin = origin
            )
            SelectionHandleOverlay(
                registry = controller.registry,
                selection = uiState.activeSelection,
                controller = controller,
                origin = origin,
                listBounds = listBounds.value,
                scope = scope,
                onAutoScroll = { delta -> listState.scrollBy(delta) }
            )
        }
    }
}

@Composable
private fun MobileParagraphSurface(
    index: Int,
    element: DocumentElement.Paragraph,
    viewModel: EditorViewModel,
    uiState: EditorUiState,
    textStyleMapper: DocumentTextStyleMapper,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    selectionController: SelectionDragController?
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val density = LocalDensity.current
    val baseStyle = MaterialTheme.typography.bodyLarge
    val model = remember(
        element,
        baseStyle,
        uiState.showHiddenText,
        uiState.styleCatalogue
    ) {
        textStyleMapper.map(
            paragraph = element,
            baseStyle = baseStyle,
            isDarkMode = false,
            showHiddenText = uiState.showHiddenText,
            catalogue = uiState.styleCatalogue,
            mode = TypographyMode.MOBILE_REFLOW
        )
    }
    val labelPrefix = element.listLabel?.let { "$it " }
        ?.takeIf { model.text.text.startsWith(it) }
        .orEmpty()
    val contentLength = (model.text.length - labelPrefix.length).coerceAtLeast(0)
    val active = uiState.activeEditingElementId == element.id
    val focusRequester = remember(element.id) { FocusRequester() }
    val surfaceKey = remember(element.id) { "mobile:${element.id}" }
    val geometry = remember { MobileParagraphGeometry() }
    val contentWidth = maxWidth
    val availablePx = with(density) { contentWidth.toPx().toInt() }
    val layout = textMeasurer.measure(
        text = model.text,
        style = model.textStyle,
        constraints = Constraints(maxWidth = availablePx)
    )
    val textHeight = with(density) { layout.size.height.toDp() }
    val textTop = model.spaceBefore + 4.dp
    val rowHeight = textHeight + model.spaceBefore + model.spaceAfter + 8.dp
    val initialSelection = uiState.activeSelection
        ?.takeIf { it.elementId == element.id }
        ?.let { TextRange(it.start + labelPrefix.length, it.end + labelPrefix.length) }
        ?: TextRange(model.text.length)
    var fieldValue by remember(element.id) {
        mutableStateOf(TextFieldValue(model.text, selection = initialSelection))
    }

    LaunchedEffect(model.text) {
        if (fieldValue.composition == null && fieldValue.annotatedString != model.text) {
            val caret = fieldValue.selection.end.coerceIn(0, model.text.length)
            fieldValue = TextFieldValue(model.text, selection = TextRange(caret))
        }
    }
    LaunchedEffect(uiState.activeSelection, uiState.pendingFocusElementId, uiState.pendingFocusOffset) {
        if (fieldValue.composition != null) return@LaunchedEffect
        val selectedRange = when (val selection = uiState.activeSelection) {
            is DocumentSelection.Range -> selection
                .takeIf { it.elementId == element.id }
                ?.let { TextRange(it.min + labelPrefix.length, it.max + labelPrefix.length) }

            is DocumentSelection.Parts -> selection.sliceFor(element.id)
                ?.let { TextRange(it.min + labelPrefix.length, it.max + labelPrefix.length) }

            null -> null
        }
        val pendingRange = uiState.pendingFocusOffset
            .takeIf { uiState.pendingFocusElementId == element.id }
            ?.let { TextRange(it + labelPrefix.length) }
        val target = selectedRange ?: pendingRange
        if (target != null && target != fieldValue.selection) {
            fieldValue = fieldValue.copy(selection = target)
        }
    }
    LaunchedEffect(active) {
        if (active) focusRequester.requestFocus()
    }
    DisposableEffect(selectionController, surfaceKey) {
        onDispose { selectionController?.registry?.unregister(surfaceKey) }
    }
    SideEffect {
        selectionController?.let { controller ->
            val currentLayout = geometry.layout ?: layout
            controller.registry.registerLayout(
                surfaceKey = surfaceKey,
                elementId = element.id,
                elementIndex = controller.elementIndex(element.id),
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                layout = currentLayout,
                fieldLength = model.text.length,
                fieldOffsetStart = labelPrefix.length,
                contentStart = 0,
                contentEnd = contentLength,
                offsetBase = 0
            )
            geometry.bounds?.let { rootBounds ->
                val top = with(density) { textTop.toPx() }
                controller.registry.registerBounds(
                    surfaceKey,
                    androidx.compose.ui.geometry.Rect(
                        rootBounds.left,
                        rootBounds.top + top,
                        rootBounds.left + currentLayout.size.width,
                        rootBounds.top + top + currentLayout.size.height
                    ).toSelectionRect()
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .testTag("mobile-paragraph-${element.id}")
            .onGloballyPositioned { coordinates ->
                geometry.bounds = coordinates.boundsInRoot()
                val currentLayout = geometry.layout ?: layout
                val top = with(density) { textTop.toPx() }
                val rootTopLeft = coordinates.localToRoot(Offset(0f, top))
                selectionController?.registry?.registerBounds(
                    surfaceKey,
                    androidx.compose.ui.geometry.Rect(
                        rootTopLeft.x,
                        rootTopLeft.y,
                        rootTopLeft.x + currentLayout.size.width,
                        rootTopLeft.y + currentLayout.size.height
                    ).toSelectionRect()
                )
            }
            .pointerInput(element.id, layout, active) {
                if (!active) {
                    detectTapGestures { position ->
                        val local = Offset(position.x, position.y - with(density) { textTop.toPx() })
                        val renderedOffset = layout.getOffsetForPosition(local)
                            .coerceIn(0, model.text.length)
                        val contentOffset = (renderedOffset - labelPrefix.length)
                            .coerceIn(0, contentLength)
                        viewModel.focusCaretAt(
                            element.id,
                            contentOffset,
                            DocumentSelection.Kind.PARAGRAPH_TEXT
                        )
                    }
                }
            }
    ) {
        if (active) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalTextSelectionColors provides TextSelectionColors(
                    handleColor = Color.Transparent,
                    backgroundColor = Color.Transparent
                )
            ) {
                ThumbTextField(
                    value = fieldValue,
                    onValueChange = { newValue ->
                        if (labelPrefix.isNotEmpty() &&
                            !newValue.text.startsWith(labelPrefix)
                        ) {
                            return@ThumbTextField
                        }
                        val selectionStart = newValue.selection.start.coerceAtLeast(labelPrefix.length)
                        val selectionEnd = newValue.selection.end.coerceAtLeast(labelPrefix.length)
                        val normalized = newValue.copy(
                            selection = TextRange(selectionStart, selectionEnd)
                        )
                        fieldValue = normalized
                        viewModel.updateParagraph(
                            index = index,
                            newContent = normalized.annotatedString,
                            caretOffset = normalized.selection.end,
                            isComposing = normalized.composition != null
                        )
                        if (normalized.composition == null) {
                            reportMobileSelection(
                                viewModel,
                                element.id,
                                normalized,
                                labelPrefix.length,
                                contentLength
                            )
                        }
                    },
                    modifier = Modifier
                        .offset(y = textTop)
                        .size(width = contentWidth, height = textHeight)
                        .focusRequester(focusRequester)
                        .onGloballyPositioned { coordinates ->
                            val actual = geometry.layout ?: layout
                            val rootTopLeft = coordinates.localToRoot(Offset.Zero)
                            selectionController?.let { controller ->
                                controller.registry.registerLayout(
                                    surfaceKey = surfaceKey,
                                    elementId = element.id,
                                    elementIndex = controller.elementIndex(element.id),
                                    kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                                    layout = actual,
                                    fieldLength = actual.layoutInput.text.length,
                                    fieldOffsetStart = labelPrefix.length,
                                    contentStart = 0,
                                    contentEnd = contentLength,
                                    offsetBase = 0
                                )
                                controller.registry.registerBounds(
                                    surfaceKey,
                                    androidx.compose.ui.geometry.Rect(
                                        rootTopLeft.x,
                                        rootTopLeft.y,
                                        rootTopLeft.x + actual.size.width,
                                        rootTopLeft.y + actual.size.height
                                    ).toSelectionRect()
                                )
                            }
                        },
                    textStyle = model.textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorColor = Color.Transparent,
                    onTextLayout = { result -> geometry.layout = result },
                    onSelectionChange = { value ->
                        reportMobileSelection(
                            viewModel = viewModel,
                            elementId = element.id,
                            value = value,
                            labelLength = labelPrefix.length,
                            contentLength = contentLength
                        )
                    },
                    onNavigationKey = { value, direction ->
                        val controller = selectionController
                        controller?.moveCaret(
                            elementId = element.id,
                            contentOffset = (value.selection.min - labelPrefix.length)
                                .coerceIn(0, contentLength),
                            direction = direction,
                            surfaceKey = surfaceKey
                        ) == true
                    },
                    onSelectAll = {
                        val selected = fieldValue.copy(
                            selection = TextRange(labelPrefix.length, fieldValue.text.length)
                        )
                        fieldValue = selected
                        reportMobileSelection(
                            viewModel,
                            element.id,
                            selected,
                            labelPrefix.length,
                            contentLength
                        )
                    },
                    onFocusChanged = { hasFocus ->
                        if (hasFocus && uiState.activeEditingElementId != element.id) {
                            viewModel.setActiveEditingElement(element.id)
                        }
                    },
                    onEnterKey = { value ->
                        val offset = (value.selection.end - labelPrefix.length)
                            .coerceIn(0, contentLength)
                        if (!viewModel.splitNativeBlock(
                                element.id,
                                offset,
                                DocumentSelection.Kind.PARAGRAPH_TEXT
                            )
                        ) {
                            viewModel.splitBlockAtCaret(element.id, offset)
                        }
                        true
                    },
                    onBoundaryDelete = { value, backward ->
                        val offset = (value.selection.end - labelPrefix.length)
                            .coerceIn(0, contentLength)
                        val atBoundary = value.selection.collapsed &&
                                if (backward) offset == 0 else offset == contentLength
                        if (!atBoundary) {
                            false
                        } else {
                            if (!viewModel.mergeNativeBlock(
                                    element.id,
                                    backward,
                                    DocumentSelection.Kind.PARAGRAPH_TEXT
                                )
                            ) {
                                if (backward) viewModel.mergeBlockBackward(element.id)
                                else viewModel.mergeBlockForward(element.id)
                            }
                            true
                        }
                    }
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(0f, with(density) { textTop.toPx() })
                )
            }
        }
        }
    }
}

private fun reportMobileSelection(
    viewModel: EditorViewModel,
    elementId: String,
    value: TextFieldValue,
    labelLength: Int,
    contentLength: Int
) {
    viewModel.setActiveSelection(
        DocumentSelection(
            elementId = elementId,
            start = (value.selection.start - labelLength).coerceIn(0, contentLength),
            end = (value.selection.end - labelLength).coerceIn(0, contentLength),
            kind = DocumentSelection.Kind.PARAGRAPH_TEXT
        )
    )
}

private class MobileParagraphGeometry {
    var layout: TextLayoutResult? = null
    var bounds: Rect? = null
}
