package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.editor.IndentStepPolicy
import com.tosin.docprocessor.domain.editor.ListFormatPolicy
import com.tosin.docprocessor.domain.editor.ParagraphFormatPolicy
import com.tosin.docprocessor.domain.editor.ParagraphSelectionPolicy
import com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListFormatPatch
import com.tosin.docprocessor.domain.formatting.ListTemplate
import com.tosin.docprocessor.domain.formatting.ParagraphFormat
import com.tosin.docprocessor.domain.formatting.ParagraphFormatUnits
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.style.ParagraphStyleEditPolicy
import com.tosin.docprocessor.domain.style.StyleDeletionPolicy

/**
 * Applies paragraph formatting, styles, indentation, and list structures to document text.
 */
class ParagraphAndListFormatCommands(
    private val session: EditorSession
) {
    private fun selectedParagraphFormatIndices(): Set<Int> = session.selectedParagraphFormatIndices()
    private fun selectedParagraphIndices(): Set<Int> = session.selectedParagraphIndices()

    /** Applies a paragraph-format patch to the active paragraph selection (WF-E14). */
    fun applyParagraphFormat(patch: ParagraphFormat) {
        if (!session.canEditBlocks() || patch.isEmpty) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        val next = session.documentElements.mapIndexed { index, element ->
            if (index !in indices) return@mapIndexed element
            val style = ParagraphSelectionPolicy.styleOf(element) ?: return@mapIndexed element
            ParagraphSelectionPolicy.withStyle(
                element,
                ParagraphFormatPolicy.apply(style, patch)
            )
        }
        val refreshOutline = patch.outlineLevel !is CharacterValue.Keep ||
                patch.styleId !is CharacterValue.Keep ||
                patch.styleName !is CharacterValue.Keep
        session.applyMutation(next, "paragraph format", refreshOutline = refreshOutline)
        session.refreshParagraphFormatState()
    }

    /** Clears direct paragraph formatting over the active paragraph selection. */
    fun clearParagraphFormatting() {
        applyParagraphFormat(ParagraphFormat.clear())
    }

    /** Increases start-side indentation by the default 0.25in step (WF-E17). */
    fun increaseIndent() {
        if (!session.canEditBlocks()) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        val next = IndentStepPolicy.stepAll(
            session.documentElements, indices, ParagraphFormatUnits.INDENT_STEP_TWIPS
        )
        if (next != session.documentElements) {
            session.applyMutation(next, "increase indent", coalesceKey = "indent")
        }
        session.refreshParagraphFormatState()
    }

    /** Decreases start-side indentation by the default 0.25in step (WF-E17). */
    fun decreaseIndent() {
        if (!session.canEditBlocks()) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        if (!IndentStepPolicy.canDecrease(session.documentElements, indices)) return
        val next = IndentStepPolicy.stepAll(
            session.documentElements, indices, -ParagraphFormatUnits.INDENT_STEP_TWIPS
        )
        if (next != session.documentElements) {
            session.applyMutation(next, "decrease indent", coalesceKey = "indent")
        }
        session.refreshParagraphFormatState()
    }

    /** Paragraph style gallery entries for the active document (WF-E16). */
    fun paragraphStyleEntries(): List<ParagraphStyleGalleryPolicy.Entry> =
        ParagraphStyleGalleryPolicy.entries(session.parsedDocument)

    /** Applies a gallery paragraph style to the active paragraph selection (WF-E16). */
    fun applyParagraphStyle(entry: ParagraphStyleGalleryPolicy.Entry) {
        if (!session.canEditBlocks()) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        val next = ParagraphStyleGalleryPolicy.apply(session.documentElements, indices, entry)
        if (next != session.documentElements) {
            session.applyMutation(next, "paragraph style", refreshOutline = true)
        }
        session.refreshParagraphFormatState()
    }

    fun saveParagraphStyle(entry: ParagraphStyleGalleryPolicy.Entry) {
        if (!session.canEditBlocks()) return
        val styles = session.parsedDocument.styles
        val name = entry.name.trim().ifBlank { return }
        val existing = styles.paragraphStyles[entry.id]
        val (catalogue, _) = if (existing != null) {
            styles.copy(paragraphStyles = styles.paragraphStyles + (entry.id to entry.style.copy(
                styleId = entry.id, styleName = name
            ))) to entry.style
        } else ParagraphStyleEditPolicy.createStyle(
            name = name,
            paragraphProperties = entry.style,
            catalogue = styles
        )
        session.parsedDocument = session.parsedDocument.copy(
            styles = catalogue
        )
        session.syncDocumentState(hasUnsavedChanges = true)
    }

    fun deleteParagraphStyle(id: String) {
        if (!session.canEditBlocks() || id.equals("Normal", true) || id.startsWith("Heading", true)) return
        val (catalogue, elements) = StyleDeletionPolicy.deleteParagraphStyle(
            session.parsedDocument.styles, session.documentElements, id
        )
        if (catalogue == session.parsedDocument.styles) return
        session.parsedDocument = session.parsedDocument.copy(styles = catalogue)
        session.applyMutation(elements, "delete paragraph style", refreshOutline = true)
        session.syncDocumentState(hasUnsavedChanges = true)
    }

    /** Restores the document default paragraph style on the active selection. */
    fun clearParagraphStyle() {
        val default = session.parsedDocument.styles.defaultParagraphStyle
            ?: ParagraphStyle(styleId = "Normal", styleName = "Normal")
        applyParagraphStyle(
            ParagraphStyleGalleryPolicy.Entry(
                id = default.styleId ?: "Normal",
                name = default.styleName ?: "Normal",
                style = default
            )
        )
    }

    /**
     * Applies one immutable list patch to the active paragraph selection.
     */
    fun applyListFormat(patch: ListFormatPatch) {
        if (!session.canEditBlocks() || patch.isEmpty) return
        val indices = selectedParagraphIndices()
        if (indices.isEmpty()) return
        val next = ListFormatPolicy.apply(session.documentElements, indices, patch)
        if (next != session.documentElements) {
            session.applyMutation(next, "list format")
        }
        session.refreshListFormatState()
    }

    /** Converts the active paragraph(s) to a bullet/numbered/legal/checklist. */
    fun createList(
        kind: ListFormatKind,
        template: ListTemplate? = null
    ) {
        val patch = when (kind) {
            ListFormatKind.BULLET -> ListFormatPatch(
                kind = kind, template = template ?: ListTemplate.BULLETS
            )
            ListFormatKind.NUMBERED -> ListFormatPatch(
                kind = kind, template = template ?: ListTemplate.NUMBERS
            )
            ListFormatKind.LEGAL -> ListFormatPatch(
                kind = kind, template = template ?: ListTemplate.LEGAL
            )
            ListFormatKind.CHECKBOX -> ListFormatPatch(
                kind = kind, template = template ?: ListTemplate.CHECKBOXES
            )
            ListFormatKind.NONE -> return
        }
        applyListFormat(patch)
    }

    /** Applies a reusable multilevel template (WF-F9). */
    fun setListTemplate(template: ListTemplate) {
        applyListFormat(
            ListFormatPatch(
                template = template,
                isLegal = template.isLegal
            )
        )
    }

    /** Sets the start value of the selected list items (WF-F12). */
    fun setListStartValue(value: Int) {
        applyListFormat(
            ListFormatPatch(
                startValue = value.coerceAtLeast(1), restart = true
            )
        )
    }

    /** Restarts numbering at the selected item (WF-F10). */
    fun restartListNumbering() {
        applyListFormat(ListFormatPatch(restart = true))
    }

    /** Continues numbering from the list immediately before the selection (WF-F11). */
    fun continueListFromPrevious() {
        val indices = selectedParagraphIndices()
        val first = indices.minOrNull() ?: return
        val previousId = session.documentElements.take(first).asReversed().firstNotNullOfOrNull { element ->
            (element as? DocumentElement.Paragraph)?.listInfo?.listId
        } ?: return
        applyListFormat(
            ListFormatPatch(continueFromListId = previousId, restart = false)
        )
    }

    /** Promotes (moves out) selected list items by one level (WF-F16). */
    fun promoteListItems() {
        applyListFormat(ListFormatPatch(levelDelta = -1))
    }

    /** Demotes (moves in) selected list items by one level (WF-F16). */
    fun demoteListItems() {
        applyListFormat(ListFormatPatch(levelDelta = 1))
    }

    /** Increases/decreases list indentation in points (WF-F15). */
    fun changeListIndent(deltaPoints: Float) {
        applyListFormat(ListFormatPatch(indentDeltaPoints = deltaPoints))
    }

    /** Toggles checkbox state for selected checkbox items (WF-F14). */
    fun toggleListCheckbox() {
        val current = session.uiState.value.listFormat?.isChecked == true
        applyListFormat(ListFormatPatch(checked = !current, kind = null))
    }

    /** Removes list formatting but keeps every text span (WF-F17). */
    fun removeListFormatting() {
        if (!session.canEditBlocks()) return
        val indices = selectedParagraphIndices()
        if (indices.isEmpty()) return
        val next = ListFormatPolicy.removeListFormatting(
            session.documentElements, indices,
            ListFormatPatch(
                kind = ListFormatKind.NONE,
                indentPoints = 0f
            )
        )
        if (next != session.documentElements) session.applyMutation(next, "remove list formatting")
        session.refreshListFormatState()
    }
}
