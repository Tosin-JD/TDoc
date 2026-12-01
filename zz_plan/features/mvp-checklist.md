# TDoc Feature Roadmap — MVP feature checklist

# 2. MVP feature checklist

Goal: a usable Android document editor/viewer that can open common DOCX/ODT files, preserve enough formatting to be credible, edit text safely, save back without losing content, and produce a real PDF/print output.

## 2.1 [MVP-A] MVP file lifecycle

- [x] **MVP-A1** Open `.docx` via Android file picker
- [x] **MVP-A2** Open `.odt` via Android file picker
- [x] **MVP-A3** Create a new blank document correctly (DOCX/ODT via `onFileCreated` + `DocumentTemplateFactory`; template gallery also available)
- [x] **MVP-A4** Save current document to its source URI (`saveDocument`/`saveCurrentFile` → `writeDocumentToUri`)
- [x] **MVP-A5** Save As to a user-selected URI (Save As sheet + `saveAs`)
- [x] **MVP-A6** Choose output format on Save As/export: DOCX, ODT, PDF (**partial**: Save As/Export offer DOCX/ODT/RTF/HTML/TXT; PDF is a separate export action)
- [x] **MVP-A7** Show clear success/failure messages for save/export (snackbar `_events` + `errorMessage` state)
- [x] **MVP-A8** Maintain recent documents
- [x] **MVP-A9** Search and sort recent documents
- [x] **MVP-A10** Remove stale/invalid recent entries gracefully
- [x] **MVP-A11** Recover gracefully from unsupported/corrupt/encrypted files (parser diagnostics + error states + draft recovery; encrypted DOCX rejected with diagnostic)
- [x] **MVP-A12** Preserve unsupported package parts when saving (**partial**: `OpaquePartPolicy` in writers; policy-gated coverage)

## 2.2 [MVP-B] MVP reading and layout

- [x] **MVP-B1** Mobile reflowing view for quick reading/editing
- [x] **MVP-B2** Print-layout paginated view
- [x] **MVP-B3** Correct page size, orientation, margins, and basic section geometry
- [x] **MVP-B4** Readable dark/light/system themes
- [x] **MVP-B5** Images render with correct aspect ratio
- [x] **MVP-B6** Tables render legibly with borders and basic merged cells
- [x] **MVP-B7** Headings, paragraphs, lists, and basic character formatting render
- [x] **MVP-B8** Headers/footers render without corrupting body flow
- [x] **MVP-B9** Page count and current-page indicator
- [x] **MVP-B10** Zoom/pan in print layout
- [x] **MVP-B11** Hide unsupported objects behind clear placeholders instead of dropping content silently (`OpaqueNode`/`BlockNode.Opaque` placeholders)
- [x] **MVP-B12** Loading, empty, error, and import-warning states (loading spinner, diagnostics chip/report sheet, error messages)

## 2.3 [MVP-C] MVP editing

- [x] **MVP-C1** Edit paragraph and heading text
- [x] **MVP-C2** Enter creates a new paragraph block (`splitBlockAtCaret`/`ParagraphSplitPolicy`)
- [x] **MVP-C3** Backspace/delete works across paragraph boundaries (`mergeBlockBackward/Forward`)
- [x] **MVP-C4** Basic text selection and thumb-friendly handles (`ThumbTextField` + selection handles)
- [x] **MVP-C5** Copy and paste plain text (`pastePlainText`/`PasteMode.PLAIN_TEXT`)
- [x] **MVP-C6** Copy and paste formatted text where safe (rich paste via `PasteMode.KEEP_SOURCE`/`MERGE_FORMATTING`)
- [x] **MVP-C7** Undo
- [x] **MVP-C8** Redo
- [x] **MVP-C9** Prevent data loss when editing fragmented paragraphs across pages (`updateParagraphFragment` + `ParagraphFragmentEdit`)
- [ ] **MVP-C10** Warn before discarding unsaved changes (**partial**: autosave drafts mitigate loss; no explicit confirm dialog on close)
- [x] **MVP-C11** Autosave or explicit dirty-state save flow (`AutosaveCoordinator` + `hasUnsavedChanges` + explicit save)
- [x] **MVP-C12** Read-only preview selection/copy (`PrintSelectionEngine` in print preview)

## 2.4 [MVP-D] MVP formatting

- [x] **MVP-D1** Bold
- [x] **MVP-D2** Italic
- [x] **MVP-D3** Underline
- [x] **MVP-D4** Strikethrough
- [x] **MVP-D5** Font family picker with safe fallbacks (`CharacterFormatSheet` font row + `FontFamilyResolver`)
- [x] **MVP-D6** Font size picker
- [x] **MVP-D7** Text color picker
- [x] **MVP-D8** Highlight color picker
- [x] **MVP-D9** Clear formatting
- [x] **MVP-D10** Paragraph alignment controls (`ParagraphFormatSheet`)
- [x] **MVP-D11** Bullet list toggle (`ListFormatSheet` templates)
- [x] **MVP-D12** Numbered list toggle (`ListFormatSheet` templates)
- [x] **MVP-D13** Indent/outdent controls (`increaseIndent`/`decreaseIndent`)
- [x] **MVP-D14** Line spacing control (line-spacing presets in `ParagraphFormatSheet`)
- [x] **MVP-D15** Space before/after control (`ParagraphFormatSheet` spacing section)
- [x] **MVP-D16** Apply formatting to selected text/paragraph (`applyCharacterFormat`/`applyParagraphFormat` on active selection)
- [x] **MVP-D17** Preserve existing run formatting when editing text (`SpanSplicer`/`MergeFormatPolicy`)

## 2.5 [MVP-E] MVP structure and objects

- [x] **MVP-E1** Insert page break (`insertBreak` page kind)
- [ ] **MVP-E2** Insert horizontal line (**partial**: menu stub unwired; `SHAPE_LINE` workaround)
- [x] **MVP-E3** Insert table with basic rows/columns (`InsertTableDialog`)
- [x] **MVP-E4** Insert image from device/gallery (`insertImage`)
- [x] **MVP-E5** Basic image resize/caption/alt text (**partial**: `PictureFormatSheet` size/crop/rotate + `updateImageMetadata`; no drag-resize handles)
- [ ] **MVP-E6** Insert hyperlink
- [ ] **MVP-E7** Insert footnote/endnote placeholder or full support if feasible (**partial**: `NoteReference`/`NoteEditPolicy` model exists; no insert UI)
- [ ] **MVP-E8** Insert comment placeholder or defer comments to post-MVP (**partial**: comment model parsed; no add-comment UI — deferred)
- [x] **MVP-E9** Insert heading styles for outline/navigation (paragraph style gallery + outline pane)

## 2.6 [MVP-F] MVP navigation and search

- [ ] **MVP-F1** Find text (**partial**: more-menu stub; no find implementation)
- [ ] **MVP-F2** Replace text (**partial**: more-menu stub; no replace implementation)
- [ ] **MVP-F3** Go to page (**partial**: `NavigationPane` Pages tab lists pages but is display-only)
- [x] **MVP-F4** Document outline/navigation for headings (**partial**: `NavigationPane` Outline tab; display-only)
- [ ] **MVP-F5** Word/character count (**partial**: menu stub unwired; only metadata parsing)
- [ ] **MVP-F6** Tap hyperlink to open URL where supported (**partial**: hyperlinks render styled; no click handling)

## 2.7 [MVP-G] MVP output and sharing

- [x] **MVP-G1** Save edited document back to original URI
- [x] **MVP-G2** Save As DOCX
- [x] **MVP-G3** Save As ODT
- [x] **MVP-G4** Export PDF that renders the actual document pages (`PdfExporter` + `PdfPageRenderer`)
- [x] **MVP-G5** Android print output that renders the actual document pages (`DocumentPrintAdapter`)
- [x] **MVP-G6** Share exported file (`ACTION_SEND` share sheet)
- [ ] **MVP-G7** Export progress and cancellation for large documents (**partial**: `isSaving` spinner only; no progress/cancel)

## 2.8 [MVP-H] MVP quality and reliability

- [x] **MVP-H1** No silent content loss on open/edit/save round-trip (**partial**: `OpaqueNode` placeholders + `OpaquePartPolicy` + round-trip tests; not exhaustive)
- [x] **MVP-H2** Parser/render diagnostics surfaced to user when content is unsupported (diagnostics chip/report sheet + `recordRendererDiagnostic`)
- [x] **MVP-H3** Unit tests for editor state transitions (`EditorViewModelTest`, `EditHistoryTest`, policy tests — ~190 test files)
- [x] **MVP-H4** Unit tests for save/export adapters (`DocxDocumentWriterTest`, `LegacyDocumentExportAdapterTest`, `HtmlDocumentWriterTest`, etc.)
- [x] **MVP-H5** Instrumented/UI tests for open → edit → save → reopen (`app/src/androidTest` suites exist; device-run verification pending)
- [x] **MVP-H6** Golden or snapshot tests for representative DOCX/ODT fixtures (`IncrementalPaginatorGoldenTest` + `src/test/resources/conformance` corpus)
- [x] **MVP-H7** Performance test with a large real-world document (`LargeDocumentPaginationStressTest`; self-generated corpus)
- [ ] **MVP-H8** Crash-safe file writes using temp file + atomic rename/replace where possible (**partial**: writes go directly through `openOutputStream`; draft snapshots mitigate but no atomic replace)**

## 2.9 [MVP-I] Suggested MVP priority order

1. Fix create/save/save-as flows and dirty-state handling.
2. Implement undo/redo and safe block-level editing.
3. Wire formatting controls for the already-rendered character/paragraph properties.
4. Wire find/replace, word count, outline, and hyperlink navigation.
5. Implement real PDF/print rendering from `PageModel`.
6. Add basic insert operations: paragraph break, page break, table, image, hyperlink.
7. Harden round-trip fidelity and add regression fixtures.
8. Add comments/track changes only after core editing is stable.

---

## Audit notes / known blockers (updated 2026-11-19)

- `EditorScreen` still does not wire find/replace, word count, horizontal line, document-outline jump, or share-export handlers; those more-menu items remain visual stubs.
- `PdfExporter` and `DocumentPrintAdapter` now render real `PageModel` content via `PdfPageRenderer` (WF-S3/WF-S8 implemented).
- `saveCurrentFile()` is wired to the visible save action; Save As is wired through the format sheet.
- Home create-document flow calls `EditorViewModel.onFileCreated()`.
- Undo/redo are implemented via `EditHistory` + `HistoryCoalescePolicy`.
- Editing now covers paragraphs/headings, lists, table cells, headers/footers, images/pictures, shapes/text boxes/WordArt, charts, SmartArt, icons, equations, and media objects; comments, footnotes/endnotes, field results, and track-changes accept/reject remain read-only/model-level.
- Rich parser coverage remains broader than editor coverage; checklist items distinguish parsed/model support from usable product features.

---
