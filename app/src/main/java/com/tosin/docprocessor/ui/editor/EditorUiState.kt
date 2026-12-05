package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.document.CompatibilityLevel
import com.tosin.docprocessor.domain.document.DiagnosticsSummary
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.SelectionState
import com.tosin.docprocessor.domain.model.ViewMode
import com.tosin.docprocessor.domain.document.model.OutlineEntry
import com.tosin.docprocessor.domain.editor.AutosavePolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.layout.PageLayoutState

data class EditorUiState(
    val documentData: DocumentData? = null,
    /** Immutable style cascade for the open document (renderer + format tools). */
    val styleCatalogue: StyleCatalogue = StyleCatalogue(),
    val viewMode: ViewMode = ViewMode.MOBILE,
    val editorMode: EditorMode = EditorMode.PREVIEW,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    /** True when editor content differs from what was last written to disk. */
    val hasUnsavedChanges: Boolean = false,
    val isStarred: Boolean = false,
    val isSuggestChangesEnabled: Boolean = false,
    val errorMessage: String? = null,
    val compatibility: CompatibilityLevel? = null,
    val diagnostics: DiagnosticsSummary = DiagnosticsSummary(),
    val outline: List<OutlineEntry> = emptyList(),
    val protected: Boolean = false,
    val pageLayout: PageLayoutState = PageLayoutState(),
    val activeEditingElementId: String? = null,
    /** Element whose editable text field currently owns keyboard focus (transient UI). */
    val focusedElementId: String? = null,
    val zoomScale: Float = 1.0f,
    /** True for formats that open view-only (e.g. rendered PDFs). */
    val isReadOnly: Boolean = false,
    /** Autosave draft status (WF-A30). */
    val autosaveStatus: AutosavePolicy.AutosaveStatus = AutosavePolicy.AutosaveStatus.IDLE,
    val lastAutosavedAt: Long? = null,
    /** Focus/immersive mode hides editor chrome (WF-B22). */
    val isFocusMode: Boolean = false,
    /** Show/hide formatting marks such as pilcrows (WF-B27). */
    val showFormattingMarks: Boolean = false,
    /** Table gridlines visibility toggle (WF-B28). */
    val showTableGridlines: Boolean = true,
    /** Object anchor/selection handles in print layout (WF-B29). */
    val showObjectHandles: Boolean = false,
    /** Print ruler visibility (WF-B26). */
    val showRuler: Boolean = true,
    /** Current text selection inside the active editable element (WF-C4). */
    val activeSelection: DocumentSelection? = null,
    /**
     * TODO10D D.1 — cell-scoped text selection (Option 2 decision, see
     * `NestedTableSelection` KDoc). Lives beside [activeSelection]: the two
     * describe different scopes and are arbitrated in `SelectionCommands`.
     * Null when no table cell owns a selection.
     */
    val tableCellSelection: com.tosin.docprocessor.domain.editor.TableCellRange? = null,
    /** One-shot focus request after block split/merge (WF-C7/C10). */
    val pendingFocusElementId: String? = null,
    val pendingFocusOffset: Int = 0,
    /** Undo history availability (WF-C19–C21). */
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** Image whose properties sheet is open (WF-C25). */
    val editingImageId: String? = null,
    /** Object type armed for drag-to-create on the print canvas (WF-I15). */
    val pendingObjectKind: com.tosin.docprocessor.domain.editor.InsertObjectKind? = null,
    /** Reveal hidden text runs (WF-D16); persisted via EditorPreferences. */
    val showHiddenText: Boolean = false,
    /** Effective character formatting at the active selection/caret (WF-D21). */
    val characterFormat: com.tosin.docprocessor.domain.editor.CharacterFormatState? = null,
    /** Effective list formatting at the active selection/caret (WF-F6–F17). */
    val listFormat: com.tosin.docprocessor.domain.editor.ListFormatState? = null,
    /** Effective paragraph formatting at the active selection/caret (WF-E14–E18). */
    val paragraphFormat: com.tosin.docprocessor.domain.editor.ParagraphFormatState? = null,
    /** Format Painter is armed and waiting for a target selection (WF-D28). */
    val formatPainterActive: Boolean = false,
    /** Mail merge state (WF-Q1+). */
    val mailMerge: MailMergeUiState = MailMergeUiState(),
    /** Field-code editor sheet state (WF-L4). */
    val editingFieldOrdinal: Int? = null,
    val fieldCodeDraft: String = "",
    val fieldCodeMessage: String? = null,
    /** Which WF-L reference sheet is open, if any. */
    val activeReferenceSheet: ReferenceSheetKind? = null,
    /** Note body being edited in the note sheet (WF-L13/L14). */
    val editingNoteId: String? = null,
    /** Show field instructions instead of cached results (WF-L4). */
    val showFieldCodes: Boolean = false,
    /** Active-content/macro warnings surfaced at open (WF-R9/R10). */
    val securityWarnings: List<String> = emptyList(),
    /** Set when a macro/active-content document needs user confirmation (WF-R10). */
    val pendingMacroGate: MacroGateState? = null,
    /** Document was opened from a macro-enabled source; macros stripped (WF-R10). */
    val macroContentStripped: Boolean = false,
    /** Read-only recommendation advisory state (WF-R4). */
    val isReadOnlyRecommended: Boolean = false,
    /** Mark-as-final state (WF-R5). */
    val isMarkedAsFinal: Boolean = false,
    /** User chose "Edit Anyway" for a marked-as-final document this session (WF-R5). */
    val finalEditAnyway: Boolean = false
) {
    /** Flattened canvas selection derived from the rich editor selection (TODO2). */
    val selectionState: SelectionState
        get() = SelectionState.from(activeSelection, activeEditingElementId)

    /** Caret character offset inside the active block, when collapsed (TODO2). */
    val selectionIndex: Int?
        get() = activeSelection?.takeIf { it.collapsed }?.end
}

/** Pending macro-enabled open decision (WF-R10). */
data class MacroGateState(
    val title: String,
    val message: String,
    val canOpenReadOnly: Boolean = true
)

/** WF-L picker/editor sheets hosted by the editor screen. */
enum class ReferenceSheetKind {
    FIELD_CODE, CROSS_REFERENCE, CITATION, CAPTION, NOTE, MERGE_FIELD, INDEXES, COMMENTS
}

/** Mail-merge connection and preview state (WF-Q1/Q3 foundations). */
data class MailMergeUiState(
    val dataSource: com.tosin.docprocessor.domain.mailmerge.MergeDataSource? = null,
    val isConnecting: Boolean = false,
    val errorMessage: String? = null,
    val warnings: List<String> = emptyList(),
    val previewEnabled: Boolean = false,
    val selectedRecordIndex: Int = 0
)
