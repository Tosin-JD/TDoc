package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter

/**
 * Dedicated, metric-matched, single-instance in-place editor for Print Layout.
 *
 * Replaces the multi-field EditablePrintOverlay. Mounts only when the user selects
 * an element to edit, applying exact pageScale to font metrics, zeroing out Compose
 * text field internal padding, and isolating list markers to prevent corruption.
 *
 * Paragraph fragments and headings delegate to [ActiveParagraphEditor] and
 * [ActiveHeaderEditor]; caret/selection plumbing lives in the helpers of
 * this package. Merge eligibility is derived by the caller
 * (`PrintLayout`).
 */
@Composable
fun ActivePrintElementEditor(
    positionedElement: PositionedElement,
    pageScale: Float,
    unitConverter: UnitConverter,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
    onCommitParagraph: (TextFieldValue) -> Unit,
    onCommitHeader: (TextFieldValue) -> Unit,
    onSelectionChange: (DocumentSelection) -> Unit = {},
    onEnterKey: (Int) -> Unit = {},
    onBoundaryDelete: (backward: Boolean) -> Unit = {},
    caretOffset: Int? = null,
    canMergeBackward: Boolean = true,
    canMergeForward: Boolean = true,
    onPendingFocusConsumed: () -> Unit = {},
    activeSelection: DocumentSelection? = null,
    selectionOffsetBase: Int = positionedElement.charStart,
    markerLabel: String? = (positionedElement.element as? DocumentElement.Paragraph)?.listLabel,
    onNavigationKey: PrintNavigationKeyHandler? = null,
    suppressNativeSelection: Boolean = false,
    modifier: Modifier = Modifier
) {
    when (val element = positionedElement.element) {
        is DocumentElement.Paragraph -> {
            ActiveParagraphEditor(
                positionedElement = positionedElement,
                paragraph = element,
                pageScale = pageScale,
                unitConverter = unitConverter,
                tokens = tokens,
                isDarkMode = isDarkMode,
                onCommitText = onCommitParagraph,
                onSelectionChange = onSelectionChange,
                onEnterKey = onEnterKey,
                onBoundaryDelete = onBoundaryDelete,
                absoluteCaretOffset = caretOffset,
                canMergeBackward = canMergeBackward,
                canMergeForward = canMergeForward,
                onPendingFocusConsumed = onPendingFocusConsumed,
                activeSelection = activeSelection,
                selectionOffsetBase = selectionOffsetBase,
                markerLabel = markerLabel,
                onNavigationKey = onNavigationKey,
                suppressNativeSelection = suppressNativeSelection,
                modifier = modifier
            )
        }

        is DocumentElement.SectionHeader -> {
            ActiveHeaderEditor(
                positionedElement = positionedElement,
                header = element,
                pageScale = pageScale,
                unitConverter = unitConverter,
                tokens = tokens,
                onCommitText = onCommitHeader,
                onSelectionChange = onSelectionChange,
                onEnterKey = onEnterKey,
                onBoundaryDelete = onBoundaryDelete,
                absoluteCaretOffset = caretOffset,
                canMergeBackward = canMergeBackward,
                canMergeForward = canMergeForward,
                onPendingFocusConsumed = onPendingFocusConsumed,
                activeSelection = activeSelection,
                onNavigationKey = onNavigationKey,
                suppressNativeSelection = suppressNativeSelection,
                modifier = modifier
            )
        }

        else -> Unit
    }
}
