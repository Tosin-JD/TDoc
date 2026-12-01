package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tosin.docprocessor.core.rendering.DocumentImageLoader
import com.tosin.docprocessor.core.rendering.DocumentImageLoaders
import com.tosin.docprocessor.data.clipboard.ClipboardGateway
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.draft.DraftRepository
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.editor.DocumentOutlinePolicy
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.EditHistory
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.print.PrintSettings
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Owns the editor's shared mutable state and the single mutation funnel that every document edit flows through.
 */
class EditorSession(
    internal val exportAdapter: LegacyDocumentExportAdapter,
    internal val draftRepository: DraftRepository,
    internal val homePreferences: HomePreferences,
    internal val scope: CoroutineScope,
    internal val androidContext: EditorAndroidContext,
    internal val crashReporter: CrashReporter,
    internal val clipboardGateway: ClipboardGateway,
    internal val editorPreferences: com.tosin.docprocessor.data.local.EditorPreferences?,
    internal val documentRepository: com.tosin.docprocessor.data.repository.DocumentRepository,
    internal val recentFileDao: com.tosin.docprocessor.data.local.dao.RecentFileDao,
    internal val templateProvider: com.tosin.docprocessor.data.templates.TemplateProvider,
    internal val injectedLayoutEngine: com.tosin.docprocessor.domain.pagination.LayoutEngine
) {
    internal val documentElementsState = mutableStateOf<List<DocumentElement>>(emptyList())

    var documentElements: List<DocumentElement>
        get() = documentElementsState.value
        internal set(value) {
            documentElementsState.value = value
        }

    internal val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    internal val _currentDocument = MutableStateFlow<DocumentData?>(null)
    val currentDocument: StateFlow<DocumentData?> = _currentDocument.asStateFlow()

    internal val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    internal val _diagnostics = MutableStateFlow<List<ParseDiagnostic>>(emptyList())
    val diagnostics: StateFlow<List<ParseDiagnostic>> = _diagnostics.asStateFlow()

    /** Index of the block changed by the latest mutation (TODO2 Phase 4). */
    internal val _editIndex = MutableStateFlow<Int?>(null)
    val editIndex: StateFlow<Int?> = _editIndex.asStateFlow()

    /** Null in JVM tests/harnesses, where Android Context APIs are unavailable. */
    internal val imageLoader: DocumentImageLoader?
        get() = androidContext.value?.let(DocumentImageLoaders::forContext)

    internal var currentUri: Uri? = null
    val currentDocumentUri = MutableStateFlow<Uri?>(null)
    internal var parsedDocument: ParsedDocument = ParsedDocument()

    // Undo/redo history (WF-C19–C21). Snapshots are the pre-mutation
    // documentElements lists recorded by [applyMutation]; cleared whenever a
    // different document is loaded.
    internal val editHistory = EditHistory()

    // Latest print pagination result, reported by PrintLayout (WF-C12 page selection).
    internal var printPages: List<PageModel> = emptyList()

    /** Layout refresh hook installed by [LayoutCoordinator]. */
    internal var onMutation: ((refreshOutline: Boolean) -> Unit)? = null

    /** Generated-index refresh hook installed by the index commands. */
    internal var onIndexesRefresh: (() -> Unit)? = null

    // WF-D21: pending caret format / clear-formatting shared by character formatting commands and text edits.
    internal var pendingCharacterFormat: CharacterFormat? = null
    internal var pendingClearFormatting = false

    /** Disarms pending collapsed-caret format (caret move, commit, mode change). */
    internal fun clearPendingCharacterFormat() {
        pendingCharacterFormat = null
        pendingClearFormatting = false
    }

    // WF-S10/S11: print/PDF options mirrored as compose state.
    internal var printScalePercent by mutableStateOf<Int?>(null)
    internal var printSettings by mutableStateOf(PrintSettings())
    internal var pdfExportOptions by mutableStateOf(PdfExportOptions())

    private val autosave = SessionAutosave(
        session = this,
        exportAdapter = exportAdapter,
        draftRepository = draftRepository
    )

    internal val autosaveCoordinator get() = autosave.coordinator

    internal var autosaveDebounceMs: Long
        get() = autosave.debounceMs
        set(value) {
            autosave.debounceMs = value
        }

    init {
        // Star state is shared with Home through HomePreferences.
        scope.launch {
            combine(
                homePreferences.starredUrisFlow,
                currentDocumentUri
            ) { starred, uri -> uri != null && starred.contains(uri.toString()) }
                .collect { isStarred ->
                    if (_uiState.value.isStarred != isStarred) {
                        _uiState.value = _uiState.value.copy(isStarred = isStarred)
                    }
                }
        }
    }

    /** Surfaces a user-facing message through the events channel. */
    fun emit(message: String) {
        scope.launch { _events.emit(message) }
    }

    /** Autosave entry point for lifecycle pause/stop (WF-A30). */
    fun flushAutosave() = autosave.flush()

    internal fun onContentChangedForAutosave() = autosave.onContentChanged()

    internal fun canEditBlocks(): Boolean =
        _uiState.value.editorMode == EditorMode.EDIT && !_uiState.value.isReadOnly

    /**
     * Single content-mutation funnel (WF-C19–C21): snapshots the current
     * elements into [editHistory], applies [newElements] and syncs derived
     * state (autosave included).
     */
    internal fun applyMutation(
        newElements: List<DocumentElement>,
        label: String,
        coalesceKey: String? = null,
        refreshOutline: Boolean = false
    ) {
        if (newElements == documentElements) return
        editHistory.recordBefore(documentElements, label, coalesceKey)
        _editIndex.value = firstChangedIndex(documentElements, newElements)
        documentElements = newElements
        refreshHistoryFlags()
        refreshCharacterFormatState()
        refreshListFormatState()
        refreshParagraphFormatState()
        syncDocumentState(hasUnsavedChanges = true, refreshOutline = refreshOutline)
        onMutation?.invoke(refreshOutline)
    }

    private fun firstChangedIndex(
        before: List<DocumentElement>,
        after: List<DocumentElement>
    ): Int? {
        if (before.size != after.size) return null
        for (index in before.indices) {
            if (before[index] != after[index]) return index
        }
        return null
    }

    internal fun refreshHistoryFlags() {
        val canUndo = editHistory.canUndo
        val canRedo = editHistory.canRedo
        if (_uiState.value.canUndo != canUndo || _uiState.value.canRedo != canRedo) {
            _uiState.value = _uiState.value.copy(canUndo = canUndo, canRedo = canRedo)
        }
    }

    /** Recomputes [EditorUiState.characterFormat] for the active selection. */
    internal fun refreshCharacterFormatState() {
        val sel = _uiState.value.activeSelection
        val state = when (sel) {
            is DocumentSelection.Range -> {
                val el = documentElements.firstOrNull { it.id == sel.elementId }
                if (el is DocumentElement.Paragraph) {
                    com.tosin.docprocessor.domain.editor.CharacterFormatStatePolicy
                        .effective(el.spans, sel.min, sel.max)
                } else null
            }

            is DocumentSelection.Parts -> {
                val first = sel.parts.firstOrNull()
                val el = first?.let { id -> documentElements.firstOrNull { it.id == id.elementId } }
                if (first != null && el is DocumentElement.Paragraph) {
                    com.tosin.docprocessor.domain.editor.CharacterFormatStatePolicy
                        .effective(el.spans, first.min, first.max)
                } else null
            }

            null -> null
        }
        if (_uiState.value.characterFormat != state) {
            _uiState.value = _uiState.value.copy(characterFormat = state)
        }
    }

    /** Refreshes the effective list state shown by the list toolbar/sheet (WF-F6). */
    internal fun refreshListFormatState() {
        val state = com.tosin.docprocessor.domain.editor.ListFormatStatePolicy.effective(
            documentElements, selectedParagraphIndices()
        )
        if (_uiState.value.listFormat != state) {
            _uiState.value = _uiState.value.copy(listFormat = state)
        }
    }

    /** Refreshes the effective paragraph-format state shown by the sheet/toolbar (WF-E14). */
    internal fun refreshParagraphFormatState() {
        val indices = com.tosin.docprocessor.domain.editor.ParagraphSelectionPolicy.affectedIndices(
            documentElements,
            _uiState.value.activeSelection,
            _uiState.value.activeEditingElementId
        )
        val state = com.tosin.docprocessor.domain.editor.ParagraphFormatStatePolicy
            .effective(documentElements, indices)
        if (_uiState.value.paragraphFormat != state) {
            _uiState.value = _uiState.value.copy(paragraphFormat = state)
        }
    }

    /**
     * Paragraph indices covered by the current selection, or the active
     * editing block when the caret is collapsed.
     */
    internal fun selectedParagraphIndices(): Set<Int> {
        val selection = _uiState.value.activeSelection
        val elementIds = when (selection) {
            is DocumentSelection.Range -> listOf(selection.elementId)
            is DocumentSelection.Parts -> selection.parts.map { it.elementId }
            null -> listOfNotNull(_uiState.value.activeEditingElementId)
        }.toSet()
        return documentElements.indices.filter { index ->
            documentElements[index].id in elementIds &&
                    documentElements[index] is DocumentElement.Paragraph
        }.toSet()
    }

    /** Indices of paragraph-like blocks touched by the active selection/caret. */
    internal fun selectedParagraphFormatIndices(): Set<Int> =
        com.tosin.docprocessor.domain.editor.ParagraphSelectionPolicy.affectedIndices(
            documentElements,
            _uiState.value.activeSelection,
            _uiState.value.activeEditingElementId
        )

    /** Drops caret/selection/focus state that may point at stale offsets after undo/redo. */
    internal fun clearEditTransientState() {
        _uiState.value = _uiState.value.copy(
            activeEditingElementId = null,
            activeSelection = null,
            pendingFocusElementId = null,
            pendingFocusOffset = 0,
            pendingSelectAllElementId = null,
            focusedElementId = null
        )
    }

    /** Rebuilds displayed elements for view-only changes without an undo step. */
    internal fun setDisplayedElements(elements: List<DocumentElement>) {
        documentElements = elements
        refreshHistoryFlags(); refreshCharacterFormatState(); refreshListFormatState()
        refreshParagraphFormatState()
        syncDocumentState(hasUnsavedChanges = _uiState.value.hasUnsavedChanges)
    }

    /** Restores an undo/redo snapshot without recording a new history entry. */
    internal fun restoreHistorySnapshot(elements: List<DocumentElement>) {
        documentElements = elements
        clearEditTransientState(); refreshHistoryFlags()
        refreshListFormatState(); syncDocumentState(hasUnsavedChanges = true, refreshOutline = true)
    }

    internal fun syncDocumentState(
        document: DocumentData? = _currentDocument.value,
        hasUnsavedChanges: Boolean,
        refreshOutline: Boolean = false
    ) {
        val updatedDocument = document?.copy(content = documentElements)
        _currentDocument.value = updatedDocument
        _uiState.value = _uiState.value.copy(
            documentData = updatedDocument,
            styleCatalogue = parsedDocument.styles,
            hasUnsavedChanges = hasUnsavedChanges,
            outline = if (refreshOutline) DocumentOutlinePolicy.outline(documentElements) else _uiState.value.outline,
            errorMessage = null
        )
        onContentChangedForAutosave()
    }
}
