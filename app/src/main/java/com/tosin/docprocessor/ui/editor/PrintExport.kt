package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tosin.docprocessor.core.rendering.ImageSourceDecoder
import com.tosin.docprocessor.core.rendering.PrintElementRenderer
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptions
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptionsResolver
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.export.PageSelectionPolicy
import com.tosin.docprocessor.domain.print.PrintSettings
import com.tosin.docprocessor.domain.print.PrintSettingsResolver
import com.tosin.docprocessor.ui.print.PdfExporter
import com.tosin.docprocessor.ui.print.PrintHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Prints the document and exports it to PDF with the configured options.
 */
class PrintExport(
    private val session: EditorSession,
    private val repository: DocumentRepository,
    private val context: EditorAndroidContext,
    private val scope: CoroutineScope,
    private val snapshotPages: () -> List<PageModel>,
    private val pagesForDimensions: suspend (DocumentData, PageDimensions) -> List<PageModel>,
    private val dimensionsFor: (DocumentData) -> PageDimensions,
    private val layoutIsDarkMode: () -> Boolean,
    private val onDiagnostic: (ParseDiagnostic) -> Unit,
    private val onNonFatal: (DiagnosticEvent.Stage, String, String, Throwable) -> Unit
) {
    /** Print scaling percent for the print preview (WF-J16); null = 100%. */
    var printScalePercent by mutableStateOf<Int?>(null)
        internal set

    fun updatePrintScale(percent: Int?) {
        printScalePercent = percent?.coerceIn(10, 400)
        session.currentUri?.let {
            session.homePreferences.setPrintScalePercent(it.toString(), printScalePercent)
        }
    }

    // WF-S10: print settings (paper size, orientation, margins, scale, range).
    // Copies/duplex are advisory — the system print dialog owns them.
    var printSettings by mutableStateOf(PrintSettings())
        internal set

    fun updatePrintSettings(settings: PrintSettings) {
        printSettings = settings
    }

    // WF-S11/S12: PDF export options (geometry, headers/footers, image
    // quality, page range, archival mode).
    var pdfExportOptions by mutableStateOf(PdfExportOptions())
        internal set

    fun updatePdfExportOptions(options: PdfExportOptions) {
        pdfExportOptions = options
    }

    fun currentDocumentData(): DocumentData = DocumentData(
        id = session._currentDocument.value?.id.orEmpty(),
        filename = session._currentDocument.value?.filename.orEmpty(),
        content = session.documentElements,
        format = session._currentDocument.value?.format.orEmpty()
    )

    /** Current preview page as a 0-based index for "current" page ranges. */
    fun currentPageIndexZeroBased(): Int =
        (session.uiState.value.pageLayout.currentPage - 1).coerceAtLeast(0)

    fun onPrintPageChanged(currentPage: Int, pageCount: Int) {
        val safePageCount = pageCount.coerceAtLeast(1)
        val pageLayout = com.tosin.docprocessor.domain.model.layout.PageLayoutState(
            pageCount = safePageCount,
            currentPage = currentPage.coerceIn(1, safePageCount)
        )
        if (session.uiState.value.pageLayout != pageLayout) {
            session._uiState.value = session._uiState.value.copy(pageLayout = pageLayout)
        }
    }

    /**
     * Sends the document to the system print service (WF-S8/S10/S14). When
     * print settings change page geometry the document is re-paginated for the
     * job; a page range selects a subset while preserving original page
     * numbers inside headers/footers.
     */
    fun printCurrentDocument() {
        if (snapshotPages().isEmpty()) {
            session.emit("Nothing to print yet — the document is still laying out.")
            return
        }
        scope.launch(Dispatchers.IO) {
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
                    snapshotPages()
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
                val ctx = context.value ?: return@launch
                val jobName = session._currentDocument.value?.filename?.ifBlank { null } ?: "document"
                PrintHelper(ctx).printDocument(
                    jobName = jobName,
                    pages = selected,
                    settings = printSettings,
                    isDarkMode = layoutIsDarkMode()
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
        if (snapshotPages().isEmpty()) {
            session.emit("Nothing to export yet — the document is still laying out.")
            return
        }
        scope.launch(Dispatchers.IO) {
            val ctx = context.value
            if (ctx == null) {
                session.emit("PDF export is unavailable in this environment.")
                return@launch
            }
            PdfExportOptionsResolver.validate(pdfExportOptions).firstOrNull()?.let { problem ->
                session.emit(problem)
                return@launch
            }
            try {
                session._uiState.value = session._uiState.value.copy(isSaving = true, errorMessage = null)
                val data = currentDocumentData()
                val baseDimensions = dimensionsFor(data)
                val allPages = if (PdfExportOptionsResolver.requiresRepagination(pdfExportOptions, baseDimensions)) {
                    pagesForDimensions(
                        data,
                        PdfExportOptionsResolver.effectiveDimensions(pdfExportOptions, baseDimensions)
                    )
                } else {
                    snapshotPages()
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
                val loader = com.tosin.docprocessor.core.rendering.DocumentImageLoaders.forContext(ctx)
                val unitConverter = com.tosin.docprocessor.domain.pagination.UnitConverter(ctx)
                val exporter = PdfExporter(
                    ctx,
                    unitConverter,
                    PrintElementRenderer(
                        unitConverter = unitConverter,
                        imageDecoder = ImageSourceDecoder(ctx, loader),
                        imageLoader = loader,
                        onDiagnostic = onDiagnostic
                    )
                )
                // WF-S12: archival mode is best-effort only — consistent light
                // output is the one archival-friendly choice we control.
                val archival = pdfExportOptions.archivalMode ==
                    com.tosin.docprocessor.domain.export.pdf.PdfArchivalMode.BEST_EFFORT_ARCHIVAL
                val result = exporter.exportToUri(
                    pages, uri,
                    documentName = session._currentDocument.value?.filename.orEmpty(),
                    isDarkMode = layoutIsDarkMode() && !archival,
                    options = pdfExportOptions
                )
                result.fold(
                    onSuccess = {
                        val name = repository.getFileName(uri).ifBlank { "document.pdf" }
                        session.emit("Exported PDF: $name")
                    },
                    onFailure = { throw it }
                )
            } catch (e: Exception) {
                onNonFatal(
                    DiagnosticEvent.Stage.EXPORT,
                    "PDF_EXPORT_FAILED",
                    "export.pdf.failed",
                    e
                )
                val message = e.localizedMessage ?: "Unable to export PDF"
                session._uiState.value = session._uiState.value.copy(errorMessage = message)
                session.emit("PDF export failed: $message")
            } finally {
                session._uiState.value = session._uiState.value.copy(isSaving = false)
            }
        }
    }
}
