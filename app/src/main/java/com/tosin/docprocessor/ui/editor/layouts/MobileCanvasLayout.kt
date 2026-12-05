package com.tosin.docprocessor.ui.editor.layouts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.layout.SelectionRect
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.input.mergeNativeBlock
import com.tosin.docprocessor.ui.editor.input.splitNativeBlock
import com.tosin.docprocessor.ui.editor.renderer.DocumentElementRenderer
import com.tosin.docprocessor.ui.editor.renderer.DocumentTextStyleMapper
import com.tosin.docprocessor.ui.editor.renderer.SectionHeaderElementEditor
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField
import com.tosin.docprocessor.ui.editor.selection.DocumentCaretNavigator
import com.tosin.docprocessor.ui.editor.selection.DocumentSelectionController
import com.tosin.docprocessor.ui.editor.selection.DocumentSelectionDragEvent
import com.tosin.docprocessor.ui.editor.selection.DocumentSelectionHighlightLayer
import com.tosin.docprocessor.ui.editor.selection.LocalSelectionSurfaceRegistry
import com.tosin.docprocessor.ui.editor.selection.SelectionAnchor
import com.tosin.docprocessor.ui.editor.selection.SelectionRenderAuthority
import com.tosin.docprocessor.ui.editor.selection.SelectionRenderAuthorityPolicy
import com.tosin.docprocessor.ui.editor.selection.SelectionSurfaceRegistry
import com.tosin.docprocessor.ui.editor.selection.documentSelectionDrag

@Composable
fun MobileCanvasLayout(
    viewModel: EditorViewModel,
    showGridlines: Boolean,
    modifier: Modifier = Modifier,
    selectionController: DocumentSelectionController? = null
) {
    val elements = viewModel.documentElements
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val textStyleMapper = remember { DocumentTextStyleMapper() }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // TODO10B: live selection surface registry + gesture controller.
    // TODO10C C.5: the controller may be shared with print mode so one
    // instance serves both view modes; gesture state is transient anyway.
    val selectionRegistry = remember { SelectionSurfaceRegistry() }
    val selectionController = selectionController
        ?: remember { DocumentSelectionController() }
    var selectionDragHit by remember { mutableStateOf<SelectionAnchor?>(null) }
    val rootOrigin = remember { mutableStateOf(Offset.Zero) }
    var viewportHeightPx by remember { mutableStateOf(0f) }
    var autoScrollStep by remember { mutableStateOf(0f) }
    var preGestureSelection by remember {
        mutableStateOf<DocumentSelection?>(null)
    }

    // TODO10B B.4: edge auto-scroll during a selection drag. The gesture
    // detector cannot suspend on the scroll mutex, so it reports a delta
    // per move event and this loop applies it while non-zero.
    LaunchedEffect(Unit) {
        while (true) {
            val step = autoScrollStep
            if (step != 0f) {
                listState.scroll { scrollBy(step) }
                kotlinx.coroutines.delay(16)
            } else {
                kotlinx.coroutines.delay(50)
            }
        }
    }

    // Only paragraphs mount an IME-owning field; headings/tables/etc. are
    // selectable but have no native selection surface.
    val activeElementHasField = uiState.activeEditingElementId?.let { id ->
        elements.any { it.id == id && it is DocumentElement.Paragraph }
    } ?: false
    val authority = SelectionRenderAuthorityPolicy.forSelection(
        uiState.activeSelection,
        uiState.activeEditingElementId,
        activeElementHasField
    )
    val selectionColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)

    // pointerInput(Unit) captures its lambdas once; route events through a
    // remembered state so the handler always sees the latest uiState/elements.
    val latestDragEventHandler = rememberUpdatedState { event: DocumentSelectionDragEvent ->
        when (event) {
            is DocumentSelectionDragEvent.Begin -> {
                preGestureSelection = uiState.activeSelection
                selectionController.begin(elements, event.hit)
                    ?.let { viewModel.setActiveSelection(it) }
                selectionDragHit = event.hit
            }

            is DocumentSelectionDragEvent.Move -> {
                autoScrollStep = event.scrollDeltaPx
                val hit = event.hit
                if (hit != null) {
                    selectionDragHit = hit
                    selectionController.update(elements, hit)
                        ?.let { viewModel.setActiveSelection(it) }
                }
                // null hit (margins/non-text): keep last valid focus.
            }

            DocumentSelectionDragEvent.End -> {
                selectionDragHit = null
                autoScrollStep = 0f
            }

            DocumentSelectionDragEvent.Cancel -> {
                selectionController.cancel()
                preGestureSelection?.let { viewModel.setActiveSelection(it) }
                selectionDragHit = null
                autoScrollStep = 0f
            }
        }
    }

    // Purge registry records for elements removed from the document
    // (recycling edge cases; DisposableEffect covers normal disposal).
    // TODO10D D.2: cell surfaces ("cell:$tableId:*") are retained for every
    // editable grid cell of every live table; removed tables lose theirs.
    LaunchedEffect(elements) {
        val validKeys = elements
            .filter {
                it is DocumentElement.Paragraph ||
                        (it is DocumentElement.SectionHeader && it.text.isNotBlank())
            }
            .map { "mobile:${it.id}" }
            .toMutableSet()
        elements.filterIsInstance<DocumentElement.Table>().forEach { table ->
            TableCellEditPolicy.editableGridCells(table).forEach { (row, column) ->
                validKeys += "cell:${table.id}:$row:$column"
            }
        }
        selectionRegistry.retainOnly(validKeys)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                rootOrigin.value = coordinates.boundsInRoot().topLeft
            }
            .onSizeChanged { viewportHeightPx = it.height.toFloat() }
            .documentSelectionDrag(
                hitTest = { position ->
                    selectionRegistry.hitTest(
                        position.x + rootOrigin.value.x,
                        position.y + rootOrigin.value.y
                    )
                },
                viewportHeightPx = { viewportHeightPx },
                autoScrollEdgePx = with(density) { 56.dp.toPx() },
                autoScrollMaxPx = with(density) { 14.dp.toPx() },
                onEvent = { event -> latestDragEventHandler.value(event) }
            )
    ) {
        // TODO10D D.2: cell surfaces inside DocumentTableLayout read the
        // registry through this ambient local.
        CompositionLocalProvider(LocalSelectionSurfaceRegistry provides selectionRegistry) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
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
                            selectionRegistry = selectionRegistry,
                            suppressNativeSelection =
                                authority == SelectionRenderAuthority.OVERLAY_ALL
                        )

                        is DocumentElement.SectionHeader -> MobileHeadingSurface(
                            index = index,
                            element = element,
                            uiState = uiState,
                            textStyleMapper = textStyleMapper,
                            selectionRegistry = selectionRegistry
                        )

                        else -> DocumentElementRenderer(
                            element = element,
                            viewModel = viewModel,
                            isEditable = true,
                            showGridlines = showGridlines,
                            showHiddenText = uiState.showHiddenText,
                            styleCatalogue = uiState.styleCatalogue,
                            textStyleMapper = textStyleMapper,
                            elementIndex = index
                        )
                    }
                }
            }

            if (authority == SelectionRenderAuthority.OVERLAY_ALL) {
                DocumentSelectionHighlightLayer(
                    registry = selectionRegistry,
                    selection = uiState.activeSelection,
                    origin = rootOrigin.value,
                    color = selectionColor,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * TODO10B B.2 — read-only heading surface. Headings have no IME-owning
 * field (asymmetry documented in TODO10B §2.2.5): they register selection
 * geometry so `Parts` can cover them and highlights render, but they never
 * become `activeEditingElementId`'s editable field.
 */
@Composable
private fun MobileHeadingSurface(
    index: Int,
    element: DocumentElement.SectionHeader,
    uiState: EditorUiState,
    textStyleMapper: DocumentTextStyleMapper,
    selectionRegistry: SelectionSurfaceRegistry
) {
    var textBounds by remember(element.id) { mutableStateOf<SelectionRect?>(null) }
    var textLayout by remember(element.id) { mutableStateOf<TextLayoutResult?>(null) }
    val surfaceKey = "mobile:${element.id}"
    val contentLength = SelectionGranularityPolicy.contentLength(element)

    LaunchedEffect(textBounds, textLayout, contentLength) {
        val bounds = textBounds ?: return@LaunchedEffect
        val layout = textLayout ?: return@LaunchedEffect
        selectionRegistry.registerLayout(
            surfaceKey = surfaceKey,
            elementId = element.id,
            elementIndex = index,
            kind = DocumentSelection.Kind.HEADING_TEXT,
            contentLength = contentLength,
            labelPrefixLength = 0,
            bounds = bounds,
            layoutLeft = bounds.left,
            layoutTop = bounds.top,
            layout = layout
        )
    }
    DisposableEffect(element.id) {
        onDispose { selectionRegistry.unregister(surfaceKey) }
    }

    SectionHeaderElementEditor(
        element = element,
        showHiddenText = uiState.showHiddenText,
        catalogue = uiState.styleCatalogue,
        typographyMode = TypographyMode.MOBILE_REFLOW,
        textStyleMapper = textStyleMapper,
        onTextLayout = { textLayout = it },
        onTextBounds = { left, top, right, bottom ->
            textBounds = SelectionRect(left, top, right, bottom)
        },
        modifier = Modifier.testTag("mobile-heading-${element.id}")
    )
}

@Composable
private fun MobileParagraphSurface(
    index: Int,
    element: DocumentElement.Paragraph,
    viewModel: EditorViewModel,
    uiState: EditorUiState,
    textStyleMapper: DocumentTextStyleMapper,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    selectionRegistry: SelectionSurfaceRegistry,
    suppressNativeSelection: Boolean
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
        val contentWidth = maxWidth
        val availablePx = with(density) { contentWidth.toPx().toInt() }
        val measuredLayout = textMeasurer.measure(
            text = model.text,
            style = model.textStyle,
            constraints = Constraints(maxWidth = availablePx)
        )
        val textHeight = with(density) { measuredLayout.size.height.toDp() }
        val textTop = model.spaceBefore + 4.dp
        val rowHeight = textHeight + model.spaceBefore + model.spaceAfter + 8.dp
        val textTopPx = with(density) { textTop.toPx() }

        // TODO10B B.2: surface geometry for document-level selection.
        // bounds = whole row (hit area); layout origin sits below textTop.
        var boxBounds by remember(element.id) { mutableStateOf<SelectionRect?>(null) }
        var fieldLayout by remember(element.id) { mutableStateOf<TextLayoutResult?>(null) }
        val surfaceKey = "mobile:${element.id}"
        // The field's own TextLayoutResult is preferred only while the field
        // is mounted; afterwards the measurer result is authoritative again.
        val effectiveLayout = if (active) fieldLayout ?: measuredLayout else measuredLayout
        LaunchedEffect(boxBounds, effectiveLayout, contentLength, labelPrefix.length, index) {
            val bounds = boxBounds ?: return@LaunchedEffect
            selectionRegistry.registerLayout(
                surfaceKey = surfaceKey,
                elementId = element.id,
                elementIndex = index,
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                contentLength = contentLength,
                labelPrefixLength = labelPrefix.length,
                bounds = bounds,
                layoutLeft = bounds.left,
                layoutTop = bounds.top + textTopPx,
                layout = effectiveLayout
            )
        }
        DisposableEffect(element.id) {
            onDispose { selectionRegistry.unregister(surfaceKey) }
        }

        // TODO10A A.4: a document selection must project through the same
        // slice rules as the live effect below — Range restricted to this
        // element, Parts sliced per element — with offsets clamped into the
        // field text so a stale or out-of-range selection cannot seed an
        // invalid TextRange.
        val initialSelection = when (val selection = uiState.activeSelection) {
            is DocumentSelection.Range -> selection
                .takeIf { it.elementId == element.id }
                ?.let { slice ->
                    TextRange(
                        (slice.min + labelPrefix.length).coerceIn(0, model.text.length),
                        (slice.max + labelPrefix.length).coerceIn(0, model.text.length)
                    )
                }

            is DocumentSelection.Parts -> selection.sliceFor(element.id)
                ?.let { slice ->
                    TextRange(
                        (slice.min + labelPrefix.length).coerceIn(0, model.text.length),
                        (slice.max + labelPrefix.length).coerceIn(0, model.text.length)
                    )
                }

            null -> null
        } ?: TextRange(model.text.length)
        var fieldValue by remember(element.id) {
            mutableStateOf(TextFieldValue(model.text, selection = initialSelection))
        }

        LaunchedEffect(model.text) {
            if (fieldValue.composition == null && fieldValue.annotatedString != model.text) {
                val caret = fieldValue.selection.end.coerceIn(0, model.text.length)
                fieldValue = TextFieldValue(model.text, selection = TextRange(caret))
            }
        }
        LaunchedEffect(
            uiState.activeSelection,
            uiState.pendingFocusElementId,
            uiState.pendingFocusOffset,
            active
        ) {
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
            when {
                target != null && target != fieldValue.selection ->
                    fieldValue = fieldValue.copy(selection = target)

                // No document selection targets this element: collapse any
                // stale field range instead of resurrecting it when the
                // paragraph is re-activated (TODO10A A.4).
                target == null && !fieldValue.selection.collapsed ->
                    fieldValue = fieldValue.copy(
                        selection = TextRange(fieldValue.selection.min)
                    )
            }
        }
        LaunchedEffect(active) {
            if (active) focusRequester.requestFocus()
        }

        // TODO10B B.8: boundary navigation for arrow/Home/End keys.
        val navigationKeyHandler: (Key, Boolean, Boolean) -> Boolean = handler@{ key, shift, ctrlMeta ->
            val caretRendered = fieldValue.selection.end.coerceIn(0, model.text.length)
            val caretContent = (caretRendered - labelPrefix.length)
                .coerceIn(0, contentLength)
            val caretLine = fieldLayout?.getLineForOffset(caretRendered)
            val action = DocumentCaretNavigator.actionFor(
                key = key,
                shiftPressed = shift,
                ctrlOrMetaPressed = ctrlMeta,
                elementId = element.id,
                contentOffset = caretContent,
                contentLength = contentLength,
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                isFirstLine = caretLine == 0,
                isLastLine = caretLine != null &&
                        fieldLayout != null && caretLine == fieldLayout!!.lineCount - 1,
                fieldSelectionCollapsed = fieldValue.selection.collapsed,
                selection = uiState.activeSelection,
                blocks = CrossSelectionPolicy.textBlocks(viewModel.documentElements)
            ) ?: return@handler false
            when (action) {
                is DocumentCaretNavigator.Action.PlaceCaret -> {
                    viewModel.focusCaretAt(action.elementId, action.offset, action.kind)
                    true
                }

                is DocumentCaretNavigator.Action.Extend -> {
                    val selection = CrossSelectionPolicy.selectionBetween(
                        viewModel.documentElements,
                        action.anchor,
                        action.focus
                    )
                    if (selection != null) {
                        viewModel.setActiveSelection(selection)
                        true
                    } else {
                        false
                    }
                }
            }
        }

        // TODO10B B.6: when the overlay owns the selection, suppress the
        // field's native highlight colors (handles may still render —
        // device verification pending, see TODO10B B.5 step 5).
        val fieldColors = if (suppressNativeSelection) {
            remember {
                TextSelectionColors(
                    handleColor = Color.Transparent,
                    backgroundColor = Color.Transparent
                )
            }
        } else {
            LocalTextSelectionColors.current
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .testTag("mobile-paragraph-${element.id}")
                .onGloballyPositioned { coordinates ->
                    boxBounds = coordinates.boundsInRoot().let {
                        SelectionRect(it.left, it.top, it.right, it.bottom)
                    }
                }
                .pointerInput(element.id, measuredLayout, active) {
                    if (!active) {
                        detectTapGestures { position ->
                            val local = Offset(position.x, position.y - textTopPx)
                            val renderedOffset = measuredLayout.getOffsetForPosition(local)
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
                CompositionLocalProvider(LocalTextSelectionColors provides fieldColors) {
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
                                reportMobileSelectionIfChanged(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    elementId = element.id,
                                    value = normalized,
                                    labelLength = labelPrefix.length,
                                    contentLength = contentLength,
                                    textLength = model.text.length
                                )
                            }
                        },
                        modifier = Modifier
                            .offset(y = textTop)
                            .size(width = contentWidth, height = textHeight)
                            .focusRequester(focusRequester),
                        textStyle = model.textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorColor = MaterialTheme.colorScheme.primary,
                        onTextLayout = { fieldLayout = it },
                        onNavigationKey = navigationKeyHandler,
                        onSelectionChange = { value ->
                            // TODO10B B.6: skip reporting when the field
                            // selection already equals the projected document
                            // selection — prevents a report/projection loop.
                            reportMobileSelectionIfChanged(
                                viewModel = viewModel,
                                uiState = uiState,
                                elementId = element.id,
                                value = value,
                                labelLength = labelPrefix.length,
                                contentLength = contentLength,
                                textLength = model.text.length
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
                        textLayoutResult = measuredLayout,
                        topLeft = Offset(0f, textTopPx)
                    )
                }
            }
        }
    }
}

/**
 * The field-text [TextRange] the document selection projects to for
 * [elementId], or null when no document selection covers it.
 */
private fun projectedFieldSelection(
    selection: DocumentSelection?,
    elementId: String,
    labelLength: Int,
    textLength: Int
): TextRange? {
    val slice = when (selection) {
        is DocumentSelection.Range -> selection.takeIf { it.elementId == elementId }
        is DocumentSelection.Parts -> selection.sliceFor(elementId)
        null -> null
    } ?: return null
    return TextRange(
        (slice.min + labelLength).coerceIn(0, textLength),
        (slice.max + labelLength).coerceIn(0, textLength)
    )
}

private fun reportMobileSelectionIfChanged(
    viewModel: EditorViewModel,
    uiState: EditorUiState,
    elementId: String,
    value: TextFieldValue,
    labelLength: Int,
    contentLength: Int,
    textLength: Int
) {
    val projected = projectedFieldSelection(
        uiState.activeSelection, elementId, labelLength, textLength
    )
    if (projected != null && value.selection == projected) return
    viewModel.setActiveSelection(
        DocumentSelection(
            elementId = elementId,
            start = (value.selection.start - labelLength).coerceIn(0, contentLength),
            end = (value.selection.end - labelLength).coerceIn(0, contentLength),
            kind = DocumentSelection.Kind.PARAGRAPH_TEXT
        )
    )
}
