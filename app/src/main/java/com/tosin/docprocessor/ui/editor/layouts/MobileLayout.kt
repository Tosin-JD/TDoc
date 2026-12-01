package com.tosin.docprocessor.ui.editor.layouts

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.LocalSelectionDragController
import com.tosin.docprocessor.ui.editor.renderer.DocumentElementRenderer
import com.tosin.docprocessor.ui.editor.renderer.DocumentTextStyleMapper
import com.tosin.docprocessor.ui.editor.selection.SelectionHandleOverlay
import com.tosin.docprocessor.ui.editor.selection.SelectionHighlightOverlay
import com.tosin.docprocessor.ui.editor.selection.crossSelectionDrag

/** A body element plus its index in the full element list (used for edits). */
private data class MobileListItem(
    val index: Int,
    val element: DocumentElement
)

/**
 * Reflowing mobile reading/editing surface.
 *
 * The list shows only [MobileContentPolicy] body content, in document order,
 * wrapped to the available width. Layout control data and metadata records stay
 * out of the list entirely. Horizontal padding adapts to the window width and
 * avoids display cutouts in landscape; the background follows the one resolved
 * app theme and animates when it changes.
 */
@Composable
fun MobileLayout(
    viewModel: EditorViewModel,
    focusRequester: FocusRequester,
    isEditable: Boolean,
    maxContentWidth: androidx.compose.ui.unit.Dp = 840.dp,
    showFormattingMarks: Boolean = false,
    showGridlines: Boolean = true,
    modifier: Modifier = Modifier
) {
    val elements = viewModel.documentElements
    val uiState by viewModel.uiState.collectAsState()
    val textStyleMapper = remember { DocumentTextStyleMapper() }
    val selectionController = LocalSelectionDragController.current
    val listItems by remember(elements) {
        derivedStateOf {
            elements.withIndex()
                .filter { MobileContentPolicy.isBodyContent(it.value) }
                .map { MobileListItem(index = it.index, element = it.value) }
        }
    }
    val background by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surface,
        label = "mobile-background"
    )
    var containerTopLeft by remember { mutableStateOf(Offset.Zero) }
    val listState = rememberLazyListState()
    val listBounds = remember { mutableStateOf(Rect.Zero) }
    val gestureScope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .onGloballyPositioned { containerTopLeft = it.boundsInRoot().topLeft },
        contentAlignment = Alignment.TopCenter
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                )
        ) {
            val horizontalPadding = when {
                maxWidth >= 840.dp -> 48.dp
                maxWidth >= 600.dp -> 32.dp
                else -> 20.dp
            }

            // WF-C32: preview text is selectable/copyable. SelectionContainer
            // wraps the whole list so a selection can span sibling blocks;
            // in edit mode ThumbTextField provides its own selection UI.
            val listModifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = maxContentWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .focusRequester(focusRequester)
                .testTag("mobile-editor-list")
                .pointerInput(isEditable) {
                    if (!isEditable) detectTapGestures(onDoubleTap = { viewModel.enterEditMode() })
                }
                .onGloballyPositioned { listBounds.value = it.boundsInRoot() }
                .crossSelectionDrag(selectionController, isEditable, listBounds, gestureScope) { delta ->
                    if (delta != 0f) listState.scrollBy(delta)
                }
            if (isEditable) {
                LazyColumn(
                    modifier = listModifier,
                    state = listState,
                    contentPadding = listPadding(horizontalPadding)
                ) {
                    mobileItems(
                        listItems, viewModel, isEditable, showFormattingMarks, showGridlines, uiState, textStyleMapper
                    )
                }
            } else {
                SelectionContainer(modifier = listModifier) {
                    LazyColumn(
                        state = listState,
                        contentPadding = listPadding(horizontalPadding)
                    ) {
                        mobileItems(
                            listItems,
                            viewModel,
                            isEditable,
                            showFormattingMarks,
                            showGridlines,
                            uiState,
                            textStyleMapper
                        )
                    }
                }
            }
        }
        // WF-C3/C13: one canvas owns edit-mode selection paint across all blocks,
        // drawn above the list without intercepting pointer events.
        if (isEditable && selectionController != null) {
            SelectionHighlightOverlay(
                registry = selectionController.registry,
                selection = uiState.activeSelection,
                origin = containerTopLeft
            )
            SelectionHandleOverlay(
                registry = selectionController.registry,
                selection = uiState.activeSelection,
                controller = selectionController,
                origin = containerTopLeft,
                listBounds = listBounds.value,
                scope = gestureScope,
                onAutoScroll = { delta -> listState.scrollBy(delta) }
            )
        }
    }
}

private fun listPadding(horizontal: androidx.compose.ui.unit.Dp) = PaddingValues(
    start = horizontal,
    end = horizontal,
    top = 12.dp,
    bottom = 32.dp
)

private fun androidx.compose.foundation.lazy.LazyListScope.mobileItems(
    listItems: List<MobileListItem>,
    viewModel: EditorViewModel,
    isEditable: Boolean,
    showFormattingMarks: Boolean,
    showGridlines: Boolean,
    uiState: EditorUiState,
    textStyleMapper: DocumentTextStyleMapper
) {
    items(
        items = listItems,
        key = { item -> item.element.id },
        contentType = { item -> item.element::class }
    ) { item ->
        Column(modifier = Modifier.fillMaxWidth()) {
            DocumentElementRenderer(
                element = item.element,
                index = item.index,
                viewModel = viewModel,
                isEditable = isEditable,
                showGridlines = showGridlines,
                showHiddenText = uiState.showHiddenText,
                activeSelection = uiState.activeSelection,
                pendingFocusElementId = uiState.pendingFocusElementId,
                pendingFocusOffset = uiState.pendingFocusOffset,
                pendingSelectAllElementId = uiState.pendingSelectAllElementId,
                styleCatalogue = uiState.styleCatalogue,
                textStyleMapper = textStyleMapper
            )
            // WF-B27: optional pilcrow after each block in preview.
            if (showFormattingMarks && !isEditable) {
                Text(
                    text = com.tosin.docprocessor.domain.editor.FormattingMarksPolicy.PARAGRAPH_MARK,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}
