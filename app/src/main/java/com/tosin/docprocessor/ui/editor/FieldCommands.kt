package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.document.FieldCodePolicy
import com.tosin.docprocessor.domain.document.FieldEvaluator
import com.tosin.docprocessor.domain.document.FieldNodePolicy

/**
 * Edits and evaluates document fields through the rich-document support helpers.
 */
class FieldCommands(
    private val session: EditorSession,
    private val support: RichDocumentSupport,
    private val requestLayout: () -> Unit
) {
    /** Re-evaluates every unlocked field against the current page context (WF-L3). */
    fun updateAllFields() {
        val context = support.currentFieldContext()
        support.mutateRichDocument("update fields") { doc ->
            doc.copy(blocks = FieldNodePolicy.updateAllFields(doc.blocks, context))
        }
    }

    /** Field descriptors in document order for the field-code sheet (WF-L4). */
    fun fieldDescriptors(): List<FieldNodePolicy.FieldDescriptor> =
        FieldNodePolicy.descriptors(
            session.exportAdapter.adapt(session.documentElements, session.parsedDocument).blocks
        )

    fun openFieldCodeEditor(ordinal: Int) {
        val descriptor = fieldDescriptors().firstOrNull { it.ordinal == ordinal } ?: return
        session._uiState.value = session._uiState.value.copy(
            editingFieldOrdinal = ordinal,
            fieldCodeDraft = descriptor.instruction,
            fieldCodeMessage = null
        )
    }

    fun updateFieldCodeDraft(code: String) {
        session._uiState.value = session._uiState.value.copy(fieldCodeDraft = code)
    }

    fun fieldCodeValidation(code: String, kind: String? = null): FieldCodePolicy.FieldCodeValidation =
        FieldCodePolicy.validate(code, kind)

    /** Applies the draft field code to the field being edited (WF-L4). */
    fun applyFieldCodeEdit(): Boolean {
        val state = session._uiState.value
        val ordinal = state.editingFieldOrdinal ?: return false
        val code = state.fieldCodeDraft.trim()
        val descriptor = fieldDescriptors().firstOrNull { it.ordinal == ordinal } ?: return false
        val validation = FieldCodePolicy.validate(code, descriptor.kind)
        if (!validation.ok) {
            session._uiState.value = state.copy(fieldCodeMessage = validation.message)
            return false
        }
        val applied = support.mutateRichDocument("edit field code") { doc ->
            doc.copy(
                blocks = FieldNodePolicy.updateField(doc.blocks, ordinal) { field ->
                    val newKind = code.substringBefore(' ').substringBefore('\\').ifBlank { null }
                    val updated = field.copy(kind = newKind, instruction = code)
                    updated.copy(
                        // Re-evaluate so the cached result reflects the new code.
                        result = FieldEvaluator.evaluate(updated, support.currentFieldContext())
                    )
                }
            )
        }
        if (applied) {
            session._uiState.value = session._uiState.value.copy(
                editingFieldOrdinal = null,
                fieldCodeDraft = "",
                fieldCodeMessage = validation.message
            )
        } else {
            session._uiState.value = session._uiState.value.copy(fieldCodeMessage = validation.message)
        }
        return applied
    }

    fun cancelFieldCodeEdit() {
        session._uiState.value = session._uiState.value.copy(
            editingFieldOrdinal = null,
            fieldCodeDraft = "",
            fieldCodeMessage = null
        )
    }

    /** Sets the field shading colour (hex/`rgb()`/named) or clears it (WF-L5). */
    fun setFieldShading(ordinal: Int, shading: String?) {
        support.mutateRichDocument("field shading") { doc ->
            doc.copy(
                blocks = FieldNodePolicy.updateField(doc.blocks, ordinal) { field ->
                    field.copy(shading = shading?.takeIf { it.isNotBlank() })
                }
            )
        }
    }

    /** Locks/unlocks a field so update-all skips it (WF-L5). */
    fun setFieldLocked(ordinal: Int, locked: Boolean) {
        support.mutateRichDocument("lock field") { doc ->
            doc.copy(
                blocks = FieldNodePolicy.updateField(doc.blocks, ordinal) { field ->
                    field.copy(locked = locked)
                }
            )
        }
    }

    /** Toggles field-code display; view-only, does not dirty the document (WF-L4). */
    fun toggleShowFieldCodes() {
        val show = !session._uiState.value.showFieldCodes
        session._uiState.value = session._uiState.value.copy(showFieldCodes = show)
        val synced = session.exportAdapter.adapt(session.documentElements, session.parsedDocument)
        session.setDisplayedElements(support.adaptForDisplay(synced, show))
        requestLayout()
    }
}
