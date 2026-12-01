# TDoc Feature Roadmap — Output and platform (WF-P..U)

## 1.16 [WF-P] Equations

- [x] **WF-P1** Linear equation input (`LinearEquationValidator` + `EquationEditorSheet`)
- [ ] **WF-P2** Professional equation rendering (**partial**: preview shows linear text; no typeset math layout)
- [x] **WF-P3** Equation palette/symbols (`domain/equation/palette` categories in `EquationEditorSheet`)
- [x] **WF-P4** Fractions, integrals, sums, matrices, roots, scripts (**partial**: `LinearEquationParser`/`MathNode` cover a practical subset incl. matrices/scripts)
- [x] **WF-P5** Equation conversion between linear and professional forms (**partial**: linear ↔ AST (`toLinear`/`parse`); no professional-form renderer)
- [ ] **WF-P6** Equation numbering and cross-references
- [x] **WF-P7** OMML import/export fidelity (**partial**: OMML payload preserved and emitted raw in DOCX/ODT writers; no typeset OMML generation)

## 1.17 [WF-Q] Mail merge and personalization

- [ ] **WF-Q1** Connect mail-merge data source
- [ ] **WF-Q2** Insert merge fields
- [ ] **WF-Q3** Preview merged document
- [ ] **WF-Q4** Merge rules and conditions
- [ ] **WF-Q5** Merge to new document, email, or printer
- [ ] **WF-Q6** Address block insertion
- [ ] **WF-Q7** Envelope/label merge layouts

## 1.18 [WF-R] Security, privacy, and document protection

- [ ] **WF-R1** Password-protect document
- [ ] **WF-R2** Remove password/encryption on save
- [ ] **WF-R3** Restrict editing by password
- [ ] **WF-R4** Read-only recommendation
- [ ] **WF-R5** Mark as final
- [ ] **WF-R6** Digital signatures
- [ ] **WF-R7** IRM/permission management
- [ ] **WF-R8** Inspect document and remove hidden data/comments/revisions
- [ ] **WF-R9** Safe handling of macros and active content
- [ ] **WF-R10** Macro-enabled document warning/blocking

## 1.19 [WF-S] Export, print, and PDF

Current state: DOCX/ODT/RTF/HTML/TXT writers are wired through `WriterFactory`/`DocumentOutputFormatResolver`, and both `PdfExporter` and `DocumentPrintAdapter` now render real `PageModel` content via `PdfPageRenderer`.

- [x] **WF-S1** Export document as DOCX (**partial**: basic rich blocks/images/lists/tables; advanced objects/styles incomplete)
- [x] **WF-S2** Export document as ODT (**partial**: basic rich blocks/images/lists/tables; advanced objects/styles incomplete)
- [x] **WF-S3** Export document as PDF with actual rendered pages (**partial**: `PdfExporter` renders every `PageModel` via `PdfPageRenderer`; no PDF/A, tags, or PDF options)
- [x] **WF-S4** Export document as RTF (`RtfDocumentWriter` via `WriterFactory`)
- [x] **WF-S5** Export document as TXT/plain text (`PlainTextExporter` + text MIME fallback)
- [x] **WF-S6** Export document as HTML (`HtmlDocumentWriter` via `WriterFactory`)
- [ ] **WF-S7** Export document as XPS/other formats
- [x] **WF-S8** Print document through Android print framework (`printCurrentDocument` → `PrintHelper` → `DocumentPrintAdapter`, which draws pages)
- [x] **WF-S9** Print preview matching final output (**partial**: print layout and PDF/print share `PageModel` + `PdfPageRenderer`; fidelity gaps remain)
- [x] **WF-S10** Print settings: paper size, orientation, margins, scaling, pages, copies, duplex (**partial**: app-side print scale + `PageSetupSheet`; paper/orientation/duplex delegated to the Android print dialog; adapter honours page ranges)
- [ ] **WF-S11** PDF options: page size, margins, headers/footers, image quality, accessibility tags
- [ ] **WF-S12** PDF/A export
- [x] **WF-S13** Preserve formatting in exported files (**partial**: DOCX/ODT/RTF/HTML writers carry rich formatting; advanced objects/styles still lossy)
- [x] **WF-S14** Export only selected pages/range (**partial**: `DocumentPrintAdapter.requestedIndices` honours print page ranges; `PdfExporter` exports all pages)
- [ ] **WF-S15** Export images/media separately
- [ ] **WF-S16** Export document as Markdown (follow-up from WF-S7; see `TODOS16.md`)
- [ ] **WF-S17** Export document as EPUB (follow-up from WF-S7; see `TODOS17.md`)

## 1.20 [WF-T] Platform, integrations, and ecosystem

- [ ] **WF-T1** Android file-type intents and Open-with support
- [ ] **WF-T2** Share-in from other apps
- [x] **WF-T3** Share-out to other apps (`ACTION_SEND` share sheet on home recents)
- [ ] **WF-T4** Drag-and-drop files into app
- [ ] **WF-T5** Clipboard image/file paste
- [ ] **WF-T6** Cloud provider integrations
- [ ] **WF-T7** Notifications for long-running export/print
- [ ] **WF-T8** Background export/print jobs
- [ ] **WF-T9** Keyboard shortcut support for desktop-like workflows
- [ ] **WF-T10** Google Drive/OneDrive/Dropbox pickers
- [ ] **WF-T11** Printing service integration
- [ ] **WF-T12** PDF viewer integration
- [ ] **WF-T13** Backup to cloud
- [ ] **WF-T14** Wearable/companion quick actions (**optional / low priority**)

## 1.21 [WF-U] Performance, reliability, and quality

- [x] **WF-U1** Secure ZIP/XML parsing protections for DOCX/ODT
- [x] **WF-U2** Parser diagnostics for unsupported constructs
- [x] **WF-U3** Native text measurement infrastructure
- [x] **WF-U4** Type phase separation: parse, layout, render
- [x] **WF-U5** Incremental/lazy pagination for large documents
- [x] **WF-U6** Memory-bounded image decoding and caching
- [x] **WF-U7** Lazy loading of off-screen pages
- [x] **WF-U8** Large-document stress tests
- [x] **WF-U9** Round-trip fidelity tests for DOCX
- [x] **WF-U10** Round-trip fidelity tests for ODT
- [x] **WF-U11** Golden/visual pagination tests
- [x] **WF-U12** UI tests for editor flows
- [x] **WF-U13** Parser conformance corpus from real-world DOCX/ODT files
- [x] **WF-U14** Crash reporting and non-fatal diagnostics
- [x] **WF-U15** Performance benchmarks for open/edit/save/export
- [x] **WF-U16** Battery/thermal profiling on low-end devices

> **Status note (2026-11-19):** WF-U5–WF-U16 are implementation-complete.
> Device-only criteria (U7/U8/U11/U12 scroll and visual assertions, U15 benchmark
> runs, and U16 battery/thermal runs) were not executed locally. WF-U9/U10/U13
> use a deterministic self-generated corpus; license-clean third-party real-world
> files are still outstanding. See each `TODOU*.md` “Verification status” section
> for the exact split.

---
