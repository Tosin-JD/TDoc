# TDoc Feature Roadmap — References and review (WF-K..O)

## 1.11 [WF-K] Headers, footers, and page numbers

- [x] **WF-K1** Import/render header and footer stories (**partial**: basic styled text reservation/rendering exists)
- [x] **WF-K2** First/even/default header/footer variants in pagination logic (**partial**: heuristic variant resolution exists)
- [x] **WF-K3** Header/footer fields parsed as document fields (**partial**: fields are filtered out of body flow)
- [x] **WF-K4** Edit headers and footers (`HeadersFootersSheet` + `ThumbTextField` story editors)
- [x] **WF-K5** Different first-page header/footer (first-page variant creation in `HeadersFootersSheet`)
- [x] **WF-K6** Different odd/even-page headers/footers (even variant creation in `HeadersFootersSheet`)
- [x] **WF-K7** Link/unlink header/footer to previous section (`linkHeaderFooterToPrevious`/`unlinkHeaderFooter` + sheet controls)
- [x] **WF-K8** Page number insertion and formatting (**partial**: `HeaderFooterFieldInsertionPolicy` inserts PAGE/SECTION fields; formats/position styling limited)
- [ ] **WF-K9** Page number position: top/bottom, left/center/right, inside/outside
- [ ] **WF-K10** Page number formats: 1,2,3; i,ii,iii; I,II,III; a,b,c; A,B,C; custom start
- [x] **WF-K11** Total page count fields in headers/footers (**partial**: NUMPAGES/SECTIONPAGES field kinds inserted; cached values, verify live evaluation)
- [ ] **WF-K12** Header/footer images, shapes, tables, and fields
- [ ] **WF-K13** Header/footer spacing and border controls

## 1.12 [WF-L] Fields, TOC, indexes, captions, and references

- [x] **WF-L1** Parse common field structures into `InlineNode.Field` (**partial**: parser support exists)
- [x] **WF-L2** Evaluate PAGE, NUMPAGES, SECTION, STYLEREF, DATE, and TIME fields (**partial**: domain evaluator exists; verify print/mobile integration)
- [ ] **WF-L3** Update all fields command
- [ ] **WF-L4** Field code display/editing
- [ ] **WF-L5** Field shading and locked fields
- [ ] **WF-L6** Table of Contents generation
- [ ] **WF-L7** Table of Contents update after edits
- [ ] **WF-L8** TOC hyperlinks and page numbers
- [ ] **WF-L9** Table of Figures
- [ ] **WF-L10** Index creation and update
- [ ] **WF-L11** Captions for figures/tables/equations
- [ ] **WF-L12** Cross-references to headings, figures, tables, equations, bookmarks
- [ ] **WF-L13** Footnotes
- [ ] **WF-L14** Endnotes
- [ ] **WF-L15** Note separator/continuation handling
- [ ] **WF-L16** Citations and bibliography
- [ ] **WF-L17** Mail-merge fields

## 1.13 [WF-M] Comments, review, track changes, and collaboration

- [x] **WF-M1** Parse DOCX comments and tracked insertions/deletions (**partial**: parser support exists)
- [x] **WF-M2** Parse ODT tracked changes (**partial**: parser support exists)
- [x] **WF-M3** Store comments/notes/revisions in rich model (**partial**: model support exists)
- [ ] **WF-M4** Add comments
- [ ] **WF-M5** Edit/delete/reply/resolve comments
- [ ] **WF-M6** Comment threads and mentions
- [ ] **WF-M7** Track changes UI
- [ ] **WF-M8** Accept/reject individual changes
- [ ] **WF-M9** Accept/reject all changes
- [ ] **WF-M10** Suggesting mode
- [x] **WF-M11** Compare two documents (**partial**: `compareWithDocument` + `CompareSheet` shows a `DocumentDiffPolicy` added/removed/changed summary; no merge view)
- [ ] **WF-M12** Combine/merge documents
- [ ] **WF-M13** Restrict editing/password protection
- [ ] **WF-M14** Read-only enforcement
- [ ] **WF-M15** Real-time coauthoring/cloud collaboration
- [ ] **WF-M16** Version history UI
- [ ] **WF-M17** Comments/notes/revisions in print rendering (**partial**: currently excluded from main flow to avoid pollution; needs proper annotation UI)

## 1.14 [WF-N] Search, navigation, proofing, and accessibility

- [ ] **WF-N1** Find in document
- [ ] **WF-N2** Replace text
- [ ] **WF-N3** Find with match case, whole word, wildcards, and reading highlight
- [ ] **WF-N4** Go to page, section, heading, table, image, comment, or bookmark
- [ ] **WF-N5** Word count and character count UI (**partial**: menu action exists but is not wired)
- [ ] **WF-N6** Spell check
- [ ] **WF-N7** Grammar check
- [ ] **WF-N8** Thesaurus
- [ ] **WF-N9** Readability statistics
- [ ] **WF-N10** Language detection and per-run language
- [ ] **WF-N11** Hyphenation dictionary/control
- [ ] **WF-N12** Accessibility checker
- [x] **WF-N13** Alt text editing for images (`updateImageMetadata` + picture/image property sheets)
- [ ] **WF-N14** Screen-reader-friendly semantics
- [ ] **WF-N15** High-contrast/readability mode
- [ ] **WF-N16** Keyboard-only navigation

## 1.15 [WF-O] Insert and content controls

- [x] **WF-O1** Insert page break (`insertBreak` → `DocumentBreakPolicy.BreakKind.PAGE`, wired in more menu)
- [x] **WF-O2** Insert section break (`onInsertSectionBreak` → `SectionBreakType`, wired in more menu)
- [x] **WF-O3** Insert column break (`BreakKind.COLUMN`, gated on multi-column sections)
- [ ] **WF-O4** Insert horizontal line/rule (**partial**: more-menu item exists but `onHorizontalLineClick` is not wired; `SHAPE_LINE` is the current workaround)
- [x] **WF-O5** Insert table (`InsertTableDialog` → `insertTable`)
- [x] **WF-O6** Insert picture (`insertImage` via image picker)
- [x] **WF-O7** Insert shape (`InsertObjectKind.SHAPE_*` via `InsertObjectSheet`)
- [x] **WF-O8** Insert text box (`InsertObjectKind.TEXT_BOX`)
- [x] **WF-O9** Insert WordArt (`InsertObjectKind.WORD_ART`)
- [x] **WF-O10** Insert chart (`InsertObjectKind.CHART` + `ObjectDataSheet` chart editor)
- [x] **WF-O11** Insert SmartArt (`InsertObjectKind.SMART_ART` + diagram editor)
- [x] **WF-O12** Insert equation (`InsertObjectKind.EQUATION` + `EquationEditorSheet`)
- [ ] **WF-O13** Insert symbol/special character
- [ ] **WF-O14** Insert date/time field
- [ ] **WF-O15** Insert hyperlink
- [ ] **WF-O16** Insert bookmark
- [ ] **WF-O17** Insert footnote/endnote
- [ ] **WF-O18** Insert caption
- [ ] **WF-O19** Insert cross-reference
- [ ] **WF-O20** Insert citation/bibliography
- [ ] **WF-O21** Insert content control/form field
- [ ] **WF-O22** Insert signature line
- [ ] **WF-O23** Insert cover page
- [ ] **WF-O24** Insert page color/background
- [ ] **WF-O25** Insert OLE object/link

