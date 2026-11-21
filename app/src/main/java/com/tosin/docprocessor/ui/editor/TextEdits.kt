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
    var pendingFormatConsumer: ((originalSpans: List<TextSpan>, nextSpans: List<TextSpan>) -> List<TextSpan>)? = null

    fun updateParagraph(index: Int, newContent: AnnotatedString) {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val currentList = session.documentElements.toMutableList()
        if (index !in currentList.indices) return
        val element = currentList[index] as? DocumentElement.Paragraph ?: return
        val spans = AnnotatedStringMappers.toTextSpans(
            annotatedString = newContent,
            originalSpans = element.spans,
            listLabel = element.listLabel
        )
        if (spans == element.spans) return
        val nextSpans = pendingFormatConsumer?.invoke(element.spans, spans) ?: spans
        currentList[index] = element.copy(spans = nextSpans)
        session.applyMutation(currentList, "edit text", coalesceKey = "text:${element.id}")
    }

    fun updateSectionHeader(index: Int, newText: String) {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val currentList = session.documentElements.toMutableList()
        if (index !in currentList.indices) return
        val element = currentList[index] as? DocumentElement.SectionHeader ?: return
        if (element.text == newText) return
        currentList[index] = element.copy(text = newText)
        session.applyMutation(currentList, "edit heading", coalesceKey = "text:${element.id}", refreshOutline = true)
    }

    fun updateParagraphFragment(
        logicalId: String, fragmentIndex: Int, isFragment: Boolean,
        charStart: Int, charEnd: Int, updatedFragmentContent: AnnotatedString
    ) {
        if (session.uiState.value.editorMode != EditorMode.EDIT || session.uiState.value.isReadOnly) return
        val currentList = session.documentElements.toMutableList()
        val index = currentList.indexOfFirst { it.id == logicalId }
        if (index < 0) return
        val element = currentList[index] as? DocumentElement.Paragraph ?: return

        if (!isFragment || (charStart == 0 && charEnd == 0)) {
            updateParagraph(index, updatedFragmentContent)
            return
        }

        val masterSpans = element.spans
        val (_, fromStart) = AnnotatedStringMappers.splitSpans(masterSpans, charStart)
        val fragmentLength = (charEnd - charStart).coerceAtLeast(0)
        val (targetFragmentSpans, _) = AnnotatedStringMappers.splitSpans(fromStart, fragmentLength)

        val mergedSpans = ParagraphFragmentEdit.mergeFragmentEdit(
            masterSpans = element.spans,
            charStart = charStart,
            charEnd = charEnd,
            fragmentSpans = AnnotatedStringMappers.toTextSpans(
                annotatedString = updatedFragmentContent,
                originalSpans = targetFragmentSpans,
                listLabel = if (charStart == 0) element.listLabel else null
            )
        )
        if (mergedSpans == element.spans) return
        currentList[index] = element.copy(spans = mergedSpans)
        session.applyMutation(currentList, "edit text", coalesceKey = "text:$logicalId")
    }

    fun updateParagraphById(elementId: String, newContent: AnnotatedString) {
        val index = session.documentElements.indexOfFirst { it.id == elementId }
        if (index >= 0) updateParagraph(index, newContent)
    }

    fun updateSectionHeaderById(elementId: String, newText: String) {
        val index = session.documentElements.indexOfFirst { it.id == elementId }
        if (index >= 0) updateSectionHeader(index, newText)
    }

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
        session.applyMutation(elements, "split block", refreshOutline = true)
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
                session.applyMutation(result.elements, "merge blocks", refreshOutline = true)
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
        session.applyMutation(next, "insert break", refreshOutline = true)
    }

    fun moveElementById(elementId: String, targetElementIndex: Int) {
        if (!session.canEditBlocks()) return
        val from = session.documentElements.indexOfFirst { it.id == elementId }
        if (from < 0) return
        val to = BlockReorderPolicy.normalizedTarget(from, targetElementIndex, session.documentElements.size) ?: return
        session.applyMutation(DocumentEditCommands.moveBlock(session.documentElements, from, to), "move block", refreshOutline = true)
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
                session.applyMutation(
                    session.documentElements.toMutableList().also { it[index] = element.copy(spans = spans) },
                    "paste"
                )
                focusCaretAt(elementId, caret + normalized.length, DocumentSelection.Kind.PARAGRAPH_TEXT)
            }
            is DocumentElement.SectionHeader -> {
                val contentLength = element.text.length
                val hasSelection = selection != null && selection.elementId == elementId && !selection.collapsed
                val caret = if (hasSelection) {
                    selection.min.coerceIn(0, contentLength)
                } else if (selection != null && selection.elementId == elementId) {
                    selection.min.coerceIn(0, contentLength)
                } else contentLength
                val to = if (hasSelection) selection.max.coerceIn(caret, contentLength) else caret
                val newText = element.text.substring(0, caret) + normalized + element.text.substring(to)
                session.applyMutation(
                    session.documentElements.toMutableList().also { it[index] = element.copy(text = newText) },
                    "paste",
                    refreshOutline = true
                )
                focusCaretAt(elementId, caret + normalized.length, DocumentSelection.Kind.HEADING_TEXT)
            }
            else -> Unit
        }
    }

    internal fun insertedRange(original: List<TextSpan>, updated: List<TextSpan>): Pair<Int, Int>? {
        val oldText = original.joinToString("") { it.text }
        val newText = updated.joinToString("") { it.text }
        if (newText.length <= oldText.length) return null
        val prefix = commonPrefix(oldText, newText)
        val insertedLen = newText.length - oldText.length
        return prefix to (prefix + insertedLen)
    }

    private fun commonPrefix(a: String, b: String): Int {
        var i = 0
        while (i < minOf(a.length, b.length) && a[i] == b[i]) i++
        return i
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
        session._uiState.value = session._uiState.value.copy(
            activeEditingElementId = elementId,
            activeSelection = DocumentSelection(elementId, contentOffset, contentOffset, kind),
            pendingFocusElementId = elementId,
            pendingFocusOffset = contentOffset
        )
    }
}
