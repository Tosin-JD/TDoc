package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.clipboard.ClipboardContent
import com.tosin.docprocessor.data.local.EditorPreferences
import com.tosin.docprocessor.data.parser.html.HtmlDocumentParser
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.MergeFormatPolicy
import com.tosin.docprocessor.domain.editor.PasteMode
import com.tosin.docprocessor.domain.editor.PasteOptionsPolicy
import com.tosin.docprocessor.domain.editor.PastePolicy
import com.tosin.docprocessor.domain.editor.PlainTextPastePolicy
import com.tosin.docprocessor.domain.editor.SelectionDeletePolicy
import com.tosin.docprocessor.domain.editor.SpanCodec
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Resolves clipboard content and applies rich or plain text pastes at the caret.
 */
class PasteCommands(
    private val session: EditorSession,
    private val clipboard: com.tosin.docprocessor.data.clipboard.ClipboardGateway,
    private val editorPreferences: EditorPreferences?
) {
    /** Clipboard snapshot captured when the paste-options sheet opens. */
    private var pendingPasteContent: ClipboardContent? = null

    private val _showPasteOptions = MutableStateFlow(false)
    val showPasteOptions: StateFlow<Boolean> = _showPasteOptions.asStateFlow()

    /**
     * Paste entry point (WF-C16/C18): reads the clipboard, picks a source
     * (TDoc-native → HTML → plain), applies the remembered [PasteMode] or
     * opens the options sheet for rich content. Plain-only clipboards paste
     * directly as [PasteMode.PLAIN_TEXT].
     */
    fun paste() {
        if (!session.canEditBlocks()) return
        val content = clipboard.read() ?: return
        pendingPasteContent = content
        val preferred = editorPreferences?.preferredPasteMode
            ?.let { runCatching { PasteMode.valueOf(it) }.getOrNull() }
        val alwaysAsk = editorPreferences?.pasteAlwaysAsk == true
        when (
            val decision = PasteOptionsPolicy.decide(
                hasRichContent = content.hasRichContent,
                preferredMode = preferred,
                alwaysAsk = alwaysAsk
            )
        ) {
            is PasteOptionsPolicy.Decision.Direct -> pasteWithMode(content, decision.mode)
            PasteOptionsPolicy.Decision.AskUser -> _showPasteOptions.value = true
        }
    }

    /** Applies [mode] to the pending (or fresh) clipboard content. */
    fun pasteWithMode(content: ClipboardContent, mode: PasteMode) {
        if (!session.canEditBlocks()) return
        pendingPasteContent = null
        _showPasteOptions.value = false
        session.scope.launch(Dispatchers.Default) {
            val blocks = resolvePasteBlocks(content, mode)
            withContext(Dispatchers.Main) { applyPasteBlocks(blocks) }
        }
    }

    /** Applies [mode] chosen in the paste-options sheet and remembers it. */
    fun pasteOptionSelected(mode: PasteMode) {
        val content = pendingPasteContent ?: return
        editorPreferences?.preferredPasteMode = mode.name
        pasteWithMode(content, mode)
    }

    fun dismissPasteOptions() {
        pendingPasteContent = null
        _showPasteOptions.value = false
    }

    fun setPreferredPasteMode(mode: PasteMode) {
        editorPreferences?.preferredPasteMode = mode.name
    }

    private suspend fun resolvePasteBlocks(
        content: ClipboardContent,
        mode: PasteMode
    ): List<PastePolicy.PasteBlock> {
        var blocks = when (mode) {
            PasteMode.PLAIN_TEXT -> PlainTextPastePolicy.toBlocks(content.plainText.orEmpty())
            PasteMode.KEEP_SOURCE, PasteMode.MERGE_FORMATTING -> {
                // TDoc-native payload wins: it round-trips every TextSpan field.
                val native = SpanCodec.decode(content.tdocPayload)
                if (native != null) {
                    PastePolicy.blocksFromClipboard(native)
                } else if (!content.html.isNullOrBlank()) {
                    runCatching {
                        val parsed = HtmlDocumentParser().parseBytes(content.html.toByteArray())
                        PastePolicy.blocksFromElements(parsed.content)
                    }.getOrElse {
                        PlainTextPastePolicy.toBlocks(content.plainText.orEmpty())
                    }
                } else {
                    PlainTextPastePolicy.toBlocks(content.plainText.orEmpty())
                }
            }
        }
        if (mode == PasteMode.MERGE_FORMATTING && blocks.isNotEmpty()) {
            blocks = MergeFormatPolicy.mergeBlocks(blocks, destinationStyleAtCaret())
        }
        return blocks
    }

    /** Style at the caret used as the merge-formatting destination. */
    private fun destinationStyleAtCaret(): com.tosin.docprocessor.data.parser.internal.models.TextSpan? {
        val state = session.uiState.value
        val elementId = state.activeSelection?.elementId ?: state.activeEditingElementId
        ?: return null
        val element = session.documentElements.firstOrNull { it.id == elementId }
            ?: return null
        return when (element) {
            is DocumentElement.Paragraph -> {
                val offset = state.activeSelection
                    ?.takeIf { it.elementId == elementId && it.collapsed }
                    ?.min ?: TextSpanPolicy.length(element.spans)
                com.tosin.docprocessor.domain.editor.CaretStylePolicy
                    .typingSpan(element.spans, offset)
            }

            else -> null
        }
    }

    /**
     * Applies resolved paste blocks at the caret/selection (WF-C16): an active
     * selection is deleted first, then [PastePolicy.insertBlocks] performs the
     * splice/split and the caret lands after the pasted content.
     */
    private fun applyPasteBlocks(blocks: List<PastePolicy.PasteBlock>) {
        if (blocks.isEmpty()) return
        val state = session.uiState.value
        var elementId = state.activeSelection?.elementId ?: state.activeEditingElementId
        ?: return
        var caretOffset = state.activeSelection
            ?.takeIf { it.elementId == elementId && it.collapsed }
            ?.min ?: run {
            val el = session.documentElements.firstOrNull { it.id == elementId }
            when (el) {
                is DocumentElement.Paragraph -> TextSpanPolicy.length(el.spans)
                is DocumentElement.SectionHeader -> el.text.length
                else -> 0
            }
        }

        // Replace an active selection first (delete-then-insert).
        val selection = state.activeSelection
        if (selection != null && selection.elementId == elementId && !selection.collapsed) {
            when (val result = SelectionDeletePolicy.delete(session.documentElements, selection)) {
                is SelectionDeletePolicy.DeleteResult.Success -> {
                    session.commitProjectedTransform("delete for paste", result.elements, refreshOutline = true)
                    elementId = result.caretElementId
                    caretOffset = result.caretOffset
                }

                else -> {
                    caretOffset = selection.min.coerceAtLeast(0)
                }
            }
        }

        val result = PastePolicy.insertBlocks(session.documentElements, elementId, caretOffset, blocks)
            ?: return
        session.commitProjectedTransform("paste", result.elements, refreshOutline = true)
        focusCaretAt(result.caretElementId, result.caretOffset, result.caretKind)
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
