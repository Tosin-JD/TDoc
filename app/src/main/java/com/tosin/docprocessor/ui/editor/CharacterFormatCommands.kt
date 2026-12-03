package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.local.EditorPreferences
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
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
import com.tosin.docprocessor.domain.style.CharacterStyleEditPolicy
import com.tosin.docprocessor.domain.style.StyleDeletionPolicy
import com.tosin.docprocessor.domain.style.StyleLibraryPolicy
import com.tosin.docprocessor.domain.style.StyleRenamePolicy

/**
 * Applies character formatting, styles, and case transformations to document text.
 */
class CharacterFormatCommands(
    private val session: EditorSession,
    private val editorPreferences: EditorPreferences? = session.editorPreferences
) {
    // Pending collapsed-caret format lives on the session so TextEdits can
    // consume it on the next committed field update (TODO6).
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
        val updates = mutableMapOf<String, List<TextSpan>>()
        session.documentElements.forEach { element ->
            if (element !is DocumentElement.Paragraph) return@forEach
            val ranges = parts.filter { it.elementId == element.id }
            if (ranges.isEmpty()) return@forEach
            var spans = element.spans
            var touched = false
            ranges.forEach { range ->
                if (range.collapsed) {
                    session.pendingCharacterFormat = mergePendingFormat(patch)
                } else {
                    spans = CharacterFormatPolicy.apply(spans, range.min, range.max, patch)
                    touched = true
                }
            }
            if (touched) {
                mutated = true
                updates[element.id] = spans
            }
        }
        if (mutated) {
            session.pendingCharacterFormat = null
            session.pendingClearFormatting = false
            session.commitRichSpanUpdates("character format", updates)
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
        val updates = mutableMapOf<String, List<TextSpan>>()
        session.documentElements.forEach { element ->
            if (element !is DocumentElement.Paragraph) return@forEach
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@forEach
            var spans = element.spans
            ranges.forEach { r ->
                spans = ClearFormattingPolicy.apply(spans, r.min, r.max)
            }
            mutated = true
            updates[element.id] = spans
        }
        val allCollapsed = parts.all { it.collapsed }
        if (allCollapsed) {
            session.pendingClearFormatting = true
            session.pendingCharacterFormat = null
        } else if (mutated) {
            session.pendingClearFormatting = false
            session.commitRichSpanUpdates("clear formatting", updates)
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
        val updates = mutableMapOf<String, List<TextSpan>>()
        session.documentElements.forEach { element ->
            if (element !is DocumentElement.Paragraph) return@forEach
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@forEach
            var spans = element.spans
            ranges.forEach { r ->
                spans = CaseTransformPolicy.applyToSpans(spans, r.min, r.max, transform)
            }
            mutated = true
            updates[element.id] = spans
        }
        if (mutated) {
            session.commitRichSpanUpdates("change case", updates)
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
        val updates = mutableMapOf<String, List<TextSpan>>()
        session.documentElements.forEach { element ->
            if (element !is DocumentElement.Paragraph) return@forEach
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@forEach
            var spans = element.spans
            ranges.forEach { r ->
                spans = CharacterFormatPolicy.apply(spans, r.min, r.max, snapshot.patch)
            }
            mutated = true
            updates[element.id] = spans
        }
        if (mutated) {
            session.commitRichSpanUpdates("format painter", updates)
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

    /** Validates a new or renamed character-style name; null when usable. */
    fun validateCharacterStyleName(name: String, excludingId: String? = null): String? =
        StyleLibraryPolicy.validateName(
            session.parsedDocument.styles, StyleLibraryPolicy.Kind.CHARACTER, name, excludingId
        )

    fun applyCharacterStyle(entry: CharacterStylePolicy.CharacterStyleEntry) {
        applyCharacterFormat(
            CharacterStylePolicy.toPatch(entry.style)
                .copy(characterStyleId = entry.id, characterStyleName = entry.name)
        )
    }

    /** Applies a character style by id, resolving it through the catalogue. */
    fun applyCharacterStyleById(styleId: String): Boolean {
        val entry = characterStyleEntries().firstOrNull { it.id == styleId } ?: return false
        applyCharacterStyle(entry)
        return true
    }

    /** First span overlapping the active selection (the style sample). */
    private fun selectedSpan(): TextSpan? {
        val selection = session.uiState.value.activeSelection ?: return null
        val range = when (selection) {
            is DocumentSelection.Range -> selection
            is DocumentSelection.Parts -> selection.parts.firstOrNull()
        } ?: return null
        val paragraph = session.documentElements.filterIsInstance<DocumentElement.Paragraph>()
            .firstOrNull { it.id == range.elementId } ?: return null
        var offset = 0
        return paragraph.spans.firstOrNull { candidate ->
            val from = offset
            offset += candidate.text.length
            from < range.max && offset > range.min
        }
    }

    /**
     * Creates a character style from the active selection and attaches it to
     * that selection (WF-D30). Returns the new style id, or null on failure.
     */
    fun createCharacterStyleFromSelection(name: String): String? {
        if (!session.canEditBlocks()) return null
        val span = selectedSpan() ?: return null
        val trimmed = name.trim()
        val styles = session.parsedDocument.styles
        if (StyleLibraryPolicy.validateName(
                styles, StyleLibraryPolicy.Kind.CHARACTER, trimmed
            ) != null
        ) {
            return null
        }
        val (catalogue, style) = CharacterStyleEditPolicy.fromSelection(
            span = span, name = trimmed, catalogue = styles
        )
        val newId = style.characterStyleId ?: return null
        if (!session.updateRichDocument("create character style") { doc -> doc.copy(styles = catalogue) }) {
            return null
        }
        applyCharacterStyle(
            CharacterStylePolicy.CharacterStyleEntry(id = newId, name = trimmed, style = style)
        )
        return newId
    }

    /**
     * Updates [styleId] from the active selection's direct formatting and
     * re-applies it to that selection (WF-D30).
     */
    fun updateCharacterStyleFromSelection(styleId: String): Boolean {
        if (!session.canEditBlocks()) return false
        val span = selectedSpan() ?: return false
        val styles = session.parsedDocument.styles
        val key = StyleLibraryPolicy.catalogueKey(styles, StyleLibraryPolicy.Kind.CHARACTER, styleId)
            ?: return false
        val prior = styles.textStyles[key] ?: return false
        val updated = prior.copy(
            fontAscii = span.fontFamily,
            fontSizePoints = span.fontSize?.toDouble(),
            bold = span.isBold,
            italic = span.isItalic,
            underline = when {
                span.underlineKind != null -> span.underlineKind
                span.isUnderline -> UnderlineKind.SINGLE
                else -> null
            },
            underlineColor = span.underlineColor,
            strike = span.isStrikethrough,
            color = span.color,
            colorTheme = span.colorTheme,
            highlight = span.highlightColor
        )
        val catalogue = styles.copy(textStyles = styles.textStyles + (key to updated))
        if (!session.updateRichDocument("update character style") { doc -> doc.copy(styles = catalogue) }) {
            return false
        }
        // Re-apply under the same key so the span carries the refreshed identity.
        applyCharacterStyle(
            CharacterStylePolicy.CharacterStyleEntry(
                id = key,
                name = updated.characterStyleName ?: key,
                style = updated
            )
        )
        return true
    }

    /** Renames a character style, migrating custom style ids (WF-D30). */
    fun renameCharacterStyle(styleId: String, newName: String): String? {
        if (!session.canEditBlocks()) return null
        val catalogue = session.parsedDocument.styles
        val key = StyleLibraryPolicy.catalogueKey(catalogue, StyleLibraryPolicy.Kind.CHARACTER, styleId)
            ?: return null
        if (StyleLibraryPolicy.validateName(
                catalogue, StyleLibraryPolicy.Kind.CHARACTER, newName, excludingId = styleId
            ) != null
        ) {
            return null
        }
        val (updated, elements) = StyleRenamePolicy.renameCharacterStyle(
            catalogue, session.documentElements, key, newName
        )
        if (updated == catalogue) return null
        session.commitProjectedTransform("rename character style", elements) { doc ->
            doc.copy(styles = updated)
        }
        session.refreshCharacterFormatState()
        return updated.textStyles[key]?.characterStyleId ?: key
    }

    /** Deletes a character style and clears it from every span using it. */
    fun deleteCharacterStyle(id: String): Boolean {
        if (!session.canEditBlocks()) return false
        val catalogue = session.parsedDocument.styles
        if (StyleLibraryPolicy.validateDelete(
                catalogue, StyleLibraryPolicy.Kind.CHARACTER, id
            ) != null
        ) {
            return false
        }
        val key = StyleLibraryPolicy.catalogueKey(catalogue, StyleLibraryPolicy.Kind.CHARACTER, id)
            ?: return false
        val (updated, elements) = StyleDeletionPolicy.deleteCharacterStyle(
            catalogue, session.documentElements, key
        )
        if (updated == catalogue) return false
        session.commitProjectedTransform("delete character style", elements) { doc ->
            doc.copy(styles = updated)
        }
        session.refreshCharacterFormatState()
        return true
    }
}
