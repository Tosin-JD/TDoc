package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import com.tosin.docprocessor.domain.editor.BlockMergePolicy
import com.tosin.docprocessor.domain.editor.BlockReorderPolicy
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy
import com.tosin.docprocessor.domain.editor.DocumentEditCommands
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.ListNumberingPolicy
import com.tosin.docprocessor.domain.editor.ParagraphFragmentEdit
import com.tosin.docprocessor.domain.editor.ParagraphSplitPolicy
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.style.NextParagraphStylePolicy
import com.tosin.docprocessor.ui.editor.layouts.MobileContentPolicy
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers

/**
 * Edits paragraph and section text content, breaks, and block structure.
 */
class TextEdits(
    private val session: EditorSession
) {

    /**
     * Commits a paragraph's edited field content (TODO6).
     *
     * [caretOffset] is the field-coordinate caret/selection end used only to
     * disambiguate repeated characters; [isComposing] marks IME composition
     * updates, which never consume the pending collapsed-caret format — the
     * patch is applied to inserted text but only cleared on commit.
     * [showHiddenText] overrides the session preference for surfaces (Print
     * Layout) whose field never renders hidden runs.
     */
    fun updateParagraph(
        index: Int,
        newContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false,
        showHiddenText: Boolean? = null
    ) {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val currentList = session.documentElements.toMutableList()
        if (index !in currentList.indices) return
        val element = currentList[index] as? DocumentElement.Paragraph ?: return
        val spans = AnnotatedStringMappers.toTextSpans(
            annotatedString = newContent,
            originalSpans = element.spans,
            listLabel = element.listLabel,
            caretOffset = caretOffset,
            pendingPatch = session.pendingCharacterFormat,
            pendingClearFormatting = session.pendingClearFormatting,
            showHiddenText = showHiddenText ?: session.uiState.value.showHiddenText
        )
        if (spans != element.spans) {
            commitSpansUpdate(element.id, spans, "edit text")
        }
        if (!isComposing) clearPendingFormat()
    }

    fun updateSectionHeader(index: Int, newText: String) =
        updateSectionHeader(index, AnnotatedString(newText))

    /**
     * Commits a heading's edited field content. Mirrors [updateParagraph]: the
     * [AnnotatedString] is an input event, not a style source — untouched runs
     * keep their document styles and inserted text inherits the caret run.
     */
    fun updateSectionHeader(
        index: Int,
        newContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false,
        showHiddenText: Boolean? = null
    ) {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val currentList = session.documentElements.toMutableList()
        if (index !in currentList.indices) return
        val element = currentList[index] as? DocumentElement.SectionHeader ?: return
        val originalSpans = element.contentSpans()
        val spans = AnnotatedStringMappers.toTextSpans(
            annotatedString = newContent,
            originalSpans = originalSpans,
            caretOffset = caretOffset,
            pendingPatch = session.pendingCharacterFormat,
            pendingClearFormatting = session.pendingClearFormatting,
            showHiddenText = showHiddenText ?: session.uiState.value.showHiddenText
        )
        if (spans != originalSpans || TextSpanPolicy.text(spans) != element.text) {
            commitSpansUpdate(element.id, spans, "edit heading", refreshOutline = true)
        }
        if (!isComposing) clearPendingFormat()
    }

    /**
     * Commits one print-layout fragment's edited field content.
     *
     * [charStart]/[charEnd] arrive in the fragment's rendered coordinates,
     * which include the materialized list label for split list paragraphs;
     * [labelOffset] converts them back to master-span coordinates.
     */
    fun updateParagraphFragment(
        logicalId: String, fragmentIndex: Int, isFragment: Boolean,
        charStart: Int, charEnd: Int, updatedFragmentContent: AnnotatedString,
        caretOffset: Int? = null, isComposing: Boolean = false,
        labelOffset: Int = 0
    ) {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val currentList = session.documentElements.toMutableList()
        val index = currentList.indexOfFirst { it.id == logicalId }
        if (index < 0) return
        val element = currentList[index] as? DocumentElement.Paragraph ?: return

        if (!isFragment || (charStart == 0 && charEnd == 0)) {
            // Print Layout never renders hidden runs in the fragment field.
            updateParagraph(index, updatedFragmentContent, caretOffset, isComposing, showHiddenText = false)
            return
        }

        val masterSpans = element.spans
        val masterStart = (charStart - labelOffset).coerceAtLeast(0)
        val masterEnd = (charEnd - labelOffset).coerceAtLeast(masterStart)
        val (_, fromStart) = TextSpanPolicy.splitSpans(masterSpans, masterStart)
        val fragmentLength = (masterEnd - masterStart).coerceAtLeast(0)
        val (targetFragmentSpans, _) = TextSpanPolicy.splitSpans(fromStart, fragmentLength)

        val mergedSpans = ParagraphFragmentEdit.mergeFragmentEdit(
            masterSpans = element.spans,
            charStart = masterStart,
            charEnd = masterEnd,
            fragmentSpans = AnnotatedStringMappers.toTextSpans(
                annotatedString = updatedFragmentContent,
                originalSpans = targetFragmentSpans,
                listLabel = if (charStart == 0) element.listLabel else null,
                caretOffset = caretOffset,
                pendingPatch = session.pendingCharacterFormat,
                pendingClearFormatting = session.pendingClearFormatting,
                showHiddenText = false
            )
        )
        if (mergedSpans != element.spans) {
            commitSpansUpdate(element.id, mergedSpans, "edit text")
        }
        if (!isComposing) clearPendingFormat()
    }

    fun updateParagraphById(
        elementId: String, newContent: AnnotatedString,
        caretOffset: Int? = null, isComposing: Boolean = false
    ) {
        val index = session.documentElements.indexOfFirst { it.id == elementId }
        if (index >= 0) updateParagraph(index, newContent, caretOffset, isComposing)
    }

    fun updateSectionHeaderById(
        elementId: String,
        newContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false,
        showHiddenText: Boolean? = null
    ) {
        val index = session.documentElements.indexOfFirst { it.id == elementId }
        if (index >= 0) {
            updateSectionHeader(
                index, newContent, caretOffset, isComposing,
                showHiddenText = showHiddenText
            )
        }
    }

    fun updateSectionHeaderById(elementId: String, newText: String) =
        updateSectionHeaderById(elementId, AnnotatedString(newText))

    fun splitBlockAtCaret(elementId: String, caretOffset: Int) {
        if (!session.canEditBlocks()) return
        val index = session.documentElements.indexOfFirst { it.id == elementId }
        if (index < 0) return
        val nextStyle = resolveNextParagraphStyleForSplit(session.documentElements[index])
        val result = ParagraphSplitPolicy.splitBlockAtCaret(
            session.documentElements, index, caretOffset, nextParagraphStyle = nextStyle
        ) ?: return
        val elements = ListNumberingPolicy.renderLabels(result.elements)
        session._uiState.value = session._uiState.value.copy(
            activeEditingElementId = result.secondElementId,
            pendingFocusElementId = result.secondElementId,
            pendingFocusOffset = 0
        )
        session.commitProjectedTransform("split block", elements, refreshOutline = true)
    }

    fun mergeBlockBackward(elementId: String) = mergeBlock(elementId, backward = true)
    fun mergeBlockForward(elementId: String) = mergeBlock(elementId, backward = false)

    private fun mergeBlock(elementId: String, backward: Boolean) {
        if (!session.canEditBlocks()) return
        val index = session.documentElements.indexOfFirst { it.id == elementId }
        if (index < 0) return
        val result = if (backward) {
            BlockMergePolicy.mergeBackward(session.documentElements, index)
        } else {
            BlockMergePolicy.mergeForward(session.documentElements, index)
        }
        when (result) {
            is BlockMergePolicy.MergeResult.Merged -> {
                session._uiState.value = session._uiState.value.copy(
                    activeEditingElementId = result.caretElementId,
                    pendingFocusElementId = result.caretElementId,
                    pendingFocusOffset = result.caretOffset
                )
                session.commitProjectedTransform("merge blocks", result.elements, refreshOutline = true)
            }

            BlockMergePolicy.MergeResult.Blocked -> session.emit("Cannot merge across this element")
            BlockMergePolicy.MergeResult.NotAtBoundary -> Unit
        }
    }

    fun insertBreak(kind: DocumentBreakPolicy.BreakKind) {
        insertBreak(kind, SectionBreakType.NEXT_PAGE)
    }

    fun insertBreak(kind: DocumentBreakPolicy.BreakKind, sectionType: SectionBreakType) {
        if (!session.canEditBlocks()) return
        val anchorId = session.uiState.value.activeSelection?.elementId ?: session.uiState.value.activeEditingElementId
        val index = anchorId?.let { id -> session.documentElements.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
            ?: session.documentElements.indexOfLast { MobileContentPolicy.isBodyContent(it) }
        if (index < 0) return
        val caret = session.uiState.value.activeSelection?.takeIf { it.elementId == anchorId && it.collapsed }?.end
        val next = DocumentBreakPolicy.insertBreak(session.documentElements, index, kind, caret, sectionType)
        session.commitProjectedTransform("insert break", next, refreshOutline = true)
    }

    fun moveElementById(elementId: String, targetElementIndex: Int) {
        if (!session.canEditBlocks()) return
        val from = session.documentElements.indexOfFirst { it.id == elementId }
        if (from < 0) return
        val to = BlockReorderPolicy.normalizedTarget(from, targetElementIndex, session.documentElements.size) ?: return
        val next = DocumentEditCommands.moveBlock(session.documentElements, from, to)
        session.commitProjectedTransform("move block", next, refreshOutline = true)
    }

    fun pastePlainText(text: String) {
        if (!session.canEditBlocks()) return
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        if (normalized.isEmpty()) return
        val state = session.uiState.value
        val selection = state.activeSelection
        val elementId = selection?.elementId ?: state.activeEditingElementId ?: return
        val index = session.documentElements.indexOfFirst { it.id == elementId }
        if (index < 0) return
        when (val element = session.documentElements[index]) {
            is DocumentElement.Paragraph -> {
                var spans = element.spans
                val hasSelection = selection != null && selection.elementId == elementId && !selection.collapsed
                val caret = if (hasSelection) {
                    spans = TextSpanPolicy.removeRange(spans, selection.min, selection.max)
                    selection.min.coerceIn(0, TextSpanPolicy.length(spans))
                } else if (selection != null && selection.elementId == elementId) {
                    selection.min.coerceIn(0, TextSpanPolicy.length(spans))
                } else {
                    TextSpanPolicy.length(spans)
                }
                spans = TextSpanPolicy.insertText(spans, caret, normalized)
                // Paste is a discrete edit, not a typing burst: never coalesce.
                commitSpansUpdate(elementId, spans, "paste", coalesceKey = null)
                focusCaretAt(elementId, caret + normalized.length, DocumentSelection.Kind.PARAGRAPH_TEXT)
            }

            is DocumentElement.SectionHeader -> {
                val contentSpans = element.contentSpans()
                val contentLength = TextSpanPolicy.length(contentSpans)
                val hasSelection = selection != null && selection.elementId == elementId && !selection.collapsed
                val caret = if (hasSelection) {
                    selection.min.coerceIn(0, contentLength)
                } else if (selection != null && selection.elementId == elementId) {
                    selection.min.coerceIn(0, contentLength)
                } else contentLength
                val to = if (hasSelection) selection.max.coerceIn(caret, contentLength) else caret
                var merged = TextSpanPolicy.removeRange(contentSpans, caret, to)
                merged = TextSpanPolicy.insertText(merged, caret, normalized)
                commitSpansUpdate(
                    elementId, merged, "paste",
                    refreshOutline = true, coalesceKey = null
                )
                focusCaretAt(elementId, caret + normalized.length, DocumentSelection.Kind.HEADING_TEXT)
            }

            else -> Unit
        }
    }

    /**
     * Pending collapsed-caret format is one-shot: any committed (non-IME)
     * field update consumes it — applied to inserted text inside
     * [AnnotatedStringMappers.toTextSpans] — and a no-change commit means the
     * caret moved, which also disarms it. Composition updates keep it armed
     * so the patch lands on the committed text.
     */
    private fun clearPendingFormat() {
        if (session.pendingCharacterFormat != null || session.pendingClearFormatting) {
            session.clearPendingCharacterFormat()
        }
    }

    private fun resolveNextParagraphStyleForSplit(element: DocumentElement): ParagraphStyle? {
        val catalogue = session.parsedDocument.styles
        return when (element) {
            is DocumentElement.Paragraph -> {
                if (element.listInfo != null) return null
                NextParagraphStylePolicy.resolveAfterParagraph(element, catalogue)?.style
            }

            is DocumentElement.SectionHeader -> null
            else -> null
        }
    }

    private fun focusCaretAt(elementId: String, contentOffset: Int, kind: DocumentSelection.Kind) {
        session.clearPendingCharacterFormat()
        session._uiState.value = session._uiState.value.copy(
            activeEditingElementId = elementId,
            activeSelection = DocumentSelection(elementId, contentOffset, contentOffset, kind),
            pendingFocusElementId = elementId,
            pendingFocusOffset = contentOffset
        )
    }

    /**
     * Commits edited [spans] onto the rich block addressed by [elementId].
     *
     * Flat paragraph/heading element ids are the rich block's
     * [StableNodeId] (path-derived or source-anchor native id), so the update
     * targets the block directly instead of round-tripping the whole flat
     * list through the migration adapter (P5-T05). Elements whose id does
     * not resolve to an editable rich block — richBlock carriers such as note
     * separators and suppressed index entries — are a no-op, matching the
     * previous adapter behaviour where their flat span edits were ignored.
     */
    private fun commitSpansUpdate(
        elementId: String,
        spans: List<TextSpan>,
        label: String,
        refreshOutline: Boolean = false,
        coalesceKey: String? = "text:$elementId"
    ) {
        session.commitRichSpanUpdates(
            label,
            mapOf(elementId to spans),
            refreshOutline,
            coalesceKey
        )
    }
}
