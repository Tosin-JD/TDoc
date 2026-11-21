package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.local.EditorPreferences
import com.tosin.docprocessor.domain.editor.CharacterFormatPolicy
import com.tosin.docprocessor.domain.editor.CharacterFormatStatePolicy
import com.tosin.docprocessor.domain.editor.ClearFormattingPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.FormatTriState
import com.tosin.docprocessor.domain.formatting.CaseTransformPolicy
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterFormatSnapshot
import com.tosin.docprocessor.domain.formatting.CharacterStylePolicy
import com.tosin.docprocessor.domain.formatting.FormatPainterPolicy
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Applies character formatting, styles, and case transformations to document text.
 */
class CharacterFormatCommands(
    private val session: EditorSession,
    private val editorPreferences: EditorPreferences? = session.editorPreferences
) {
    internal var pendingCharacterFormat: CharacterFormat? = null
    internal var pendingClearFormatting = false
    private var formatPainterSnapshot: CharacterFormatSnapshot? = null
    private var formatPainterSticky = false

    init {
        editorPreferences?.let { prefs ->
            if (session.uiState.value.showHiddenText != prefs.showHiddenText) {
                session._uiState.value = session._uiState.value.copy(showHiddenText = prefs.showHiddenText)
            }
        }
    }

    /** Persisted reveal-hidden-text toggle (WF-D16). */
    fun toggleShowHiddenText() {
        val next = !session.uiState.value.showHiddenText
        session._uiState.value = session._uiState.value.copy(showHiddenText = next)
        editorPreferences?.showHiddenText = next
    }

    /**
     * Applies a character-format patch to the active selection (WF-D21).
     * Collapsed selections arm a pending format for the next typed text.
     */
    fun applyCharacterFormat(patch: CharacterFormat) {
        if (!session.canEditBlocks() || patch.isEmpty) return
        val sel = session.uiState.value.activeSelection ?: return
        val parts = when (sel) {
            is DocumentSelection.Range -> listOf(sel)
            is DocumentSelection.Parts -> sel.parts
        }
        var mutated = false
        val newElements = session.documentElements.map { element ->
            if (element !is DocumentElement.Paragraph) return@map element
            val ranges = parts.filter { it.elementId == element.id }
            if (ranges.isEmpty()) return@map element
            var spans = element.spans
            var touched = false
            ranges.forEach { range ->
                if (range.collapsed) {
                    pendingCharacterFormat = mergePendingFormat(patch)
                } else {
                    spans = CharacterFormatPolicy.apply(spans, range.min, range.max, patch)
                    touched = true
                }
            }
            if (touched) {
                mutated = true
                element.copy(spans = spans)
            } else element
        }
        if (mutated) {
            pendingCharacterFormat = null
            pendingClearFormatting = false
            session.applyMutation(newElements, "character format", coalesceKey = "format:${sel.elementId}")
        }
        session.refreshCharacterFormatState()
    }

    private fun mergePendingFormat(patch: CharacterFormat): CharacterFormat {
        val caret = session.uiState.value.activeSelection
        val base = caret?.let { sel ->
            session.documentElements.firstOrNull { it.id == sel.elementId }
                ?.let { it as? DocumentElement.Paragraph }
                ?.let { p ->
                    CharacterFormatStatePolicy.effective(p.spans, sel.min, sel.max)
                }
        }
        var out = patch
        patch.bold?.let { want ->
            val current = base?.bold == FormatTriState.ON
            if (want == current) out = out.copy(bold = null) else out = out.copy(bold = want)
        }
        return out
    }

    /** Clears direct character formatting over the selection (WF-D27). */
    fun clearCharacterFormatting() {
        if (!session.canEditBlocks()) return
        val sel = session.uiState.value.activeSelection ?: return
        val parts = when (sel) {
            is DocumentSelection.Range -> listOf(sel)
            is DocumentSelection.Parts -> sel.parts
        }
        var mutated = false
        val newElements = session.documentElements.map { element ->
            if (element !is DocumentElement.Paragraph) return@map element
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@map element
            var spans = element.spans
            ranges.forEach { r ->
                spans = ClearFormattingPolicy.apply(spans, r.min, r.max)
            }
            mutated = true
            element.copy(spans = spans)
        }
        val allCollapsed = parts.all { it.collapsed }
        if (allCollapsed) {
            pendingClearFormatting = true
            pendingCharacterFormat = null
        } else if (mutated) {
            pendingClearFormatting = false
            session.applyMutation(newElements, "clear formatting", coalesceKey = "format:${sel.elementId}")
        }
        session.refreshCharacterFormatState()
    }

    /** Change-case transform over the selection (WF-D29). */
    fun changeCase(transform: CaseTransformPolicy.CaseTransform) {
        if (!session.canEditBlocks()) return
        val sel = session.uiState.value.activeSelection ?: return
        val parts = when (sel) {
            is DocumentSelection.Range -> listOf(sel)
            is DocumentSelection.Parts -> sel.parts
        }
        var mutated = false
        val newElements = session.documentElements.map { element ->
            if (element !is DocumentElement.Paragraph) return@map element
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@map element
            var spans = element.spans
            ranges.forEach { r ->
                spans = CaseTransformPolicy.applyToSpans(spans, r.min, r.max, transform)
            }
            mutated = true
            element.copy(spans = spans)
        }
        if (mutated) {
            session.applyMutation(newElements, "change case", coalesceKey = "format:${sel.elementId}")
        }
        session.refreshCharacterFormatState()
    }

    /** Arms the Format Painter with the current selection's formatting (WF-D28). */
    fun activateFormatPainter(sticky: Boolean = false) {
        val sel = session.uiState.value.activeSelection ?: return
        val snapshot = when (sel) {
            is DocumentSelection.Range -> {
                session.documentElements.firstOrNull { it.id == sel.elementId }
                    ?.let { it as? DocumentElement.Paragraph }
                    ?.let { FormatPainterPolicy.capture(it.spans, sel.min, sel.max) }
            }
            is DocumentSelection.Parts -> {
                val first = sel.parts.firstOrNull() ?: return
                session.documentElements.firstOrNull { it.id == first.elementId }
                    ?.let { it as? DocumentElement.Paragraph }
                    ?.let { FormatPainterPolicy.capture(it.spans, first.min, first.max) }
            }
            null -> null
        }
        if (FormatPainterPolicy.isApplicable(snapshot)) {
            formatPainterSnapshot = snapshot
            formatPainterSticky = sticky
            session._uiState.value = session._uiState.value.copy(formatPainterActive = true)
        }
    }

    /** Applies the armed painter snapshot to the current selection (WF-D28). */
    fun applyFormatPainter() {
        val snapshot = formatPainterSnapshot ?: return cancelFormatPainter()
        val sel = session.uiState.value.activeSelection ?: return
        val parts = when (sel) {
            is DocumentSelection.Range -> listOf(sel)
            is DocumentSelection.Parts -> sel.parts
        }
        var mutated = false
        val newElements = session.documentElements.map { element ->
            if (element !is DocumentElement.Paragraph) return@map element
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@map element
            var spans = element.spans
            ranges.forEach { r ->
                spans = CharacterFormatPolicy.apply(spans, r.min, r.max, snapshot.patch)
            }
            mutated = true
            element.copy(spans = spans)
        }
        if (mutated) {
            session.applyMutation(newElements, "format painter", coalesceKey = "format:${sel.elementId}")
        }
        if (!formatPainterSticky) cancelFormatPainter() else session.refreshCharacterFormatState()
    }

    fun cancelFormatPainter() {
        formatPainterSnapshot = null
        formatPainterSticky = false
        if (session.uiState.value.formatPainterActive) {
            session._uiState.value = session._uiState.value.copy(formatPainterActive = false)
        }
    }

    /** Document character styles for the gallery (WF-D30). */
    fun characterStyleEntries(): List<CharacterStylePolicy.CharacterStyleEntry> =
        CharacterStylePolicy.catalog(session.parsedDocument.styles.textStyles)

    fun applyCharacterStyle(entry: CharacterStylePolicy.CharacterStyleEntry) {
        applyCharacterFormat(
            CharacterStylePolicy.toPatch(entry.style)
                .copy(characterStyleId = entry.id, characterStyleName = entry.name)
        )
    }
}
