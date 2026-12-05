package com.tosin.docprocessor.ui.editor.layouts

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.renderer.DocumentElementRenderer
import com.tosin.docprocessor.ui.editor.renderer.DocumentTextStyleMapper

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
    modifier: Modifier = Modifier,
    selectionController: com.tosin.docprocessor.ui.editor.selection
    .DocumentSelectionController? = null
) {
    val elements = viewModel.documentElements
    val uiState by viewModel.uiState.collectAsState()
    val textStyleMapper = remember { DocumentTextStyleMapper() }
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
    val listState = rememberLazyListState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background),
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

            // Preview text is selectable/copyable. Native edit hosts own IME
            // input in edit mode and the preview renderer remains read-only.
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
            if (isEditable) {
                MobileCanvasLayout(
                    viewModel = viewModel,
                    showGridlines = showGridlines,
                    modifier = listModifier
                        .padding(horizontal = horizontalPadding),
                    selectionController = selectionController
                )
            } else {
                // Preview remains explicitly read-only; edit mode owns native text
                // hosts through MobileCanvasLayout.
                // Preview call: isEditable = false
                val previewEditable: Boolean = false
                val previewElementRendererIsEditable = previewEditable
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
            val element = item.element
            DocumentElementRenderer(
                element = element,
                viewModel = viewModel,
                isEditable = isEditable,
                showGridlines = showGridlines,
                showHiddenText = uiState.showHiddenText,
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
