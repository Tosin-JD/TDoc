package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tosin.docprocessor.core.rendering.DocumentImageLoader
import com.tosin.docprocessor.data.clipboard.ClipboardContent
import com.tosin.docprocessor.data.clipboard.ClipboardGateway
import com.tosin.docprocessor.data.clipboard.NoopClipboardGateway
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.NoopCrashReporter
import com.tosin.docprocessor.data.draft.DraftRepository
import com.tosin.docprocessor.data.local.EditorPreferences
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.CrossReferencePolicy
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.IndexEntry
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.HeaderFooterEditPolicy
import com.tosin.docprocessor.domain.editor.InsertObjectKind
import com.tosin.docprocessor.domain.editor.PasteMode
import com.tosin.docprocessor.domain.editor.PictureFormat
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.editor.TableCellCursor
import com.tosin.docprocessor.domain.editor.TableCellRange
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptions
import com.tosin.docprocessor.domain.formatting.CaseTransformPolicy
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterStylePolicy
import com.tosin.docprocessor.domain.formatting.ListFormatPatch
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListTemplate
import com.tosin.docprocessor.domain.formatting.ParagraphFormat
import com.tosin.docprocessor.domain.mailmerge.MergeDataSource
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.SelectionState
import com.tosin.docprocessor.domain.model.ViewMode
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.pagination.LayoutEngine
import com.tosin.docprocessor.domain.pagination.SectionResolver
import com.tosin.docprocessor.domain.print.PrintSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Exposes the editor's state and commands through one stable ViewModel facade. */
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
    /** Identifies one captionable block for the caption sheet. */
    data class CaptionTarget(val ordinal: Int, val kind: String, val currentText: String, val anchorName: String?)

    /** Describes one note body shown in the note editor sheet. */
    data class NoteDescriptor(val noteId: String, val kind: NoteKind, val text: String)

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
    val characterFormat = CharacterFormatCommands(session, editorPreferences)
    val paragraphAndListFormat = ParagraphAndListFormatCommands(session)
    val table = TableCommands(session)
    val headerFooter = HeaderFooterCommands(session)
    val objectCommands = ObjectCommands(session, viewModelScope)
    val selectionCommands = SelectionCommands(session) { layoutCoordinator.currentPageModel() }
    val pasteCommands = PasteCommands(session, clipboardGateway, editorPreferences)
    private val `documentElements$delegate` = session.documentElementsState
    private val _uiState: MutableStateFlow<EditorUiState> = session._uiState
    val documentElements: List<DocumentElement>
        get() = `documentElements$delegate`.value
    val uiState: StateFlow<EditorUiState> = session.uiState
    val currentDocument: StateFlow<DocumentData?> = session.currentDocument
    val events = session.events
    val diagnostics: StateFlow<List<ParseDiagnostic>> = session.diagnostics
    val currentDocumentUri = session.currentDocumentUri
    private val imageDiagnosticSink: (ParseDiagnostic) -> Unit = { diagnostic -> recordRendererDiagnostic(diagnostic) }
    private val imageLoader: DocumentImageLoader? get() = session.imageLoader
    private var tocRefreshAfterLayout: Boolean
        get() = layoutCoordinator.tocRefreshAfterLayout;
        set(value) {
            layoutCoordinator.tocRefreshAfterLayout = value
        }
    private val sectionResolver = SectionResolver()
    val layoutCoordinator = LayoutCoordinator(session, injectedLayoutEngine, sectionResolver, viewModelScope)
    val textEdits = TextEdits(session)
    val documentOpenFlow = DocumentOpenFlow(session) { printScalePercent = it }
    val documentSaveAs = DocumentSaveAs(session) { stage, code, messageKey, failure ->
        diagnosticsAndSecurity.recordNonFatal(
            stage,
            code,
            messageKey,
            failure
        )
    }
    val documentLifecycle = DocumentLifecycle(
        session = session,
        applyParseResult = { uri, result -> documentOpenFlow.applyParseResult(uri, result) },
        reportFidelityLosses = { document, uri -> documentOpenFlow.reportFidelityLosses(document, uri) },
        requestLayout = { force -> layoutCoordinator.requestLayout(force) },
        onNonFatal = { stage, code, messageKey, failure ->
            diagnosticsAndSecurity.recordNonFatal(
                stage,
                code,
                messageKey,
                failure
            )
        })
    private val editorUiCommands = EditorUiCommands(session, homePreferences, READ_ONLY_MESSAGE)
    private val historyCommands = HistoryCommands(session)
    private val blockEditCommands = BlockEditCommands(session) { tocRefreshAfterLayout = true }
    private val richDocumentSupport =
        RichDocumentSupport(session, { layoutCoordinator.snapshotPages }, { layoutCoordinator.currentPageModel() })
    private val fieldCommands = FieldCommands(session, richDocumentSupport) { layoutCoordinator.requestLayout() }
    private val indexCommands = IndexCommands(session, richDocumentSupport) { selectionCommands.selectedPlainText() }
    private val contentReferenceCommands = ContentReferenceCommands(session, richDocumentSupport)
    private val mailMergeCommands = MailMergeCommands(session, richDocumentSupport)
    val fileManipulation = FileManipulation(session, homePreferences)
    val diagnosticsAndSecurity = DiagnosticsAndSecurity(session)
    val printExport = PrintExport(
        session = session,
        repository = documentRepository,
        context = androidContext,
        scope = viewModelScope,
        snapshotPages = { layoutCoordinator.snapshotPages },
        pagesForDimensions = { data, dimensions -> layoutCoordinator.pagesForDimensions(data, dimensions) },
        dimensionsFor = { data -> layoutCoordinator.dimensionsFor(data) },
        layoutIsDarkMode = { layoutCoordinator.layoutIsDarkMode },
        onDiagnostic = { diagnostic -> diagnosticsAndSecurity.recordRendererDiagnostic(diagnostic) },
        onNonFatal = { stage, code, messageKey, failure ->
            diagnosticsAndSecurity.recordNonFatal(
                stage,
                code,
                messageKey,
                failure
            )
        })
    val layoutPages: StateFlow<List<PageModel>> = layoutCoordinator.layoutPages

    /**
     * Zero-based page holding the content the reader was on before the latest
     * repagination (P4-T12). Print layout scrolls here so an edit above the
     * viewport does not visually jump the reader to a different page.
     */
    val layoutAnchoredPage: StateFlow<Int> = layoutCoordinator.layoutAnchoredPage

    /** Index of the most recently edited block (TODO2 Phase 4). */
    val editIndex: StateFlow<Int?> = session.editIndex
    val selectionState: StateFlow<SelectionState> = session.uiState
        .map { it.selectionState }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SelectionState.Empty)

    /** Current caret character offset in the active block (TODO2 Phase 4). */
    val selectionIndex: StateFlow<Int?> = session.uiState
        .map { it.selectionIndex }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    internal var layoutDebounceMs: Long
        get() = layoutCoordinator.layoutDebounceMs;
        set(value) {
            layoutCoordinator.layoutDebounceMs = value
        }
    internal var autosaveDebounceMs: Long
        get() = session.autosaveDebounceMs;
        set(value) {
            session.autosaveDebounceMs = value
        }
    private val autosaveCoordinator get() = session.autosaveCoordinator

    init {
        imageLoader?.addDiagnosticSink(imageDiagnosticSink); session.onMutation =
            { requestLayout(changedElementIndex = session.editIndex.value) }
    }

    val isSaving: Boolean get() = session._uiState.value.isSaving

    // --- Stable command delegates ---
    fun flushAutosave() = session.flushAutosave();
    val isLoading: Boolean get() = session._uiState.value.isLoading;
    fun setViewMode(viewMode: ViewMode) = editorUiCommands.setViewMode(viewMode)
    fun toggleFocusMode() = editorUiCommands.toggleFocusMode();
    fun toggleFormattingMarks() = editorUiCommands.toggleFormattingMarks()
    fun toggleTableGridlines() = editorUiCommands.toggleTableGridlines();
    fun toggleObjectHandles() = editorUiCommands.toggleObjectHandles();
    fun toggleRuler() = editorUiCommands.toggleRuler()
    fun toggleShowHiddenText() = characterFormat.toggleShowHiddenText();
    fun applyCharacterFormat(patch: com.tosin.docprocessor.domain.formatting.CharacterFormat) =
        characterFormat.applyCharacterFormat(patch);

    fun clearCharacterFormatting() = characterFormat.clearCharacterFormatting()
    fun applyParagraphFormat(patch: com.tosin.docprocessor.domain.formatting.ParagraphFormat) =
        paragraphAndListFormat.applyParagraphFormat(patch);

    fun clearParagraphFormatting() = paragraphAndListFormat.clearParagraphFormatting();
    fun increaseIndent() = paragraphAndListFormat.increaseIndent()
    fun decreaseIndent() = paragraphAndListFormat.decreaseIndent();
    fun paragraphStyleEntries(): List<com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy.Entry> =
        paragraphAndListFormat.paragraphStyleEntries();

    fun applyParagraphStyle(entry: com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy.Entry) =
        paragraphAndListFormat.applyParagraphStyle(entry)

    fun saveParagraphStyle(entry: com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy.Entry): String? =
        paragraphAndListFormat.saveParagraphStyle(entry)

    fun deleteParagraphStyle(id: String) = paragraphAndListFormat.deleteParagraphStyle(id)

    fun validateParagraphStyleName(name: String, excludingId: String? = null): String? =
        paragraphAndListFormat.validateParagraphStyleName(name, excludingId)

    fun createParagraphStyleFromSelection(name: String): String? =
        paragraphAndListFormat.createParagraphStyleFromSelection(name)

    fun renameParagraphStyle(styleId: String, newName: String): String? =
        paragraphAndListFormat.renameParagraphStyle(styleId, newName)

    fun updateParagraphStyleFromSelection(styleId: String): Boolean =
        paragraphAndListFormat.updateParagraphStyleFromSelection(styleId)

    fun applyParagraphStyleById(styleId: String): Boolean =
        paragraphAndListFormat.applyParagraphStyleById(styleId)

    fun clearParagraphStyle() = paragraphAndListFormat.clearParagraphStyle();
    fun applyListFormat(patch: com.tosin.docprocessor.domain.formatting.ListFormatPatch) =
        paragraphAndListFormat.applyListFormat(patch);

    fun createList(
        kind: com.tosin.docprocessor.domain.formatting.ListFormatKind,
        template: com.tosin.docprocessor.domain.formatting.ListTemplate? = null
    ) = paragraphAndListFormat.createList(kind, template)

    fun setListTemplate(template: com.tosin.docprocessor.domain.formatting.ListTemplate) =
        paragraphAndListFormat.setListTemplate(template);

    fun setListStartValue(value: Int) = paragraphAndListFormat.setListStartValue(value);
    fun restartListNumbering() = paragraphAndListFormat.restartListNumbering()
    fun continueListFromPrevious() = paragraphAndListFormat.continueListFromPrevious();
    fun promoteListItems() = paragraphAndListFormat.promoteListItems();
    fun demoteListItems() = paragraphAndListFormat.demoteListItems()
    fun changeListIndent(deltaPoints: Float) = paragraphAndListFormat.changeListIndent(deltaPoints);
    fun toggleListCheckbox() = paragraphAndListFormat.toggleListCheckbox();
    fun removeListFormatting() = paragraphAndListFormat.removeListFormatting()
    fun changeCase(transform: com.tosin.docprocessor.domain.formatting.CaseTransformPolicy.CaseTransform) =
        characterFormat.changeCase(transform);

    fun activateFormatPainter(sticky: Boolean = false) = characterFormat.activateFormatPainter(sticky);
    fun applyFormatPainter() = characterFormat.applyFormatPainter()
    fun cancelFormatPainter() = characterFormat.cancelFormatPainter();
    fun characterStyleEntries(): List<com.tosin.docprocessor.domain.formatting.CharacterStylePolicy.CharacterStyleEntry> =
        characterFormat.characterStyleEntries();

    fun applyCharacterStyle(entry: com.tosin.docprocessor.domain.formatting.CharacterStylePolicy.CharacterStyleEntry) =
        characterFormat.applyCharacterStyle(entry)

    fun validateCharacterStyleName(name: String, excludingId: String? = null): String? =
        characterFormat.validateCharacterStyleName(name, excludingId)

    fun createCharacterStyleFromSelection(name: String): String? =
        characterFormat.createCharacterStyleFromSelection(name)

    fun updateCharacterStyleFromSelection(styleId: String): Boolean =
        characterFormat.updateCharacterStyleFromSelection(styleId)

    fun renameCharacterStyle(styleId: String, newName: String): String? =
        characterFormat.renameCharacterStyle(styleId, newName)

    fun deleteCharacterStyle(id: String) = characterFormat.deleteCharacterStyle(id)

    fun applyCharacterStyleById(styleId: String): Boolean =
        characterFormat.applyCharacterStyleById(styleId)

    fun insertTable(rowCount: Int = 2, columnCount: Int = 2, headerRow: Boolean = false) =
        table.insertTable(rowCount, columnCount, headerRow)

    val activeTableCell: Pair<Int, Int>? get() = table.activeTableCell;
    fun setActiveTableCell(row: Int, col: Int, tableId: String? = null) =
        table.setActiveTableCell(row, col, tableId);

    fun insertTableRow(rowIndex: Int? = null, atBeginning: Boolean = false) =
        table.insertTableRow(rowIndex, atBeginning)

    fun insertTableColumn(columnIndex: Int? = null, atBeginning: Boolean = false) =
        table.insertTableColumn(columnIndex, atBeginning);

    fun deleteTableRow(rowIndex: Int? = null) = table.deleteTableRow(rowIndex);
    fun deleteTableColumn(columnIndex: Int? = null) = table.deleteTableColumn(columnIndex)
    fun mergeCellsHorizontally(row: Int? = null, col: Int? = null) = table.mergeCellsHorizontally(row, col);
    fun mergeCellsVertically(row: Int? = null, col: Int? = null) = table.mergeCellsVertically(row, col);
    fun splitCell(row: Int? = null, col: Int? = null) = table.splitCell(row, col)
    fun sortTable(columnIndex: Int, ascending: Boolean) = table.sortTable(columnIndex, ascending);
    fun setTableCellAlignment(align: com.tosin.docprocessor.domain.document.model.style.TextAlignment) =
        table.setTableCellAlignment(align);

    fun setTableCellVerticalAlign(align: com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign) =
        table.setTableCellVerticalAlign(align)

    fun setTableCellTextWrap(nowrap: Boolean) = table.setTableCellTextWrap(nowrap);
    fun setTableAlignment(align: com.tosin.docprocessor.domain.document.model.style.TextAlignment) =
        table.setTableAlignment(align);

    fun setTableAnchorKind(kind: com.tosin.docprocessor.domain.document.model.style.TableAnchorKind) =
        table.setTableAnchorKind(kind)

    fun setTableAnchorPosition(position: com.tosin.docprocessor.domain.document.model.style.TablePosition) =
        table.setTableAnchorPosition(position);

    fun setTableCaption(caption: String?) = table.setTableCaption(caption);
    fun setTableDescription(description: String?) = table.setTableDescription(description)
    val comparison = fileManipulation.comparison;
    val comparisonName = fileManipulation.comparisonName;
    fun compareWithDocument(uri: Uri) = fileManipulation.compareWithDocument(uri)
    fun clearComparison() = fileManipulation.clearComparison();
    fun onPrintPageChanged(currentPage: Int, pageCount: Int) = printExport.onPrintPageChanged(currentPage, pageCount);

    /** Accessibility page navigation: positive [delta] moves to later pages. */
    fun scrollByPages(delta: Int) = layoutCoordinator.scrollByPages(delta)

    /** Accessibility document navigation: first or last page. */
    fun scrollToDocumentEdge(last: Boolean) = layoutCoordinator.scrollToDocumentEdge(last)
    fun toggleEditorMode() = editorUiCommands.toggleEditorMode()
    fun enterEditMode() = editorUiCommands.enterEditMode();
    fun saveEditsAndExitEditMode() = documentLifecycle.saveEditsAndExitEditMode();
    fun toggleStarred() = editorUiCommands.toggleStarred()
    fun toggleSuggestChanges() = editorUiCommands.toggleSuggestChanges();
    fun updateSearchQuery(query: String) = editorUiCommands.updateSearchQuery(query);
    fun undo() = historyCommands.undo()
    fun redo() = historyCommands.redo();
    fun onFilePicked(uri: Uri?) = documentLifecycle.onFilePicked(uri);
    fun recordRendererDiagnostic(diagnostic: ParseDiagnostic) =
        diagnosticsAndSecurity.recordRendererDiagnostic(diagnostic)

    fun closeDocument() = documentLifecycle.closeDocument();
    fun updateParagraph(
        index: Int,
        newContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false
    ) = textEdits.updateParagraph(index, newContent, caretOffset, isComposing);

    fun updateSectionHeader(index: Int, newText: String) = textEdits.updateSectionHeader(index, newText)

    fun updateSectionHeader(
        index: Int,
        newContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false,
        showHiddenText: Boolean? = null
    ) = textEdits.updateSectionHeader(index, newContent, caretOffset, isComposing, showHiddenText)

    fun setActiveEditingElement(elementId: String?) = selectionCommands.setActiveEditingElement(elementId);
    fun setActiveSelection(selection: DocumentSelection?) = selectionCommands.setActiveSelection(selection);
    fun commitRichTransaction(transaction: com.tosin.docprocessor.domain.editor.DocumentTransaction) =
        session.commitRichTransaction(transaction)

    fun focusCaretAt(elementId: String, contentOffset: Int, kind: DocumentSelection.Kind) =
        selectionCommands.focusCaretAt(elementId, contentOffset, kind)

    fun consumePendingFocus() = selectionCommands.consumePendingFocus()
    fun splitBlockAtCaret(elementId: String, caretOffset: Int) = textEdits.splitBlockAtCaret(elementId, caretOffset);
    fun mergeBlockBackward(elementId: String) = textEdits.mergeBlockBackward(elementId);
    fun mergeBlockForward(elementId: String) = textEdits.mergeBlockForward(elementId)
    fun insertBreak(kind: DocumentBreakPolicy.BreakKind) = textEdits.insertBreak(kind);
    fun insertBreak(
        kind: DocumentBreakPolicy.BreakKind,
        sectionType: com.tosin.docprocessor.domain.document.model.style.SectionBreakType
    ) = textEdits.insertBreak(kind, sectionType);

    fun insertHorizontalRule() = blockEditCommands.insertHorizontalRule()
    fun pageSetupProperties() = blockEditCommands.pageSetupProperties();
    fun updatePageSetup(transform: (SectionProperties) -> SectionProperties) =
        blockEditCommands.updatePageSetup(transform);

    var printScalePercent: Int?
        get() = printExport.printScalePercent;
        private set(value) {
            printExport.printScalePercent = value
        }

    fun updatePrintScale(percent: Int?) = printExport.updatePrintScale(percent);
    var printSettings: PrintSettings
        get() = printExport.printSettings;
        private set(value) {
            printExport.printSettings = value
        };

    fun updatePrintSettings(settings: PrintSettings) = printExport.updatePrintSettings(settings)
    var pdfExportOptions: PdfExportOptions
        get() = printExport.pdfExportOptions;
        private set(value) {
            printExport.pdfExportOptions = value
        };

    fun updatePdfExportOptions(options: PdfExportOptions) = printExport.updatePdfExportOptions(options);
    fun printCurrentDocument() = printExport.printCurrentDocument()
    fun exportPdf(uri: Uri) = printExport.exportPdf(uri);
    fun notifyUser(message: String) = editorUiCommands.notifyUser(message);
    fun onPrintPagesChanged(pages: List<PageModel>) = layoutCoordinator.onPrintPagesChanged(pages)
    fun attachLayoutEngine(engine: LayoutEngine) = layoutCoordinator.attachLayoutEngine(engine);
    fun onLayoutThemeChanged(isDarkMode: Boolean) = layoutCoordinator.onLayoutThemeChanged(isDarkMode);
    fun requestLayout(force: Boolean = false, changedElementIndex: Int? = null) =
        layoutCoordinator.requestLayout(force, changedElementIndex)

    fun onVisiblePagesChanged(firstVisible: Int, lastVisible: Int) =
        layoutCoordinator.onVisiblePagesChanged(firstVisible, lastVisible);

    fun selectedPlainText(): String? = selectionCommands.selectedPlainText();
    fun copySelection() = selectionCommands.copySelection()
    fun cutSelection() = selectionCommands.cutSelection();
    fun expandSelectionTo(granularity: SelectionGranularityPolicy.Granularity) =
        selectionCommands.expandSelectionTo(granularity);

    fun deleteActiveSelection() = selectionCommands.deleteActiveSelection()
    val showPasteOptions: StateFlow<Boolean> = pasteCommands.showPasteOptions;
    fun paste() = pasteCommands.paste();
    fun pasteWithMode(content: ClipboardContent, mode: PasteMode) = pasteCommands.pasteWithMode(content, mode)
    fun pasteOptionSelected(mode: PasteMode) = pasteCommands.pasteOptionSelected(mode);
    fun dismissPasteOptions() = pasteCommands.dismissPasteOptions();
    fun setPreferredPasteMode(mode: PasteMode) = pasteCommands.setPreferredPasteMode(mode)
    fun updateTableCell(tableId: String, row: Int, col: Int, newContent: AnnotatedString) =
        table.updateTableCell(tableId, row, col, newContent);

    /**
     * TODO10D D.4: commits the active cell field's full [TextFieldValue] —
     * caret offset disambiguates repeated characters and IME composition
     * state gates pending-format consumption.
     */
    fun updateTableCellValue(tableId: String, row: Int, col: Int, value: TextFieldValue) =
        table.updateTableCell(
            tableId, row, col, value.annotatedString,
            caretOffset = value.selection.end,
            isComposing = value.composition != null
        )

    /** Moves the active table cell by a grid step (Tab / arrow-out). */
    fun moveActiveTableCell(rowDelta: Int, columnDelta: Int) =
        table.moveActiveTableCell(rowDelta, columnDelta);

    fun clearActiveTableCell() {
        table.clearActiveTableCell()
        selectionCommands.clearTableCellSelection()
    }

    // --- TODO10D D.3/D.6: cell selection reporting + table exit ---------

    /** Reports the active cell field's selection as a [TableCellRange]. */
    fun setTableCellSelection(
        tableId: String, row: Int, col: Int, start: Int, end: Int
    ) {
        val id = StableNodeId(tableId)
        val anchor = TableCellCursor(id, row, col, utf16Offset = minOf(start, end))
        val focus = TableCellCursor(id, row, col, utf16Offset = maxOf(start, end))
        selectionCommands.setTableCellSelection(TableCellRange(anchor, focus))
    }

    /**
     * TODO10D D.6: escapes the table at a grid boundary — clears the active
     * cell and places the document caret in the nearest text element before
     * ([backward]) or after the table.
     */
    fun exitTableCell(backward: Boolean) {
        val tableId = table.activeTableId
        val elements = documentElements
        val tableIndex = elements.indexOfFirst { it.id == tableId }
        table.clearActiveTableCell()
        selectionCommands.clearTableCellSelection()
        if (tableIndex < 0) return
        val step = if (backward) -1 else 1
        var index = tableIndex + step
        while (index in elements.indices) {
            val element = elements[index]
            // Only paragraphs own an IME field on mobile; headings are
            // read-only surfaces there, so skipping them avoids a dead caret.
            if (element is DocumentElement.Paragraph) {
                val length = SelectionGranularityPolicy.contentLength(element)
                selectionCommands.focusCaretAt(
                    element.id, if (backward) length else 0,
                    DocumentSelection.Kind.PARAGRAPH_TEXT
                )
                return
            }
            index += step
        }
    }

    fun headerFooterStories(): List<HeaderFooterEditPolicy.StorySummary> = headerFooter.headerFooterStories();
    fun updateHeaderFooterSpans(key: HeaderFooterEditPolicy.StoryKey, newContent: AnnotatedString) =
        headerFooter.updateHeaderFooterSpans(key, newContent)

    fun updateHeaderFooterSpans(
        kind: com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind,
        variant: String,
        newContent: AnnotatedString
    ) = headerFooter.updateHeaderFooterSpans(kind, variant, newContent);

    fun addHeaderFooterStory(key: HeaderFooterEditPolicy.StoryKey) = headerFooter.addHeaderFooterStory(key);
    fun removeHeaderFooterStory(key: HeaderFooterEditPolicy.StoryKey) = headerFooter.removeHeaderFooterStory(key)
    fun linkHeaderFooterToPrevious(key: HeaderFooterEditPolicy.StoryKey) = headerFooter.linkHeaderFooterToPrevious(key);
    fun unlinkHeaderFooter(key: HeaderFooterEditPolicy.StoryKey) = headerFooter.unlinkHeaderFooter(key);
    fun insertHeaderFooterField(
        key: HeaderFooterEditPolicy.StoryKey,
        kind: com.tosin.docprocessor.domain.editor.HeaderFooterFieldInsertionPolicy.PageFieldKind,
        offset: Int
    ) = headerFooter.insertHeaderFooterField(key, kind, offset)

    fun setEditingImage(imageId: String?) = objectCommands.setEditingImage(imageId);
    fun updateImageMetadata(imageId: String, altText: String?, caption: String?) =
        objectCommands.updateImageMetadata(imageId, altText, caption);

    fun updatePictureFormat(targetId: String, format: PictureFormat) =
        objectCommands.updatePictureFormat(targetId, format)

    fun setPictureWrap(targetId: String, wrapKind: PictureWrapKind) = objectCommands.setPictureWrap(targetId, wrapKind);
    fun pictureFormatFor(targetId: String): PictureFormat? = objectCommands.pictureFormatFor(targetId);
    fun insertImage(sourceUri: String, altText: String? = null) = objectCommands.insertImage(sourceUri, altText)
    fun replaceImage(sourceUri: String, targetId: String? = session._uiState.value.editingImageId) =
        objectCommands.replaceImage(sourceUri, targetId);

    fun resizePicture(targetId: String, widthPoints: Double, heightPoints: Double) =
        objectCommands.resizePicture(targetId, widthPoints, heightPoints);

    fun setPictureGeometry(
        targetId: String,
        cropLeft: Double? = null,
        cropTop: Double? = null,
        cropRight: Double? = null,
        cropBottom: Double? = null,
        flipHorizontal: Boolean? = null,
        flipVertical: Boolean? = null
    ) = objectCommands.setPictureGeometry(
        targetId,
        cropLeft,
        cropTop,
        cropRight,
        cropBottom,
        flipHorizontal,
        flipVertical
    )

    fun insertObject(kind: InsertObjectKind) = objectCommands.insertObject(kind);
    fun updateObjectText(targetId: String, text: String) = objectCommands.updateObjectText(targetId, text);
    fun updateObjectFrame(targetId: String, frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle) =
        objectCommands.updateObjectFrame(targetId, frameStyle)

    fun updateChartData(
        targetId: String,
        chartType: com.tosin.docprocessor.domain.document.model.ChartType,
        title: String?,
        categories: List<String>,
        series: List<com.tosin.docprocessor.domain.document.model.ChartSeries>
    ) = objectCommands.updateChartData(targetId, chartType, title, categories, series);

    fun updateSmartArtData(
        targetId: String,
        layout: String?,
        nodes: List<com.tosin.docprocessor.domain.document.model.DiagramNode>,
        connectors: List<com.tosin.docprocessor.domain.document.model.DiagramConnector>
    ) = objectCommands.updateSmartArtData(targetId, layout, nodes, connectors);

    fun updateEquationData(targetId: String, latex: String?, omml: String?) =
        objectCommands.updateEquationData(targetId, latex, omml)

    fun updateEquationContent(targetId: String, linear: String?, latex: String? = null, omml: String? = null) =
        objectCommands.updateEquationContent(targetId, linear, latex, omml);

    fun convertEquation(
        targetId: String,
        target: com.tosin.docprocessor.domain.equation.EquationConversionService.Target
    ) = objectCommands.convertEquation(targetId, target);

    fun syncEquationRepresentations(targetId: String) = objectCommands.syncEquationRepresentations(targetId)
    fun toggleEquationNumbering(targetId: String) = objectCommands.toggleEquationNumbering(targetId);
    fun updateMediaData(targetId: String, sourceUri: String, mimeType: String?, caption: String?) =
        objectCommands.updateMediaData(targetId, sourceUri, mimeType, caption);

    fun updateWordArtStyle(targetId: String, textStyle: com.tosin.docprocessor.domain.document.model.style.TextStyle) =
        objectCommands.updateWordArtStyle(targetId, textStyle)

    fun updateIconData(targetId: String, iconName: String, sourceUri: String?) =
        objectCommands.updateIconData(targetId, iconName, sourceUri);

    fun prepareObjectInsertion(kind: InsertObjectKind) = objectCommands.prepareObjectInsertion(kind);
    fun cancelObjectInsertion() = objectCommands.cancelObjectInsertion()
    fun insertObjectFromDrag(
        kind: InsertObjectKind,
        leftPoints: Double,
        topPoints: Double,
        widthPoints: Double,
        heightPoints: Double
    ) = objectCommands.insertObjectFromDrag(kind, leftPoints, topPoints, widthPoints, heightPoints);

    fun moveElementById(elementId: String, targetElementIndex: Int) =
        textEdits.moveElementById(elementId, targetElementIndex);

    fun pastePlainText(text: String) = textEdits.pastePlainText(text)
    fun requestSelectAll() = selectionCommands.requestSelectAll();

    fun setZoomScale(scale: Float) = editorUiCommands.setZoomScale(scale);
    fun setFocusedElement(elementId: String?) = editorUiCommands.setFocusedElement(elementId)
    fun clearFocusedElement(elementId: String) = editorUiCommands.clearFocusedElement(elementId)
    fun updateParagraphFragment(
        logicalId: String,
        fragmentIndex: Int,
        isFragment: Boolean,
        charStart: Int,
        charEnd: Int,
        updatedFragmentContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false,
        labelOffset: Int = 0
    ) = textEdits.updateParagraphFragment(
        logicalId,
        fragmentIndex,
        isFragment,
        charStart,
        charEnd,
        updatedFragmentContent,
        caretOffset,
        isComposing,
        labelOffset
    );

    fun updateParagraphById(
        elementId: String,
        newContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false
    ) = textEdits.updateParagraphById(elementId, newContent, caretOffset, isComposing);

    fun updateSectionHeaderById(elementId: String, newText: String) =
        textEdits.updateSectionHeaderById(elementId, newText)

    fun updateSectionHeaderById(
        elementId: String,
        newContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false,
        showHiddenText: Boolean? = null
    ) = textEdits.updateSectionHeaderById(elementId, newContent, caretOffset, isComposing, showHiddenText)

    fun saveCurrentFile() = documentLifecycle.saveCurrentFile();
    fun setMarkedAsFinal(marked: Boolean) = diagnosticsAndSecurity.setMarkedAsFinal(marked);
    fun editAnywayFromFinal() = diagnosticsAndSecurity.editAnywayFromFinal()
    fun setReadOnlyRecommendation(recommended: Boolean) = diagnosticsAndSecurity.setReadOnlyRecommendation(recommended);
    fun runDocumentInspection() = diagnosticsAndSecurity.runDocumentInspection();
    private suspend fun writeDocumentToUri(uri: Uri): Boolean =
        documentLifecycle.writeDocumentToUri(uri)

    private suspend fun reportFidelityLosses(document: ParsedDocument, uri: Uri) =
        documentOpenFlow.reportFidelityLosses(document, uri);

    fun saveDocumentToUri(uri: Uri) = documentLifecycle.saveDocumentToUri(uri);
    fun onFileCreated(uri: Uri?, templateId: String? = null) = documentLifecycle.onFileCreated(uri, templateId);
    fun openRestoredDraft(result: ParseResult, uri: Uri?, fileName: String) =
        documentOpenFlow.openRestoredDraft(result, uri, fileName)

    private suspend fun applyParseResult(uri: Uri, result: ParseResult) =
        documentOpenFlow.applyParseResult(uri, result);

    fun confirmOpenMacroDocument(asReadOnly: Boolean = false) = documentOpenFlow.confirmOpenMacroDocument(asReadOnly);
    fun cancelOpenMacroDocument() = documentOpenFlow.cancelOpenMacroDocument()
    fun onSaveAs(uri: Uri?) = documentSaveAs.onSaveAs(uri);
    fun saveAs(uri: Uri, target: DocumentOutputTarget?) = documentSaveAs.saveAs(uri, target);
    fun renameCurrentDocument(newName: String) = fileManipulation.renameCurrentDocument(newName)
    fun moveCurrentDocument(destinationTreeUri: Uri) = fileManipulation.moveCurrentDocument(destinationTreeUri);
    fun copyCurrentDocument(destUri: Uri) = fileManipulation.copyCurrentDocument(destUri);
    fun exportCurrentDocument(treeUri: Uri, choice: ExportDocumentPolicy.ExportChoice) =
        fileManipulation.exportCurrentDocument(treeUri, choice)

    fun updateAllFields() = fieldCommands.updateAllFields();
    fun fieldDescriptors() = fieldCommands.fieldDescriptors();
    fun openFieldCodeEditor(ordinal: Int) = fieldCommands.openFieldCodeEditor(ordinal)
    fun updateFieldCodeDraft(code: String) = fieldCommands.updateFieldCodeDraft(code);
    fun fieldCodeValidation(code: String, kind: String? = null) = fieldCommands.fieldCodeValidation(code, kind);
    fun applyFieldCodeEdit(): Boolean = fieldCommands.applyFieldCodeEdit()
    fun cancelFieldCodeEdit() = fieldCommands.cancelFieldCodeEdit();
    fun openReferenceSheet(kind: ReferenceSheetKind) = contentReferenceCommands.openReferenceSheet(kind);
    fun openNoteEditor(noteId: String) = contentReferenceCommands.openNoteEditor(noteId);
    fun closeReferenceSheet() = contentReferenceCommands.closeReferenceSheet();
    fun setFieldShading(ordinal: Int, shading: String?) = fieldCommands.setFieldShading(ordinal, shading);
    fun setFieldLocked(ordinal: Int, locked: Boolean) = fieldCommands.setFieldLocked(ordinal, locked)
    fun toggleShowFieldCodes() = fieldCommands.toggleShowFieldCodes();
    fun insertTableOfContents() = indexCommands.insertTableOfContents();
    fun updateTableOfContents() = indexCommands.updateTableOfContents()
    fun insertTableOf(kind: IndexKind) = indexCommands.insertTableOf(kind);
    fun indexMarkCount(): Int = indexCommands.indexMarkCount();
    fun toggleIndexMark(text: String? = null): Boolean = indexCommands.toggleIndexMark(text)
    fun indexEntries(): List<IndexEntry> = indexCommands.indexEntries();
    fun updateIndex() = indexCommands.updateIndex()
    fun captionTargets(): List<CaptionTarget> = contentReferenceCommands.captionTargets();
    fun setCaption(ordinal: Int, text: String) = contentReferenceCommands.setCaption(ordinal, text);
    fun crossReferenceTargets() = contentReferenceCommands.crossReferenceTargets()
    fun insertCrossReference(
        target: CrossReferencePolicy.Target,
        displayText: String? = null,
        includesPageNumber: Boolean = true,
        includeHyperlink: Boolean = true
    ) = contentReferenceCommands.insertCrossReference(target, displayText, includesPageNumber, includeHyperlink);

    fun noteDescriptors(kind: NoteKind): List<NoteDescriptor> = contentReferenceCommands.noteDescriptors(kind);
    fun insertNote(kind: NoteKind) = contentReferenceCommands.insertNote(kind)
    fun updateNote(noteId: String, text: String) = contentReferenceCommands.updateNote(noteId, text);
    fun deleteNote(noteId: String) = contentReferenceCommands.deleteNote(noteId);
    fun commentDescriptors() = contentReferenceCommands.commentDescriptors()
    fun updateComment(commentId: String, text: String) = contentReferenceCommands.updateComment(commentId, text)
    fun deleteComment(commentId: String) = contentReferenceCommands.deleteComment(commentId)
    fun insertCitation(sourceKey: String, displayText: String? = null, pageNumber: String? = null) =
        contentReferenceCommands.insertCitation(sourceKey, displayText, pageNumber);

    fun updateBibliography() = indexCommands.updateBibliography()
    fun insertMailMergeField(fieldName: String, displayText: String? = null) =
        mailMergeCommands.insertMailMergeField(fieldName, displayText);

    fun mergeFieldNames(): List<String> = mailMergeCommands.mergeFieldNames();
    fun documentMergeFieldNames(): List<String> = mailMergeCommands.documentMergeFieldNames()
    fun applyMergePreview(recordIndex: Int) = mailMergeCommands.applyMergePreview(recordIndex);
    fun clearMergePreview() = mailMergeCommands.clearMergePreview();
    fun setMergeDataSource(source: MergeDataSource?) = mailMergeCommands.setMergeDataSource(source)

    private companion object {
        const val READ_ONLY_MESSAGE = "This document is read-only and cannot be edited."
        const val MAX_RENDERER_DIAGNOSTICS = 32
    }

    /** Default for tests that don't exercise autosave. */
    private object NoopDraftRepository : DraftRepository {
        override suspend fun saveDraft(documentKey: String, document: ParsedDocument) = Unit;
        override suspend fun loadDraft(documentKey: String): ParsedDocument? = null;
        override suspend fun deleteDraft(documentKey: String) = Unit
    }

    override fun onCleared() {
        imageLoader?.removeDiagnosticSink(imageDiagnosticSink)
        layoutCoordinator.layoutJob?.cancel()
        // Flush any pending draft save; the coordinator scope outlives this
        // ViewModel so the write can still complete during teardown.
        autosaveCoordinator.flushAll()
        super.onCleared()
    }
}

typealias CaptionTarget = EditorViewModel.CaptionTarget
typealias NoteDescriptor = EditorViewModel.NoteDescriptor
