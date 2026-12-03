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
import com.tosin.docprocessor.domain.style.StyleLibraryPolicy
import com.tosin.docprocessor.domain.style.StyleModificationPolicy
import com.tosin.docprocessor.domain.style.StyleRenamePolicy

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
        session.commitProjectedTransform("paragraph format", next, refreshOutline = refreshOutline)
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
            session.commitProjectedTransform("increase indent", next)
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
            session.commitProjectedTransform("decrease indent", next)
        }
        session.refreshParagraphFormatState()
    }

    /** Paragraph style gallery entries for the active document (WF-E16). */
    fun paragraphStyleEntries(): List<ParagraphStyleGalleryPolicy.Entry> =
        ParagraphStyleGalleryPolicy.entries(session.parsedDocument)

    /** Validates a new or renamed paragraph-style name; null when usable. */
    fun validateParagraphStyleName(name: String, excludingId: String? = null): String? =
        StyleLibraryPolicy.validateName(
            session.parsedDocument.styles, StyleLibraryPolicy.Kind.PARAGRAPH, name, excludingId
        )

    /** Gallery entry backing [styleId], or null when the id is unknown. */
    private fun paragraphGalleryEntry(styleId: String): ParagraphStyleGalleryPolicy.Entry? =
        paragraphStyleEntries().firstOrNull { it.id == styleId }
            ?: StyleLibraryPolicy.defaultParagraphEntries().firstOrNull { it.id == styleId }
                ?.let { fallback ->
                    // Documents without a style catalogue still offer the
                    // built-in fallbacks, so they must be applicable too.
                    ParagraphStyleGalleryPolicy.Entry(
                        id = fallback.id,
                        name = fallback.name,
                        style = com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                            styleId = fallback.id,
                            styleName = fallback.name,
                            alignment = when (fallback.preview.alignment) {
                                "CENTER" -> com.tosin.docprocessor.domain.document.model.style.TextAlignment.CENTER
                                "END" -> com.tosin.docprocessor.domain.document.model.style.TextAlignment.END
                                else -> com.tosin.docprocessor.domain.document.model.style.TextAlignment.START
                            },
                            outlineLevel = fallback.preview.outlineLevel,
                            keepNext = fallback.preview.outlineLevel != null,
                            defaultRunStyle = com.tosin.docprocessor.domain.document.model.style.TextStyle(
                                fontSizePoints = fallback.preview.fontSizePoints,
                                bold = fallback.preview.bold.takeIf { it },
                                italic = fallback.preview.italic.takeIf { it }
                            )
                        )
                    )
                }

    private fun currentParagraph(): DocumentElement.Paragraph? {
        val index = selectedParagraphFormatIndices().firstOrNull() ?: return null
        return session.documentElements.getOrNull(index) as? DocumentElement.Paragraph
    }

    /**
     * Creates a paragraph style from the formatting of the active paragraph
     * (WF-E16). Returns the new style id, or null when it could not be
     * created (read-only mode, no paragraph, or an invalid name).
     */
    fun createParagraphStyleFromSelection(name: String): String? {
        if (!session.canEditBlocks()) return null
        val paragraph = currentParagraph() ?: return null
        val trimmed = name.trim()
        if (StyleLibraryPolicy.validateName(
                session.parsedDocument.styles, StyleLibraryPolicy.Kind.PARAGRAPH, trimmed
            ) != null
        ) {
            return null
        }
        val (catalogue, style) = ParagraphStyleEditPolicy.fromSelection(
            paragraph = paragraph,
            name = trimmed,
            basedOn = paragraph.style.styleId ?: "Normal",
            catalogue = session.parsedDocument.styles
        )
        val newId = style.styleId ?: return null
        if (!session.updateRichDocument("create paragraph style") { doc -> doc.copy(styles = catalogue) }) {
            return null
        }
        // Applying the new style records the identity on the edited paragraph.
        applyParagraphStyle(
            ParagraphStyleGalleryPolicy.Entry(id = newId, name = trimmed, style = style)
        )
        return newId
    }

    /** Renames a paragraph style, migrating custom style ids (WF-E16). */
    fun renameParagraphStyle(styleId: String, newName: String): String? {
        if (!session.canEditBlocks()) return null
        val catalogue = session.parsedDocument.styles
        val key = StyleLibraryPolicy.catalogueKey(catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, styleId)
            ?: return null
        if (StyleLibraryPolicy.validateName(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, newName, excludingId = styleId
            ) != null
        ) {
            return null
        }
        val (updated, elements) = StyleRenamePolicy.renameParagraphStyle(
            catalogue, session.documentElements, key, newName
        )
        if (updated == catalogue) return null
        session.commitProjectedTransform("rename paragraph style", elements, refreshOutline = true) { doc ->
            doc.copy(styles = updated)
        }
        session.refreshParagraphFormatState()
        return StyleLibraryPolicy.catalogueKey(updated, StyleLibraryPolicy.Kind.PARAGRAPH, newName.trim())
    }

    /**
     * Restyles [styleId] from the active paragraph's direct formatting and
     * cascades the change to every paragraph using the style (WF-E16).
     */
    fun updateParagraphStyleFromSelection(styleId: String): Boolean {
        if (!session.canEditBlocks()) return false
        val paragraph = currentParagraph() ?: return false
        val catalogue = session.parsedDocument.styles
        val key = StyleLibraryPolicy.catalogueKey(catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, styleId)
            ?: return false
        val target = if (paragraph.style.styleId == key) paragraph
        else paragraph.copy(style = paragraph.style.copy(styleId = key))
        val (updated, elements) = StyleModificationPolicy.updateParagraphStyleFromSelection(
            catalogue, session.documentElements, target
        )
        if (updated == catalogue) return false
        session.commitProjectedTransform("update paragraph style", elements, refreshOutline = true) { doc ->
            doc.copy(styles = updated)
        }
        session.refreshParagraphFormatState()
        return true
    }

    /** Applies a gallery paragraph style to the active paragraph selection (WF-E16). */
    fun applyParagraphStyle(entry: ParagraphStyleGalleryPolicy.Entry) {
        if (!session.canEditBlocks()) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        val next = ParagraphStyleGalleryPolicy.apply(session.documentElements, indices, entry)
        if (next != session.documentElements) {
            session.commitProjectedTransform("paragraph style", next, refreshOutline = true)
        }
        session.refreshParagraphFormatState()
    }

    /** Applies a paragraph style by id, resolving it through the gallery. */
    fun applyParagraphStyleById(styleId: String): Boolean {
        val entry = paragraphGalleryEntry(styleId) ?: return false
        applyParagraphStyle(entry)
        return true
    }

    fun saveParagraphStyle(entry: ParagraphStyleGalleryPolicy.Entry): String? {
        if (!session.canEditBlocks()) return null
        val styles = session.parsedDocument.styles
        val name = entry.name.trim().ifBlank { return null }
        val existing = styles.paragraphStyles[entry.id]
        if (StyleLibraryPolicy.validateName(
                styles, StyleLibraryPolicy.Kind.PARAGRAPH, name,
                excludingId = entry.id.takeIf { existing != null }
            ) != null
        ) {
            return null
        }
        val (catalogue, created) = if (existing != null) {
            styles.copy(paragraphStyles = styles.paragraphStyles + (entry.id to entry.style.copy(
                styleId = entry.id, styleName = name
            ))) to entry.style
        } else ParagraphStyleEditPolicy.createStyle(
            name = name,
            paragraphProperties = entry.style,
            catalogue = styles
        )
        session.updateRichDocument("save paragraph style") { doc ->
            doc.copy(styles = catalogue)
        }
        return created.styleId
    }

    fun deleteParagraphStyle(id: String): Boolean {
        if (!session.canEditBlocks()) return false
        val catalogue = session.parsedDocument.styles
        if (StyleLibraryPolicy.validateDelete(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, id
            ) != null
        ) {
            return false
        }
        val key = StyleLibraryPolicy.catalogueKey(catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, id)
            ?: return false
        val (updated, elements) = StyleDeletionPolicy.deleteParagraphStyle(
            catalogue, session.documentElements, key
        )
        if (updated == catalogue) return false
        session.commitProjectedTransform("delete paragraph style", elements, refreshOutline = true) { doc ->
            doc.copy(styles = updated)
        }
        session.refreshParagraphFormatState()
        return true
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
            session.commitProjectedTransform("list format", next)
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
        if (next != session.documentElements) {
            session.commitProjectedTransform("remove list formatting", next)
        }
        session.refreshListFormatState()
    }
}
