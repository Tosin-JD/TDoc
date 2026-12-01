# Parser Progress — Element/feature coverage by format

[Back to parser progress](../../parser_progress.md)

## A. Package & part discovery

| Element / feature | DOCX | ODT | Notes |
|---|---|---|---|
| ZIP entry reading with path-traversal, size and XXE safety checks | ✅ | ✅ | `OfficePackageSafetyTest` covers traversal, oversize, XXE |
| Content-type / manifest recognition (`[Content_Types].xml`, `mimetype`, `META-INF/manifest.xml`) | ✅ | ✅ | |
| Relationship resolution (OPC `.rels` ↔ ODF manifest + `xlink:href`) | ✅ | ✅ | External targets kept external (`DocxPackageTest`) |
| Unrecognised package parts preserved as opaque parts (round-trip safe) | ✅ | ✅ | `OpaquePackagePart` + package inventory report |
| Encrypted package detection with a clear error | ✅ | ✅ | DOCX encrypted parts/content types raise `ParseException`; ODT rejects encrypted `content.xml` |

## B. Body block elements

| Element / feature | DOCX | ODT | Notes |
|---|---|---|---|
| Paragraph (`w:p` / `text:p`) | ✅ | ✅ | |
| Heading (`w:p` with Heading style / `outlineLvl`; `text:h`) | ✅ | ✅ | Level from style name, `w:outlineLvl`, or `text:outline-level` |
| Table (`w:tbl` / `table:table`) | ✅ | ✅ | |
| List block creation | ✅ | ✅ | DOCX: consecutive `numPr` paragraphs grouped into `ListBlock` |
| Nested list hierarchy by level | ✅ | ✅ | DOCX: `ilvl` → nested `ListBlock` via `ListBlockGrouper` (TODO2a F3); ODT recurses by depth |
| Block-level content control (`w:sdt`) | ✅ | — | Content unwrapped into blocks; empty `sdtContent` preserved |
| Block-level tracked insert/delete (`w:ins`/`w:del`) | ✅ | ✅ | Both formats map revisions and preserve attribution |
| Block-level tracked move (`w:moveFrom`/`w:moveTo`) | ✅ | — | DOCX block moves map to revision blocks |
| Section container (`text:section`) | — | ✅ | Content is flattened in flow with an associated master-page section break |
| Text box content (`w:txbxContent` / inline `draw:text-box`) | ✅ | ✅ | DrawingML/VML and ODF inline frames recursively map their text |
| Soft page break as block (`text:soft-page-break`) | — | ✅ | |
| Index / TOC block (`text:table-of-content`, `alphabetical-index`, …) | ✅ | ✅ | ODT title/entries parsed; cached DOCX field entries are extractable |
| `w:altChunk` captured as Opaque | ✅ | — | Preserved with an explicit unsupported-merge diagnostic |
| Unknown block → `Opaque` fallback with diagnostics | ✅ | ✅ | Never silently dropped |

## C. Inline elements

| Element / feature | DOCX | ODT | Notes |
|---|---|---|---|
| Text runs (`w:t`, `w:delText`; text/CDATA nodes) | ✅ | ✅ | Source order preserved, runs never flattened |
| Tab (`w:tab` / `text:tab`) | ✅ | ✅ | |
| Line / page / column breaks (`w:br type`, `w:cr` / `text:line-break`) | ✅ | ✅ | |
| Explicit spaces (`text:s` with count) | — | ✅ | |
| Non-breaking & soft hyphens (`w:noBreakHyphen`, `w:softHyphen`) | ✅ | — | |
| Symbol run (`w:sym`) | ✅ | — | |
| Cached/soft page-break marker inline (`w:lastRenderedPageBreak` / `text:soft-page-break`) | ✅ | ✅ | |
| Hyperlink — external target, internal anchor, tooltip, docLocation / `text:a` | ✅ | ✅ | |
| Bookmark start/end boundaries | ✅ | ✅ | |
| Comment range anchors (`w:commentRange*` / `office:annotation` + `annotation-end`) | ✅ | ✅ | |
| Footnote/endnote reference inline | ✅ | ✅ | Body collected separately (see J) |
| Comment reference inline | ✅ | ✅ | |
| Complex field (`w:fldChar` begin/separate/end + `w:instrText`) | ✅ | — | Instruction + result nodes captured as `InlineNode.Field` |
| Simple field (`w:fldSimple`) | ✅ | — | |
| ODF text fields (`text:page-number`, `page-count`, `sheet-name`, `file-name`, `ref`, `sequence`, …) | — | ✅ | Mapped to `InlineNode.Field` with cached display text as `result` (TODO2a F5) |
| Inline tracked insert/delete/move (`w:ins`/`w:del`/`w:moveFrom`/`w:moveTo`) | ✅ | ✅ | ODF change ranges are matched by change id; unmatched boundaries diagnose |
| Format-change revisions (`w:rPrChange`, `w:pPrChange`, ODF format changes) | ✅ | — | DOCX current formatting is wrapped; old snapshots are diagnosed as best-effort |
| Inline content control (inline `w:sdt` with tag/alias/dataBinding) | ✅ | — | |
| `w:smartTag` / `w:customXml` unwrapped, children parsed | ✅ | — | |
| Proof errors (`w:proofErr`) correctly skipped | ✅ | — | |
| Ruby (`w:ruby` base + rt) | ✅ | ✅ | Both formats map base and annotation separately |
| Inline image/drawing with extent, rotation, alt text, title | ✅ | ✅ | `InlineNode.Drawing` |
| Frame position & wrap (x/y, wrap style, z-order) | ✅ | ✅ | Anchored position/wrap/z-order mapped; inline position remains unset |
| Legacy VML picture (`w:pict` > `vml:shape` > `imagedata`) | ✅ | — | |
| Shapes without image payload (VML shapes, `draw:shape`) | ❌ | ❌ | Preserved Opaque |
| Charts (`c:chart` / `draw:chart`) | ✅ | ✅ | Preserved Opaque with cached title metadata; rendering remains out of scope |
| SmartArt / diagrams (`a:diagram`) | ✅ | — | Preserved Opaque with an explicit diagram reason |
| Embedded OLE objects (`w:object`, `draw:object`/`draw:ole`) | ✅ | ✅ | Preserved Opaque with ProgID/name metadata |
| Numbered text (`text:number`) | — | ✅ | |
| Note citation skipped in flow (`text:note-citation`) | — | ✅ | |
| Unknown inline → Opaque / child walk fallback | ✅ | ✅ | |

## D. Text (character) properties

| Property | DOCX (`w:rPr`) | ODT (`style:text-properties`) | Notes |
|---|---|---|---|
| Font family (ascii/hAnsi/eastAsia/complex-script / `fo:font-family`) | ✅ | ✅ | DOCX theme font references resolve through `theme1.xml` |
| Font size | ✅ | ✅ | |
| Bold / italic | ✅ | ✅ | `onOff` tri-state; ODF weight/style values |
| Underline kind + color | ✅ | 🟡 | ODF: style mapped, `text-underline-color` not read |
| Strikethrough (single/double) | ✅ | ✅ | |
| Superscript / subscript / baseline position | ✅ | ✅ | `w:vertAlign`, `fo:position`/`style:text-position` |
| Color + theme color | ✅ | ✅ | DOCX theme palette and tint/shade are resolved to concrete RGB |
| Highlight | ✅ | ✅ | |
| Run shading (`w:shd` / `fo:background-color`) | ✅ | ✅ | |
| All-caps / small-caps | ✅ | 🟡 | ODF caps via `fo:text-transform`; no small-caps equivalent |
| Letter spacing | ✅ | ✅ | |
| Kerning | ✅ | — | |
| Language | ✅ | ✅ | |
| Right-to-left / writing direction | ✅ | ✅ | |
| Hidden text (`w:vanish`/`webHidden`) | ✅ | ❌ | ODF visibility attributes not read |
| Character style resolution (`w:rStyle` / `text:span` style-name) | ✅ | ✅ | Chains resolved, cached |

## E. Paragraph properties

| Property | DOCX (`w:pPr`) | ODT (`style:paragraph-properties`) | Notes |
|---|---|---|---|
| Style reference | ✅ | ✅ | |
| Alignment | ✅ | ✅ | incl. justify/distribute |
| Indents start/end, first-line, hanging | ✅ | ✅ | ODF `text-indent` sign split into first-line vs hanging |
| Spacing before/after | ✅ | ✅ | |
| Line spacing + rule (auto 240ths / exact twips / %) | ✅ | ✅ | |
| keep-with-next | ✅ | ✅ | |
| keep-lines / keep-together | ✅ | ✅ | |
| Page-break-before | ✅ | ✅ | ODF `fo:break-before="page"` |
| Widow/orphan control | ✅ | — | |
| Outline level | ✅ | ✅ | |
| Tab stops (`w:tabs`) | ✅ | ✅ | ODF position, type, and leader mapped |
| Paragraph borders (`w:pBdr`) | ✅ | ✅ | ODF single `fo:border` → one border |
| Paragraph shading | ✅ | ✅ | |
| Paragraph-mark / default run props (`pPr/rPr`) | ✅ | ✅ | Feeds `defaultRunStyle` |

## F. Lists

| Feature | DOCX | ODT | Notes |
|---|---|---|---|
| Numbering definition parsed (`word/numbering.xml` / `text:list-style`) | ✅ | ✅ | |
| Level format, level text, start value, indent, bullet font/char | ✅ | ✅ | |
| Level overrides (`w:lvlOverride` / `w:startOverride`) | ✅ | — | |
| Style → numbering links (`styleLinks`) | ✅ | — | |
| Bullet marker text | ✅ | ✅ | |
| Ordered marker with `%1` substitution, roman/letter formats | ✅ | ✅ | Shared `ListMarkerFormatter` (decimal/zero/letter/roman/bullet); ODF prefix/suffix templates substituted (TODO2a F1) |
| Sequential per-item renumbering (item 1, 2, 3…) | ✅ | ✅ | `ListNumberingState` per numId / list style; DOCX `startOverride` and ODF `start-value` honoured (TODO2a F2) |
| Nested list structure preserved (DOCX `ilvl`) | ✅ | ✅ | See B |
| ODF list `text:start` / `text:restart` / continue overrides | — | ✅ | Explicit start/restart resets per-list numbering state |
| List-level indents carried into `ListStyle.levels` | ✅ | ✅ | |

## G. Tables

| Feature | DOCX | ODT | Notes |
|---|---|---|---|
| Row / cell parsing, nested block content in cells | ✅ | ✅ | Nested tables work in both |
| Grid columns (`w:tblGrid` / `table:table-column` widths) | ✅ | ✅ | ODT: column styles + `number-columns-repeated` expanded into `gridColumns` (TODO2a F4) |
| Header rows (`w:tblHeader` / `table:table-header-rows`) | ✅ | ✅ | |
| Row height (`w:trHeight` / `style:row-height`) | ✅ | ✅ | ODT via `style:row-properties` (TODO2a F6) |
| Column span (`w:gridSpan` / `number-columns-spanned`) | ✅ | ✅ | |
| Row span / vertical merge (`w:vMerge` / covered cells + `number-rows-spanned`) | ✅ | ✅ | ODT inserts CONTINUE cells into omitted covered positions |
| Horizontal merge (`w:hMerge`) | ✅ | — | |
| Repeated columns (`number-columns-repeated`) | — | ✅ | |
| Repeated rows (`number-rows-repeated`) | — | ✅ | Expanded with cap + diagnostic (TODO2a F6) |
| Cell width (`w:tcW` / cell style width) | ✅ | ✅ | Relative ODT widths remain unspecified with a diagnostic |
| Table width, alignment, fixed/auto layout | ✅ | 🟡 | ODT: width + align, no layout concept (N/A) |
| Table borders (per-side) | ✅ | ✅ | ODT: single `fo:border` applied to all sides |
| Table shading | ✅ | ✅ | |
| Cell borders (per-side) | ✅ | ✅ | |
| Cell margins / padding (`w:tcMar`, `w:tblCellMar` / `fo:padding`) | ✅ | ✅ | Separate from borders; per-cell overrides and table defaults retained |
| Cell vertical align | ✅ | ✅ | |
| Cell text direction | ✅ | ✅ | |
| Table caption / description | ✅ | ✅ | ODT reads `table:caption`/`table:description` and `table:name` |
| Table style resolved from styles (borders, banding `firstRow`/`bandRow`) | ✅ | ✅ | DOCX per-side borders, margins, and conditional banding flags |
| Row properties (`w:cantSplit`, …) | ❌ | ❌ | Header flag is parsed; splitting not |

## H. Sections & page setup

| Feature | DOCX (`w:sectPr`) | ODT (master pages / page layouts) | Notes |
|---|---|---|---|
| Section collection (paragraph-level + final `sectPr`) | ✅ | ✅ | ODT: master pages listed from `styles.xml` |
| Page size + orientation | ✅ | ✅ | |
| Margins incl. header/footer/gutter | ✅ | ✅ | |
| Columns: count + spacing | ✅ | ✅ | |
| Columns: widths, `equalWidth`, `separate` | ✅ | — | DOCX non-equal column widths parsed |
| Page-number start (`w:pgNumType`) | ✅ | ✅ | ODF master-page page-number start parsed when declared |
| Different first page (`w:titlePg` / `header-first`) | ✅ | ✅ | |
| Even/odd headers (`w:evenAndOddHeaders` / `header-left`) | ✅ | ✅ | |
| Section break type (`w:type` next/continuous) | ✅ | ✅ | ODF uses next-page master-page changes |
| Master-page ↔ content binding (which section uses which master page) | — | ✅ | Paragraph and section style master-page bindings emit in-flow breaks |
| Page borders (`w:pgBorders`) | ✅ | — | |
| Line numbering (`w:lnNumType`) | ✅ | — | Step parsed |
| Footnote/endnote placement props in `sectPr` | ✅ | — | |
| Section vertical alignment (`w:vAlign`) | ✅ | — | |
| Page background color/image | ✅ | ✅ | DOCX background relationship and ODF master-page image resources resolved |

## I. Headers & footers

| Feature | DOCX | ODT | Notes |
|---|---|---|---|
| Header/footer parts parsed as full block stories | ✅ | ✅ | Full `BlockNode` lists (paragraphs, tables, images) |
| Variants: default / first / even | ✅ | ✅ | |
| Dedup of shared header/footer references | ✅ | ✅ | |
| Field evaluation inside stories (PAGE, NUMPAGES, STYLEREF, `text:page-number`) | ✅ | ✅ | Pure `FieldEvaluator` resolves render-context values and falls back to cached results |

## J. Notes & comments

| Feature | DOCX | ODT | Notes |
|---|---|---|---|
| Footnote reference + body | ✅ | ✅ | |
| Endnote reference + body | ✅ | ✅ | |
| Separator/continuation entries filtered (id ≤ 0) | ✅ | — | |
| Note body parsed as blocks | ✅ | ✅ | |
| Comment definition (author, initials, date, body blocks) | ✅ | ✅ | ODT `office:annotation` (no initials fallback in meta) |
| Comment anchors in document flow | ✅ | ✅ | |

## K. Metadata & settings

| Feature | DOCX | ODT | Notes |
|---|---|---|---|
| Core properties (title, subject, creator, dates, revision, keywords, …) | ✅ | ✅ | |
| Extended properties (app, company, template, word/page stats) | ✅ | ✅ | ODT via `meta:document-statistic` |
| Custom / user-defined properties | ✅ | ✅ | |
| Settings: protection, track-changes, even/odd headers, view/zoom | ✅ | ✅ | ODT via `config-item` map |
| Default tab stop | ✅ | ✅ | ODT `DefaultTabStop` configuration item parsed |

## L. Styles

| Feature | DOCX | ODT | Notes |
|---|---|---|---|
| Style catalogue built and exposed on `ParsedDocument` | ✅ | ✅ |
| Inheritance chain (`w:basedOn` / `style:parent-style-name`), cycle-safe | ✅ | ✅ |
| Paragraph / character / table style families separated | ✅ | ✅ |
| List styles in catalogue | ✅ | ✅ |
| Document defaults (`w:docDefaults` / `style:default-style`) | ✅ | ✅ |
| Automatic styles (content.xml) override common styles | — | ✅ | `OdtStyleParserTest` |
| Theme font resolution (`word/theme/theme1.xml`) | ✅ | — | Theme fonts/colors resolve in run styles |

## M. Images & resources

| Feature | DOCX | ODT | Notes |
|---|---|---|---|
| Embedded image bytes collected (`ResourceCollector`) | ✅ | ✅ | |
| External image targets flagged, not inlined | ✅ | ✅ | |
| Intrinsic size carried (`wp:extent` / `svg:width`/`height`) | ✅ | ✅ | |
| Alt text + title | ✅ | ✅ | `wp:docPr descr/title`, `svg:title`/`desc` |
| Rotation | ✅ | ✅ | ODF `draw:transform` parsed |
| Figure caption extraction (`figcaption`, `text:caption`) | — | ✅ | ODF frame captions and adjacent caption-style paragraphs attach to figures; DOCX remains inline |

## N. Diagnostics & preservation (infrastructure)

| Feature | DOCX | ODT | Notes |
|---|---|---|---|
| Unknown construct → `OpaqueNode` with captured XML fragment | ✅ | ✅ | Testable via `preserves unknown block constructs…` |
| Diagnostics collector (preserve/info, compatibility level) | ✅ | ✅ | |
| Package inventory report | ✅ | ✅ | |

---

