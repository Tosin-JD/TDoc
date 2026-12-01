# TDoc Feature Roadmap — Document lifecycle and app shell

# 1. Microsoft Word feature inventory

## 1.1 [WF-A] Document lifecycle, files, and compatibility

- [x] **WF-A1** Open DOCX documents from Android file picker / SAF URI
- [x] **WF-A2** Open ODT documents from Android file picker / SAF URI
- [x] **WF-A3** Open legacy binary `.doc` files (CFB container + FIB piece-table parser: `DocDocumentParser`)
- [x] **WF-A4** Open `.docm`, `.dotx`, `.dotm`, `.doc`, and Strict OOXML variants (**partial**: `.docm`/`.dotx`/`.dotm` resolve to the DOCX parser and `.doc` has a dedicated parser; Strict OOXML namespace variants unverified)
- [x] **WF-A5** Open PDF files as editable or convertible documents (**partial**: `PdfDocumentParser` renders pages to images; result is read-only, not editable)
- [x] **WF-A6** Open RTF files
- [x] **WF-A7** Open HTML files
- [x] **WF-A8** Open TXT files reliably (PlainTextDecoder + PlainTextDocumentParser: per-line paragraphs, BOM/UTF-16/cp1252 detection, binary rejection, recents support)
- [x] **WF-A9** Create a new blank DOCX document correctly
- [x] **WF-A10** Create a new blank ODT document
- [x] **WF-A11** Create documents from templates
- [x] **WF-A12** Template gallery / template picker
- [x] **WF-A13** Recent documents list
- [x] **WF-A14** Recent document search/filter
- [x] **WF-A15** Recent document sorting by name/date/size
- [x] **WF-A16** Recent document list/grid toggle
- [x] **WF-A17** Star/unstar recent documents
- [x] **WF-A18** Remove document from recents
- [x] **WF-A19** Share document file through Android share sheet
- [x] **WF-A20** Browse arbitrary folders, cloud providers, Downloads, SD card, or OTG storage as document sources (`BrowserScreen`/`BrowserViewModel` browse SAF document trees)
- [x] **WF-A21** Rename document or file (`renameCurrentDocument` → `DocumentsContract.renameDocument` + rename dialog)
- [x] **WF-A22** Make a copy of a document (`copyCurrentDocument` + copy-destination sheet)
- [x] **WF-A23** Move document to another location (`moveCurrentDocument` + SAF tree picker)
- [x] **WF-A24** Export/copy document to a chosen folder (`exportCurrentDocument` + `ExportDocumentPolicy`)
- [x] **WF-A25** Save current document explicitly from preview mode (`saveCurrentFile()` wired to the save action)
- [x] **WF-A26** Save As with format selection (Save As sheet → `DocumentOutputTarget`: DOCX/ODT/RTF/HTML/TXT)
- [x] **WF-A27** Write DOCX package output
- [x] **WF-A28** Write ODT package output
- [x] **WF-A29** Round-trip preserve unsupported package parts (**partial**: `OpaquePartPolicy` preserves eligible parts in the ODT/DOCX writers; coverage is policy-gated)
- [x] **WF-A30** Autosave while editing (`AutosaveCoordinator` + `AutosavePolicy` dirty-state snapshots)
- [x] **WF-A31** Crash recovery / recovered drafts (`DraftRepository` + `DraftRecoveryDialog` in `AppRoot`)
- [ ] **WF-A32** Version history and restore
- [ ] **WF-A33** Multiple open documents / tabs / recent session restore
- [ ] **WF-A34** Android Open-with / file association intents
- [ ] **WF-A35** Cloud storage providers and sync
- [ ] **WF-A36** Offline-first cloud document support
- [x] **WF-A37** Detect unsupported/invalid/corrupt documents and surface diagnostics (**partial**: parser diagnostics and editor error state exist)
- [ ] **WF-A38** Password-protected document unlock flow
- [ ] **WF-A39** Encrypted DOCX editing support
- [ ] **WF-A40** Document metadata/details editor
- [ ] **WF-A41** Document properties panel: title, author, subject, keywords, category, comments
- [ ] **WF-A42** Personal information inspection/removal
- [ ] **WF-A43** Backup and restore app data

## 1.2 [WF-B] App shell, navigation, and workspace modes

- [x] **WF-B1** Home screen with recent documents
- [x] **WF-B2** Editor screen
- [x] **WF-B3** Mobile reflowing reading/editing view
- [x] **WF-B4** Print-layout paginated WYSIWYG view (**partial**: layout exists but fidelity is incomplete)
- [x] **WF-B5** Preview mode
- [x] **WF-B6** Edit mode
- [x] **WF-B7** Double-tap/FAB to enter edit mode on mobile
- [x] **WF-B8** Tap-to-edit paragraph/heading blocks in print layout
- [x] **WF-B9** Switch between mobile and print views
- [x] **WF-B10** Page indicator `x / y`
- [x] **WF-B11** Page labels under printed pages
- [x] **WF-B12** Pinch zoom and pan in print layout
- [x] **WF-B13** Double-tap zoom toggle in print layout
- [x] **WF-B14** Light/dark/system theme selection
- [x] **WF-B15** Document color tokens for authored colors in light/dark mode
- [x] **WF-B16** Import diagnostics chip and report sheet
- [x] **WF-B17** Loading, empty, and error states
- [x] **WF-B18** Draft view (`DraftLayout`)
- [x] **WF-B19** Web layout view (`WebLayout`)
- [x] **WF-B20** Read mode (`ViewMode.READ` reuses the mobile layout read-only)
- [x] **WF-B21** Outline view (**partial**: `NavigationPane` Outline tab lists headings; display-only, no jump-to-heading yet)
- [x] **WF-B22** Focus/immersive editing mode (`toggleFocusMode` hides chrome/FAB/toolbar)
- [ ] **WF-B23** Side-by-side document comparison (**partial**: `CompareSheet` shows a `DocumentDiffPolicy` diff summary; not a side-by-side view)
- [x] **WF-B24** Split panes / two-document view (**partial**: `setSplitView` shows print+mobile panes of the same document at ≥840dp; not two different documents)
- [x] **WF-B25** Navigation pane with headings, pages, results, and comments (**partial**: `NavigationPane` has Outline + Pages tabs; display-only)
- [x] **WF-B26** Ruler (`PrintRuler` in the print layout, toggleable)
- [x] **WF-B27** Show/hide formatting marks such as pilcrow, spaces, tabs, and paragraph marks (`FormattingMarksPolicy` + toggle)
- [x] **WF-B28** Table gridlines visibility toggle (`showTableGridlines`)
- [x] **WF-B29** Object anchor/selection handles visibility toggle (`showObjectHandles`)
- [ ] **WF-B30** Hardware keyboard shortcuts
- [ ] **WF-B31** Stylus/handwriting input support
- [ ] **WF-B32** Landscape/tablet-specific layouts (**partial**: width-adaptive padding exists, no dedicated tablet UX)
- [ ] **WF-B33** Accessibility navigation and screen-reader semantics (**partial**: images have alt text, headings use semantics)

