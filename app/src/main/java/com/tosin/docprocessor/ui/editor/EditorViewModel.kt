package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.domain.model.ViewMode
import com.tosin.docprocessor.domain.model.layout.PageLayoutState
import com.tosin.docprocessor.domain.document.DiagnosticsSummary
import com.tosin.docprocessor.domain.document.DocumentDiffPolicy
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.MoveDocumentPolicy
import com.tosin.docprocessor.domain.document.MoveResult
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.RenameDocumentPolicy
import com.tosin.docprocessor.domain.document.RenameResult
import com.tosin.docprocessor.domain.document.SaveAsDocumentPolicy
import com.tosin.docprocessor.domain.document.SaveAsResult
import com.tosin.docprocessor.domain.document.BibliographyGenerator
import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.CrossReferencePolicy
import com.tosin.docprocessor.domain.document.FieldCodePolicy
import com.tosin.docprocessor.domain.document.FieldContextBuilder
import com.tosin.docprocessor.domain.document.FieldEvaluator
import com.tosin.docprocessor.domain.document.FieldNodePolicy
import com.tosin.docprocessor.domain.document.IndexGenerator
import com.tosin.docprocessor.domain.document.ReferenceAnchorPolicy
import com.tosin.docprocessor.domain.document.TofGenerator
import com.tosin.docprocessor.domain.document.TocGenerator
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.displayText
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.editor.AutosaveCoordinator
import com.tosin.docprocessor.domain.editor.AutosavePolicy
import com.tosin.docprocessor.domain.editor.BlockMergePolicy
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy
import com.tosin.docprocessor.domain.editor.DocumentEditCommands
import com.tosin.docprocessor.domain.editor.DocumentOutlinePolicy
import com.tosin.docprocessor.domain.editor.HorizontalRulePolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.EditHistory
import com.tosin.docprocessor.domain.editor.MergeFormatPolicy
import com.tosin.docprocessor.domain.editor.PasteMode
import com.tosin.docprocessor.domain.editor.PasteOptionsPolicy
import com.tosin.docprocessor.domain.editor.PastePolicy
import com.tosin.docprocessor.domain.editor.PlainTextPastePolicy
import com.tosin.docprocessor.domain.editor.SpanCodec
import com.tosin.docprocessor.domain.editor.HeaderFooterEditPolicy
import com.tosin.docprocessor.domain.editor.ImageMetadataPolicy
import com.tosin.docprocessor.domain.editor.InsertObjectKind
import com.tosin.docprocessor.domain.editor.ObjectEditPolicy
import com.tosin.docprocessor.domain.editor.PictureEditPolicy
import com.tosin.docprocessor.domain.editor.PictureFormat
import com.tosin.docprocessor.domain.editor.SectionEditPolicy
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.editor.BlockReorderPolicy
import com.tosin.docprocessor.data.clipboard.ClipboardContent
import com.tosin.docprocessor.data.local.EditorPreferences
import com.tosin.docprocessor.data.parser.html.HtmlDocumentParser
import com.tosin.docprocessor.domain.editor.ParagraphBreakPolicy
import com.tosin.docprocessor.domain.editor.ParagraphFragmentEdit
import com.tosin.docprocessor.domain.editor.ParagraphSplitPolicy
import com.tosin.docprocessor.domain.editor.SelectionDeletePolicy
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.editor.SelectionSerializer
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.export.FidelityContract
import com.tosin.docprocessor.domain.export.PageSelectionPolicy
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptions
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptionsResolver
import com.tosin.docprocessor.domain.print.PrintSettings
import com.tosin.docprocessor.domain.print.PrintSettingsResolver
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.pagination.LayoutEngine
import com.tosin.docprocessor.domain.pagination.PageWindowPolicy
import com.tosin.docprocessor.domain.pagination.SectionResolver
import com.tosin.docprocessor.data.clipboard.ClipboardGateway
import com.tosin.docprocessor.data.clipboard.NoopClipboardGateway
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.NoopCrashReporter
import com.tosin.docprocessor.data.draft.DraftRepository
import com.tosin.docprocessor.core.rendering.DocumentImageLoader
import com.tosin.docprocessor.core.rendering.DocumentImageLoaders
import com.tosin.docprocessor.core.rendering.ImageSourceDecoder
import com.tosin.docprocessor.data.writer.DocumentOutputFormatResolver
import com.tosin.docprocessor.domain.home.StarredDocumentPolicy
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers
import com.tosin.docprocessor.ui.print.PrintHelper
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val androidContext: EditorAndroidContext,
    private val documentRepository: DocumentRepository,
    private val recentFileDao: RecentFileDao,
    private val exportAdapter: LegacyDocumentExportAdapter,
    private val templateProvider: TemplateProvider,
    private val homePreferences: HomePreferences,
    private val draftRepository: DraftRepository = NoopDraftRepository,
    private val clipboardGateway: ClipboardGateway = NoopClipboardGateway,
    private val editorPreferences: EditorPreferences? = null,
    private val injectedLayoutEngine: LayoutEngine = LayoutEngine.Noop,
    private val crashReporter: CrashReporter = NoopCrashReporter
) : ViewModel() {

    /** Test/harness constructor; the no-op context is never used for IO. */
    constructor(
        documentRepository: DocumentRepository,
        recentFileDao: RecentFileDao,
        exportAdapter: LegacyDocumentExportAdapter,
        templateProvider: TemplateProvider,
        homePreferences: HomePreferences,
        draftRepository: DraftRepository = NoopDraftRepository,
        clipboardGateway: ClipboardGateway = NoopClipboardGateway,
        editorPreferences: EditorPreferences? = null,
        injectedLayoutEngine: LayoutEngine = LayoutEngine.Noop,
        crashReporter: CrashReporter = NoopCrashReporter
    ) : this(
        EditorAndroidContext(null),
        documentRepository,
        recentFileDao,
        exportAdapter,
        templateProvider,
        homePreferences,
        draftRepository,
        clipboardGateway,
        editorPreferences,
        injectedLayoutEngine,
        crashReporter
    )

    val session: EditorSession = EditorSession(
        exportAdapter = exportAdapter,
        draftRepository = draftRepository,
        homePreferences = homePreferences,
        scope = viewModelScope,
        androidContext = androidContext,
        crashReporter = crashReporter,
        clipboardGateway = clipboardGateway,
        editorPreferences = editorPreferences,
        documentRepository = documentRepository,
        recentFileDao = recentFileDao,
        templateProvider = templateProvider,
        injectedLayoutEngine = injectedLayoutEngine
    )

    // Named to match the delegate field tests reflect on; shares the session's state.
    private val `documentElements$delegate` = session.documentElementsState

    var documentElements: List<DocumentElement>
        get() = `documentElements$delegate`.value
        private set(value) {
            `documentElements$delegate`.value = value
        }

    private val _uiState = session._uiState
    private val _currentDocument = session._currentDocument
    private val _events = session._events
    private val _diagnostics = session._diagnostics

    val uiState: StateFlow<EditorUiState> = session.uiState
    val currentDocument: StateFlow<DocumentData?> = session.currentDocument
    val events = session.events
    val diagnostics: StateFlow<List<ParseDiagnostic>> = session.diagnostics

    private val imageDiagnosticSink: (ParseDiagnostic) -> Unit = { diagnostic ->
        recordRendererDiagnostic(diagnostic)
    }

    /** Null in JVM tests/harnesses, where Android Context APIs are unavailable. */
    private val imageLoader: DocumentImageLoader?
        get() = session.imageLoader

    private var currentUri: Uri?
        get() = session.currentUri
        set(value) {
            session.currentUri = value
        }
    val currentDocumentUri = session.currentDocumentUri
    private var parsedDocument: ParsedDocument
        get() = session.parsedDocument
        set(value) {
            session.parsedDocument = value
        }

    // Undo/redo history (WF-C19–C21). Snapshots are the pre-mutation
    // documentElements lists recorded by [applyMutation]; cleared whenever a
    // different document is loaded.
    private val editHistory get() = session.editHistory

    // Latest print pagination result, reported by PrintLayout (WF-C12 page
    // selection). Not part of uiState: PageModels are heavy render snapshots.
    private var printPages: List<PageModel>
        get() = session.printPages
        set(value) {
            session.printPages = value
        }

    // WF-U4/U5/U7: layout is owned by the ViewModel, not the composable.
    private val sectionResolver = SectionResolver()
    private var layoutEngine: LayoutEngine = injectedLayoutEngine
    private var layoutSnapshot: LayoutEngine.Snapshot = LayoutEngine.Snapshot()
    private var layoutInput: DocumentData? = null
    private var layoutJob: Job? = null
    private var layoutGeneration = 0
    private var layoutIsDarkMode = false
    private var layoutVisibleRange: IntRange = 0..-1

    private val _layoutPages = MutableStateFlow<List<PageModel>>(emptyList())

    /** Heavy page snapshots kept outside [uiState] for page selection/rendering. */
    val layoutPages: StateFlow<List<PageModel>> = _layoutPages.asStateFlow()

    internal var layoutDebounceMs: Long = LAYOUT_DEBOUNCE_MS

    internal var autosaveDebounceMs: Long
        get() = session.autosaveDebounceMs
        set(value) {
            session.autosaveDebounceMs = value
        }
    private val autosaveCoordinator get() = session.autosaveCoordinator

    init {
        imageLoader?.addDiagnosticSink(imageDiagnosticSink)
        // Every content mutation funnels through the session; keep the
        // layout request that applyMutation used to trigger directly.
        session.onMutation = { requestLayout() }
    }

    val isSaving: Boolean
        get() = _uiState.value.isSaving

    /**
     * Autosave entry point for lifecycle pause/stop (WF-A30): runs any pending
     * debounced save immediately instead of waiting out the timer.
     */
    fun flushAutosave() = session.flushAutosave()

    val isLoading: Boolean
        get() = _uiState.value.isLoading

    fun setViewMode(viewMode: ViewMode) {
        _uiState.value = _uiState.value.copy(viewMode = viewMode)
        // Print-only state must not leak into non-print surfaces.
        if (viewMode != ViewMode.PRINT) {
            _uiState.value = _uiState.value.copy(
                activeEditingElementId = null,
                activeSelection = null,
                pendingFocusElementId = null,
                pendingFocusOffset = 0,
                pendingSelectAllElementId = null
            )
        }
    }

    fun toggleFocusMode() {
        _uiState.value = _uiState.value.copy(isFocusMode = !_uiState.value.isFocusMode)
    }

    fun setSplitView(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(splitView = enabled)
    }

    fun toggleFormattingMarks() {
        _uiState.value = _uiState.value.copy(showFormattingMarks = !_uiState.value.showFormattingMarks)
    }

    fun toggleTableGridlines() {
        _uiState.value = _uiState.value.copy(showTableGridlines = !_uiState.value.showTableGridlines)
    }

    fun toggleObjectHandles() {
        _uiState.value = _uiState.value.copy(showObjectHandles = !_uiState.value.showObjectHandles)
    }

    fun toggleRuler() {
        _uiState.value = _uiState.value.copy(showRuler = !_uiState.value.showRuler)
    }

    // --- Character formatting commands (WF-D16/D21–D31) ---

    private var pendingCharacterFormat: com.tosin.docprocessor.domain.formatting.CharacterFormat? = null
    private var pendingClearFormatting = false
    private var formatPainterSnapshot: com.tosin.docprocessor.domain.formatting.CharacterFormatSnapshot? = null
    private var formatPainterSticky = false

    init {
        editorPreferences?.let { prefs ->
            if (_uiState.value.showHiddenText != prefs.showHiddenText) {
                _uiState.value = _uiState.value.copy(showHiddenText = prefs.showHiddenText)
            }
        }
    }

    /** Persisted reveal-hidden-text toggle (WF-D16). */
    fun toggleShowHiddenText() {
        val next = !_uiState.value.showHiddenText
        _uiState.value = _uiState.value.copy(showHiddenText = next)
        editorPreferences?.showHiddenText = next
    }

    /** Recomputes [EditorUiState.characterFormat] for the active selection. */
    private fun refreshCharacterFormatState() = session.refreshCharacterFormatState()

    /** Refreshes the effective list state shown by the list toolbar/sheet (WF-F6). */
    private fun refreshListFormatState() = session.refreshListFormatState()

    /** Refreshes the effective paragraph-format state shown by the sheet/toolbar (WF-E14). */
    private fun refreshParagraphFormatState() = session.refreshParagraphFormatState()

    /**
     * Paragraph indices covered by the current selection, or the active
     * editing block when the caret is collapsed. Offsets are irrelevant here:
     * list formatting is a paragraph property.
     */
    private fun selectedParagraphIndices(): Set<Int> = session.selectedParagraphIndices()

    /**
     * Applies a character-format patch to the active selection (WF-D21).
     * Collapsed selections arm a pending format for the next typed text.
     */
    fun applyCharacterFormat(
        patch: com.tosin.docprocessor.domain.formatting.CharacterFormat
    ) {
        if (!canEditBlocks() || patch.isEmpty) return
        val sel = _uiState.value.activeSelection
        if (sel == null) return
        val parts = when (sel) {
            is DocumentSelection.Range -> listOf(sel)
            is DocumentSelection.Parts -> sel.parts
        }
        var mutated = false
        val newElements = documentElements.map { element ->
            if (element !is DocumentElement.Paragraph) return@map element
            val ranges = parts.filter { it.elementId == element.id }
            if (ranges.isEmpty()) return@map element
            var spans = element.spans
            var touched = false
            ranges.forEach { range ->
                if (range.collapsed) {
                    pendingCharacterFormat = mergePendingFormat(patch)
                } else {
                    spans = com.tosin.docprocessor.domain.editor.CharacterFormatPolicy
                        .apply(spans, range.min, range.max, patch)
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
            applyMutation(newElements, "character format", coalesceKey = "format:${sel.elementId}")
        }
        refreshCharacterFormatState()
    }

    private fun mergePendingFormat(
        patch: com.tosin.docprocessor.domain.formatting.CharacterFormat
    ): com.tosin.docprocessor.domain.formatting.CharacterFormat {
        // Toggle semantics for pending caret formatting: booleans flip against
        // the style the caret would inherit.
        val caret = _uiState.value.activeSelection
        val base = caret?.let { sel ->
            documentElements.firstOrNull { it.id == sel.elementId }
                ?.let { it as? DocumentElement.Paragraph }
                ?.let { p ->
                    com.tosin.docprocessor.domain.editor.CharacterFormatStatePolicy
                        .effective(p.spans, sel.min, sel.max)
                }
        }
        var out = patch
        patch.bold?.let { want ->
            val current = base?.bold == com.tosin.docprocessor.domain.editor.FormatTriState.ON
            if (want == current) out = out.copy(bold = null) else out = out.copy(bold = want)
        }
        return out
    }

    /** Clears direct character formatting over the selection (WF-D27). */
    fun clearCharacterFormatting() {
        if (!canEditBlocks()) return
        val sel = _uiState.value.activeSelection ?: return
        val parts = when (sel) {
            is DocumentSelection.Range -> listOf(sel)
            is DocumentSelection.Parts -> sel.parts
        }
        var mutated = false
        val newElements = documentElements.map { element ->
            if (element !is DocumentElement.Paragraph) return@map element
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@map element
            var spans = element.spans
            ranges.forEach { r ->
                spans = com.tosin.docprocessor.domain.editor.ClearFormattingPolicy
                    .apply(spans, r.min, r.max)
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
            applyMutation(newElements, "clear formatting", coalesceKey = "format:${sel.elementId}")
        }
        refreshCharacterFormatState()
    }

    // --- Paragraph formatting commands (WF-E14–E18) ---

    /** Indices of paragraph-like blocks touched by the active selection/caret. */
    private fun selectedParagraphFormatIndices(): Set<Int> = session.selectedParagraphFormatIndices()

    /** Applies a paragraph-format patch to the active paragraph selection (WF-E14). */
    fun applyParagraphFormat(
        patch: com.tosin.docprocessor.domain.formatting.ParagraphFormat
    ) {
        if (!canEditBlocks() || patch.isEmpty) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        val next = documentElements.mapIndexed { index, element ->
            if (index !in indices) return@mapIndexed element
            val style = com.tosin.docprocessor.domain.editor.ParagraphSelectionPolicy
                .styleOf(element) ?: return@mapIndexed element
            com.tosin.docprocessor.domain.editor.ParagraphSelectionPolicy.withStyle(
                element,
                com.tosin.docprocessor.domain.editor.ParagraphFormatPolicy.apply(style, patch)
            )
        }
        val refreshOutline = patch.outlineLevel !is com.tosin.docprocessor.domain.formatting.CharacterValue.Keep ||
                patch.styleId !is com.tosin.docprocessor.domain.formatting.CharacterValue.Keep ||
                patch.styleName !is com.tosin.docprocessor.domain.formatting.CharacterValue.Keep
        applyMutation(next, "paragraph format", refreshOutline = refreshOutline)
        refreshParagraphFormatState()
    }

    /** Clears direct paragraph formatting over the active paragraph selection. */
    fun clearParagraphFormatting() {
        applyParagraphFormat(com.tosin.docprocessor.domain.formatting.ParagraphFormat.clear())
    }

    /** Increases start-side indentation by the default 0.25in step (WF-E17). */
    fun increaseIndent() {
        if (!canEditBlocks()) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        val next = com.tosin.docprocessor.domain.editor.IndentStepPolicy.stepAll(
            documentElements, indices, com.tosin.docprocessor.domain.formatting.ParagraphFormatUnits.INDENT_STEP_TWIPS
        )
        if (next != documentElements) {
            applyMutation(next, "increase indent", coalesceKey = "indent")
        }
        refreshParagraphFormatState()
    }

    /** Decreases start-side indentation by the default 0.25in step (WF-E17). */
    fun decreaseIndent() {
        if (!canEditBlocks()) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        if (!com.tosin.docprocessor.domain.editor.IndentStepPolicy.canDecrease(documentElements, indices)) return
        val next = com.tosin.docprocessor.domain.editor.IndentStepPolicy.stepAll(
            documentElements, indices, -com.tosin.docprocessor.domain.formatting.ParagraphFormatUnits.INDENT_STEP_TWIPS
        )
        if (next != documentElements) {
            applyMutation(next, "decrease indent", coalesceKey = "indent")
        }
        refreshParagraphFormatState()
    }

    /** Paragraph style gallery entries for the active document (WF-E16). */
    fun paragraphStyleEntries(): List<com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy.Entry> =
        com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy.entries(parsedDocument)

    /** Applies a gallery paragraph style to the active paragraph selection (WF-E16). */
    fun applyParagraphStyle(
        entry: com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy.Entry
    ) {
        if (!canEditBlocks()) return
        val indices = selectedParagraphFormatIndices()
        if (indices.isEmpty()) return
        val next = com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy.apply(
            documentElements, indices, entry
        )
        if (next != documentElements) {
            applyMutation(next, "paragraph style", refreshOutline = true)
        }
        refreshParagraphFormatState()
    }

    /** Restores the document default paragraph style on the active selection. */
    fun clearParagraphStyle() {
        val default = parsedDocument.styles.defaultParagraphStyle
            ?: com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                styleId = "Normal",
                styleName = "Normal"
            )
        applyParagraphStyle(
            com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy.Entry(
                id = default.styleId ?: "Normal",
                name = default.styleName ?: "Normal",
                style = default
            )
        )
    }

    // --- List formatting commands (WF-F6–F17) ---

    /**
     * Applies one immutable list patch to the active paragraph selection.
     * All list state changes go through this method and [applyMutation], so
     * undo/redo, dirty state and autosave behave like every other edit.
     */
    fun applyListFormat(patch: com.tosin.docprocessor.domain.formatting.ListFormatPatch) {
        if (!canEditBlocks() || patch.isEmpty) return
        val indices = selectedParagraphIndices()
        if (indices.isEmpty()) return
        val next = com.tosin.docprocessor.domain.editor.ListFormatPolicy.apply(
            documentElements, indices, patch
        )
        if (next != documentElements) {
            applyMutation(next, "list format")
        }
        refreshListFormatState()
    }

    /** Converts the active paragraph(s) to a bullet/numbered/legal/checklist. */
    fun createList(
        kind: com.tosin.docprocessor.domain.formatting.ListFormatKind,
        template: com.tosin.docprocessor.domain.formatting.ListTemplate? = null
    ) {
        val patch = when (kind) {
            com.tosin.docprocessor.domain.formatting.ListFormatKind.BULLET ->
                com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                    kind = kind, template = template
                        ?: com.tosin.docprocessor.domain.formatting.ListTemplate.BULLETS
                )

            com.tosin.docprocessor.domain.formatting.ListFormatKind.NUMBERED ->
                com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                    kind = kind, template = template
                        ?: com.tosin.docprocessor.domain.formatting.ListTemplate.NUMBERS
                )

            com.tosin.docprocessor.domain.formatting.ListFormatKind.LEGAL ->
                com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                    kind = kind, template = template
                        ?: com.tosin.docprocessor.domain.formatting.ListTemplate.LEGAL
                )

            com.tosin.docprocessor.domain.formatting.ListFormatKind.CHECKBOX ->
                com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                    kind = kind, template = template
                        ?: com.tosin.docprocessor.domain.formatting.ListTemplate.CHECKBOXES
                )

            com.tosin.docprocessor.domain.formatting.ListFormatKind.NONE -> return
        }
        applyListFormat(patch)
    }

    /** Applies a reusable multilevel template (WF-F9). */
    fun setListTemplate(template: com.tosin.docprocessor.domain.formatting.ListTemplate) {
        applyListFormat(
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                template = template,
                isLegal = template.isLegal
            )
        )
    }

    /** Sets the start value of the selected list items (WF-F12). */
    fun setListStartValue(value: Int) {
        applyListFormat(
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                startValue = value.coerceAtLeast(1), restart = true
            )
        )
    }

    /** Restarts numbering at the selected item (WF-F10). */
    fun restartListNumbering() {
        applyListFormat(com.tosin.docprocessor.domain.formatting.ListFormatPatch(restart = true))
    }

    /** Continues numbering from the list immediately before the selection (WF-F11). */
    fun continueListFromPrevious() {
        val indices = selectedParagraphIndices()
        val first = indices.minOrNull() ?: return
        val previousId = documentElements.take(first).asReversed().firstNotNullOfOrNull { element ->
            (element as? DocumentElement.Paragraph)?.listInfo?.listId
        } ?: return
        applyListFormat(
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                continueFromListId = previousId, restart = false
            )
        )
    }

    /** Promotes (moves out) selected list items by one level (WF-F16). */
    fun promoteListItems() {
        applyListFormat(com.tosin.docprocessor.domain.formatting.ListFormatPatch(levelDelta = -1))
    }

    /** Demotes (moves in) selected list items by one level (WF-F16). */
    fun demoteListItems() {
        applyListFormat(com.tosin.docprocessor.domain.formatting.ListFormatPatch(levelDelta = 1))
    }

    /** Increases/decreases list indentation in points (WF-F15). */
    fun changeListIndent(deltaPoints: Float) {
        applyListFormat(
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                indentDeltaPoints = deltaPoints
            )
        )
    }

    /** Toggles checkbox state for selected checkbox items (WF-F14). */
    fun toggleListCheckbox() {
        val current = _uiState.value.listFormat?.isChecked == true
        applyListFormat(
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(checked = !current, kind = null)
        )
    }

    /** Removes list formatting but keeps every text span (WF-F17). */
    fun removeListFormatting() {
        if (!canEditBlocks()) return
        val indices = selectedParagraphIndices()
        if (indices.isEmpty()) return
        val next = com.tosin.docprocessor.domain.editor.ListFormatPolicy.removeListFormatting(
            documentElements, indices,
            com.tosin.docprocessor.domain.formatting.ListFormatPatch(
                kind = com.tosin.docprocessor.domain.formatting.ListFormatKind.NONE,
                indentPoints = 0f
            )
        )
        if (next != documentElements) applyMutation(next, "remove list formatting")
        refreshListFormatState()
    }

    /** Change-case transform over the selection (WF-D29). */
    fun changeCase(transform: com.tosin.docprocessor.domain.formatting.CaseTransformPolicy.CaseTransform) {
        if (!canEditBlocks()) return
        val sel = _uiState.value.activeSelection ?: return
        val parts = when (sel) {
            is DocumentSelection.Range -> listOf(sel)
            is DocumentSelection.Parts -> sel.parts
        }
        var mutated = false
        val newElements = documentElements.map { element ->
            if (element !is DocumentElement.Paragraph) return@map element
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@map element
            var spans = element.spans
            ranges.forEach { r ->
                spans = com.tosin.docprocessor.domain.formatting.CaseTransformPolicy
                    .applyToSpans(spans, r.min, r.max, transform)
            }
            mutated = true
            element.copy(spans = spans)
        }
        if (mutated) {
            applyMutation(newElements, "change case", coalesceKey = "format:${sel.elementId}")
        }
        refreshCharacterFormatState()
    }

    /** Arms the Format Painter with the current selection's formatting (WF-D28). */
    fun activateFormatPainter(sticky: Boolean = false) {
        val sel = _uiState.value.activeSelection ?: return
        val snapshot = when (sel) {
            is DocumentSelection.Range -> {
                documentElements.firstOrNull { it.id == sel.elementId }
                    ?.let { it as? DocumentElement.Paragraph }
                    ?.let {
                        com.tosin.docprocessor.domain.formatting.FormatPainterPolicy.capture(
                            it.spans, sel.min, sel.max
                        )
                    }
            }

            is DocumentSelection.Parts -> {
                val first = sel.parts.firstOrNull() ?: return
                documentElements.firstOrNull { it.id == first.elementId }
                    ?.let { it as? DocumentElement.Paragraph }
                    ?.let {
                        com.tosin.docprocessor.domain.formatting.FormatPainterPolicy.capture(
                            it.spans, first.min, first.max
                        )
                    }
            }

            null -> null
        }
        if (com.tosin.docprocessor.domain.formatting.FormatPainterPolicy.isApplicable(snapshot)) {
            formatPainterSnapshot = snapshot
            formatPainterSticky = sticky
            _uiState.value = _uiState.value.copy(formatPainterActive = true)
        }
    }

    /** Applies the armed painter snapshot to the current selection (WF-D28). */
    fun applyFormatPainter() {
        val snapshot = formatPainterSnapshot ?: return cancelFormatPainter()
        val sel = _uiState.value.activeSelection ?: return
        val parts = when (sel) {
            is DocumentSelection.Range -> listOf(sel)
            is DocumentSelection.Parts -> sel.parts
        }
        var mutated = false
        val newElements = documentElements.map { element ->
            if (element !is DocumentElement.Paragraph) return@map element
            val ranges = parts.filter { it.elementId == element.id && !it.collapsed }
            if (ranges.isEmpty()) return@map element
            var spans = element.spans
            ranges.forEach { r ->
                spans = com.tosin.docprocessor.domain.editor.CharacterFormatPolicy
                    .apply(spans, r.min, r.max, snapshot.patch)
            }
            mutated = true
            element.copy(spans = spans)
        }
        if (mutated) {
            applyMutation(newElements, "format painter", coalesceKey = "format:${sel.elementId}")
        }
        if (!formatPainterSticky) cancelFormatPainter() else refreshCharacterFormatState()
    }

    fun cancelFormatPainter() {
        formatPainterSnapshot = null
        formatPainterSticky = false
        if (_uiState.value.formatPainterActive) {
            _uiState.value = _uiState.value.copy(formatPainterActive = false)
        }
    }

    /** Document character styles for the gallery (WF-D30). */
    fun characterStyleEntries(): List<com.tosin.docprocessor.domain.formatting.CharacterStylePolicy.CharacterStyleEntry> =
        com.tosin.docprocessor.domain.formatting.CharacterStylePolicy.catalog(
            parsedDocument.styles.textStyles
        )

    fun applyCharacterStyle(entry: com.tosin.docprocessor.domain.formatting.CharacterStylePolicy.CharacterStyleEntry) {
        applyCharacterFormat(
            com.tosin.docprocessor.domain.formatting.CharacterStylePolicy.toPatch(entry.style)
                .copy(characterStyleId = entry.id, characterStyleName = entry.name)
        )
    }

    // --- Draft view block commands (WF-B18) ---

    private fun canMutateDraft(): Boolean = session.canMutateDraft()

    /**
     * Single content-mutation funnel (WF-C19–C21): snapshots the current
     * elements into [editHistory], applies [newElements] and syncs derived
     * state (autosave included). Every document edit must go through here so
     * undo/redo and autosave stay consistent. [coalesceKey] groups typing
     * bursts (e.g. `"text:$elementId"`) into one undo step; structural edits
     * pass null. No-ops (identical content) are ignored.
     */
    private fun applyMutation(
        newElements: List<DocumentElement>,
        label: String,
        coalesceKey: String? = null,
        refreshOutline: Boolean = false
    ) = session.applyMutation(newElements, label, coalesceKey, refreshOutline)

    private fun refreshHistoryFlags() = session.refreshHistoryFlags()

    private fun applyDraftMutation(
        newElements: List<DocumentElement>,
        label: String = "edit"
    ) = session.applyDraftMutation(newElements, label)

    fun insertDraftBlock(kind: com.tosin.docprocessor.domain.editor.DraftBlockKind, afterIndex: Int) {
        val elements = documentElements
        val next = when (kind) {
            com.tosin.docprocessor.domain.editor.DraftBlockKind.PARAGRAPH ->
                DocumentEditCommands.insertParagraph(elements, afterIndex)

            com.tosin.docprocessor.domain.editor.DraftBlockKind.HEADING ->
                DocumentEditCommands.insertHeading(elements, afterIndex)

            com.tosin.docprocessor.domain.editor.DraftBlockKind.LIST_ITEM ->
                DocumentEditCommands.insertListItem(elements, afterIndex)

            com.tosin.docprocessor.domain.editor.DraftBlockKind.TABLE ->
                DocumentEditCommands.insertTablePlaceholder(elements, afterIndex)

            com.tosin.docprocessor.domain.editor.DraftBlockKind.IMAGE,
            com.tosin.docprocessor.domain.editor.DraftBlockKind.OBJECT,
            com.tosin.docprocessor.domain.editor.DraftBlockKind.OTHER ->
                DocumentEditCommands.insertImagePlaceholder(elements, afterIndex)
        }
        applyDraftMutation(next, "insert ${kind.name.lowercase()}")
    }

    /** Inserts a new editable table at the active selection / caret (WF-H11). */
    fun insertTable(rowCount: Int = 2, columnCount: Int = 2, headerRow: Boolean = false) {
        if (!canEditBlocks()) return
        val elementId = _uiState.value.activeSelection?.elementId
            ?: _uiState.value.activeEditingElementId
            ?: return
        val index = documentElements.indexOfFirst { it.id == elementId }
        if (index < 0) return
        val next = DocumentEditCommands.insertTable(
            elements = documentElements,
            afterIndex = index,
            rowCount = rowCount,
            columnCount = columnCount,
            headerRow = headerRow
        )
        applyMutation(next, "insert table", refreshOutline = true)
    }

    // --- Table structure edits (WF-H12) -------------------------------------

    /** Grid coordinates of the cell the user last interacted with, if any. */
    var activeTableCell: Pair<Int, Int>? = null
        private set

    fun setActiveTableCell(row: Int, col: Int) {
        activeTableCell = row to col
    }

    private fun activeTableIndex(): Int? {
        val cell = activeTableCell ?: return null
        val index = documentElements.indexOfFirst { it is DocumentElement.Table }
        return index.takeIf { it >= 0 && cell.first >= 0 }
    }

    fun insertTableRow(rowIndex: Int? = null, atBeginning: Boolean = false) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val cell = activeTableCell
        val at = rowIndex ?: cell?.first?.let { if (atBeginning) it else it + 1 }
        ?: if (atBeginning) 0 else Int.MAX_VALUE
        applyMutation(
            DocumentEditCommands.insertTableRow(documentElements, index, at, atBeginning),
            "insert table row",
            refreshOutline = true
        )
    }

    fun insertTableColumn(columnIndex: Int? = null, atBeginning: Boolean = false) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val cell = activeTableCell
        val at = columnIndex ?: cell?.second?.let { if (atBeginning) it else it + 1 }
        applyMutation(
            DocumentEditCommands.insertTableColumn(documentElements, index, at, atBeginning),
            "insert table column",
            refreshOutline = true
        )
    }

    fun deleteTableRow(rowIndex: Int? = null) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val row = rowIndex ?: activeTableCell?.first ?: return
        applyMutation(
            DocumentEditCommands.deleteTableRow(documentElements, index, row),
            "delete table row",
            refreshOutline = true
        )
    }

    fun deleteTableColumn(columnIndex: Int? = null) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val col = columnIndex ?: activeTableCell?.second ?: return
        applyMutation(
            DocumentEditCommands.deleteTableColumn(documentElements, index, col),
            "delete table column",
            refreshOutline = true
        )
    }

    // --- Merge / split (WF-H13) ------------------------------------------------

    fun mergeCellsHorizontally(row: Int? = null, col: Int? = null) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        applyMutation(
            DocumentEditCommands.mergeCellsHorizontally(documentElements, index, r, c),
            "merge cells horizontally",
            refreshOutline = true
        )
    }

    fun mergeCellsVertically(row: Int? = null, col: Int? = null) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        applyMutation(
            DocumentEditCommands.mergeCellsVertically(documentElements, index, r, c),
            "merge cells vertically",
            refreshOutline = true
        )
    }

    fun splitCell(row: Int? = null, col: Int? = null) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        applyMutation(
            DocumentEditCommands.splitCell(documentElements, index, r, c),
            "split cell",
            refreshOutline = true
        )
    }

    /** Sorts the active table's body rows by [columnIndex] (WF-H15). */
    fun sortTable(columnIndex: Int, ascending: Boolean) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        applyMutation(
            DocumentEditCommands.sortTableRows(documentElements, index, columnIndex, ascending),
            "sort table rows",
            refreshOutline = true
        )
    }

    // --- Cell / table alignment & wrap (WF-H16) ---------------------------------

    private fun activeCellCoords(): Pair<Int, Int> =
        activeTableCell ?: (0 to 0)

    fun setTableCellAlignment(
        align: com.tosin.docprocessor.domain.document.model.style.TextAlignment
    ) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        applyMutation(
            DocumentEditCommands.setTableCellAlignment(documentElements, index, r, c, align),
            "set cell alignment",
            refreshOutline = true
        )
    }

    fun setTableCellVerticalAlign(
        align: com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
    ) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        applyMutation(
            DocumentEditCommands.setTableCellVerticalAlign(documentElements, index, r, c, align),
            "set cell vertical alignment",
            refreshOutline = true
        )
    }

    fun setTableCellTextWrap(nowrap: Boolean) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        applyMutation(
            DocumentEditCommands.setTableCellTextWrap(documentElements, index, r, c, if (nowrap) "nowrap" else null),
            "set cell text wrap",
            refreshOutline = true
        )
    }

    fun setTableAlignment(
        align: com.tosin.docprocessor.domain.document.model.style.TextAlignment
    ) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        applyMutation(
            DocumentEditCommands.setTableAlignment(documentElements, index, align),
            "set table alignment",
            refreshOutline = true
        )
    }

    // --- Anchor / position (WF-H17) ---------------------------------------------

    fun setTableAnchorKind(
        kind: com.tosin.docprocessor.domain.document.model.style.TableAnchorKind
    ) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        applyMutation(
            DocumentEditCommands.setTableAnchorKind(documentElements, index, kind),
            "set table anchor",
            refreshOutline = true
        )
    }

    fun setTableAnchorPosition(
        position: com.tosin.docprocessor.domain.document.model.style.TablePosition
    ) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        applyMutation(
            DocumentEditCommands.setTableAnchorPosition(documentElements, index, position),
            "set table position",
            refreshOutline = true
        )
    }

    // --- Caption / description (WF-H18) ------------------------------------------

    fun setTableCaption(caption: String?) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        applyMutation(
            DocumentEditCommands.setTableCaption(documentElements, index, caption),
            "set table caption",
            refreshOutline = true
        )
    }

    fun setTableDescription(description: String?) {
        if (!canEditBlocks()) return
        val index = activeTableIndex() ?: return
        applyMutation(
            DocumentEditCommands.setTableDescription(documentElements, index, description),
            "set table description",
            refreshOutline = true
        )
    }

    fun deleteDraftBlock(index: Int) =
        applyDraftMutation(
            DocumentEditCommands.deleteBlock(documentElements, index),
            "delete block"
        )

    fun moveDraftBlock(fromIndex: Int, toIndex: Int) =
        applyDraftMutation(
            DocumentEditCommands.moveBlock(documentElements, fromIndex, toIndex),
            "move block"
        )

    fun convertDraftBlock(index: Int, toHeading: Boolean) =
        applyDraftMutation(
            DocumentEditCommands.convertBlock(documentElements, index, toHeading),
            "convert block"
        )

    // --- Document comparison (WF-B23) ---

    private val _comparison = MutableStateFlow<DocumentDiffPolicy.ComparisonResult?>(null)
    private val _comparisonName = MutableStateFlow<String?>(null)
    val comparison = _comparison.asStateFlow()
    val comparisonName = _comparisonName.asStateFlow()

    /** Loads [uri] and diffs it against the open document's body content. */
    fun compareWithDocument(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val other = documentRepository.readDocumentFromUri(uri)
                val result = DocumentDiffPolicy.compare(documentElements, other.content)
                val name = runCatching { documentRepository.getFileName(uri) }
                    .getOrNull() ?: uri.lastPathSegment.orEmpty()
                _comparisonName.value = name
                _comparison.value = result
            } catch (e: Exception) {
                session.emit("Compare failed: ${e.localizedMessage}")
            }
        }
    }

    fun clearComparison() {
        _comparison.value = null
        _comparisonName.value = null
    }

    fun onPrintPageChanged(currentPage: Int, pageCount: Int) {
        val safePageCount = pageCount.coerceAtLeast(1)
        val pageLayout = PageLayoutState(
            pageCount = safePageCount,
            currentPage = currentPage.coerceIn(1, safePageCount)
        )
        if (_uiState.value.pageLayout != pageLayout) {
            _uiState.value = _uiState.value.copy(pageLayout = pageLayout)
        }
    }

    fun toggleEditorMode() {
        val state = _uiState.value
        if (state.editorMode != EditorMode.EDIT && state.isReadOnly) {
            session.emit(READ_ONLY_MESSAGE)
            return
        }
        val nextMode = if (state.editorMode == EditorMode.EDIT) EditorMode.PREVIEW else EditorMode.EDIT
        val leavingEdit = state.editorMode == EditorMode.EDIT && nextMode == EditorMode.PREVIEW
        _uiState.value = state.copy(
            editorMode = nextMode,
            activeEditingElementId = if (leavingEdit) null else state.activeEditingElementId,
            activeSelection = if (leavingEdit) null else state.activeSelection,
            pendingFocusElementId = if (leavingEdit) null else state.pendingFocusElementId,
            pendingFocusOffset = if (leavingEdit) 0 else state.pendingFocusOffset,
            pendingSelectAllElementId = if (leavingEdit) null else state.pendingSelectAllElementId
        )
    }

    fun enterEditMode() {
        val state = _uiState.value
        if (state.isReadOnly) {
            session.emit(READ_ONLY_MESSAGE)
            return
        }
        if (state.editorMode != EditorMode.EDIT) {
            _uiState.value = state.copy(editorMode = EditorMode.EDIT)
        }
    }

    fun saveEditsAndExitEditMode() {
        val state = _uiState.value
        if (state.editorMode != EditorMode.EDIT || state.isSaving) return
        val uri = currentUri
        if (uri == null) {
            _uiState.value = state.copy(errorMessage = "No file to save. Use Save As first.")
            session.emit("No file to save. Use Save As first.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
            try {
                val content = documentElements.toList()
                if (writeDocumentToUri(uri, content)) {
                    documentElements = content
                    val savedDocument = _currentDocument.value?.copy(content = content)
                    _currentDocument.value = savedDocument
                    _uiState.value = _uiState.value.copy(
                        documentData = savedDocument,
                        editorMode = EditorMode.PREVIEW,
                        activeEditingElementId = null,
                        activeSelection = null,
                        pendingFocusElementId = null,
                        pendingFocusOffset = 0,
                        pendingSelectAllElementId = null,
                        errorMessage = null,
                        hasUnsavedChanges = false
                    )
                    session.emit("File saved successfully!")
                }
            } finally {
                _uiState.value = _uiState.value.copy(isSaving = false)
            }
        }
    }

    /**
     * Toggles the star for the open document in the shared Home store.
     * No-op for unsaved documents (no URI to key the star on).
     */
    fun toggleStarred() {
        val uri = currentUri ?: return
        homePreferences.starredUris = StarredDocumentPolicy.toggleStarredUri(
            homePreferences.starredUris, uri.toString()
        )
    }

    fun toggleSuggestChanges() {
        _uiState.value = _uiState.value.copy(isSuggestChangesEnabled = !_uiState.value.isSuggestChangesEnabled)
    }

    fun updateSearchQuery(query: String) {
        // Implement search logic if needed
    }

    /**
     * Reverts the last content mutation (WF-C19). Works in any editor mode —
     * the history belongs to the document, not the surface. Restoring marks
     * the document dirty and re-syncs outline/autosave.
     */
    fun undo() {
        val restored = editHistory.undo(documentElements) ?: return
        documentElements = restored
        clearEditTransientState()
        refreshHistoryFlags()
        refreshListFormatState()
        syncDocumentState(hasUnsavedChanges = true, refreshOutline = true)
    }

    /** Reapplies the most recently undone mutation (WF-C20). */
    fun redo() {
        val restored = editHistory.redo(documentElements) ?: return
        documentElements = restored
        clearEditTransientState()
        refreshHistoryFlags()
        refreshListFormatState()
        syncDocumentState(hasUnsavedChanges = true, refreshOutline = true)
    }

    /** Drops caret/selection/focus state that may point at stale offsets after undo/redo. */
    private fun clearEditTransientState() = session.clearEditTransientState()

    fun onFilePicked(uri: Uri?) {
        uri?.let {
            currentUri = it
            currentDocumentUri.value = it
            viewModelScope.launch(Dispatchers.IO) {
                _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
                try {
                    applyParseResult(it, documentRepository.readDocumentFromUri(it))
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(errorMessage = e.message ?: "Failed to load file")
                    session.emit("Failed to open file: ${e.localizedMessage}")
                } finally {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
            }
        }
    }

    /** WF-U6/U2/U14: surfaces bounded image-decode degradation in the diagnostics pane. */
    fun recordRendererDiagnostic(diagnostic: ParseDiagnostic) {
        if (diagnostic.severity == ParseDiagnostic.Severity.ERROR) {
            recordNonFatal(
                stage = DiagnosticEvent.Stage.RENDER,
                code = diagnostic.code?.name ?: "RENDER_UNCLASSIFIED_ERROR",
                messageKey = "render.diagnostic.error"
            )
        }
        val current = _diagnostics.value
        val duplicate = current.any { existing ->
            existing.code == diagnostic.code &&
                    existing.construct == diagnostic.construct &&
                    existing.message == diagnostic.message
        }
        if (duplicate) return
        val updated = (current + diagnostic).takeLast(MAX_RENDERER_DIAGNOSTICS)
        _diagnostics.value = updated
        _uiState.value = _uiState.value.copy(diagnostics = DiagnosticsSummary.from(updated))
    }

    fun closeDocument() {
        imageLoader?.clearNow()
        // Cancel the pending timer but keep any written draft: it is the only
        // recovery copy when the document closes with unsaved changes.
        currentUri?.let { autosaveCoordinator.cancel(it.toString()) }
        editHistory.clear()
        currentUri = null
        currentDocumentUri.value = null
        parsedDocument = ParsedDocument()
        documentElements = emptyList()
        printPages = emptyList()
        _currentDocument.value = null
        _diagnostics.value = emptyList()
        _uiState.value = EditorUiState()
    }

    fun updateParagraph(index: Int, newContent: AnnotatedString) {
        if (_uiState.value.editorMode != EditorMode.EDIT || _uiState.value.isReadOnly) return

        val currentList = documentElements.toMutableList()
        if (index in currentList.indices) {
            val element = currentList[index]
            if (element is DocumentElement.Paragraph) {
                val spans = AnnotatedStringMappers.toTextSpans(
                    annotatedString = newContent,
                    originalSpans = element.spans,
                    listLabel = element.listLabel
                )
                if (spans == element.spans) return
                var nextSpans = spans
                // WF-D21: apply pending caret format / clear-formatting to the
                // freshly inserted range so typed text inherits the toggle.
                if (pendingCharacterFormat != null || pendingClearFormatting) {
                    val inserted = insertedRange(element.spans, nextSpans)
                    if (inserted != null) {
                        if (pendingClearFormatting) {
                            nextSpans = com.tosin.docprocessor.domain.editor.ClearFormattingPolicy
                                .apply(nextSpans, inserted.first, inserted.second)
                        }
                        pendingCharacterFormat?.let { patch ->
                            nextSpans = com.tosin.docprocessor.domain.editor.CharacterFormatPolicy
                                .apply(nextSpans, inserted.first, inserted.second, patch)
                        }
                        pendingCharacterFormat = null
                        pendingClearFormatting = false
                    }
                }
                currentList[index] = element.copy(spans = nextSpans)
                applyMutation(
                    currentList,
                    "edit text",
                    coalesceKey = "text:${element.id}"
                )
            }
        }
    }

    fun updateSectionHeader(index: Int, newText: String) {
        if (_uiState.value.editorMode != EditorMode.EDIT || _uiState.value.isReadOnly) return

        val currentList = documentElements.toMutableList()
        if (index in currentList.indices) {
            val element = currentList[index]
            if (element is DocumentElement.SectionHeader) {
                if (element.text == newText) return
                currentList[index] = element.copy(text = newText)
                applyMutation(
                    currentList,
                    "edit heading",
                    coalesceKey = "text:${element.id}",
                    refreshOutline = true
                )
            }
        }
    }

    fun setActiveEditingElement(elementId: String?) {
        if (_uiState.value.activeEditingElementId != elementId) {
            _uiState.value = _uiState.value.copy(
                activeEditingElementId = elementId,
                activeSelection = null
            )
            refreshCharacterFormatState()
            refreshListFormatState()
            refreshParagraphFormatState()
        }
    }

    fun setActiveSelection(selection: DocumentSelection?) {
        if (_uiState.value.activeSelection != selection) {
            _uiState.value = _uiState.value.copy(activeSelection = selection)
            refreshCharacterFormatState()
            refreshListFormatState()
            refreshParagraphFormatState()
        }
    }

    /**
     * Locates the range of newly inserted text between old and new span lists
     * (same concatenated length delta). Returns null when the edit was not a
     * pure insertion (e.g. deletion or replacement).
     */
    private fun insertedRange(
        oldSpans: List<com.tosin.docprocessor.data.parser.internal.models.TextSpan>,
        newSpans: List<com.tosin.docprocessor.data.parser.internal.models.TextSpan>
    ): Pair<Int, Int>? {
        val oldText = com.tosin.docprocessor.domain.editor.TextSpanPolicy.text(oldSpans)
        val newText = com.tosin.docprocessor.domain.editor.TextSpanPolicy.text(newSpans)
        if (newText.length <= oldText.length || !newText.startsWith(
                oldText.substring(
                    0,
                    commonPrefix(oldText, newText)
                )
            )
        ) {
            // Fall through to prefix/suffix diff below.
        }
        var prefix = 0
        val maxPrefix = minOf(oldText.length, newText.length)
        while (prefix < maxPrefix && oldText[prefix] == newText[prefix]) prefix++
        var suffix = 0
        val maxSuffix = minOf(oldText.length - prefix, newText.length - prefix)
        while (suffix < maxSuffix &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) suffix++
        val insertedLength = newText.length - oldText.length
        if (insertedLength <= 0) return null
        if (prefix + suffix != oldText.length) return null
        return prefix to (prefix + insertedLength)
    }

    private fun commonPrefix(a: String, b: String): Int {
        var i = 0
        while (i < minOf(a.length, b.length) && a[i] == b[i]) i++
        return i
    }

    fun consumePendingFocus() {
        if (_uiState.value.pendingFocusElementId != null) {
            _uiState.value = _uiState.value.copy(
                pendingFocusElementId = null,
                pendingFocusOffset = 0
            )
        }
    }

    private fun canEditBlocks(): Boolean = session.canEditBlocks()

    /** Splits the paragraph/heading containing [caretOffset] and focuses the new block. */
    fun splitBlockAtCaret(elementId: String, caretOffset: Int) {
        if (!canEditBlocks()) return
        val index = documentElements.indexOfFirst { it.id == elementId }
        if (index < 0) return
        val nextStyle = resolveNextParagraphStyleForSplit(documentElements[index])
        val result = ParagraphSplitPolicy.splitBlockAtCaret(
            documentElements, index, caretOffset, nextParagraphStyle = nextStyle
        ) ?: return
        // Enter inside a list creates the next logical item: both halves carry
        // listInfo, so a numbering pass advances the marker on the new block.
        val elements = com.tosin.docprocessor.domain.editor.ListNumberingPolicy
            .renderLabels(result.elements)
        _uiState.value = _uiState.value.copy(
            activeEditingElementId = result.secondElementId,
            pendingFocusElementId = result.secondElementId,
            pendingFocusOffset = 0
        )
        applyMutation(elements, "split block", refreshOutline = true)
    }

    private fun resolveNextParagraphStyleForSplit(
        element: com.tosin.docprocessor.domain.model.DocumentElement
    ): com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle? {
        val catalogue = parsedDocument.styles
        return when (element) {
            is com.tosin.docprocessor.domain.model.DocumentElement.Paragraph -> {
                // List items continue their own list/style; next-style transitions
                // apply to ordinary paragraphs/headings.
                if (element.listInfo != null) return null
                com.tosin.docprocessor.domain.style.NextParagraphStylePolicy
                    .resolveAfterParagraph(element, catalogue)
                    ?.style
            }

            // Splitting a heading keeps the same heading level on both halves;
            // a "next style" transition applies only when leaving the heading.
            is com.tosin.docprocessor.domain.model.DocumentElement.SectionHeader -> null

            else -> null
        }
    }

    fun mergeBlockBackward(elementId: String) = mergeBlock(elementId, backward = true)

    fun mergeBlockForward(elementId: String) = mergeBlock(elementId, backward = false)

    private fun mergeBlock(elementId: String, backward: Boolean) {
        if (!canEditBlocks()) return
        val index = documentElements.indexOfFirst { it.id == elementId }
        if (index < 0) return
        val result = if (backward) {
            BlockMergePolicy.mergeBackward(documentElements, index)
        } else {
            BlockMergePolicy.mergeForward(documentElements, index)
        }
        when (result) {
            is BlockMergePolicy.MergeResult.Merged -> {
                _uiState.value = _uiState.value.copy(
                    activeEditingElementId = result.caretElementId,
                    pendingFocusElementId = result.caretElementId,
                    pendingFocusOffset = result.caretOffset
                )
                applyMutation(result.elements, "merge blocks", refreshOutline = true)
            }

            BlockMergePolicy.MergeResult.Blocked -> {
                session.emit("Cannot merge across this element")
            }

            BlockMergePolicy.MergeResult.NotAtBoundary -> Unit
        }
    }

    /** Inserts a break after the active/selected block, splitting at the caret when needed. */
    fun insertBreak(kind: DocumentBreakPolicy.BreakKind) {
        insertBreak(kind, com.tosin.docprocessor.domain.document.model.style.SectionBreakType.NEXT_PAGE)
    }

    /** Section breaks honour the authored start type (WF-J9). */
    fun insertBreak(
        kind: DocumentBreakPolicy.BreakKind,
        sectionType: com.tosin.docprocessor.domain.document.model.style.SectionBreakType
    ) {
        if (!canEditBlocks()) return
        val anchorId = _uiState.value.activeSelection?.elementId
            ?: _uiState.value.activeEditingElementId
        val index = anchorId?.let { id -> documentElements.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?: documentElements.indexOfLast { MobileContentPolicyLike.isBody(it) }
        if (index < 0) return
        val caret = _uiState.value.activeSelection
            ?.takeIf { it.elementId == anchorId && it.collapsed }
            ?.let { it.end }
        val next = DocumentBreakPolicy.insertBreak(documentElements, index, kind, caret, sectionType)
        applyMutation(next, "insert break", refreshOutline = true)
    }

    /** Inserts a horizontal rule after the active/selected block (WF-O4). */
    fun insertHorizontalRule() {
        if (!canEditBlocks()) return
        val anchorId = _uiState.value.activeSelection?.elementId
            ?: _uiState.value.activeEditingElementId
        val index = anchorId?.let { id -> documentElements.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?: documentElements.indexOfLast { MobileContentPolicyLike.isBody(it) }
        if (index < 0) return
        val caret = _uiState.value.activeSelection
            ?.takeIf { it.elementId == anchorId && it.collapsed }
            ?.let { it.end }
        val next = HorizontalRulePolicy.insert(documentElements, index, caret)
        applyMutation(next, "insert horizontal line", refreshOutline = true)
    }

    // --- Page setup (WF-J7/J9/J10/J15/J17/J18) ---

    /** Current effective page-setup properties (first section or defaults). */
    fun pageSetupProperties(): com.tosin.docprocessor.data.parser.internal.models.SectionProperties =
        SectionEditPolicy.currentProperties(documentElements)
            ?: SectionEditPolicy.defaultProperties()

    /** Applies a page-setup transform to every section in one undo step. */
    fun updatePageSetup(
        transform: (com.tosin.docprocessor.data.parser.internal.models.SectionProperties)
        -> com.tosin.docprocessor.data.parser.internal.models.SectionProperties
    ) {
        if (!canEditBlocks()) return
        val next = SectionEditPolicy.updateAll(documentElements, transform)
        applyMutation(next, "page setup", refreshOutline = true)
        // WF-L7: page geometry changes pagination, so generated indexes get a
        // deferred refresh once the next layout snapshot is available.
        if (exportAdapter.adapt(documentElements, parsedDocument).blocks
                .filterIsInstance<BlockNode.IndexBlock>().isNotEmpty()
        ) {
            tocRefreshAfterLayout = true
        }
    }

    /** Print scaling percent for the print preview (WF-J16); null = 100%. */
    var printScalePercent by mutableStateOf<Int?>(null)
        private set

    fun updatePrintScale(percent: Int?) {
        printScalePercent = percent?.coerceIn(10, 400)
        currentUri?.let { homePreferences.setPrintScalePercent(it.toString(), printScalePercent) }
    }

    // WF-S10: print settings (paper size, orientation, margins, scale, range).
    // Copies/duplex are advisory — the system print dialog owns them.
    var printSettings by mutableStateOf(PrintSettings())
        private set

    fun updatePrintSettings(settings: PrintSettings) {
        printSettings = settings
    }

    // WF-S11/S12: PDF export options (geometry, headers/footers, image
    // quality, page range, archival mode).
    var pdfExportOptions by mutableStateOf(PdfExportOptions())
        private set

    fun updatePdfExportOptions(options: PdfExportOptions) {
        pdfExportOptions = options
    }

    /**
     * Paginates [data] with an explicit [dimensions] override for export/print
     * (WF-S10/S11). Runs a full pagination pass without touching the UI
     * snapshot, so preview state is unaffected.
     */
    private suspend fun pagesForDimensions(
        data: DocumentData,
        dimensions: PageDimensions
    ): List<PageModel> = withContext(Dispatchers.Default) {
        layoutEngine.paginate(data, dimensions, layoutIsDarkMode).pages
    }

    private fun currentDocumentData(): DocumentData = DocumentData(
        id = _currentDocument.value?.id.orEmpty(),
        filename = _currentDocument.value?.filename.orEmpty(),
        content = documentElements,
        format = _currentDocument.value?.format.orEmpty()
    )

    /** Current preview page as a 0-based index for "current" page ranges. */
    private fun currentPageIndexZeroBased(): Int =
        (_uiState.value.pageLayout.currentPage - 1).coerceAtLeast(0)

    /**
     * Sends the document to the system print service (WF-S8/S10/S14). When
     * print settings change page geometry the document is re-paginated for the
     * job; a page range selects a subset while preserving original page
     * numbers inside headers/footers.
     */
    fun printCurrentDocument() {
        if (layoutSnapshot.pages.isEmpty()) {
            session.emit("Nothing to print yet — the document is still laying out.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            PrintSettingsResolver.validate(printSettings).firstOrNull()?.let { problem ->
                session.emit(problem)
                return@launch
            }
            try {
                val data = currentDocumentData()
                val baseDimensions = dimensionsFor(data)
                val pages = if (PrintSettingsResolver.requiresRepagination(printSettings, baseDimensions)) {
                    pagesForDimensions(
                        data,
                        PrintSettingsResolver.effectiveDimensions(printSettings, baseDimensions)
                    )
                } else {
                    layoutSnapshot.pages
                }
                if (pages.isEmpty()) {
                    session.emit("Nothing to print — the selected settings produced no pages.")
                    return@launch
                }
                val selected = PageSelectionPolicy.selectBySpec(
                    pages, printSettings.pageRange, currentPageIndexZeroBased()
                ).getOrElse { failure ->
                    session.emit(failure.message ?: "Invalid page range.")
                    return@launch
                }
                val context = androidContext.value ?: return@launch
                val jobName = _currentDocument.value?.filename?.ifBlank { null } ?: "document"
                PrintHelper(context).printDocument(
                    jobName = jobName,
                    pages = selected,
                    settings = printSettings,
                    isDarkMode = layoutIsDarkMode
                )
            } catch (e: Exception) {
                session.emit("Print failed: ${e.localizedMessage}")
            }
        }
    }

    /**
     * Exports the document to a PDF file (WF-S3/S11/S12/S14). Geometry options
     * trigger a dedicated re-pagination pass; headers/footers, image quality
     * and page range are applied to the resulting page list.
     */
    fun exportPdf(uri: Uri) {
        if (layoutSnapshot.pages.isEmpty()) {
            session.emit("Nothing to export yet — the document is still laying out.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val context = androidContext.value
            if (context == null) {
                session.emit("PDF export is unavailable in this environment.")
                return@launch
            }
            PdfExportOptionsResolver.validate(pdfExportOptions).firstOrNull()?.let { problem ->
                session.emit(problem)
                return@launch
            }
            try {
                _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
                val data = currentDocumentData()
                val baseDimensions = dimensionsFor(data)
                val allPages = if (PdfExportOptionsResolver.requiresRepagination(pdfExportOptions, baseDimensions)) {
                    pagesForDimensions(
                        data,
                        PdfExportOptionsResolver.effectiveDimensions(pdfExportOptions, baseDimensions)
                    )
                } else {
                    layoutSnapshot.pages
                }
                if (allPages.isEmpty()) {
                    session.emit("Nothing to export — the selected options produced no pages.")
                    return@launch
                }
                val pages = PageSelectionPolicy.selectBySpec(
                    allPages, pdfExportOptions.pageRange, currentPageIndexZeroBased()
                ).getOrElse { failure ->
                    session.emit(failure.message ?: "Invalid page range.")
                    return@launch
                }
                val loader = DocumentImageLoaders.forContext(context)
                val unitConverter = com.tosin.docprocessor.domain.pagination.UnitConverter(context)
                val exporter = com.tosin.docprocessor.ui.print.PdfExporter(
                    context,
                    unitConverter,
                    com.tosin.docprocessor.core.rendering.PrintElementRenderer(
                        unitConverter = unitConverter,
                        imageDecoder = ImageSourceDecoder(context, loader),
                        imageLoader = loader,
                        onDiagnostic = ::recordRendererDiagnostic
                    )
                )
                // WF-S12: archival mode is best-effort only — consistent light
                // output is the one archival-friendly choice we control.
                val archival = pdfExportOptions.archivalMode ==
                        com.tosin.docprocessor.domain.export.pdf.PdfArchivalMode.BEST_EFFORT_ARCHIVAL
                val result = exporter.exportToUri(
                    pages, uri,
                    documentName = _currentDocument.value?.filename.orEmpty(),
                    isDarkMode = layoutIsDarkMode && !archival,
                    options = pdfExportOptions
                )
                result.fold(
                    onSuccess = {
                        val name = documentRepository.getFileName(uri).ifBlank { "document.pdf" }
                        session.emit("Exported PDF: $name")
                    },
                    onFailure = { throw it }
                )
            } catch (e: Exception) {
                recordNonFatal(
                    stage = DiagnosticEvent.Stage.EXPORT,
                    code = "PDF_EXPORT_FAILED",
                    messageKey = "export.pdf.failed",
                    failure = e
                )
                val message = e.localizedMessage ?: "Unable to export PDF"
                _uiState.value = _uiState.value.copy(errorMessage = message)
                session.emit("PDF export failed: $message")
            } finally {
                _uiState.value = _uiState.value.copy(isSaving = false)
            }
        }
    }

    /** Local predicate kept private so ViewModel does not depend on a layout package. */
    private object MobileContentPolicyLike {
        fun isBody(element: DocumentElement): Boolean = when (element) {
            is DocumentElement.Paragraph,
            is DocumentElement.SectionHeader,
            is DocumentElement.Table,
            is DocumentElement.Image,
            is DocumentElement.HorizontalRule -> true

            else -> false
        }
    }

    /** Surfaces a user-facing message through the events channel. */
    fun notifyUser(message: String) {
        session.emit(message)
    }

    // --- Selection actions (WF-C4/C11–C15) ---

    /** Latest print pages for page-granularity selection (WF-C12). */
    fun onPrintPagesChanged(pages: List<PageModel>) {
        printPages = pages
    }

    // --- Layout phase ownership (WF-U4/U5/U7) ---

    /** Installs the layout engine and triggers the first layout pass. */
    fun attachLayoutEngine(engine: LayoutEngine) {
        layoutEngine = engine
        layoutSnapshot = LayoutEngine.Snapshot()
        layoutInput = null
        requestLayout(force = true)
    }

    fun onLayoutThemeChanged(isDarkMode: Boolean) {
        if (layoutIsDarkMode == isDarkMode) return
        layoutIsDarkMode = isDarkMode
        imageLoader?.clearNow()
        requestLayout(force = true)
    }

    /** Debounced, cancellable layout request. Stale generations are discarded. */
    fun requestLayout(force: Boolean = false) {
        val engine = layoutEngine
        if (force) engine.invalidate()
        val data = DocumentData(
            id = _currentDocument.value?.id.orEmpty(),
            filename = _currentDocument.value?.filename.orEmpty(),
            content = documentElements,
            format = _currentDocument.value?.format.orEmpty()
        )
        val dimensions = dimensionsFor(data)
        val previousData = layoutInput
        val generation = ++layoutGeneration

        layoutJob?.cancel()
        layoutJob = viewModelScope.launch {
            if (!force && previousData != null) delay(layoutDebounceMs)
            if (generation != layoutGeneration) return@launch

            val snapshot = withContext(Dispatchers.Default) {
                engine.update(
                    previous = layoutSnapshot,
                    previousData = previousData,
                    currentData = data,
                    dimensions = dimensions,
                    isDarkMode = layoutIsDarkMode
                )
            }
            if (generation != layoutGeneration) return@launch

            layoutSnapshot = snapshot
            layoutInput = data
            publishLayoutWindow()
            onPrintPageChanged(
                _uiState.value.pageLayout.currentPage,
                snapshot.estimatedPageCount.coerceAtLeast(1)
            )
            if (tocRefreshAfterLayout) {
                tocRefreshAfterLayout = false
                refreshGeneratedIndexes()
            }
        }
    }

    /**
     * Reports the visible page range from the lazy list. Only page models in the
     * window (plus prefetch) are retained; the full snapshot stays in the engine
     * so scrolling back does not require re-pagination.
     */
    fun onVisiblePagesChanged(firstVisible: Int, lastVisible: Int) {
        val range = if (firstVisible < 0 || lastVisible < firstVisible) {
            0..-1
        } else {
            firstVisible..lastVisible
        }
        if (range == layoutVisibleRange) return
        layoutVisibleRange = range
        publishLayoutWindow()
    }

    private fun publishLayoutWindow() {
        val allPages = layoutSnapshot.pages
        val retained = if (layoutVisibleRange.first > layoutVisibleRange.last) {
            allPages
        } else {
            val window = PageWindowPolicy.windowFor(
                visibleIndices = layoutVisibleRange.toList(),
                prefetch = PageWindowPolicy.DEFAULT_PREFETCH_PAGES,
                totalEstimatedPages = allPages.size
            )
            allPages.filterIndexed { index, _ -> index in window.range }
        }
        _layoutPages.value = retained
        onPrintPagesChanged(retained)
    }

    private fun dimensionsFor(data: DocumentData): PageDimensions {
        val section = data.content.filterIsInstance<DocumentElement.Section>().firstOrNull()
        return section?.let { sectionResolver.resolve(it.properties) } ?: PageDimensions.Default
    }

    private fun currentPageModel(): PageModel? {
        val pageIndex = _uiState.value.pageLayout.currentPage - 1
        return printPages.firstOrNull { it.index == pageIndex }
            ?: layoutSnapshot.pages.getOrNull(pageIndex)
    }

    /** Plain text covered by [EditorUiState.activeSelection], or null. */
    fun selectedPlainText(): String? =
        SelectionSerializer.serialize(documentElements, _uiState.value.activeSelection)
            ?.plainText
            ?.ifEmpty { null }

    /**
     * Copies the active selection to the clipboard with formatting (WF-C14):
     * plain text plus an HTML representation via [ClipboardGateway].
     */
    fun copySelection() {
        val payload = SelectionSerializer.serialize(
            documentElements, _uiState.value.activeSelection
        ) ?: return
        clipboardGateway.setSelection(payload)
    }

    /**
     * Cuts the active selection (WF-C15): rich copy followed by deletion
     * through [SelectionDeletePolicy]. Disabled in read-only mode.
     */
    fun cutSelection() {
        if (!canEditBlocks()) return
        copySelection()
        deleteActiveSelection()
    }

    /**
     * Expands the caret/selection to a granularity (WF-C12): word, sentence,
     * paragraph, current print page, or the whole document body.
     */
    fun expandSelectionTo(granularity: SelectionGranularityPolicy.Granularity) {
        if (_uiState.value.editorMode != EditorMode.EDIT || _uiState.value.isReadOnly) return
        val selection = SelectionGranularityPolicy.expand(
            elements = documentElements,
            selection = _uiState.value.activeSelection,
            fallbackElementId = _uiState.value.activeEditingElementId,
            granularity = granularity,
            page = if (granularity == SelectionGranularityPolicy.Granularity.PAGE) {
                currentPageModel()
            } else {
                null
            }
        ) ?: return
        setActiveSelection(selection)
    }

    /** Removes the active selection and places the caret at the junction. */
    fun deleteActiveSelection() {
        if (!canEditBlocks()) return
        val selection = _uiState.value.activeSelection?.takeUnless { it.collapsed }
            ?: return
        when (val result = SelectionDeletePolicy.delete(documentElements, selection)) {
            is SelectionDeletePolicy.DeleteResult.Success -> {
                val kind = result.elements.firstOrNull { it.id == result.caretElementId }
                    .let { element ->
                        if (element is DocumentElement.SectionHeader) {
                            DocumentSelection.Kind.HEADING_TEXT
                        } else {
                            DocumentSelection.Kind.PARAGRAPH_TEXT
                        }
                    }
                focusCaretAt(result.caretElementId, result.caretOffset, kind)
                applyMutation(result.elements, "delete selection", refreshOutline = true)
            }

            SelectionDeletePolicy.DeleteResult.EmptySelection,
            SelectionDeletePolicy.DeleteResult.Blocked -> {
                collapseSelection(selection.elementId, selection.min, selection.kind)
            }
        }
    }

    // --- Paste (WF-C16/C17/C18) ---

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
        if (!canEditBlocks()) return
        val content = clipboardGateway.read() ?: return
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
        if (!canEditBlocks()) return
        pendingPasteContent = null
        _showPasteOptions.value = false
        viewModelScope.launch(Dispatchers.Default) {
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
        val state = _uiState.value
        val elementId = state.activeSelection?.elementId ?: state.activeEditingElementId
        ?: return null
        val element = documentElements.firstOrNull { it.id == elementId }
            ?: return null
        return when (element) {
            is DocumentElement.Paragraph -> {
                val offset = state.activeSelection
                    ?.takeIf { it.elementId == elementId && it.collapsed }
                    ?.min ?: TextSpanPolicy.length(element.spans)
                TextSpanPolicy.spanAt(element.spans, offset)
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
        val state = _uiState.value
        var elementId = state.activeSelection?.elementId ?: state.activeEditingElementId
        ?: return
        var caretOffset = state.activeSelection
            ?.takeIf { it.elementId == elementId && it.collapsed }
            ?.min ?: run {
            val el = documentElements.firstOrNull { it.id == elementId }
            when (el) {
                is DocumentElement.Paragraph -> TextSpanPolicy.length(el.spans)
                is DocumentElement.SectionHeader -> el.text.length
                else -> 0
            }
        }

        // Replace an active selection first (delete-then-insert).
        val selection = state.activeSelection
        if (selection != null && selection.elementId == elementId && !selection.collapsed) {
            when (val result = SelectionDeletePolicy.delete(documentElements, selection)) {
                is SelectionDeletePolicy.DeleteResult.Success -> {
                    applyMutation(result.elements, "delete for paste", refreshOutline = true)
                    elementId = result.caretElementId
                    caretOffset = result.caretOffset
                }

                else -> {
                    caretOffset = selection.min.coerceAtLeast(0)
                }
            }
        }

        val result = PastePolicy.insertBlocks(documentElements, elementId, caretOffset, blocks)
            ?: return
        applyMutation(result.elements, "paste", refreshOutline = true)
        focusCaretAt(result.caretElementId, result.caretOffset, result.caretKind)
    }

    // --- Table cell editing (WF-C23) ---

    /**
     * Replaces the styled spans of the table cell at grid position
     * `[row]`/`[col]` (WF-C23). Coordinates are grid columns as rendered —
     * merge spans are resolved by [TableCellEditPolicy].
     */
    fun updateTableCell(tableId: String, row: Int, col: Int, newContent: AnnotatedString) {
        if (!canEditBlocks()) return
        val index = documentElements.indexOfFirst { it.id == tableId }
        if (index < 0) return
        val table = documentElements[index] as? DocumentElement.Table ?: return
        val originalSpans = TableCellEditPolicy.spansForGridCell(table, row, col)
            ?: return
        val newSpans = AnnotatedStringMappers.toTextSpans(
            annotatedString = newContent,
            originalSpans = originalSpans.ifEmpty {
                listOf(com.tosin.docprocessor.data.parser.internal.models.TextSpan(""))
            }
        )
        val updated = TableCellEditPolicy.updateGridCellSpans(table, row, col, newSpans)
            ?: return
        if (updated == table) return
        applyMutation(
            documentElements.toMutableList().also { it[index] = updated },
            "edit table cell"
        )
    }

    // --- Header/footer editing (WF-C24) ---

    /**
     * Lists editable header/footer stories (kind + variant) for the
     * headers & footers sheet (WF-C24).
     */
    fun headerFooterStories(): List<HeaderFooterEditPolicy.StorySummary> =
        HeaderFooterEditPolicy.storiesOf(documentElements)

    /** Replaces a header/footer story's spans by story key (WF-C24/K4). */
    fun updateHeaderFooterSpans(
        key: HeaderFooterEditPolicy.StoryKey,
        newContent: AnnotatedString
    ) {
        if (!canEditBlocks()) return
        val story = HeaderFooterEditPolicy.storiesOf(documentElements)
            .firstOrNull { it.key == key } ?: return
        val newSpans = AnnotatedStringMappers.toTextSpans(
            annotatedString = newContent,
            originalSpans = story.spans
        )
        val updated = HeaderFooterEditPolicy.updateStory(
            documentElements, key, newSpans
        )
        applyMutation(updated, "edit header/footer")
    }

    /** Compatibility overload for callers that only know kind + variant. */
    fun updateHeaderFooterSpans(
        kind: com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind,
        variant: String,
        newContent: AnnotatedString
    ) {
        updateHeaderFooterSpans(
            HeaderFooterEditPolicy.StoryKey(kind, variant), newContent
        )
    }

    /** Creates a header/footer variant story, cloning the default (WF-K5/K6). */
    fun addHeaderFooterStory(key: HeaderFooterEditPolicy.StoryKey) {
        if (!canEditBlocks()) return
        val updated = HeaderFooterEditPolicy.addStory(documentElements, key)
        if (updated != documentElements) applyMutation(updated, "add header/footer")
    }

    /** Removes a header/footer story (WF-K4). */
    fun removeHeaderFooterStory(key: HeaderFooterEditPolicy.StoryKey) {
        if (!canEditBlocks()) return
        val updated = HeaderFooterEditPolicy.removeStory(documentElements, key)
        if (updated != documentElements) applyMutation(updated, "remove header/footer")
    }

    /** Links a section story to the previous section's story (WF-K7). */
    fun linkHeaderFooterToPrevious(key: HeaderFooterEditPolicy.StoryKey) {
        if (!canEditBlocks()) return
        val updated = HeaderFooterEditPolicy.link(documentElements, key)
        if (updated != documentElements) applyMutation(updated, "link header/footer")
    }

    /** Unlinks a section story, cloning inherited content (WF-K7). */
    fun unlinkHeaderFooter(key: HeaderFooterEditPolicy.StoryKey) {
        if (!canEditBlocks()) return
        val updated = HeaderFooterEditPolicy.unlink(documentElements, key)
        if (updated != documentElements) applyMutation(updated, "unlink header/footer")
    }

    /**
     * Inserts a real page field (PAGE/NUMPAGES/SECTION/SECTIONPAGES) into a
     * header/footer story at [offset] (caret position, WF-K8).
     */
    fun insertHeaderFooterField(
        key: HeaderFooterEditPolicy.StoryKey,
        kind: com.tosin.docprocessor.domain.editor
        .HeaderFooterFieldInsertionPolicy.PageFieldKind,
        offset: Int
    ) {
        if (!canEditBlocks()) return
        val hf = documentElements.filterIsInstance<DocumentElement.HeaderFooter>()
            .firstOrNull { element ->
                val c = element.content
                c.kind == key.kind && c.variant == key.variant &&
                        (key.sectionIndex == null || c.sectionIndices.isEmpty() ||
                                key.sectionIndex in c.sectionIndices)
            } ?: return
        val content = hf.content
        val blocks = content.blocks.ifEmpty {
            com.tosin.docprocessor.domain.editor
                .HeaderFooterFieldInsertionPolicy.spansToBlocks(content.spans)
        }
        val (newBlocks, _) = com.tosin.docprocessor.domain.editor
            .HeaderFooterFieldInsertionPolicy.insertFieldIntoBlocks(blocks, offset, kind)
        // Refresh flat spans/text from the rich blocks so the editor and
        // exporters see the inserted field's cached value (WF-K3/K12).
        val newSpans = com.tosin.docprocessor.data.parser.common
            .LegacyElementAdapter().storySpans(newBlocks)
        val updated = HeaderFooterEditPolicy.updateStory(
            documentElements, key, newSpans, newBlocks
        )
        if (updated != documentElements) applyMutation(updated, "insert header/footer field")
    }

    // --- Image metadata editing (WF-C25) ---

    /** Sets [editingImageId] so the properties sheet knows which image it edits. */
    fun setEditingImage(imageId: String?) {
        _uiState.value = _uiState.value.copy(editingImageId = imageId)
    }

    /** Updates an image's alt text and caption (WF-C25). */
    fun updateImageMetadata(imageId: String, altText: String?, caption: String?) {
        if (!canEditBlocks()) return
        val updated = ImageMetadataPolicy.updateImage(
            documentElements, imageId, altText, caption
        )
        if (updated == documentElements) return
        applyMutation(updated, "edit image")
    }

    /**
     * Applies the complete picture properties sheet (WF-I10–I14) in one undo
     * step. Accepts both images and drawings as the target.
     */
    fun updatePictureFormat(targetId: String, format: PictureFormat) {
        if (!canEditBlocks()) return
        val pictureUpdate = PictureEditPolicy.update(documentElements, targetId, format)
        val updated = if (pictureUpdate === documentElements) {
            ObjectEditPolicy.updateFrame(documentElements, targetId, format.toFrameStyle())
        } else pictureUpdate
        if (updated == documentElements) return
        applyMutation(updated, "edit picture")
    }

    /** Convenience handler for the toolbar's wrap-mode menu (WF-I10). */
    fun setPictureWrap(targetId: String, wrapKind: PictureWrapKind) {
        if (!canEditBlocks()) return
        val updated = PictureEditPolicy.updateWrap(documentElements, targetId, wrapKind)
        if (updated == documentElements) return
        applyMutation(updated, "change picture wrap")
    }

    /** Reads the current sheet values for one picture (image or drawing). */
    fun pictureFormatFor(targetId: String): PictureFormat? = when (
        val element = documentElements.firstOrNull { it.id == targetId }
    ) {
        is DocumentElement.Image -> PictureFormat.from(
            element.frameStyle, element.altText, element.caption
        )

        is DocumentElement.Drawing -> PictureFormat.from(
            element.info.frameStyle, element.info.altText, element.info.title
        )

        is DocumentElement.Shape -> PictureFormat.from(element.frameStyle, null, element.text)
        is DocumentElement.TextBox -> PictureFormat.from(
            element.frameStyle, null, element.spans.joinToString("") { it.text }
        )

        is DocumentElement.WordArt -> PictureFormat.from(element.frameStyle, null, element.text)
        is DocumentElement.Chart -> PictureFormat.from(element.frameStyle, null, element.title)
        is DocumentElement.SmartArt -> PictureFormat.from(element.frameStyle, null, "SmartArt")
        is DocumentElement.Icon -> PictureFormat.from(element.frameStyle, null, element.iconName)
        is DocumentElement.Equation -> PictureFormat.from(element.frameStyle, null, element.latex)
        is DocumentElement.Media -> PictureFormat.from(element.frameStyle, null, element.caption)
        is DocumentElement.EmbeddedObject -> PictureFormat.from(
            element.frameStyle, null, element.info.description
        )

        else -> null
    }

    // --- Object insertion and editing (WF-I5–I24) ----------------------------------------

    /** Inserts a new image at the active block (WF-I5). */
    fun insertImage(sourceUri: String, altText: String? = null) {
        if (!canEditBlocks()) return
        val index = activeInsertionIndex() ?: documentElements.lastIndex
        val element = DocumentElement.Image(
            sourceUri = sourceUri,
            altText = altText ?: "Picture",
            frameStyle = defaultFrame()
        )
        applyMutation(
            ObjectEditPolicy.insertAfter(documentElements, index, element),
            "insert image"
        )
    }

    /** Replaces the source of the picture currently open in the properties sheet (WF-I6). */
    fun replaceImage(sourceUri: String, targetId: String? = _uiState.value.editingImageId) {
        if (!canEditBlocks() || targetId == null) return
        val previousSource = (documentElements.firstOrNull { it.id == targetId } as? DocumentElement.Image)?.sourceUri
        val updated = ObjectEditPolicy.replaceImageSource(documentElements, targetId, sourceUri)
        if (updated == documentElements) return
        previousSource?.let { source -> imageLoader?.evictNow(source) }
        applyMutation(updated, "replace image")
    }

    /** Applies a new display size in points to any framed object (WF-I7). */
    fun resizePicture(targetId: String, widthPoints: Double, heightPoints: Double) {
        if (!canEditBlocks()) return
        val current = frameFor(targetId) ?: return
        val updated = ObjectEditPolicy.updateFrame(
            documentElements,
            targetId,
            current.copy(
                widthPoints = widthPoints.takeIf { it.isFinite() && it > 0.0 },
                heightPoints = heightPoints.takeIf { it.isFinite() && it > 0.0 }
            )
        )
        if (updated == documentElements) return
        applyMutation(updated, "resize picture")
    }

    /** Updates crop insets or mirror flags through one mutation (WF-I8/I9). */
    fun setPictureGeometry(
        targetId: String,
        cropLeft: Double? = null,
        cropTop: Double? = null,
        cropRight: Double? = null,
        cropBottom: Double? = null,
        flipHorizontal: Boolean? = null,
        flipVertical: Boolean? = null
    ) {
        if (!canEditBlocks()) return
        val current = frameFor(targetId) ?: return
        val updated = ObjectEditPolicy.updateFrame(
            documentElements,
            targetId,
            current.copy(
                cropLeft = cropLeft ?: current.cropLeft,
                cropTop = cropTop ?: current.cropTop,
                cropRight = cropRight ?: current.cropRight,
                cropBottom = cropBottom ?: current.cropBottom,
                flipHorizontal = flipHorizontal ?: current.flipHorizontal,
                flipVertical = flipVertical ?: current.flipVertical
            )
        )
        if (updated == documentElements) return
        applyMutation(updated, "edit picture geometry")
    }

    /** Inserts one of the new object kinds at the active block. */
    fun insertObject(kind: InsertObjectKind) {
        if (!canEditBlocks()) return
        val index = activeInsertionIndex() ?: documentElements.lastIndex
        val frame = defaultFrame()
        val element = createObject(kind, frame)

        applyMutation(
            ObjectEditPolicy.insertAfter(documentElements, index, element),
            "insert ${ObjectEditPolicy.label(kind)}"
        )
    }

    /** Edits rich text carried by shapes, text boxes and WordArt. */
    fun updateObjectText(targetId: String, text: String) {
        if (!canEditBlocks()) return
        val updated = ObjectEditPolicy.updateText(documentElements, targetId, text)
        if (updated == documentElements) return
        applyMutation(updated, "edit object text")
    }

    /** Applies an authored frame to any framed object. */
    fun updateObjectFrame(targetId: String, frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle) {
        if (!canEditBlocks()) return
        val updated = ObjectEditPolicy.updateFrame(documentElements, targetId, frameStyle)
        if (updated == documentElements) return
        applyMutation(updated, "edit object frame")
    }

    /** Replaces chart data in one mutation / undo step. */
    fun updateChartData(
        targetId: String,
        chartType: com.tosin.docprocessor.domain.document.model.ChartType,
        title: String?,
        categories: List<String>,
        series: List<com.tosin.docprocessor.domain.document.model.ChartSeries>
    ) {
        if (!canEditBlocks()) return
        applyMutation(
            ObjectEditPolicy.updateChart(documentElements, targetId, chartType, title, categories, series),
            "edit chart data"
        )
    }

    /** Replaces SmartArt nodes/connectors in one mutation / undo step. */
    fun updateSmartArtData(
        targetId: String,
        layout: String?,
        nodes: List<com.tosin.docprocessor.domain.document.model.DiagramNode>,
        connectors: List<com.tosin.docprocessor.domain.document.model.DiagramConnector>
    ) {
        if (!canEditBlocks()) return
        applyMutation(
            ObjectEditPolicy.updateSmartArt(documentElements, targetId, layout, nodes, connectors),
            "edit diagram"
        )
    }

    fun updateEquationData(targetId: String, latex: String?, omml: String?) {
        updateEquationContent(targetId, linear = latex, latex = latex, omml = omml)
    }

    fun updateEquationContent(
        targetId: String,
        linear: String?,
        latex: String? = null,
        omml: String? = null
    ) {
        if (!canEditBlocks()) return
        val normalizedLinear = linear?.trim()?.ifEmpty { null }
        val resolvedLatex = latex?.trim()?.ifEmpty { null } ?: normalizedLinear
        val resolvedOmml = omml?.trim()?.ifEmpty { null }
        val updated = ObjectEditPolicy.updateEquation(
            documentElements,
            targetId = targetId,
            latex = resolvedLatex,
            omml = resolvedOmml,
            linear = normalizedLinear ?: resolvedLatex
        )
        if (updated == documentElements) return
        applyMutation(updated, "edit equation")
    }

    /** WF-P5: converts an equation toward linear or professional (AST-backed) form. */
    fun convertEquation(
        targetId: String,
        target: com.tosin.docprocessor.domain.equation.EquationConversionService.Target
    ) {
        val element = documentElements.filterIsInstance<DocumentElement.Equation>().firstOrNull { it.id == targetId }
            ?: return
        val content = com.tosin.docprocessor.domain.equation.EquationContent(
            linear = element.linear, latex = element.latex, omml = element.omml
        )
        val (converted, diagnostics) = com.tosin.docprocessor.domain.equation.EquationConversionService.convert(
            content,
            target
        )
        viewModelScope.launch {
            diagnostics.warnings.forEach { session.emit("Equation conversion: $it") }
        }
        updateEquationContent(
            targetId,
            linear = converted.linear,
            latex = converted.latex,
            omml = converted.omml
        )
    }

    /** WF-P5: re-derives linear/AST/latex representations from the best source. */
    fun syncEquationRepresentations(targetId: String) {
        val element = documentElements.filterIsInstance<DocumentElement.Equation>().firstOrNull { it.id == targetId }
            ?: return
        val content = com.tosin.docprocessor.domain.equation.EquationContent(
            linear = element.linear, latex = element.latex, omml = element.omml
        )
        val (synced, diagnostics) = com.tosin.docprocessor.domain.equation.EquationConversionService.sync(content)
        viewModelScope.launch {
            diagnostics.warnings.forEach { session.emit("Equation sync: $it") }
        }
        updateEquationContent(
            targetId,
            linear = synced.linear,
            latex = synced.latex,
            omml = synced.omml
        )
    }

    /** WF-P6: toggles equation numbering; auto-assigns an anchor for cross-references. */
    fun toggleEquationNumbering(targetId: String) {
        val element = documentElements.filterIsInstance<DocumentElement.Equation>().firstOrNull { it.id == targetId }
            ?: return
        applyMutation(
            ObjectEditPolicy.setEquationNumbering(documentElements, targetId, numbered = !element.numbered),
            "toggle equation numbering",
            refreshOutline = false
        )
        renumberEquations()
    }

    /** Recomputes displayed equation numbers after structural edits (WF-P6). */
    private fun renumberEquations() {
        val numbers = com.tosin.docprocessor.domain.equation.EquationNumberingPolicy.assign(documentElements)
        val updated = ObjectEditPolicy.updateEquationNumbers(documentElements, numbers)
        if (updated != documentElements) {
            applyMutation(updated, "renumber equations", refreshOutline = false)
        }
    }

    fun updateMediaData(targetId: String, sourceUri: String, mimeType: String?, caption: String?) {
        if (!canEditBlocks()) return
        applyMutation(
            ObjectEditPolicy.updateMedia(documentElements, targetId, sourceUri, mimeType, caption),
            "edit media"
        )
    }

    /** Updates WordArt fill/outline styling (WF-O9). */
    fun updateWordArtStyle(
        targetId: String,
        textStyle: com.tosin.docprocessor.domain.document.model.style.TextStyle
    ) {
        if (!canEditBlocks()) return
        applyMutation(
            ObjectEditPolicy.updateWordArtStyle(documentElements, targetId, textStyle),
            "edit wordart style"
        )
    }

    fun updateIconData(targetId: String, iconName: String, sourceUri: String?) {
        if (!canEditBlocks()) return
        applyMutation(
            ObjectEditPolicy.updateIcon(documentElements, targetId, iconName, sourceUri),
            "edit icon"
        )
    }

    /** Arms drag-to-create for a shape on the print canvas. */
    fun prepareObjectInsertion(kind: InsertObjectKind) {
        _uiState.value = _uiState.value.copy(pendingObjectKind = kind)
    }

    fun cancelObjectInsertion() {
        if (_uiState.value.pendingObjectKind == null) return
        _uiState.value = _uiState.value.copy(pendingObjectKind = null)
    }

    /** Creates an object from a canvas drag in points (WF-I15/I16). */
    fun insertObjectFromDrag(
        kind: InsertObjectKind,
        leftPoints: Double,
        topPoints: Double,
        widthPoints: Double,
        heightPoints: Double
    ) {
        if (!canEditBlocks()) return
        val frame = defaultFrame().copy(
            anchor = com.tosin.docprocessor.domain.document.model.style.FrameAnchor.ANCHORED,
            widthPoints = widthPoints.coerceAtLeast(12.0),
            heightPoints = heightPoints.coerceAtLeast(12.0),
            positionXPoints = leftPoints,
            positionYPoints = topPoints,
            wrapStyle = com.tosin.docprocessor.domain.document.model.style.PictureWrapKind.SQUARE.asString()
        )
        val element = createObject(kind, frame)
        applyMutation(
            ObjectEditPolicy.insertAfter(documentElements, documentElements.lastIndex, element),
            "draw ${ObjectEditPolicy.label(kind)}"
        )
        _uiState.value = _uiState.value.copy(pendingObjectKind = null)
    }

    private fun createObject(
        kind: InsertObjectKind,
        frame: com.tosin.docprocessor.domain.document.model.style.FrameStyle
    ): DocumentElement = when (kind) {
        InsertObjectKind.SHAPE_RECTANGLE -> DocumentElement.Shape(
            shapeType = com.tosin.docprocessor.domain.document.model.style.ShapeType.RECTANGLE,
            frameStyle = frame
        )

        InsertObjectKind.SHAPE_ELLIPSE -> DocumentElement.Shape(
            shapeType = com.tosin.docprocessor.domain.document.model.style.ShapeType.ELLIPSE,
            frameStyle = frame
        )

        InsertObjectKind.SHAPE_LINE -> DocumentElement.Shape(
            shapeType = com.tosin.docprocessor.domain.document.model.style.ShapeType.LINE,
            frameStyle = frame
        )

        InsertObjectKind.SHAPE_ARROW -> DocumentElement.Shape(
            shapeType = com.tosin.docprocessor.domain.document.model.style.ShapeType.ARROW,
            frameStyle = frame
        )

        InsertObjectKind.SHAPE_FREEFORM -> DocumentElement.Shape(
            shapeType = com.tosin.docprocessor.domain.document.model.style.ShapeType.FREEFORM,
            frameStyle = frame,
            // Seed an editable pentagon so the shape is meaningful before a
            // dedicated point editor exists (WF-O7).
            points = listOf(
                0.5f to 0f, 1f to 0.4f, 0.85f to 1f, 0.15f to 1f, 0f to 0.4f
            )
        )

        InsertObjectKind.TEXT_BOX -> DocumentElement.TextBox(
            spans = listOf(com.tosin.docprocessor.data.parser.internal.models.TextSpan("")),
            frameStyle = frame
        )

        InsertObjectKind.WORD_ART -> DocumentElement.WordArt(text = "WordArt", frameStyle = frame)

        InsertObjectKind.CHART -> DocumentElement.Chart(
            chartType = com.tosin.docprocessor.domain.document.model.ChartType.BAR,
            title = "Chart",
            categories = listOf("A", "B", "C"),
            series = listOf(
                com.tosin.docprocessor.domain.document.model.ChartSeries("Series 1", listOf(3.0, 5.0, 2.0))
            ),
            frameStyle = frame
        )

        InsertObjectKind.SMART_ART -> DocumentElement.SmartArt(
            layout = "process",
            nodes = listOf(
                com.tosin.docprocessor.domain.document.model.DiagramNode("n1", "Start"),
                com.tosin.docprocessor.domain.document.model.DiagramNode("n2", "End")
            ),
            connectors = listOf(
                com.tosin.docprocessor.domain.document.model.DiagramConnector("n1", "n2")
            ),
            frameStyle = frame
        )

        InsertObjectKind.ICON -> DocumentElement.Icon(iconName = "Star", frameStyle = frame)

        InsertObjectKind.EQUATION -> DocumentElement.Equation(
            linear = com.tosin.docprocessor.domain.equation.EquationContentDefaults.DEFAULT_LINEAR,
            latex = com.tosin.docprocessor.domain.equation.EquationContentDefaults.DEFAULT_LINEAR,
            frameStyle = frame
        )

        InsertObjectKind.MEDIA -> DocumentElement.Media(
            sourceUri = "media://placeholder", caption = "Media", frameStyle = frame
        )
    }

    private fun activeInsertionIndex(): Int? {
        val id = _uiState.value.activeSelection?.elementId ?: _uiState.value.activeEditingElementId
        return id?.let { targetId -> documentElements.indexOfFirst { element -> element.id == targetId } }
            ?.takeIf { it >= 0 }
    }

    private fun frameFor(targetId: String): com.tosin.docprocessor.domain.document.model.style.FrameStyle? =
        when (val element = documentElements.firstOrNull { it.id == targetId }) {
            is DocumentElement.Image -> element.frameStyle
            is DocumentElement.Drawing -> element.info.frameStyle
            is DocumentElement.Shape -> element.frameStyle
            is DocumentElement.TextBox -> element.frameStyle
            is DocumentElement.WordArt -> element.frameStyle
            is DocumentElement.Chart -> element.frameStyle
            is DocumentElement.SmartArt -> element.frameStyle
            is DocumentElement.Icon -> element.frameStyle
            is DocumentElement.Equation -> element.frameStyle
            is DocumentElement.Media -> element.frameStyle
            is DocumentElement.EmbeddedObject -> element.frameStyle
            else -> null
        }

    private fun defaultFrame() = com.tosin.docprocessor.domain.document.model.style.FrameStyle(
        anchor = com.tosin.docprocessor.domain.document.model.style.FrameAnchor.INLINE,
        widthPoints = 144.0,
        heightPoints = 96.0,
        wrapStyle = com.tosin.docprocessor.domain.document.model.style.PictureWrapKind.INLINE.asString()
    )

    // --- Block drag reorder (WF-C33) ---

    /**
     * Moves the element [elementId] so it lands at [targetElementIndex]
     * (a documentElements index). Used by drag-and-drop; draft view keeps
     * using [moveDraftBlock].
     */
    fun moveElementById(elementId: String, targetElementIndex: Int) {
        if (!canEditBlocks()) return
        val from = documentElements.indexOfFirst { it.id == elementId }
        if (from < 0) return
        val to = BlockReorderPolicy.normalizedTarget(
            from, targetElementIndex, documentElements.size
        ) ?: return
        applyMutation(
            DocumentEditCommands.moveBlock(documentElements, from, to),
            "move block",
            refreshOutline = true
        )
    }

    /**
     * Pastes plain text at the active selection (or caret). Newlines normalize
     * to soft breaks per [ParagraphBreakPolicy]; inserted text inherits the
     * style at the insertion point. Rich-formatted paste is WF-C16/17 scope.
     */
    fun pastePlainText(text: String) {
        if (!canEditBlocks()) return
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        if (normalized.isEmpty()) return
        val state = _uiState.value
        val selection = state.activeSelection
        val elementId = selection?.elementId ?: state.activeEditingElementId ?: return
        val index = documentElements.indexOfFirst { it.id == elementId }
        if (index < 0) return
        when (val element = documentElements[index]) {
            is DocumentElement.Paragraph -> {
                var spans = element.spans
                val hasSelection = selection != null &&
                        selection.elementId == elementId && !selection.collapsed
                val caret = if (hasSelection) {
                    spans = TextSpanPolicy.removeRange(spans, selection.min, selection.max)
                    selection.min.coerceIn(0, TextSpanPolicy.length(spans))
                } else if (selection != null && selection.elementId == elementId) {
                    selection.min.coerceIn(0, TextSpanPolicy.length(spans))
                } else {
                    TextSpanPolicy.length(spans)
                }
                spans = TextSpanPolicy.insertText(spans, caret, normalized)
                applyMutation(
                    documentElements.toMutableList().also {
                        it[index] = element.copy(spans = spans)
                    },
                    "paste"
                )
                focusCaretAt(
                    elementId,
                    caret + normalized.length,
                    DocumentSelection.Kind.PARAGRAPH_TEXT
                )
            }

            is DocumentElement.SectionHeader -> {
                val contentLength = element.text.length
                val hasSelection = selection != null &&
                        selection.elementId == elementId && !selection.collapsed
                val caret = if (hasSelection) {
                    selection.min.coerceIn(0, contentLength)
                } else if (selection != null && selection.elementId == elementId) {
                    selection.min.coerceIn(0, contentLength)
                } else {
                    contentLength
                }
                val to = if (hasSelection) selection.max.coerceIn(caret, contentLength) else caret
                val newText = element.text.substring(0, caret) + normalized + element.text.substring(to)
                applyMutation(
                    documentElements.toMutableList().also {
                        it[index] = element.copy(text = newText)
                    },
                    "paste",
                    refreshOutline = true
                )
                focusCaretAt(
                    elementId,
                    caret + normalized.length,
                    DocumentSelection.Kind.HEADING_TEXT
                )
            }

            else -> Unit
        }
    }

    /**
     * Selects the whole document body (WF-C12 "Select all"): every
     * text-bearing element becomes a [DocumentSelection.Parts] (or a single
     * [DocumentSelection.Range] for one-block documents).
     */
    fun requestSelectAll() {
        if (_uiState.value.editorMode != EditorMode.EDIT || _uiState.value.isReadOnly) return
        val selection = SelectionGranularityPolicy.all(documentElements) ?: return
        setActiveSelection(selection)
    }

    fun consumeSelectAllRequest() {
        if (_uiState.value.pendingSelectAllElementId != null) {
            _uiState.value = _uiState.value.copy(pendingSelectAllElementId = null)
        }
    }

    private fun collapseSelection(
        elementId: String,
        offset: Int,
        kind: DocumentSelection.Kind
    ) {
        _uiState.value = _uiState.value.copy(
            activeSelection = DocumentSelection(elementId, offset, offset, kind)
        )
    }

    /** Places the caret at [contentOffset] inside [elementId] and focuses it. */
    private fun focusCaretAt(
        elementId: String,
        contentOffset: Int,
        kind: DocumentSelection.Kind
    ) {
        _uiState.value = _uiState.value.copy(
            activeEditingElementId = elementId,
            activeSelection = DocumentSelection(elementId, contentOffset, contentOffset, kind),
            pendingFocusElementId = elementId,
            pendingFocusOffset = contentOffset
        )
    }

    fun setZoomScale(scale: Float) {
        val clamped = scale.coerceIn(0.5f, 2.5f)
        if (_uiState.value.zoomScale != clamped) {
            _uiState.value = _uiState.value.copy(zoomScale = clamped)
        }
    }

    fun updateParagraphFragment(
        logicalId: String,
        fragmentIndex: Int,
        isFragment: Boolean,
        charStart: Int,
        charEnd: Int,
        updatedFragmentContent: AnnotatedString
    ) {
        if (_uiState.value.editorMode != EditorMode.EDIT || _uiState.value.isReadOnly) return

        val currentList = documentElements.toMutableList()
        val index = currentList.indexOfFirst { it.id == logicalId }
        if (index < 0) return

        val element = currentList[index]
        if (element !is DocumentElement.Paragraph) return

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
        applyMutation(
            currentList,
            "edit text",
            coalesceKey = "text:$logicalId"
        )
    }

    fun updateParagraphById(elementId: String, newContent: AnnotatedString) {
        val index = documentElements.indexOfFirst { it.id == elementId }
        if (index >= 0) {
            updateParagraph(index, newContent)
        }
    }

    fun updateSectionHeaderById(elementId: String, newText: String) {
        val index = documentElements.indexOfFirst { it.id == elementId }
        if (index >= 0) {
            updateSectionHeader(index, newText)
        }
    }

    /**
     * Explicit save from preview or edit mode (WF-A25). Writes the current
     * editor state back to [currentUri]; refuses while already saving or for
     * read-only documents. Unsaved documents must go through Save As.
     */
    fun saveCurrentFile() {
        val state = _uiState.value
        if (state.isSaving || state.isReadOnly) return
        val uri = currentUri ?: run {
            session.emit("No file to save. Use Save As first.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
            try {
                if (writeDocumentToUri(uri, documentElements)) {
                    syncDocumentState(hasUnsavedChanges = false)
                    session.emit("File saved successfully!")
                }
            } finally {
                _uiState.value = _uiState.value.copy(isSaving = false)
            }
        }
    }

    // ---- WF-R4/R5/R8: document security actions ----

    /** WF-R5: mark/unmark the document as final (persisted in settings). */
    fun setMarkedAsFinal(marked: Boolean) {
        parsedDocument = parsedDocument.copy(
            settings = parsedDocument.settings.copy(markedAsFinal = marked)
        )
        _uiState.value = _uiState.value.copy(
            isMarkedAsFinal = marked,
            finalEditAnyway = false
        )
        syncDocumentState(hasUnsavedChanges = true)
    }

    /** WF-R5: session-scoped "Edit Anyway" for a marked-as-final document. */
    fun editAnywayFromFinal() {
        _uiState.value = _uiState.value.copy(finalEditAnyway = true)
    }

    /** WF-R4: set/clear the read-only recommendation flag. */
    fun setReadOnlyRecommendation(recommended: Boolean) {
        parsedDocument = parsedDocument.copy(
            settings = parsedDocument.settings.copy(readOnlyRecommended = recommended)
        )
        _uiState.value = _uiState.value.copy(isReadOnlyRecommended = recommended)
        syncDocumentState(hasUnsavedChanges = true)
    }

    /** WF-R8: run the document inspector and expose findings. */
    fun runDocumentInspection() {
        val report = com.tosin.docprocessor.domain.security.inspection.DocumentInspector.inspect(parsedDocument)
        _uiState.value = _uiState.value.copy(
            securityWarnings = report.findings.map { "${it.category}: ${it.description}" }
        )
        session.emit("Inspection found ${report.totalFindings} item(s)")
    }

    /**
     * Adapts [content] back to a [ParsedDocument] and writes it to [uri],
     * adopting the result as the current parsed state. Returns true on
     * success; failures surface through `errorMessage`/events and return
     * false so callers can skip follow-up state changes (e.g. leaving edit
     * mode).
     */
    private suspend fun writeDocumentToUri(uri: Uri, content: List<DocumentElement>): Boolean {
        return try {
            val exportDocument = exportAdapter.adapt(content, parsedDocument)
            documentRepository.saveDocumentToUri(uri, exportDocument)
            parsedDocument = exportDocument
            reportFidelityLosses(exportDocument, uri)
            // The explicit save supersedes any pending draft snapshot.
            draftRepository.deleteDraft(uri.toString())
            autosaveCoordinator.cancel(uri.toString())
            _uiState.value = _uiState.value.copy(
                autosaveStatus = AutosavePolicy.AutosaveStatus.IDLE,
                lastAutosavedAt = null
            )
            true
        } catch (e: Exception) {
            recordNonFatal(
                stage = DiagnosticEvent.Stage.EXPORT,
                code = "SAVE_FAILED",
                messageKey = "document.save.failed",
                failure = e
            )
            val message = e.localizedMessage ?: "Unable to save file"
            _uiState.value = _uiState.value.copy(errorMessage = message)
            session.emit("Save failed: $message")
            false
        }
    }

    /**
     * WF-S13: surfaces documented fidelity loss for the written target so
     * approximations are never silent. Emits a single concise event listing the
     * first few degradations; the full contract lives in [FidelityContract].
     */
    private suspend fun reportFidelityLosses(document: ParsedDocument, uri: Uri) {
        val mime = runCatching { documentRepository.getMimeType(uri) }.getOrNull()
        val target = DocumentOutputTarget.fromMimeType(mime) ?: return
        val losses = FidelityContract.detectLosses(document, target)
        if (losses.isEmpty()) return
        val shown = losses.take(3).joinToString("; ")
        val more = if (losses.size > 3) " (+${losses.size - 3} more)" else ""
        viewModelScope.launch {
            session.emit("Note: ${target.label} approximates some content: $shown$more")
        }
    }

    fun saveDocumentToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isSaving = true)
            try {
                if (writeDocumentToUri(uri, documentElements)) {
                    currentUri = uri
                    currentDocumentUri.value = uri
                    syncDocumentState(hasUnsavedChanges = false)
                    session.emit("File saved successfully!")
                }
            } finally {
                _uiState.value = _uiState.value.copy(isSaving = false)
            }
        }
    }

    fun loadDocument(filePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            documentRepository.loadDocument(filePath)
                .catch { exception ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = exception.message ?: "Unknown error"
                    )
                    session.emit("Load failed: ${exception.localizedMessage}")
                }
                .collect { document ->
                    imageLoader?.clearNow()
                    withContext(Dispatchers.Main) {
                        editHistory.clear()
                        documentElements = document.content
                        parsedDocument = exportAdapter.adapt(document.content)
                        _uiState.value = _uiState.value.copy(isReadOnly = false)
                        refreshHistoryFlags()
                    }
                    _currentDocument.value = document
                    syncDocumentState(document, hasUnsavedChanges = false)
                    _uiState.value = _uiState.value.copy(isLoading = false)
                    requestLayout(force = true)
                }
        }
    }

    fun saveDocument() {
        val document = _currentDocument.value?.copy(content = documentElements) ?: run {
            session.emit("No document to save.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
            documentRepository.saveDocument(document)
                .catch { exception ->
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        errorMessage = exception.message ?: "Unknown error"
                    )
                    session.emit("Save failed: ${exception.localizedMessage}")
                }
                .collect {
                    syncDocumentState(document, hasUnsavedChanges = false)
                    session.emit("File saved successfully!")
                    _uiState.value = _uiState.value.copy(isSaving = false)
                }
        }
    }

    fun onFileCreated(uri: Uri?, templateId: String? = null) {
        uri?.let {
            // Recomposition/config change can re-deliver the same URI; rewriting
            // the template would discard content the user already typed.
            if (currentUri == it && documentElements.isNotEmpty()) return
            currentUri = it
            currentDocumentUri.value = it
            viewModelScope.launch(Dispatchers.IO) {
                _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
                try {
                    val template = templateId?.let { id ->
                        // A stale or unknown template id must fail loudly: silently
                        // falling back to a blank document would lose the template.
                        templateProvider.findTemplate(id)
                            ?: throw IllegalArgumentException("Unknown document template: $id")
                    }
                    if (template != null) {
                        documentRepository.createDocumentFromTemplate(it, template)
                    } else {
                        documentRepository.createNewDocument(it)
                    }
                    // Parse the written package back so documentElements,
                    // parsedDocument and diagnostics come from the exact same
                    // path as opening an existing file.
                    applyParseResult(it, documentRepository.readDocumentFromUri(it))
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = e.message ?: "Failed to create document"
                    )
                    session.emit("Failed to create document: ${e.localizedMessage}")
                } finally {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
            }
        }
    }

    /**
     * Opens a recovered autosave draft (WF-A31). When [uri] is present the
     * draft is associated with that document; otherwise it opens as an
     * unsaved document that must be written via Save As.
     */
    fun openRestoredDraft(result: ParseResult, uri: Uri?, fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                if (uri != null) {
                    currentUri = uri
                    currentDocumentUri.value = uri
                    applyParseResult(uri, result)
                    // The draft may differ from what is on disk; treat the
                    // restored content as unsaved work.
                    syncDocumentState(hasUnsavedChanges = true)
                } else {
                    applyDraftResult(result, fileName)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = e.message ?: "Failed to restore draft"
                )
                session.emit("Failed to restore draft: ${e.localizedMessage}")
            } finally {
                _uiState.value = _uiState.value.copy(isLoading = false)
            }
        }
    }

    private suspend fun applyDraftResult(result: ParseResult, fileName: String) {
        val elements = result.content
        val document = DocumentData(
            filename = fileName,
            content = elements,
            format = fileName.substringAfterLast('.', "txt")
        )
        val openError = result.diagnostics
            .firstOrNull { it.severity == ParseDiagnostic.Severity.ERROR }
        imageLoader?.clearNow()
        withContext(Dispatchers.Main) {
            editHistory.clear()
            documentElements = elements
            parsedDocument = result.document
            _currentDocument.value = document
            _diagnostics.value = result.diagnostics
            syncDocumentState(document, hasUnsavedChanges = true)
            refreshHistoryFlags()
            _uiState.value = _uiState.value.copy(
                compatibility = result.compatibility,
                diagnostics = DiagnosticsSummary.from(result.diagnostics),
                outline = result.document.outline,
                protected = result.document.settings.isProtected,
                isReadOnly = result.readOnly,
                errorMessage = openError?.message
            )
        }
        session.emit("Restored draft: $fileName")
    }

    /** Shared tail of the open and create flows: state, recents, diagnostics, event. */
    private suspend fun applyParseResult(uri: Uri, result: ParseResult) {
        // WF-R10: gate macro-enabled/active-content documents before editing.
        val assessment = com.tosin.docprocessor.domain.security.activecontent.ActiveContentPolicy.assess(
            parts = result.preservedParts + result.document.opaqueParts,
            sourceMimeType = result.sourceMimeType
        )
        val macroResult = com.tosin.docprocessor.domain.security.activecontent.MacroOpenPolicy.decide(assessment)
        if (macroResult.decision == com.tosin.docprocessor.domain.security.activecontent.MacroOpenDecision.REQUIRE_CONFIRMATION) {
            pendingMacroOpen = PendingMacroOpen(uri, result, macroResult)
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    pendingMacroGate = MacroGateState(
                        title = macroResult.title,
                        message = macroResult.message
                    ),
                    securityWarnings = assessment.warnings,
                    macroContentStripped = true
                )
            }
            return
        }
        applyParseResultInner(uri, result, assessment)
    }

    private data class PendingMacroOpen(
        val uri: Uri,
        val result: ParseResult,
        val gate: com.tosin.docprocessor.domain.security.activecontent.MacroOpenResult
    )

    private var pendingMacroOpen: PendingMacroOpen? = null

    /** WF-R10: user confirmed opening a macro-enabled document without macros. */
    fun confirmOpenMacroDocument(asReadOnly: Boolean = false) {
        val pending = pendingMacroOpen ?: return
        pendingMacroOpen = null
        viewModelScope.launch(Dispatchers.IO) {
            applyParseResultInner(pending.uri, pending.result, null, forcedReadOnly = asReadOnly)
        }
    }

    /** WF-R10: user cancelled the macro-enabled open. */
    fun cancelOpenMacroDocument() {
        pendingMacroOpen = null
        _uiState.value = _uiState.value.copy(pendingMacroGate = null)
        session.emit("Open cancelled")
    }

    private suspend fun applyParseResultInner(
        uri: Uri,
        result: ParseResult,
        assessment: com.tosin.docprocessor.domain.security.activecontent.ActiveContentAssessment?,
        forcedReadOnly: Boolean = false
    ) {
        val elements = result.content
        val fileName = documentRepository.getFileName(uri)
        val document = DocumentData(
            filename = fileName,
            content = elements,
            format = fileName.substringAfterLast('.', "txt")
        )
        recentFileDao.insertFile(
            RecentFile(
                uri = uri.toString(),
                fileName = fileName,
                mimeType = result.sourceMimeType
                    ?: mimeTypeFor(result.document.sourceFormat),
                fileSize = documentRepository.getFileSize(uri)
            )
        )
        val openError = result.diagnostics
            .firstOrNull { it.severity == ParseDiagnostic.Severity.ERROR }
        printScalePercent = homePreferences.printScalePercent(uri.toString())
        imageLoader?.clearNow()
        withContext(Dispatchers.Main) {
            editHistory.clear()
            documentElements = elements
            parsedDocument = result.document
            _currentDocument.value = document
            _diagnostics.value = result.diagnostics
            syncDocumentState(document, hasUnsavedChanges = false)
            refreshHistoryFlags()
            _uiState.value = _uiState.value.copy(
                compatibility = result.compatibility,
                diagnostics = DiagnosticsSummary.from(result.diagnostics),
                outline = result.document.outline,
                protected = result.document.settings.isProtected,
                isReadOnly = result.readOnly || forcedReadOnly,
                errorMessage = openError?.message,
                securityWarnings = assessment?.warnings.orEmpty(),
                macroContentStripped = assessment?.hasFindings == true,
                isReadOnlyRecommended = result.document.settings.readOnlyRecommended,
                isMarkedAsFinal = result.document.settings.markedAsFinal,
                pendingMacroGate = null
            )
        }
        if (openError == null) {
            session.emit("Opened: $fileName")
        }
    }

    /** Compatibility wrapper: infers the output format from the URI. */
    fun onSaveAs(uri: Uri?) {
        uri?.let { saveAs(it, null) }
    }

    /**
     * Save As (WF-A26): writes the current document state to [uri], verifies
     * the destination matches [target] when one was picked, then switches the
     * editor to the new file and records it in recents.
     */
    fun saveAs(uri: Uri, target: DocumentOutputTarget?) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
                val fileName = documentRepository.getFileName(uri)
                if (target != null) {
                    when (val validation = SaveAsDocumentPolicy.validateTarget(fileName, target)) {
                        is SaveAsResult.Error -> {
                            session.emit(validation.message)
                            return@launch
                        }

                        SaveAsResult.Success -> Unit
                    }
                    val resolvedMime = runCatching {
                        DocumentOutputFormatResolver.resolve(fileName, documentRepository.getMimeType(uri))
                    }.getOrNull()
                    if (DocumentOutputTarget.fromMimeType(resolvedMime) != target) {
                        session.emit(
                            "\"$fileName\" does not match the selected ${target.label} format."
                        )
                        return@launch
                    }
                }
                val exportDocument = exportAdapter.adapt(documentElements, parsedDocument)
                documentRepository.saveDocumentToUri(uri, exportDocument)
                parsedDocument = exportDocument
                draftRepository.deleteDraft(uri.toString())
                autosaveCoordinator.cancel(uri.toString())
                val extension = fileName.substringAfterLast('.', "")
                withContext(Dispatchers.Main) {
                    currentUri = uri
                    currentDocumentUri.value = uri
                    val savedDocument = (_currentDocument.value ?: DocumentData())
                        .copy(filename = fileName, format = extension)
                    _currentDocument.value = savedDocument
                    _uiState.value = _uiState.value.copy(
                        documentData = savedDocument,
                        hasUnsavedChanges = false,
                        autosaveStatus = AutosavePolicy.AutosaveStatus.IDLE,
                        lastAutosavedAt = null
                    )
                }
                recentFileDao.insertFile(
                    RecentFile(
                        uri = uri.toString(),
                        fileName = fileName,
                        mimeType = documentRepository.getMimeType(uri)
                            ?: MimeTypes.fromExtension(extension).orEmpty(),
                        fileSize = documentRepository.getFileSize(uri)
                    )
                )
                session.emit("Saved as $fileName")
            } catch (e: Exception) {
                recordNonFatal(
                    stage = DiagnosticEvent.Stage.EXPORT,
                    code = "SAVE_FAILED",
                    messageKey = "document.save.failed",
                    failure = e
                )
                val message = e.localizedMessage ?: "Unable to save file"
                _uiState.value = _uiState.value.copy(errorMessage = message)
                session.emit("Save As failed: $message")
            } finally {
                _uiState.value = _uiState.value.copy(isSaving = false)
            }
        }
    }

    /**
     * Rename the open document through SAF (WF-A21). Recents, the starred set
     * and the editor's own URI all move to the provider-returned URI.
     */
    fun renameCurrentDocument(newName: String) {
        val uri = currentUri ?: run {
            session.emit("No document to rename.")
            return
        }
        when (val result = RenameDocumentPolicy.validateFileName(newName)) {
            is RenameResult.Error -> {
                session.emit(result.message)
                return
            }

            is RenameResult.Success -> renameTo(uri, result.name)
        }
    }

    private fun renameTo(uri: Uri, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val newUri = documentRepository.renameDocument(uri, newName)
                applyUriChange(uri, newUri)
                session.emit("Renamed to ${documentRepository.getFileName(newUri)}")
            } catch (e: Exception) {
                session.emit("Rename failed: ${e.localizedMessage}")
            }
        }
    }

    /** Move the open document into a SAF tree picked via OpenDocumentTree (WF-A23). */
    fun moveCurrentDocument(destinationTreeUri: Uri) {
        val uri = currentUri ?: run {
            session.emit("No document to move.")
            return
        }
        when (val result = MoveDocumentPolicy.validateMove(uri.toString(), destinationTreeUri.toString())) {
            is MoveResult.Error -> {
                session.emit(result.message)
                return
            }

            MoveResult.Success -> moveTo(uri, destinationTreeUri)
        }
    }

    private fun moveTo(uri: Uri, destinationTreeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val newUri = documentRepository.moveDocument(uri, destinationTreeUri)
                applyUriChange(uri, newUri)
                session.emit("Moved to ${documentRepository.getFileName(newUri)}")
            } catch (e: Exception) {
                session.emit("Move failed: ${e.localizedMessage}")
            }
        }
    }

    /**
     * Byte-copy the open document to [destUri] (WF-A22). The editor stays on
     * the original; the copy is added to recents.
     */
    fun copyCurrentDocument(destUri: Uri) {
        val uri = currentUri ?: run {
            session.emit("No document to copy.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                documentRepository.copyDocument(uri, destUri)
                val fileName = documentRepository.getFileName(destUri)
                recentFileDao.insertFile(
                    RecentFile(
                        uri = destUri.toString(),
                        fileName = fileName,
                        mimeType = documentRepository.getMimeType(destUri)
                            ?: MimeTypes.fromExtension(fileName.substringAfterLast('.', "")).orEmpty(),
                        fileSize = documentRepository.getFileSize(destUri)
                    )
                )
                session.emit("Copy created: $fileName")
            } catch (e: Exception) {
                session.emit("Copy failed: ${e.localizedMessage}")
            }
        }
    }

    /**
     * Export the open document into a SAF tree (WF-A24). [choice]
     * SAME_FORMAT streams bytes verbatim; explicit targets re-encode through
     * the matching writer. The editor stays on the original document.
     */
    fun exportCurrentDocument(treeUri: Uri, choice: ExportDocumentPolicy.ExportChoice) {
        val uri = currentUri ?: run {
            session.emit("No document to export.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val target = choice.toTarget()
                val sourceName = documentRepository.getFileName(uri)
                val destName = ExportDocumentPolicy.suggestExportName(sourceName, target)
                val destMime = target?.mimeType
                    ?: documentRepository.getMimeType(uri)
                    ?: MimeTypes.fromExtension(sourceName.substringAfterLast('.', ""))
                    ?: MimeTypes.DOCX
                val destUri = documentRepository.createDocumentInTree(treeUri, destName, destMime)
                    ?: throw IllegalStateException("Could not create \"$destName\" in the selected folder")
                if (ExportDocumentPolicy.shouldByteCopy(choice)) {
                    documentRepository.copyDocument(uri, destUri)
                } else {
                    val exportDocument = exportAdapter.adapt(documentElements, parsedDocument)
                    documentRepository.saveDocumentToUri(destUri, exportDocument)
                }
                val fileName = documentRepository.getFileName(destUri).ifBlank { destName }
                recentFileDao.insertFile(
                    RecentFile(
                        uri = destUri.toString(),
                        fileName = fileName,
                        mimeType = documentRepository.getMimeType(destUri) ?: destMime,
                        fileSize = documentRepository.getFileSize(destUri)
                    )
                )
                session.emit("Exported: $fileName")
            } catch (e: Exception) {
                session.emit("Export failed: ${e.localizedMessage}")
            }
        }
    }

    /** Shared post-rename/move bookkeeping: editor URI, recents row, star. */
    private suspend fun applyUriChange(oldUri: Uri, newUri: Uri) {
        val fileName = documentRepository.getFileName(newUri)
        val mimeType = documentRepository.getMimeType(newUri)
            ?: mimeTypeFor(parsedDocument.sourceFormat)
        recentFileDao.updateFile(
            oldUri.toString(),
            RecentFile(
                uri = newUri.toString(),
                fileName = fileName.ifBlank { oldUri.lastPathSegment.orEmpty() },
                mimeType = mimeType,
                fileSize = documentRepository.getFileSize(newUri)
            )
        )
        homePreferences.starredUris = StarredDocumentPolicy.replaceStarredUri(
            homePreferences.starredUris, oldUri.toString(), newUri.toString()
        )
        withContext(Dispatchers.Main) {
            currentUri = newUri
            currentDocumentUri.value = newUri
            val renamed = (_currentDocument.value ?: DocumentData())
                .copy(filename = fileName.ifBlank { _currentDocument.value?.filename.orEmpty() })
            _currentDocument.value = renamed
            _uiState.value = _uiState.value.copy(documentData = renamed)
        }
    }

    /**
     * WF-U14: records only stable identifiers. Free-form exception messages,
     * URIs and document text are never copied into a diagnostic report.
     */
    private fun recordNonFatal(
        stage: DiagnosticEvent.Stage,
        code: String,
        messageKey: String,
        stackTrace: String = "",
        extra: Map<String, String> = emptyMap()
    ): Unit {
        runCatching {
            crashReporter.recordNonFatal(
                DiagnosticEvent(
                    kind = DiagnosticEvent.Kind.NON_FATAL,
                    code = code,
                    stage = stage,
                    messageKey = messageKey,
                    stackTrace = stackTrace,
                    timestamp = System.currentTimeMillis(),
                    appVersion = "unknown",
                    extra = extra
                )
            )
        }
    }

    private fun recordNonFatal(
        stage: DiagnosticEvent.Stage,
        code: String,
        messageKey: String,
        failure: Throwable
    ) {
        recordNonFatal(
            stage = stage,
            code = code,
            messageKey = messageKey,
            stackTrace = runCatching { failure.stackTraceToString() }.getOrDefault(failure.toString())
        )
    }

    private fun mimeTypeFor(sourceFormat: SourceFormat): String = when (sourceFormat) {
        SourceFormat.DOCX -> MimeTypes.DOCX
        SourceFormat.ODT -> MimeTypes.ODT
        SourceFormat.DOC -> MimeTypes.DOC
        SourceFormat.PDF -> MimeTypes.PDF
        SourceFormat.RTF -> MimeTypes.RTF
        SourceFormat.HTML -> MimeTypes.HTML
        SourceFormat.TXT -> MimeTypes.PLAIN_TEXT
        SourceFormat.UNKNOWN -> ""
    }

    private companion object {
        const val READ_ONLY_MESSAGE = "This document is read-only and cannot be edited."
        const val LAYOUT_DEBOUNCE_MS = 300L
        const val MAX_RENDERER_DIAGNOSTICS = 32
    }

    /** Default for tests that don't exercise autosave. */
    private object NoopDraftRepository : DraftRepository {
        override suspend fun saveDraft(documentKey: String, document: ParsedDocument) = Unit
        override suspend fun loadDraft(documentKey: String): ParsedDocument? = null
        override suspend fun deleteDraft(documentKey: String) = Unit
    }

    override fun onCleared() {
        imageLoader?.removeDiagnosticSink(imageDiagnosticSink)
        layoutJob?.cancel()
        // Flush any pending draft save; the coordinator scope outlives this
        // ViewModel so the write can still complete during teardown.
        autosaveCoordinator.flushAll()
        super.onCleared()
    }

    // ============================ WF-L: fields, indexes, references ============================

    private val richAdapter = com.tosin.docprocessor.data.parser.common.LegacyElementAdapter()

    /** User-marked alphabetical index entries (WF-L10); session-scoped. */
    private val markedIndexEntries = mutableListOf<com.tosin.docprocessor.domain.document.model.IndexEntry>()

    /** Set by page-setup edits; consumed by the next layout snapshot (WF-L7). */
    private var tocRefreshAfterLayout = false

    /**
     * Rebuilds [parsedDocument] from the editable flat elements, applies
     * [transform] to the rich document and projects the result back into
     * [documentElements] through the single mutation funnel. Returns false
     * when the transform produced no change or edits are not allowed.
     */
    private fun mutateRichDocument(
        label: String,
        transform: (ParsedDocument) -> ParsedDocument
    ): Boolean {
        if (!canEditBlocks()) return false
        val synced = exportAdapter.adapt(documentElements, parsedDocument)
        val updated = transform(synced)
        if (updated == synced) return false
        parsedDocument = updated
        val elements = richAdapter.adapt(updated)
        applyMutation(elements, label, refreshOutline = true)
        return true
    }

    /** Plain text of the block matching the active editing element, if any. */
    private fun activeBlockText(): String? {
        val state = _uiState.value
        val elementId = state.activeSelection?.elementId ?: state.activeEditingElementId
        ?: return null
        val element = documentElements.firstOrNull { it.id == elementId } ?: return null
        return when (element) {
            is DocumentElement.Paragraph -> element.spans.joinToString("") { it.text }
            is DocumentElement.SectionHeader -> element.text
            else -> null
        }
    }

    /** First top-level block index whose text matches [text], depth-first. */
    private fun blockIndexForText(blocks: List<BlockNode>, text: String?): Int {
        if (text.isNullOrEmpty()) return -1
        fun visit(nodes: List<BlockNode>): Int {
            nodes.forEachIndexed { index, block ->
                val own = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                if (own == text) return index
            }
            return -1
        }
        return visit(blocks)
    }

    /** elementId → display page number lookup built from the current layout. */
    private fun pageNumberForElementText(): (String) -> Int? {
        val textToPage = mutableMapOf<String, Int>()
        layoutSnapshot.pages.forEach { page ->
            page.elements.forEach { positioned ->
                val text = when (val element = positioned.element) {
                    is DocumentElement.SectionHeader -> element.text
                    is DocumentElement.Paragraph -> element.spans.joinToString("") { it.text }
                    is DocumentElement.Table -> element.caption
                        ?: element.rows.flatten().joinToString(" ")

                    is DocumentElement.Image -> element.caption
                    is DocumentElement.Equation -> element.caption ?: element.latex ?: element.linear
                    else -> null
                } ?: return@forEach
                textToPage.putIfAbsent(text, page.displayPageNumber)
            }
        }
        return { key -> textToPage[key] }
    }

    /** anchorName → display page number for TOF/index/bibliography entries. */
    private fun anchorPageNumbers(): Map<String, Int> {
        val lookup = pageNumberForElementText()
        val out = mutableMapOf<String, Int>()
        fun visitInlines(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Span -> visitInlines(node.children)
                    is InlineNode.Hyperlink -> visitInlines(node.children)
                    is InlineNode.Revision -> visitInlines(node.children)
                    is InlineNode.ContentControl -> visitInlines(node.children)
                    is InlineNode.Ruby -> visitInlines(node.base)
                    is InlineNode.Field -> visitInlines(node.result)
                    else -> Unit
                }
            }
        }

        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Heading -> {
                    block.anchorName?.let { anchor ->
                        lookup(BlockTreeMapper.inlineText(block.inlines))?.let { out[anchor] = it }
                    }
                }

                is BlockNode.Figure -> {
                    block.anchorName?.let { anchor ->
                        lookup(BlockTreeMapper.inlineText(block.caption))?.let { out[anchor] = it }
                    }
                }

                is BlockNode.Table -> {
                    block.anchorName?.let { anchor ->
                        lookup(BlockTreeMapper.inlineText(block.caption))?.let { out[anchor] = it }
                    }
                }

                is BlockNode.Equation -> {
                    block.anchorName?.let { anchor ->
                        lookup(block.displayText())?.let { out[anchor] = it }
                    }
                }

                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
        exportAdapter.adapt(documentElements, parsedDocument).blocks.forEach(::visitBlock)
        return out
    }

    // ---- WF-L3: update all fields ----

    /** Re-evaluates every unlocked field against the current page context (WF-L3). */
    fun updateAllFields() {
        val pageCount = printPages.size.takeIf { it > 0 }
            ?: _uiState.value.pageLayout.pageCount.coerceAtLeast(1)
        val page = currentPageModel()
        val context = if (page != null) {
            FieldContextBuilder.printContext(page, pageCount)
        } else {
            FieldEvaluator.FieldContext(
                pageNumber = _uiState.value.pageLayout.currentPage,
                pageCount = pageCount,
                date = FieldContextBuilder.defaultDate()
            )
        }
        mutateRichDocument("update fields") { doc ->
            doc.copy(blocks = FieldNodePolicy.updateAllFields(doc.blocks, context))
        }
    }

    // ---- WF-L4/L5: field code editing, shading, locking ----

    /** Field descriptors in document order for the field-code sheet (WF-L4). */
    fun fieldDescriptors(): List<FieldNodePolicy.FieldDescriptor> =
        FieldNodePolicy.descriptors(exportAdapter.adapt(documentElements, parsedDocument).blocks)

    fun openFieldCodeEditor(ordinal: Int) {
        val descriptor = fieldDescriptors().firstOrNull { it.ordinal == ordinal } ?: return
        _uiState.value = _uiState.value.copy(
            editingFieldOrdinal = ordinal,
            fieldCodeDraft = descriptor.instruction,
            fieldCodeMessage = null
        )
    }

    fun updateFieldCodeDraft(code: String) {
        _uiState.value = _uiState.value.copy(fieldCodeDraft = code)
    }

    fun fieldCodeValidation(code: String, kind: String? = null): FieldCodePolicy.FieldCodeValidation =
        FieldCodePolicy.validate(code, kind)

    /** Applies the draft field code to the field being edited (WF-L4). */
    fun applyFieldCodeEdit(): Boolean {
        val state = _uiState.value
        val ordinal = state.editingFieldOrdinal ?: return false
        val code = state.fieldCodeDraft.trim()
        val descriptor = fieldDescriptors().firstOrNull { it.ordinal == ordinal } ?: return false
        val validation = FieldCodePolicy.validate(code, descriptor.kind)
        if (!validation.ok) {
            _uiState.value = state.copy(fieldCodeMessage = validation.message)
            return false
        }
        val applied = mutateRichDocument("edit field code") { doc ->
            doc.copy(
                blocks = FieldNodePolicy.updateField(doc.blocks, ordinal) { field ->
                    val newKind = code.substringBefore(' ').substringBefore('\\').ifBlank { null }
                    val updated = field.copy(kind = newKind, instruction = code)
                    updated.copy(
                        // Re-evaluate so the cached result reflects the new code.
                        result = FieldEvaluator.evaluate(updated, currentFieldContext())
                    )
                }
            )
        }
        if (applied) {
            _uiState.value = _uiState.value.copy(
                editingFieldOrdinal = null,
                fieldCodeDraft = "",
                fieldCodeMessage = validation.message
            )
        } else {
            _uiState.value = _uiState.value.copy(fieldCodeMessage = validation.message)
        }
        return applied
    }

    fun cancelFieldCodeEdit() {
        _uiState.value = _uiState.value.copy(
            editingFieldOrdinal = null,
            fieldCodeDraft = "",
            fieldCodeMessage = null
        )
    }

    // ---- WF-L sheet hosting ----

    fun openReferenceSheet(kind: ReferenceSheetKind) {
        _uiState.value = _uiState.value.copy(activeReferenceSheet = kind)
    }

    fun openNoteEditor(noteId: String) {
        _uiState.value = _uiState.value.copy(
            activeReferenceSheet = ReferenceSheetKind.NOTE,
            editingNoteId = noteId
        )
    }

    fun closeReferenceSheet() {
        _uiState.value = _uiState.value.copy(
            activeReferenceSheet = null,
            editingFieldOrdinal = null,
            fieldCodeDraft = "",
            fieldCodeMessage = null,
            editingNoteId = null
        )
    }

    private fun currentFieldContext(): FieldEvaluator.FieldContext {
        val pageCount = printPages.size.takeIf { it > 0 }
            ?: _uiState.value.pageLayout.pageCount.coerceAtLeast(1)
        val page = currentPageModel()
        return if (page != null) {
            FieldContextBuilder.printContext(page, pageCount)
        } else {
            FieldEvaluator.FieldContext(
                pageNumber = _uiState.value.pageLayout.currentPage,
                pageCount = pageCount,
                date = FieldContextBuilder.defaultDate()
            )
        }
    }

    /** Sets the field shading colour (hex/`rgb()`/named) or clears it (WF-L5). */
    fun setFieldShading(ordinal: Int, shading: String?) {
        mutateRichDocument("field shading") { doc ->
            doc.copy(
                blocks = FieldNodePolicy.updateField(doc.blocks, ordinal) { field ->
                    field.copy(shading = shading?.takeIf { it.isNotBlank() })
                }
            )
        }
    }

    /** Locks/unlocks a field so update-all skips it (WF-L5). */
    fun setFieldLocked(ordinal: Int, locked: Boolean) {
        mutateRichDocument("lock field") { doc ->
            doc.copy(
                blocks = FieldNodePolicy.updateField(doc.blocks, ordinal) { field ->
                    field.copy(locked = locked)
                }
            )
        }
    }

    /** Toggles field-code display; view-only, does not dirty the document (WF-L4). */
    fun toggleShowFieldCodes() {
        val show = !_uiState.value.showFieldCodes
        _uiState.value = _uiState.value.copy(showFieldCodes = show)
        val synced = exportAdapter.adapt(documentElements, parsedDocument)
        documentElements = richAdapter.adapt(synced, showFieldCodes = show)
        refreshHistoryFlags()
        refreshCharacterFormatState()
        refreshListFormatState()
        refreshParagraphFormatState()
        syncDocumentState(hasUnsavedChanges = _uiState.value.hasUnsavedChanges)
        requestLayout()
    }

    // ---- WF-L6–L8: table of contents ----

    private fun generateToc(doc: ParsedDocument): BlockNode.IndexBlock {
        val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
        val lookup = pageNumberForElementText()
        return TocGenerator.generate(
            parsed = anchored,
            pageNumberByHeading = { heading ->
                lookup(BlockTreeMapper.inlineText(heading.inlines))
            }
        )
    }

    /** Inserts a generated TOC at the caret block (or document start) (WF-L6). */
    fun insertTableOfContents() {
        mutateRichDocument("insert table of contents") { doc ->
            val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
            val toc = generateToc(anchored)
            val blocks = anchored.blocks
                .filterNot { it is BlockNode.IndexBlock && it.kind == IndexKind.TABLE_OF_CONTENTS }
                .toMutableList()
            val matchIndex = blockIndexForText(blocks, activeBlockText())
            val insertAt = if (matchIndex >= 0) matchIndex + 1 else 0
            blocks.add(insertAt, toc)
            anchored.copy(blocks = blocks)
        }
    }

    /**
     * Regenerates every generated index block (TOC, tables of figures/tables/
     * equations, alphabetical index, bibliography) in place with page numbers
     * resolved from the latest layout snapshot (WF-L7/L9/L10/L16).
     */
    private fun refreshGeneratedIndexes() {
        mutateRichDocument("refresh indexes") { doc ->
            val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
            val anchorPages = anchorPageNumbers()
            val (figures, tables, equations) = TofGenerator.collect(anchored.blocks)
            val tofBlocks = TofGenerator.generate(
                figures = figures,
                tables = tables,
                equations = equations,
                pageNumberByAnchor = { anchor -> anchorPages[anchor] }
            )
            var tocReplaced = false
            val blocks = anchored.blocks.map { block ->
                if (block !is BlockNode.IndexBlock) return@map block
                when (block.kind) {
                    IndexKind.TABLE_OF_CONTENTS -> {
                        if (tocReplaced) block else {
                            tocReplaced = true
                            generateToc(anchored)
                        }
                    }

                    IndexKind.TABLE_OF_FIGURES, IndexKind.TABLE_OF_TABLES,
                    IndexKind.TABLE_OF_EQUATIONS -> {
                        tofBlocks.firstOrNull { it.kind == block.kind } ?: block.copy(entries = emptyList())
                    }

                    IndexKind.ALPHABETICAL -> IndexGenerator.generate(
                        markedEntries = markedIndexEntries.toList(),
                        pageNumberByAnchor = { anchor -> anchor?.let { anchorPages[it] } }
                    )

                    IndexKind.BIBLIOGRAPHY -> BibliographyGenerator.generate(
                        citations = BibliographyGenerator.collectCitations(anchored.blocks),
                        pageNumberByAnchor = { anchor -> anchorPages[anchor] }
                    )

                    else -> block
                }
            }
            anchored.copy(blocks = blocks)
        }
    }

    /** Regenerates the existing TOC in place, or inserts one (WF-L7). */
    fun updateTableOfContents() {
        val hasToc = exportAdapter.adapt(documentElements, parsedDocument).blocks
            .filterIsInstance<BlockNode.IndexBlock>()
            .any { it.kind == IndexKind.TABLE_OF_CONTENTS }
        if (!hasToc) {
            insertTableOfContents()
            return
        }
        mutateRichDocument("update table of contents") { doc ->
            val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
            val toc = generateToc(anchored)
            var replaced = false
            val blocks = anchored.blocks.map { block ->
                if (!replaced && block is BlockNode.IndexBlock &&
                    block.kind == IndexKind.TABLE_OF_CONTENTS
                ) {
                    replaced = true
                    toc
                } else block
            }
            anchored.copy(blocks = blocks)
        }
    }

    // ---- WF-L9: tables of figures/tables/equations ----

    /** Inserts (or replaces) a table of figures/tables/equations (WF-L9). */
    fun insertTableOf(kind: IndexKind) {
        mutateRichDocument("insert ${kind.name.lowercase().replace('_', ' ')}") { doc ->
            val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
            val (figures, tables, equations) = TofGenerator.collect(anchored.blocks)
            val anchorPages = anchorPageNumbers()
            val generated = TofGenerator.generate(
                figures = figures,
                tables = tables,
                equations = equations,
                pageNumberByAnchor = { anchor -> anchorPages[anchor] }
            )
            val wanted = generated.firstOrNull { it.kind == kind }
                ?: run {
                    val (title, instr) = when (kind) {
                        IndexKind.TABLE_OF_FIGURES -> "Table of Figures" to "TOC \\c \"Figure\" \\h"
                        IndexKind.TABLE_OF_TABLES -> "Table of Tables" to "TOC \\c \"Table\" \\h"
                        else -> "Table of Equations" to "TOC \\c \"Equation\" \\h"
                    }
                    BlockNode.IndexBlock(kind = kind, title = title, fieldInstruction = instr)
                }
            val blocks = anchored.blocks
                .filterNot { it is BlockNode.IndexBlock && it.kind == kind }
                .toMutableList()
            val matchIndex = blockIndexForText(blocks, activeBlockText())
            blocks.add(if (matchIndex >= 0) matchIndex + 1 else blocks.size, wanted)
            anchored.copy(blocks = blocks)
        }
    }

    // ---- WF-L10: alphabetical index ----

    fun indexMarkCount(): Int = markedIndexEntries.size + markedIndexEntries.sumOf { it.subEntries.size }

    /** Toggles an index mark for [text] (selection text when null) (WF-L10). */
    fun toggleIndexMark(text: String? = null): Boolean {
        val entryText = text?.takeIf { it.isNotBlank() } ?: selectedPlainText()?.trim()
        ?: return false
        val existing = markedIndexEntries.indexOfFirst { it.text.equals(entryText, true) }
        if (existing >= 0) {
            markedIndexEntries.removeAt(existing)
        } else {
            markedIndexEntries += com.tosin.docprocessor.domain.document.model.IndexEntry(
                id = java.util.UUID.randomUUID().toString(),
                text = entryText
            )
        }
        return true
    }

    fun indexEntries(): List<com.tosin.docprocessor.domain.document.model.IndexEntry> =
        markedIndexEntries.toList()

    /** Regenerates the alphabetical index block (WF-L10). */
    fun updateIndex() {
        val marks = markedIndexEntries.toList()
        mutateRichDocument("update index") { doc ->
            val anchorPages = anchorPageNumbers()
            val index = IndexGenerator.generate(
                markedEntries = marks,
                pageNumberByAnchor = { anchor -> anchor?.let { anchorPages[it] } }
            )
            val blocks = doc.blocks
                .filterNot { it is BlockNode.IndexBlock && it.kind == IndexKind.ALPHABETICAL }
                .toMutableList()
            blocks.add(blocks.size, index)
            doc.copy(blocks = blocks)
        }
    }

    // ---- WF-L11: captions ----

    /** One captionable block (figure/table/equation) for the caption sheet. */
    data class CaptionTarget(
        val ordinal: Int,
        val kind: String,
        val currentText: String,
        val anchorName: String?
    )

    fun captionTargets(): List<CaptionTarget> {
        val out = mutableListOf<CaptionTarget>()
        var ordinal = 0
        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Figure -> out += CaptionTarget(
                    ordinal++, "Figure",
                    BlockTreeMapper.inlineText(block.caption), block.anchorName
                )

                is BlockNode.Table -> {
                    out += CaptionTarget(
                        ordinal++, "Table",
                        BlockTreeMapper.inlineText(block.caption), block.anchorName
                    )
                    block.rows.forEach { row ->
                        row.cells.forEach { cell -> cell.blocks.forEach(::visitBlock) }
                    }
                }

                is BlockNode.Equation -> out += CaptionTarget(
                    ordinal++, "Equation",
                    BlockTreeMapper.inlineText(block.caption), block.anchorName
                )

                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
        exportAdapter.adapt(documentElements, parsedDocument).blocks.forEach(::visitBlock)
        return out
    }

    /** Sets the caption text of the [ordinal]-th captionable block (WF-L11). */
    fun setCaption(ordinal: Int, text: String) {
        val inlines = textToInlines(text)
        var seen = -1
        mutateRichDocument("set caption") { doc ->
            fun mapBlock(block: BlockNode): BlockNode = when (block) {
                is BlockNode.Figure -> {
                    seen++
                    if (seen == ordinal) block.copy(caption = inlines) else block
                }

                is BlockNode.Table -> {
                    seen++
                    val updated = if (seen == ordinal) block.copy(caption = inlines) else block
                    updated.copy(
                        rows = updated.rows.map { row ->
                            row.copy(
                                cells = row.cells.map { cell ->
                                    cell.copy(blocks = cell.blocks.map(::mapBlock))
                                }
                            )
                        }
                    )
                }

                is BlockNode.Equation -> {
                    seen++
                    if (seen == ordinal) block.copy(caption = inlines) else block
                }

                is BlockNode.ListBlock -> block.copy(
                    items = block.items.map { it.copy(blocks = it.blocks.map(::mapBlock)) }
                )

                is BlockNode.ListItem -> block.copy(blocks = block.blocks.map(::mapBlock))
                is BlockNode.TextBox -> block.copy(blocks = block.blocks.map(::mapBlock))
                is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map(::mapBlock))
                is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map(::mapBlock))
                else -> block
            }
            doc.copy(blocks = doc.blocks.map(::mapBlock))
        }
    }

    // ---- WF-L12: cross-references ----

    fun crossReferenceTargets(): List<CrossReferencePolicy.Target> =
        CrossReferencePolicy.targetsOf(exportAdapter.adapt(documentElements, parsedDocument).blocks)

    /** Inserts a cross-reference at the active paragraph (WF-L12). */
    fun insertCrossReference(
        target: CrossReferencePolicy.Target,
        displayText: String? = null,
        includesPageNumber: Boolean = true,
        includeHyperlink: Boolean = true
    ) {
        mutateRichDocument("insert cross-reference") { doc ->
            val node = CrossReferencePolicy.generateFor(
                referenceKind = target.kind,
                targetAnchor = target.anchorName,
                blocks = doc.blocks,
                displayText = displayText?.takeIf { it.isNotBlank() },
                includesPageNumber = includesPageNumber,
                includeHyperlink = includeHyperlink
            )
            val activeText = activeBlockText()
            val inserted = BlockTreeMapper.insertInlineInto(doc.blocks, { block ->
                val text = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                text != null && text == activeText
            }, node)
            val blocks = inserted ?: (doc.blocks + BlockNode.Paragraph(listOf(node)))
            doc.copy(blocks = blocks)
        }
    }

    // ---- WF-L13/L14: footnotes and endnotes ----

    /** Descriptor for one note body shown in the note editor sheet. */
    data class NoteDescriptor(val noteId: String, val kind: NoteKind, val text: String)

    fun noteDescriptors(kind: NoteKind): List<NoteDescriptor> =
        exportAdapter.adapt(documentElements, parsedDocument).notes
            .mapNotNull { (id, body) ->
                if (body is BlockNode.NoteBody && body.kind == kind) {
                    NoteDescriptor(id, kind, BlockTreeMapper.plainBlocksText(body.blocks))
                } else null
            }
            .sortedBy { it.noteId }

    /** Inserts a note reference at the active paragraph plus an empty note body (WF-L13/L14). */
    fun insertNote(kind: NoteKind) {
        mutateRichDocument("insert ${kind.name.lowercase()}") { doc ->
            val noteId = "${kind.name.lowercase()}-${java.util.UUID.randomUUID()}"
            val noteBody = BlockNode.NoteBody(
                kind = kind,
                noteId = noteId,
                blocks = listOf(BlockNode.Paragraph(emptyList()))
            )
            val withBody = doc.copy(
                notes = doc.notes + (noteId to noteBody),
                noteMetadata = doc.noteMetadata + (
                        noteId to com.tosin.docprocessor.domain.document.model.NoteMetadata(
                            kind = kind, noteId = noteId
                        )
                        )
            )
            val ref = InlineNode.NoteReference(kind = kind, referenceId = noteId)
            val activeText = activeBlockText()
            val inserted = BlockTreeMapper.insertInlineInto(withBody.blocks, { block ->
                val text = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                text != null && text == activeText
            }, ref)
            withBody.copy(blocks = inserted ?: (withBody.blocks + BlockNode.Paragraph(listOf(ref))))
        }
    }

    /** Replaces the body text of note [noteId] (WF-L13/L14). */
    fun updateNote(noteId: String, text: String) {
        mutateRichDocument("edit note") { doc ->
            val body = doc.notes[noteId] as? BlockNode.NoteBody ?: return@mutateRichDocument doc
            doc.copy(
                notes = doc.notes + (
                        noteId to body.copy(
                            blocks = listOf(BlockNode.Paragraph(textToInlines(text)))
                        )
                        )
            )
        }
    }

    /** Removes the note body and every reference to it (WF-L13/L14). */
    fun deleteNote(noteId: String) {
        mutateRichDocument("delete note") { doc ->
            doc.copy(
                notes = doc.notes - noteId,
                noteMetadata = doc.noteMetadata - noteId,
                blocks = BlockTreeMapper.removeInlines(doc.blocks) { node ->
                    node is InlineNode.NoteReference && node.referenceId == noteId
                }
            )
        }
    }

    // ---- WF-L16: citations and bibliography ----

    /** Inserts a citation at the active paragraph (WF-L16). */
    fun insertCitation(sourceKey: String, displayText: String? = null, pageNumber: String? = null) {
        val key = sourceKey.trim()
        if (key.isEmpty()) return
        mutateRichDocument("insert citation") { doc ->
            val node = InlineNode.Citation(
                sourceId = key,
                sourceKey = key,
                text = displayText?.takeIf { it.isNotBlank() } ?: key,
                pageNumber = pageNumber?.takeIf { it.isNotBlank() }
            )
            val activeText = activeBlockText()
            val inserted = BlockTreeMapper.insertInlineInto(doc.blocks, { block ->
                val text = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                text != null && text == activeText
            }, node)
            doc.copy(blocks = inserted ?: (doc.blocks + BlockNode.Paragraph(listOf(node))))
        }
    }

    /** Regenerates the bibliography from all citations (WF-L16). */
    fun updateBibliography() {
        mutateRichDocument("update bibliography") { doc ->
            val anchorPages = anchorPageNumbers()
            val bibliography = BibliographyGenerator.generate(
                citations = BibliographyGenerator.collectCitations(doc.blocks),
                pageNumberByAnchor = { anchor -> anchorPages[anchor] }
            )
            val blocks = doc.blocks
                .filterNot { it is BlockNode.IndexBlock && it.kind == IndexKind.BIBLIOGRAPHY }
                .toMutableList()
            blocks.add(blocks.size, bibliography)
            doc.copy(blocks = blocks)
        }
    }

    // ---- WF-L17: mail merge ----

    /** Inserts a merge field at the active paragraph (WF-L17). */
    fun insertMailMergeField(fieldName: String, displayText: String? = null) {
        val name = fieldName.trim()
        if (name.isEmpty()) return
        mutateRichDocument("insert merge field") { doc ->
            val node = InlineNode.MailMergeField(
                fieldName = name,
                displayText = displayText?.takeIf { it.isNotBlank() } ?: "«$name»"
            )
            val activeText = activeBlockText()
            val inserted = BlockTreeMapper.insertInlineInto(doc.blocks, { block ->
                val text = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                text != null && text == activeText
            }, node)
            doc.copy(blocks = inserted ?: (doc.blocks + BlockNode.Paragraph(listOf(node))))
        }
    }

    /** Merge-field names available from the connected data source headers. */
    fun mergeFieldNames(): List<String> =
        _uiState.value.mailMerge.dataSource?.headers ?: emptyList()

    /** Merge-field names authored in the document plus source headers. */
    fun documentMergeFieldNames(): List<String> {
        val names = mutableListOf<String>()
        fun visitInline(node: InlineNode) {
            when (node) {
                is InlineNode.MailMergeField -> if (node.fieldName !in names) names += node.fieldName
                is InlineNode.Span -> node.children.forEach(::visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(::visitInline)
                is InlineNode.Revision -> node.children.forEach(::visitInline)
                is InlineNode.ContentControl -> node.children.forEach(::visitInline)
                is InlineNode.Ruby -> {
                    node.base.forEach(::visitInline)
                    node.rubyText.forEach(::visitInline)
                }

                is InlineNode.Field -> node.result.forEach(::visitInline)
                else -> Unit
            }
        }

        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Paragraph -> block.inlines.forEach(::visitInline)
                is BlockNode.Heading -> block.inlines.forEach(::visitInline)
                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.Table -> {
                    block.caption.forEach(::visitInline)
                    block.rows.forEach { row -> row.cells.forEach { it.blocks.forEach(::visitBlock) } }
                }

                is BlockNode.Figure -> block.caption.forEach(::visitInline)
                is BlockNode.Equation -> block.caption.forEach(::visitInline)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
        exportAdapter.adapt(documentElements, parsedDocument).blocks.forEach(::visitBlock)
        return names
    }

    /** Applies merge record [recordIndex] as a non-destructive preview (WF-L17). */
    fun applyMergePreview(recordIndex: Int) {
        val source = _uiState.value.mailMerge.dataSource ?: return
        val index = com.tosin.docprocessor.domain.mailmerge.MailMergePolicy
            .clampRecordIndex(recordIndex, source)
        val record = source.records.getOrNull(index) ?: return
        mutateRichDocument("merge preview") { doc ->
            doc.copy(
                blocks = BlockTreeMapper.mapInlines(doc.blocks) { node ->
                    if (node is InlineNode.MailMergeField) {
                        node.copy(
                            displayText = record.valueFor(node.fieldName)
                                ?: "«${node.fieldName}»"
                        )
                    } else node
                }
            )
        }
        _uiState.value = _uiState.value.copy(
            mailMerge = _uiState.value.mailMerge.copy(
                previewEnabled = true,
                selectedRecordIndex = index
            )
        )
    }

    /** Restores «field» placeholders after a merge preview (WF-L17). */
    fun clearMergePreview() {
        mutateRichDocument("clear merge preview") { doc ->
            doc.copy(
                blocks = BlockTreeMapper.mapInlines(doc.blocks) { node ->
                    if (node is InlineNode.MailMergeField && node.displayText?.startsWith("«") != true) {
                        node.copy(displayText = "«${node.fieldName}»")
                    } else node
                }
            )
        }
        _uiState.value = _uiState.value.copy(
            mailMerge = _uiState.value.mailMerge.copy(previewEnabled = false)
        )
    }

    /** Connects a merge data source (CSV/TSV already parsed by the caller). */
    fun setMergeDataSource(source: com.tosin.docprocessor.domain.mailmerge.MergeDataSource?) {
        _uiState.value = _uiState.value.copy(
            mailMerge = _uiState.value.mailMerge.copy(
                dataSource = source,
                selectedRecordIndex = 0,
                previewEnabled = false,
                errorMessage = null
            )
        )
    }

    private fun textToInlines(text: String): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        var start = 0
        text.forEachIndexed { index, char ->
            if (char == '\n') {
                if (index > start) out += InlineNode.Text(text.substring(start, index))
                out += InlineNode.Break(BreakKind.LINE)
                start = index + 1
            }
        }
        if (start < text.length) out += InlineNode.Text(text.substring(start))
        return out.ifEmpty { listOf(InlineNode.Text("")) }
    }

    private fun syncDocumentState(
        document: DocumentData? = _currentDocument.value,
        hasUnsavedChanges: Boolean,
        refreshOutline: Boolean = false
    ) = session.syncDocumentState(document, hasUnsavedChanges, refreshOutline)
}
