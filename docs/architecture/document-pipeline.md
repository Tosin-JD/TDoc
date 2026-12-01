# Document pipeline

How a document enters the app, is processed, displayed, and written back.

## 1. Open / import

- User picks a file via SAF (`android.net.Uri`) in `ui/home` or `ui/browser`
  (`BrowserScreen`/`BrowserViewModel` for arbitrary folders).
- `DocumentRepository.readDocumentFromUri(uri)` (`data/repository/`) reads bytes
  and metadata (name, MIME, size).
- `DocumentFormatResolver` (`data/parser/DocumentFormatResolver.kt`) determines
  the real format because providers often report `application/octet-stream`:
  it checks reported MIME, file extension, ZIP magic bytes, OOXML entry names
  (`word/document.xml`, `[Content_Types].xml`), the ODF `mimetype` entry
  (authoritative for ODF text vs. calc/impress), `%PDF-` magic (with a bounded
  scan window for junk prefixes), CFB magic for `.doc`, and HTML sniffing.

## 2. Parse

- `ParserFactory.createRichParser(bytes, mimeType)` returns a
  `DocumentParser` for DOCX (`DocxDocumentParser`), ODT (`OdtDocumentParser`),
  DOC (`DocDocumentParser`), PDF (`PdfDocumentParser` — renders pages to images,
  read-only), RTF (`RtfDocumentParser`), HTML (`HtmlDocumentParser`), TXT/MD
  (`PlainTextDocumentParser`).
- `createLegacyParser(mimeType)` is a separate path producing the flat
  `List<DocumentElement>` model for DOCX/ODT/DOC.
- Parser contract (`data/parser/DocumentParser.kt`):
  - `parse(inputStream): Result<List<DocumentElement>>` — legacy projection.
  - `parseWithReport(inputStream): Result<ParseResult>` — rich result;
    `ParseResult` wraps `domain.document.model.ParsedDocument` (blocks, styles,
    sections, header/footers, notes, comments, bookmarks, diagnostics,
    compatibility, opaque parts).
- Parsing internals live per-format under `data/parser/{docx,odt,doc,rtf,html,
  pdf,text}` with shared `opc` (ZIP package) handling, `resolve`, `mapper`,
  `internal/models`, `recovery`, `validation`, and `exception` packages.
- Security: `domain/security/activecontent` (`ActiveContentPolicy`,
  `MacroOpenPolicy`) gates macro-bearing documents; `OfficePackageSafety`
  (`data/parser/util`) hardens package reads. See
  `features/file-operations.md`.

## 3. Adapt to editor state

- `DocumentOpenFlow` (`ui/editor/DocumentOpenFlow.kt`) applies the `ParseResult`
  into `EditorSession`/`EditorViewModel` state, handles draft restores, and the
  macro-open decision gate.
- The editor works on `documentElements: List<DocumentElement>`; rich `BlockNode`
  content may be projected to flat elements (see `exportSuppressed` /
  `richBlock` on `DocumentElement.Paragraph`).

## 4. Layout & render

- `domain/pagination` turns immutable `DocumentBlock` snapshots into
  `PageModel`s of `RenderableElement`s: `PrintPaginator`,
  `IncrementalPaginator`, `LayoutEngine`, `BlockTextMeasurer`,
  `PaginationChangeDetector`, plus policies for columns, sections, tables,
  images, headers/footers and fields. `LayoutCoordinator` runs passes on
  `Dispatchers.Default` and publishes `layoutPages`.
- `ui/editor/layouts/print/CanvasPageView` paints each page in one canvas pass
  via `core/rendering/CanvasBlockPainter`; editable blocks still use
  `ui/editor/renderer/ThumbTextField`. See
  [canvas rendering](../architecture/canvas-rendering.md).
- `core/rendering` provides image loading (`DocumentImageLoader`,
  `ImageDecodePolicy`), the canvas painter and print paint support.
- Preview/PDF paths: `ui/print` (`PdfPageRenderer`, `PdfExporter`,
  `DocumentPrintAdapter`), `domain/export/pdf`.

## 5. Edit

- Mutations: `EditorViewModel` → `domain/editor` commands & policies →
  `documentElements` + `syncDocumentState(hasUnsavedChanges = true)` →
  `AutosaveCoordinator`/`AutosavePolicy` snapshot drafts via
  `DraftRepository` (`data/draft`).
- Crash recovery: `DraftRecoveryDialog`/`DraftRecoveryViewModel` +
  `domain/usecase` (`LoadDraftsUseCase`, `RestoreDraftUseCase`, …).

## 6. Save / export / write

- Explicit save / Save As: `DocumentOutputTarget`, `SaveAsDocumentPolicy`,
  `ExportDocumentPolicy` (`domain/document`, `domain/export`).
- `WriterFactory.createWriter(mimeType)` picks a `DocumentWriter`
  (`data/writer/{docx,odt,rtf,html,txt}`); writers report fidelity loss via
  `warnings`. `LegacyDocumentExportAdapter` (`data/writer/common`) adapts the
  flat `DocumentElement` model for export.
- SAF write helpers on `DocumentRepository`: `saveDocumentToUri`,
  `createDocumentInTree`, `copyDocument`, `renameDocument`, `moveDocument`.
- Opaque/unsupported package parts round-trip via `OpaquePartPolicy`
  (`domain/packaging`) — coverage is policy-gated [partial per `zz_plan`].

## End-to-end diagram

```
SAF Uri ──> DocumentRepository ──> bytes + metadata
                                      │
                    DocumentFormatResolver (sniff real format)
                                      │
                          ParserFactory.createRichParser
                                      │
              data/parser/<format> ──> ParseResult(ParsedDocument)
                                      │
                          DocumentOpenFlow ──> EditorSession/EditorViewModel
                                      │
              domain/pagination + ui/editor/renderer ──> Compose UI
                                      │
              domain/editor edits ──> documentElements + autosave drafts
                                      │
              WriterFactory ──> data/writer/<format> ──> SAF Uri
```
