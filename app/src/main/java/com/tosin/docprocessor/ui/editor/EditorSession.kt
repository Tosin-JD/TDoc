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
import com.tosin.docprocessor.data.writer.common.LegacyInlineProjection
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal
import com.tosin.docprocessor.domain.editor.DocumentOutlinePolicy
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.RichDocumentStore
import com.tosin.docprocessor.domain.editor.RichSelectionProjection
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.editor.DocumentTransaction
import com.tosin.docprocessor.domain.editor.DocumentEditResult
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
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

    /**
     * Read-only compatibility projection of [richDocumentStore]'s document.
     * The only writer is [refreshProjectionFromRich]; commands must mutate the
     * rich model rather than assigning flat elements (P5-T05/P5-T10).
     */
    val documentElements: List<DocumentElement>
        get() = documentElementsState.value

    /** View-only field-code mode applied while rebuilding the projection. */
    internal var showFieldCodesInProjection: Boolean = false

    private val projectionAdapter = LegacyElementAdapter()

    /** Rebuilds the flat compatibility view from the rich authority. */
    internal fun refreshProjectionFromRich() {
        documentElementsState.value =
            projectionAdapter.adapt(richDocumentStore.document, showFieldCodesInProjection)
    }

    /**
     * Applies [elements] to the rich authority through the single migration
     * adapter and recomputes the projection. This is the only production
     * mutation entry point that may consume flat `DocumentElement`s while the
     * command migration is in progress.
     */
    internal fun commitProjectedTransform(
        label: String,
        elements: List<DocumentElement>,
        refreshOutline: Boolean = false,
        metadata: (ParsedDocument) -> ParsedDocument = { it }
    ): Boolean {
        if (elements === documentElements) return false
        commitProjectedElementDiff(label, elements, refreshOutline, metadata)
            ?.let { return it }
        return commitRichTransform(label, refreshOutline = refreshOutline) { source ->
            metadata(projectionAdapterGateway(elements, source))
        }
    }

    /**
     * Surgical variant of [commitProjectedTransform] (P5-T05): when [elements]
     * differs from the current projection only by in-place edits to
     * top-level, diff-convertible blocks, each changed element is converted
     * with the same rules as the migration adapter and installed on its rich
     * block by [StableNodeId] — leaving untouched blocks' rich representation
     * (list structure, inline payloads, anchors) intact instead of rebuilding
     * the whole block list from the flat projection.
     *
     * Returns null when the diff is not surgically expressible — size/order
     * changes, non-convertible elements (sections, header/footers, notes,
     * drawings, suppressed entries), edits inside nested blocks (list items,
     * table cells, revisions), or ODT documents whose paragraphs carry
     * master-page stamping — in which case the caller falls back to the
     * whole-list adapt.
     */
    private fun commitProjectedElementDiff(
        label: String,
        elements: List<DocumentElement>,
        refreshOutline: Boolean,
        metadata: (ParsedDocument) -> ParsedDocument
    ): Boolean? {
        val current = documentElements
        if (elements.size != current.size) return null
        val source = richDocumentStore.document
        if (source.sourceFormat ==
            com.tosin.docprocessor.domain.document.model.SourceFormat.ODT
        ) return null

        // Positional id check: any insert/delete/reorder shows up as an id
        // mismatch and falls back to the whole-list adapt.
        val changed = mutableListOf<Pair<Int, DocumentElement>>()
        for (index in elements.indices) {
            val next = elements[index]
            val prev = current[index]
            if (next === prev || next == prev) continue
            if (next.id != prev.id) return null
            if (!exportAdapter.isDiffConvertible(next)) return null
            changed += index to next
        }

        // Every changed element must resolve to a top-level rich block;
        // nested targets (list items, table cells, revision children) keep
        // the whole-list path so container semantics are preserved.
        val doc = source
        val imageOrdinals = IntArray(elements.size)
        var imageCount = 0
        for (index in elements.indices) {
            imageOrdinals[index] = imageCount
            if (elements[index] is DocumentElement.Image) imageCount++
        }
        val targets = changed.map { (index, element) ->
            val location = RichDocumentTraversal.find(
                doc, StableNodeId(element.id), includeStories = false
            ) ?: return null
            if (location.depth != 0) return null
            Triple(location.id, element, imageOrdinals[index])
        }
        if (targets.isEmpty()) {
            // Content-equal rebuild (e.g. label re-render): only [metadata]
            // can change the document.
            return commitRichTransform(label, refreshOutline = refreshOutline) {
                metadata(it)
            }
        }

        return commitRichTransform(label, refreshOutline = refreshOutline) { base ->
            var updated = base
            val resources = base.resources.toMutableMap()
            targets.forEach { (id, element, imageOrdinal) ->
                val block = exportAdapter.diffBlock(element, base, imageOrdinal, resources)
                    ?: return@forEach
                updated = RichDocumentTraversal.update(
                    updated, id, includeStories = false
                ) { block } ?: updated
            }
            updated = updated.copy(resources = resources)
            metadata(updated)
        }
    }

    private fun projectionAdapterGateway(
        elements: List<DocumentElement>,
        source: ParsedDocument
    ): ParsedDocument = exportAdapter.adapt(elements, source)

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

    /** Rich-document authority for transaction-based editing. The flat
     * projection is a derived compatibility view. */
    internal val richDocumentStore = RichDocumentStore()

    /** Always the rich authority; there is no independent flat document. */
    val parsedDocument: ParsedDocument
        get() = richDocumentStore.document

    internal fun replaceRichDocument(document: ParsedDocument) {
        richDocumentStore.replace(document)
        refreshProjectionFromRich()
    }

    internal fun synchronizeRichDocument(document: ParsedDocument) {
        richDocumentStore.synchronize(document)
        refreshProjectionFromRich()
    }

    /** Applies settings/style-only rich metadata through the normal history path. */
    internal fun updateRichDocument(label: String, transform: (ParsedDocument) -> ParsedDocument): Boolean =
        commitRichTransform(label, refreshOutline = true, transform = transform)

    internal fun applyHistoryResult() {
        refreshProjectionFromRich()
        restoreSelectionFromRichStore()
        refreshHistoryFlags()
        refreshCharacterFormatState()
        refreshListFormatState()
        refreshParagraphFormatState()
    }

    /**
     * Rich model range mirroring the flat [EditorUiState.activeSelection]
     * (P4-T12). Transactions record this as `selectionBefore` so undo restores
     * the selection the user actually had, not a stale store value. Falls back
     * to the store's last committed range when the flat selection cannot be
     * projected (e.g. selection inside a nested container).
     */
    internal fun richSelectionRange(): DocumentRange? =
        RichSelectionProjection.fromFlatSelection(
            richDocumentStore.document, _uiState.value.activeSelection
        ) ?: richDocumentStore.selectionState.range

    /**
     * Publishes the rich store's restored selection (undo/redo, P4-T12) to the
     * flat selection state the native hosts and overlays render. Collapsed
     * ranges also arm the pending-focus caret so the correct element receives
     * focus after remount.
     */
    private fun restoreSelectionFromRichStore() {
        val restored = richDocumentStore.selectionState.range
            ?.let { RichSelectionProjection.toFlatSelection(richDocumentStore.document, it) }
        val current = _uiState.value
        if (current.activeSelection == restored) return
        val caret = (restored as? DocumentSelection.Range)?.takeIf { it.collapsed }
        _uiState.value = current.copy(
            activeSelection = restored,
            activeEditingElementId = restored?.elementId ?: current.activeEditingElementId,
            pendingFocusElementId = caret?.elementId,
            pendingFocusOffset = caret?.end ?: 0
        )
    }

    internal fun richDocumentForExport(): com.tosin.docprocessor.domain.document.model.ParsedDocument =
        richDocumentStore.document

    /**
     * Resolves the rich authority for a parse result. Parsers that only
     * produced the flat compatibility projection (no rich blocks) are adapted
     * once at the open boundary so the store always holds a rich document.
     */
    internal fun richDocumentForParseResult(result: ParseResult): ParsedDocument =
        if (result.document.blocks.isEmpty() && result.content.isNotEmpty()) {
            exportAdapter.adapt(result.content, result.document)
        } else {
            result.document
        }

    private var selectionCatalogCache: Pair<List<DocumentElement>, com.tosin.docprocessor.domain.editor.SelectionCatalog>? =
        null

    /**
     * Ordered selectable-surface catalog for cross-element gestures (P2-T07).
     * Cached on the projected element list instance; rebuilt only when the
     * projection changes.
     */
    internal fun selectionCatalog(): com.tosin.docprocessor.domain.editor.SelectionCatalog {
        val elements = documentElements
        selectionCatalogCache?.let { (cachedElements, catalog) ->
            if (cachedElements === elements) return catalog
        }
        val catalog = com.tosin.docprocessor.domain.editor.SelectionCatalog.fromElements(elements)
        selectionCatalogCache = elements to catalog
        return catalog
    }

    internal fun commitRichTransaction(transaction: DocumentTransaction): DocumentEditResult =
        richDocumentStore.commit(transaction).also { result ->
            if (result is DocumentEditResult.Success) {
                refreshProjectionFromRich()
                refreshHistoryFlags()
                refreshCharacterFormatState()
                refreshListFormatState()
                refreshParagraphFormatState()
                syncDocumentState(hasUnsavedChanges = true, refreshOutline = true)
                onMutation?.invoke(true)
            }
        }

    internal fun commitRichTransform(
        label: String,
        refreshOutline: Boolean = false,
        transform: (ParsedDocument) -> ParsedDocument
    ): Boolean {
        val current = richDocumentStore.document
        val updated = transform(current)
        if (updated == current) return false
        val result = richDocumentStore.replaceWithHistory(updated, label)
        if (result !is DocumentEditResult.Success) return false
        refreshProjectionFromRich()
        refreshHistoryFlags()
        refreshCharacterFormatState()
        refreshListFormatState()
        refreshParagraphFormatState()
        syncDocumentState(hasUnsavedChanges = true, refreshOutline = refreshOutline)
        onMutation?.invoke(refreshOutline)
        return true
    }

    private val legacyInlineProjection = LegacyInlineProjection()

    /**
     * Applies flat [TextSpan]-list edits to the rich paragraph/heading blocks
     * addressed by [updates]' keys (flat element ids are the rich
     * [StableNodeId]s). Each entry replaces the block's inlines with the
     * [LegacyInlineProjection] rendering of its spans — the same conversion
     * the migration adapter performs — without round-tripping untouched
     * elements (P5-T05). Ids that do not resolve to an editable block are
     * ignored, matching the adapter's richBlock/exportSuppressed behaviour.
     */
    internal fun commitRichSpanUpdates(
        label: String,
        updates: Map<String, List<TextSpan>>,
        refreshOutline: Boolean = false
    ): Boolean {
        if (updates.isEmpty()) return false
        val inlinesById = updates.mapValues { (_, spans) ->
            spans.flatMap(legacyInlineProjection::inline)
        }
        return commitRichTransform(label, refreshOutline = refreshOutline) { document ->
            inlinesById.entries.fold(document) { doc, (elementId, inlines) ->
                RichDocumentTraversal.update(
                    doc,
                    StableNodeId(elementId),
                    includeStories = false
                ) { block ->
                    when (block) {
                        is BlockNode.Paragraph -> block.copy(inlines = inlines)
                        is BlockNode.Heading -> block.copy(inlines = inlines)
                        else -> null
                    }
                } ?: doc
            }
        }
    }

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

    internal fun refreshHistoryFlags() {
        val canUndo = richDocumentStore.history.canUndo
        val canRedo = richDocumentStore.history.canRedo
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

    /** Rebuilds displayed elements after a view-only change without an undo step. */
    internal fun setShowFieldCodes(show: Boolean) {
        if (showFieldCodesInProjection == show) return
        showFieldCodesInProjection = show
        refreshProjectionFromRich()
        refreshHistoryFlags(); refreshCharacterFormatState(); refreshListFormatState()
        refreshParagraphFormatState()
        syncDocumentState(hasUnsavedChanges = _uiState.value.hasUnsavedChanges)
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
