# TDoc Feature Roadmap — Structure and objects (WF-G..J)

## 1.7 [WF-G] Styles, themes, and document defaults

- [x] **WF-G1** Import named/latent paragraph and character styles (**partial**: style data is parsed and used for layout, but there is no style management UI)
- [x] **WF-G2** Import/export style definitions at package level (**partial**: writers emit basic styles)
- [x] **WF-G3** Render style-based fonts, colors, spacing, and indentation
- [x] **WF-G4** Style gallery / quick styles (paragraph-style picker + character-style chips in the format sheets)
- [ ] **WF-G5** Create custom paragraph style
- [ ] **WF-G6** Create custom character style
- [ ] **WF-G7** Create custom table style
- [ ] **WF-G8** Create custom list style
- [ ] **WF-G9** Modify existing style
- [ ] **WF-G10** Delete style
- [ ] **WF-G11** Rename style
- [ ] **WF-G12** Style based-on and next-style relationships
- [ ] **WF-G13** Style sets/themes
- [ ] **WF-G14** Document defaults editor
- [x] **WF-G15** Clear all formatting / reset to document defaults (**partial**: `clearCharacterFormatting` + `clearParagraphFormatting` + `clearParagraphStyle`)
- [x] **WF-G16** Style inspector showing effective formatting (**partial**: format sheets show effective tri-state character/paragraph formatting)
- [ ] **WF-G17** Latent style discovery and application

## 1.8 [WF-H] Tables

Current state: rich table parsing/rendering, in-app table editing (insert/delete rows/columns, merge/split, sort, cell alignment/wrap, table alignment/anchor via the table toolbar in `DocumentElementRenderer`), and DOCX/ODT export exist; formulas, table↔text conversion, style gallery, and a dedicated properties sheet remain incomplete.

- [x] **WF-H1** Import/render basic tables
- [x] **WF-H2** Import/render table grid column widths
- [x] **WF-H3** Import/render row heights
- [x] **WF-H4** Import/render horizontal and vertical cell merges (**partial**: parser/model support exists; verify renderer coverage)
- [x] **WF-H5** Import/render cell borders, shading, margins, and alignment (**partial**: model support exists; TODO7/TODO8 track remaining border/style gaps)
- [x] **WF-H6** Import/render header-row styling
- [x] **WF-H7** Import/render nested table content in cells
- [x] **WF-H8** Import/render repeated header rows metadata (**partial**: model/parser support exists; verify print pagination repeats them)
- [x] **WF-H9** Export tables to DOCX (**partial**: basic plus rich metadata; verify advanced merges/styles)
- [x] **WF-H10** Export tables to ODT (**partial**: basic tables and simple spans)
- [x] **WF-H11** Insert table from editor (`insertTable` + `InsertTableDialog`)
- [x] **WF-H12** Insert/delete rows and columns (table toolbar in `DocumentElementRenderer`)
- [x] **WF-H13** Merge and split cells (`mergeCellsHorizontally/Vertically`, `splitCell`)
- [ ] **WF-H14** Table formulas/calculated columns (**partial**: `FormulaParser`/`FormulaEvaluator` exist but are not wired into table cells)
- [x] **WF-H15** Sort table rows (`sortTable` ascending/descending)
- [x] **WF-H16** Table alignment and text wrapping (table alignment + per-cell text wrap/valign controls)
- [x] **WF-H17** Table position/anchor/floating table (**partial**: anchor kind wired in the table toolbar; fine-grained position pending)
- [ ] **WF-H18** Table caption and description editing
- [ ] **WF-H19** Convert table to text and text to table
- [ ] **WF-H20** Table style gallery
- [ ] **WF-H21** Table properties editor: borders, shading, margins, alignment, width
- [ ] **WF-H22** Nested table editing
- [ ] **WF-H23** Accessibility table header semantics

## 1.9 [WF-I] Images, media, drawings, shapes, and objects

- [x] **WF-I1** Import/render images from DOCX/ODT packages
- [x] **WF-I2** Import/render image captions and alt text (**partial**: alt text is used for accessibility; captions render when present)
- [x] **WF-I3** Preserve image aspect ratio and avoid distortion
- [x] **WF-I4** Export embedded images in DOCX/ODT writers
- [x] **WF-I5** Insert image from gallery/device/camera
- [x] **WF-I6** Replace image
- [x] **WF-I7** Resize image by drag handles
- [x] **WF-I8** Crop image
- [x] **WF-I9** Rotate and flip image
- [x] **WF-I10** Image wrap modes: inline, square, tight, through, top-bottom
- [x] **WF-I11** Image position and anchor controls
- [x] **WF-I12** Image alt-text editor
- [x] **WF-I13** Image caption editor
- [x] **WF-I14** Picture styles, borders, effects, and corrections
- [x] **WF-I15** Draw shapes: rectangle, ellipse, line, arrow, freeform (**partial**: `InsertObjectKind` shapes via `InsertObjectSheet` + `insertObjectFromDrag`; fine freehand point capture limited)
- [x] **WF-I16** Shape fill, outline, effects, and text
- [x] **WF-I17** Text boxes with editable content
- [x] **WF-I18** WordArt / stylized text art
- [x] **WF-I19** Charts and chart data editing (**partial**: chart data is authored in-app; DOCX/ODT export currently emits a labelled placeholder)
- [x] **WF-I20** SmartArt and diagrams (**partial**: nodes/connectors are editable; export flattens to text)
- [x] **WF-I21** Icons and stock media
- [x] **WF-I22** OLE/embedded objects (**partial**: imported payload metadata is preserved and shown as a placeholder; no in-app embedding editor)
- [x] **WF-I23** Equation objects as images or OMML (**partial**: LaTeX/OMML editing and raw OMML emission; no visual equation typesetting)
- [x] **WF-I24** Media playback for embedded audio/video (**partial**: media objects are editable/preserved with playback placeholder; no native player integration)
- [x] **WF-I25** SVG rendering fidelity (**partial**: dependency-free rasteriser supports common SVG shapes/paths; CSS/filters/gradients are not supported)

## 1.10 [WF-J] Page layout, sections, and page setup

- [x] **WF-J1** Import paper size and orientation metadata
- [x] **WF-J2** Import margins, gutter, header/footer distances
- [x] **WF-J3** Default Letter/A4 page geometry
- [x] **WF-J4** Multi-section page geometry in model/paginator (**partial**: `DocumentElement.Section` changes dimensions; verify all section properties)
- [x] **WF-J5** Page size unit conversion
- [x] **WF-J6** Page background color metadata (**partial**: model support exists; renderer/PDF gaps remain)
- [x] **WF-J7** Page setup editor: size, orientation, margins, gutter (`PageSetupSheet` → `SectionEditPolicy`)
- [x] **WF-J8** Multiple columns and column breaks (column count in `PageSetupSheet`; `DocumentBreakPolicy.BreakKind.COLUMN` gated on multi-column sections)
- [x] **WF-J9** Section breaks: next page, continuous, even page, odd page (`SectionBreakType` + wired `onInsertSectionBreak`)
- [x] **WF-J10** Different first page, different odd/even pages ("Different first page"/"Odd & even" toggles in `PageSetupSheet`)
- [x] **WF-J11** Vertical page alignment (top/center/justify in `PageSetupSheet`)
- [ ] **WF-J12** Page borders (**partial**: `SectionEditPolicy.withPageBorders` exists; no sheet control or verified rendering)
- [x] **WF-J13** Line numbering (count-by/start/restart controls in `PageSetupSheet`)
- [ ] **WF-J14** Document grid/snap-to-grid
- [x] **WF-J15** Headers/footers distance controls (`PageSetupSheet` header/footer distance fields)
- [x] **WF-J16** Page scaling/zoom-to-fit print settings (`updatePrintScale` + `DocumentPrintAdapter` scale)
- [x] **WF-J17** Landscape/portrait editor controls (orientation chips in `PageSetupSheet`)
- [x] **WF-J18** Per-section headers/footers and page numbering (per-section stories + "Page number start" in `PageSetupSheet`)

