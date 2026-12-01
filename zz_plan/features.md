# TDoc Feature Roadmap

Status audited against the current Android codebase on 2026-11-08; re-verified and updated against the codebase on 2026-11-19. The OOXML renderer audit below was consolidated from three parallel research tracks and re-checked against source on 2026-11-19.

## How to use this checklist

- `[x]` = implemented enough to be considered usable for that feature.
- `[ ]` = not implemented, stubbed, UI-only, or only partially implemented.
- Notes marked **partial** mean some parsing/model/render/export support exists, but the feature is not complete end-to-end.
- Tick items as implementation and verification are completed.

Current high-level state:

- Strong areas: secure DOCX/ODT/DOC/PDF/RTF/HTML/TXT parsing, rich document model, print pagination, mobile editing with undo/redo/autosave, formatting sheets, table/picture/object editing, headers/footers editing, page setup, DOCX/ODT/RTF/HTML/TXT writers, real PDF/print rendering, recent-file management, template gallery, SAF folder browser, theme support.
- Main MVP gaps: find/replace/search, word count, hyperlink insertion/navigation, horizontal-line insert, footnote/endnote and comment editing UI, track-changes accept/reject, style create/modify/delete UI, mail-merge execution, open-with intents, cloud providers, and atomic file writes.
- OOXML renderer state: the rich DOCX parser is substantially broader than the legacy fallback, but the print pipeline still consumes a flattened `DocumentElement` projection. Several high-impact OOXML behaviours are parsed and then dropped before layout (keep-with-next, floating-image wrap/position, header/footer inheritance and per-story geometry, list-level indentation, table width semantics, footnote bodies, track-change deletion suppression).

---

## OOXML renderer audit — engineering specification

Severity scale: **Critical** = wrong/crashing output on common documents; **High** = visible fidelity loss on common OOXML constructs; **Medium** = visible on realistic documents or causes data loss on round-trip; **Low** = edge-case polish.

### 1. System overview & renderer pipeline

TDoc has two DOCX parse paths and one print-oriented layout path:

1. **Entry / parser selection**
   - `data/parser/ParserFactory.kt` chooses `DocxDocumentParser` for rich DOCX parsing and keeps legacy `DocxParser` as a fallback/legacy projection parser.
   - `data/repository/DocumentRepositoryFlowOps.kt` (`parseStream`) tries the rich parser, silently falls back to the legacy parser on failure, then falls back to plain text.

2. **OPC / package layer**
   - `data/parser/docx/DocxDocumentParser.kt` + `data/parser/docx/opc/OpcPackage.kt` / `ContentTypes.kt` read `[Content_Types].xml`, `_rels/.rels`, `word/document.xml`, `styles.xml`, `numbering.xml`, `settings.xml`, `theme*.xml`, headers/footers, footnotes/endnotes, comments, media and other reachable parts.
   - Strict-OOXML namespace aliases are canonicalized in `data/parser/common/Namespaces.kt`.

3. **Rich model**
   - `DocxDocumentParser` produces `ParsedDocument` (`domain/document/model/ParsedDocument.kt`) containing `BlockNode`/`InlineNode` trees, styles, sections, header/footer stories, notes, comments, resources and diagnostics.
   - Mappers live under `data/parser/docx/mapper/`; property resolvers under `data/parser/docx/resolve/`.

4. **Flat projection for layout/editing**
   - `data/parser/common/LegacyElementAdapter.kt` projects `ParsedDocument` into `List<DocumentElement>` using `data/parser/common/legacy/*Projector.kt`.
   - This projection is the main fidelity bottleneck: it converts rich paragraphs/tables/drawings/header-footer stories into flat spans and block elements.

5. **Pagination / measurement**
   - `domain/pagination/PrintPaginator.kt` orchestrates `PrintContentFilter`, `SectionResolver`, `HeaderFooterPageBinder`, `ElementFlowPlacer`, `ElementSplitter`, `ElementMeasurer`, `TableLayoutBuilder`, `PageFinalizer` and `PrintFieldLayoutRefresher`.
   - Text is measured with Android `StaticLayout` through `domain/pagination/TextMeasurer.kt` / `TextLayoutBuilder.kt` and `core/text/NativeTextMeasurer.kt`; styled runs are materialized by `core/text/SpannableTextBuilder.kt`.

6. **Rendering**
   - `ui/editor/layouts/print/CanvasPageView.kt` renders `PageModel`s.
   - `core/rendering/CanvasBlockPainter.kt`, `PrintElementRenderer.kt`, `core/rendering/print/*` draw text, tables, images, shapes and page chrome.
   - Units are centralized in `domain/document/model/Units.kt` (twips, half-points, EMU, ODF lengths) and converted to points in the domain, then to px in renderers.

Architectural risks:

- The flat projection is intentionally “temporary” for editing/export, but it is also the print input. Any rich-model feature that is not carried into `DocumentElement`/`TextSpan`/`ParagraphStyle` cannot affect pagination or pixels.
- `DocumentElement` mixes body content with header/footer stories, notes, comments, bookmarks, fields and metadata; `PrintContentFilter` excludes several element kinds from the body stream.
- Full-document `List<PageModel>` is materialized by `PrintPaginator.paginate`; large documents pay memory cost up front even though `IncrementalPaginator` exists for updates.

### 2. OOXML vs. TDoc comparison matrix

Status meanings: **Supported** = implemented end-to-end for common cases; **Partial** = parsed/modelled but incomplete in layout/render; **Broken** = implemented but produces incorrect output; **Missing** = not implemented; **Unknown** = needs fixtures/spec verification.

| Construct / area | OOXML expectation | TDoc status | Specific issues observed |
|---|---|---|---|
| OPC package, `[Content_Types].xml`, rels, main part | Resolve package parts via content types/relationships; tolerate missing optional parts | Supported | Custom `OpcPackage`; encrypted packages rejected; macros warned. Strict namespaces canonicalized. |
| `w:document`/`w:body` block flow | Paragraphs, tables, sections, SDTs, revisions, breaks in order | Partial | Rich `BlockNode` tree is good; flat projection drops nested drawings in cells/header-footers and some metadata. |
| Run properties `w:rPr` | Fonts by script slot, size, bold/italic/underline/strike, colour/theme, spacing/position, hidden, RTL, language | Partial | Many props parsed (`DocxProperties.kt`) and rendered (`SpannableTextBuilder.kt`), but `szCs/bCs/iCs`, exotic underline/strike, effects, `w:position`, ruby and some theme shading are gaps. |
| Paragraph properties `w:pPr` | Alignment, indents (incl. negative), spacing/line rules, keep flags, tabs, borders/shading, bidi, hyphenation | Partial | Alignment/spacing/keepLines/pageBreakBefore/widowControl work; `keepNext`, negative indents, tab stops, paragraph borders/shading, bidi direction and hyphenation are gaps. |
| Styles `styles.xml` | `basedOn`, `next`, `link`, latent/default styles, style `numPr` incl. `ilvl`, UI priority | Partial | `basedOn` inheritance exists; `next`/`link`/latent styles and style-level `ilvl` are weak or ignored. |
| Numbering `numbering.xml` | `num`/`abstractNum`/`lvlOverride`, level formats, level indentation/rPr, restart overrides | Partial | Counters/markers/lvlOverride mostly work; level `w:pPr` indentation is parsed but unused; level `w:rPr` mostly ignored; style `ilvl` ignored. |
| Tables `w:tbl` | `tblW`/`tcW` types, `tblGrid`, fixed/auto layout, cell margins/borders/shading, spans/merges, row height rules, header repeat, nested tables | Partial/Broken | `hMerge` default bug, pct/auto widths ignored, auto layout stretches full width, `hRule`/multiple header rows/nested tables/cell drawings are gaps. |
| Sections `w:sectPr` | Page size/margins/orientation/columns, break types (`nextPage`, `nextColumn`, `continuous`, `evenPage`, `oddPage`), line numbering, docGrid, notes placement | Partial/Broken | `nextColumn`→`NEXT_PAGE`, even/odd parity inverted, continuous marks section start on current page, `pgNumType@fmt` ignored. |
| Headers/footers | `headerReference`/`footerReference` default/first/even, `titlePg`, `evenAndOddHeaders`, linked-to-previous inheritance, fields, tables/images | Partial/Broken | Variants exist, but inheritance is not implemented, reservation is global/fixed 10pt, stories are flattened with default paragraph style, tables/images in stories are dropped. |
| Fields | `w:fldSimple`, `w:fldChar` begin/separate/end, instrText, PAGE/NUMPAGES refresh | Partial | Complex fields mostly work; unclosed `fldChar` swallows rest of paragraph; nested begin mishandled; header/footer field refresh loses paragraph style. |
| Footnotes/endnotes | References plus note bodies placed per section rules | Partial/Missing in print | References render as superscript numbers; note bodies are filtered out and no note layout exists. |
| Comments/bookmarks/revisions | Anchors, comment bodies, track-change insert/delete/move semantics | Partial | Parsed into rich model; flat projection walks revision children as normal text (deletions print); comments/bookmarks not rendered; editing UI incomplete. |
| Drawings `w:drawing`/`wp:inline`/`wp:anchor` | Inline vs anchored, EMU extent, wrap modes/distances, position offsets, z-order, crop/flip/rotation, DrawingML paint | Partial/Broken | Extent/crop/flip/rotation/paint partially supported; inline drawings are projected as blocks, wrap/position/z-order unused, VML images lose frame style, AlternateContent/SVG fallback gaps. |
| VML `w:pict`/`v:shape`/`v:imagedata` | Legacy pictures/shapes/textboxes with VML geometry | Partial | Textboxes/shapes get `frameStyle`; images do not; unsupported VML preserved opaque. |
| Math `m:oMath` | OMML equations | Partial | Preserved opaque plus concatenated linear text; not full equation layout for DOCX. |
| Charts/SmartArt/OLE/Embedded objects | Render or placeholder | Partial | Chart/SmartArt parsed into nodes/opaque; OLE preserved; no real chart/OLE preview. |
| Units | twips/half-points/EMU/pt/px/dp conversions | Supported mostly | `Units.kt` centralizes conversions; border `w:space` unit is ambiguous; VML lengths rely on ODF parser. |
| Error handling/fallback | Graceful degradation with diagnostics | Partial/Broken | Rich parser failure silently falls back to legacy parser/plain text in `parseStream`; diagnostics are not surfaced on that path. |
| Performance/memory | Bounded caches, incremental layout, mobile-safe decode | Partial | StaticLayout/image caches are bounded, but full ZIP bytes, full element list and full page list are materialized. |

### 3. Detailed renderer bugs, gaps & edge cases

#### Text & runs

- **R-01 — `w:sym` hex character not decoded** — Severity: **High**
  - Symptom: `<w:sym w:font="Wingdings" w:char="F0B7"/>` can render the literal text `F0B7` instead of the symbol glyph.
  - Code: `data/parser/docx/mapper/DocxRunMapper.kt:78-82` stores `w:char` raw; `data/parser/common/legacy/LegacySpanProjector.kt:80` emits `characterCode` directly.
  - OOXML: `w:sym/@w:char` is a hexadecimal character code in the specified symbol font.

- **R-02 — Unclosed/nested `w:fldChar` fields lose content** — Severity: **High**
  - Symptom: a field `begin` without `end` causes the rest of the paragraph’s field result to be swallowed; nested `begin` is ignored.
  - Code: `data/parser/docx/mapper/DocxInlineContainerParser.kt:24-78` keeps a single `instruction/result/inResult` state and only emits `InlineNode.Field` on `end`.
  - OOXML: fields are `begin` → optional `separate` → result runs → `end`; malformed or nested fields must degrade without dropping unrelated text.

- **R-03 — Track-change deletions/move-from print as normal text** — Severity: **High**
  - Symptom: `w:del`/`w:moveFrom` content appears in the rendered document instead of being suppressed or marked.
  - Code: `DocxInlineContainerParser.kt:103-106` wraps children in `InlineNode.Revision`; `LegacySpanProjector.kt:125` walks revision children with no kind-specific handling or `TextSpan.revision` marker.
  - OOXML: `w:del`/`w:moveFrom` are deleted/moved-from content; `w:ins`/`w:moveTo` are insertions.

- **R-04 — Complex-script run properties ignored** — Severity: **Medium**
  - Symptom: `w:szCs`, `w:bCs`, `w:iCs` do not affect complex-script runs.
  - Code: `data/parser/docx/resolve/DocxProperties.kt:30-35` reads only `w:sz`, `w:b`, `w:i`.
  - OOXML: `CT_RPr` has separate complex-script size/bold/italic switches.

- **R-05 — Strike/underline fidelity gaps** — Severity: **Medium**
  - Symptom: `w:dstrike` collapses to the same boolean as `w:strike`; exotic underline values are approximated.
  - Code: `DocxProperties.kt:35,60-70` maps `strike ?: dstrike` and normalizes `dotDash`/`dotDotDash`→DOTTED, `dash`→DASHED, `wavy`→WAVE, `words`→SINGLE.
  - OOXML: `w:dstrike` is double strikethrough; `w:u` has many more `ST_Underline` values (`wavyDouble`, `dashLong`, heavy variants, etc.).

- **R-06 — Run effects and arbitrary baseline position not rendered** — Severity: **Medium**
  - Symptom: `w:position` baseline shift is parsed but not applied; `w:shadow`, `w:outline`, `w:emboss`, `w:imprint` are not parsed.
  - Code: `DocxProperties.kt:53` parses `w:position`; `core/text/SpannableTextBuilder.kt:113-146` applies underline/strike/super/sub/shadow only through spans that are never populated for `w:position`/effects.
  - OOXML: `w:position` raises/lowers text; `w:shadow`/`w:outline`/`w:emboss`/`w:imprint` are run effects.

- **R-07 — Paragraph/run shading theme attributes ignored** — Severity: **Medium**
  - Symptom: `w:shd` with `w:themeFill`, `w:themeColor`, `w:themeTint`, `w:themeShade`, `w:lumMod`, `w:lumOff`, `w:tint`, `w:shade` is not resolved.
  - Code: `DocxProperties.kt:42-48`, paragraph shading `DocxProperties.kt:132-138`, table/cell shading `DocxTableMapper.kt:51-56,171-176` only read `fill`/`color`/`val`.
  - OOXML: shading supports theme colours and luminance modifiers.

- **R-08 — Ruby text flattened** — Severity: **Medium**
  - Symptom: `w:ruby` base and ruby text are concatenated instead of rendered as ruby annotation.
  - Code: `DocxInlineContainerParser.kt:127-130` + `LegacySpanProjector.kt:127-130` walk `base` then `rubyText` as ordinary spans.
  - OOXML: `w:ruby` requires annotation placement above/below base text.

- **R-09 — `w:br type="column"` and `w:cr` dropped in flat projection** — Severity: **Medium**
  - Symptom: column breaks inside paragraphs disappear; `w:cr` produces no visible break.
  - Code: `DocxRunMapper.kt:66-75` maps `column`/`CARRIAGE`; `LegacyParagraphProjector.kt:44-78` only splits `BreakKind.PAGE`; `LegacySpanProjector.kt:62-75` ignores `COLUMN`/`SOFT_PAGE`/`CARRIAGE`.
  - OOXML: `w:br w:type="column"` is a column break; `w:cr` is a carriage return.

#### Paragraphs & pagination

- **P-01 — `w:keepNext` parsed but never enforced** — Severity: **High**
  - Symptom: headings/paragraphs marked keep-with-next can still be stranded at a page bottom.
  - Code: `DocxProperties.kt:125` parses `keepNext`; `FlowController.shouldKeepWithNext` exists (`FlowController.kt:45-51`) but `ElementFlowPlacer.kt:16-113` never calls it; `isValidPageStart` (`FlowController.kt:173-184`) is unused.
  - OOXML: `w:keepNext` keeps a paragraph with the following paragraph.

- **P-02 — Negative indentation dropped** — Severity: **High**
  - Symptom: hanging/outdented paragraphs (`w:ind` negative `left`/`start`, negative `firstLine`) lose the negative component.
  - Code: `DocxProperties.kt:104-113` uses `takeIf { it > 0 }`; `IndentationResolver.kt:23-28` coerces all indents `>= 0`.
  - OOXML: `w:ind` values are signed twips; negative values create outdents/hanging first lines.

- **P-03 — Tab stops parsed but not applied** — Severity: **Medium**
  - Symptom: custom `w:tabs` positions/alignment/leaders and `w:defaultTabStop` do not affect layout.
  - Code: `DocxProperties.kt:156-165` parses `w:tabs`; `DocxSettingsMapper.kt` parses `defaultTabStop`; no consumer exists under `domain/pagination` (`grep` finds no `tabStop`/`tabs` usage); `LegacySpanProjector.kt:77` emits `"\t"`.
  - OOXML: `w:tab` advances to the next `w:tab` stop with `w:val` alignment and `w:leader`.

- **P-04 — Paragraph borders/shading not painted** — Severity: **Medium**
  - Symptom: `w:pBdr` and paragraph `w:shd` are parsed but absent from print output.
  - Code: `DocxProperties.kt:131-138` parses them; `core/rendering` has table border painting but no paragraph-border consumer.
  - OOXML: `w:pBdr` draws paragraph borders; `w:shd` in `w:pPr` shades the paragraph.

- **P-05 — Hyphenation/snap-to-grid ignored** — Severity: **Medium**
  - Symptom: `w:autoHyphenate`, `w:hyphenationZone`, `w:snapToGrid` are not modelled for DOCX; docGrid spacing is applied without paragraph opt-out.
  - Code: `DocxProperties.kt:96-143` does not parse these `w:pPr` children; `DocxSectionProperties.kt:63-69` parses `w:docGrid`; `SectionResolver.kt:58-59` always emits grid pitch/char space.
  - OOXML: paragraph `w:snapToGrid` controls whether document grid applies; hyphenation is controlled by `w:autoHyphenate`/`w:hyphenationZone` and settings.

- **P-06 — Paragraph/run bidi direction not applied in print layout** — Severity: **Medium**
  - Symptom: `w:bidi`/`w:rtl` are parsed but print `StaticLayout` alignment/direction does not consume them.
  - Code: `DocxProperties.kt:55,140-141` parses run `rtl` and paragraph `bidi`; `TextLayoutBuilder.kt:79-89` uses only `style.alignment`; `TextSpan.isRtl` is unused in `core/text`.
  - OOXML: `w:bidi` marks RTL paragraphs; `w:rtl` marks RTL runs.

- **P-07 — Spacing/line-rule edge cases need fixtures** — Severity: **Medium**
  - Symptom: `w:spacing@w:lineRule="exact"/"atLeast"`, `beforeAutospacing`, `afterAutospacing`, `contextualSpacing` may not match Word in all style-inheritance cases.
  - Code: `DocxProperties.kt:114-124,145-154` parses values; `SpacingResolver`/`TextLayoutBuilder` consume them, but exact/atLeast semantics and contextual spacing need fixture verification.
  - OOXML: `w:lineRule` distinguishes `auto`, `exact`, `atLeast`; autospacing/contextual spacing affect paragraph gaps.

#### Styles & lists

- **S-01 — Numbering level indentation parsed but unused** — Severity: **High**
  - Symptom: list indentation comes from a fixed 36 pt/level heuristic instead of `w:lvl/w:pPr/w:ind`.
  - Code: `DocxNumberingResolver.kt:205-232` stores `indentPoints`; no DOCX consumer uses it; `IndentationResolver.kt:21-27` adds `level * 36f`.
  - OOXML: `w:lvl/w:pPr/w:ind` defines per-level left/right/firstLine/hanging indents.

- **S-02 — Numbering level run properties mostly ignored** — Severity: **Medium**
  - Symptom: list label formatting only keeps `bulletFont` and `bulletSizePoints`; colour/bold/italic/etc. from `w:lvl/w:rPr` are lost.
  - Code: `DocxNumberingResolver.kt:211-214,226-237`; label materialization `domain/pagination/ParagraphRenderSpans.kt:7-16` uses only `bulletFont`/`bulletSizePoints`.
  - OOXML: `w:lvl/w:rPr` styles the numbering label.

- **S-03 — Style-linked numbering `ilvl` ignored** — Severity: **Medium**
  - Symptom: a paragraph style with `w:numPr/w:numId` + `w:ilvl` always resolves level 0 unless the paragraph has direct `w:numPr`.
  - Code: `DocxStyleResolver.kt:178` stores only `numId`; `DocxParagraphListMarkerParser.kt:32-36` defaults `ilvl` to 0.
  - OOXML: style `w:numPr` can carry `w:ilvl`.

- **S-04 — Latent styles, linked styles, UI priority mostly ignored** — Severity: **Medium**
  - Symptom: `w:latentStyles`, `w:link`, `w:uiPriority`, `w:qFormat` have little or no effect on default/style resolution.
  - Code: `DocxStyleResolver.kt:166-180` reads id/type/name/basedOn/next/default/pPr/rPr/numId/tblStyle only; `DocxProperties.kt` does not populate `uiPriority`/`qFormat`.
  - OOXML: latent styles define built-in defaults; linked styles tie paragraph/character styles; UI priority affects style picker only.

- **S-05 — List continuation across `numId`s needs fixture verification** — Severity: **Medium**
  - Symptom: `continueFromListId` is inferred from the previous `w:num` sharing `w:abstractNumId`; rendered print labels are computed during parse by `ListNumberingState` keyed on `numId`, but editor renumbering may treat shared-abstract lists as continuations.
  - Code: `ListNumberingState.kt:8-14,24-32`; `DocxParagraphListMarkerParser.kt:77`; `DocxNumberingResolver.kt:48-58`.
  - OOXML: each `w:num` is a numbering instance; verify whether Word continues or restarts when two `numId`s share an `abstractNumId` without `lvlOverride`.

#### Tables

- **T-01 — `w:hMerge` missing `w:val` defaults to restart instead of continue** — Severity: **High**
  - Symptom: `<w:hMerge/>` (no `w:val`) starts a new horizontal merge instead of continuing the previous cell.
  - Code: `DocxTableMapper.kt:147-150` uses `?: "restart"` when `w:val` is absent.
  - OOXML: `w:hMerge` default `w:val` is `continue`.

- **T-02 — `w:tblW`/`w:tcW` type ignored** — Severity: **High**
  - Symptom: percentage (`pct`), automatic (`auto`) and `nil` widths are treated as twips or dropped.
  - Code: `DocxTableMapper.kt:44,163-164` reads only `w:w` via `Units.twipsToPoints`.
  - OOXML: `w:tblW`/`w:tcW` have `w:type` (`auto`, `dxa`, `nil`, `pct`) that changes the meaning of `w:w`.

- **T-03 — Auto/fixed table layout not honoured; auto tables stretch full width** — Severity: **High**
  - Symptom: tables without explicit width are sized to the full printable width; `w:tblLayout type="autofit"` does not size to content.
  - Code: `TableLayoutBuilder.kt:23-31` defaults `targetWidth` to `effectiveWidth`; `TableColumnWidthCalculator.kt:16-28` scales `tblGrid` to that target or falls back to text-length heuristics.
  - OOXML: `w:tblW type="auto"`/`w:tblLayout type="autofit"` size to content; `fixed` honours grid widths.

- **T-04 — Row height rule `w:hRule` ignored** — Severity: **Medium**
  - Symptom: `w:trHeight w:hRule="exact"` behaves like a minimum because row heights are grown to fit content.
  - Code: `DocxTableMapper.kt:86` reads only `w:val`; `TableLayoutBuilder.kt:37-49` takes `max(rowHeight, contentHeight)`.
  - OOXML: `w:hRule` distinguishes `auto`, `atLeast`, `exact`.

- **T-05 — Only the first `w:tblHeader` row repeats** — Severity: **Medium**
  - Symptom: multi-row table headers repeat only row 1 on continuation pages.
  - Code: `LegacyTableProjector.kt:68` sets `hasHeader = rows.firstOrNull()?.isHeader`; `ElementSplitter.kt:81-91` repeats one header row.
  - OOXML: any leading run of `w:tr` with `w:tblHeader` repeats.

- **T-06 — `w:cantSplit` not represented** — Severity: **Medium**
  - Symptom: row-level no-split is implicit because tables split only at row boundaries, but there is no authored flag for oversized-row policy or validation.
  - Code: `DocxTableMapper.kt:82-94` does not parse `w:cantSplit`; `ElementSplitter.splitTable` splits by row fit only.
  - OOXML: `w:cantSplit` prevents a row from breaking across pages.

- **T-07 — Nested tables and cell drawings dropped** — Severity: **High**
  - Symptom: a table inside a cell becomes plain text; images/shapes/drawings inside cells are lost.
  - Code: `LegacyTableProjector.kt:83-128` flattens cell blocks to spans/plain text and ignores `LegacySpanResult.drawings` for nested tables/cells.
  - OOXML: `w:tc` can contain block-level content including nested `w:tbl` and `w:drawing`.

- **T-08 — Border `w:space` unit ambiguous** — Severity: **Low**
  - Symptom: `w:space` on borders is converted as twips; ECMA-376 border space is commonly treated as points in reference implementations. The value is also not consumed by the print border painter.
  - Code: `DocxBorderProperties.kt:33-38,73-78`; no `.space` consumer in `core/rendering`.
  - OOXML: verify `CT_Border/@w:space` units against ECMA-376 and align parser/renderer/export.

#### Sections, headers/footers, fields, notes

- **H-01 — `w:sectPr w:type="nextColumn"` becomes `NEXT_PAGE`** — Severity: **High**
  - Symptom: column-aware section breaks force a page break.
  - Code: `DocxSectionProperties.kt:31` stores raw type; `PageStyle.kt:14-19` `SectionBreakType.fromString` has no `nextColumn`; `PrintPaginator.kt:101-129` only handles continuous/even/odd/next-page.
  - OOXML: `w:type` includes `nextColumn` for column breaks.

- **H-02 — Even/odd section-break parity inverted** — Severity: **High**
  - Symptom: `evenPage`/`oddPage` section breaks can start on the wrong parity page.
  - Code: `SectionFlowPolicy.kt:27-37` compares `currentPageIndex % 2` (0-based) to the desired parity; `FlowNavigator.kt:44-53` increments `currentPageIndex`/`nextDisplayNumber` together, so display parity is `index + 1` unless `pgNumType@start` intervenes.
  - OOXML: `evenPage`/`oddPage` must start on an even/odd *displayed* page number.

- **H-03 — Continuous section break marked as section start on current page** — Severity: **High**
  - Symptom: first-page header/footer and `NEW_SECTION` line-number restart can trigger mid-page.
  - Code: `PrintPaginator.kt:101-106,131-134` sets `sectionStartPages += currentPageIndex` for every transition including `CONTINUOUS`; `PageFinalizer.kt:73-78` and `HeaderFooterPageBinder.kt:44-47` consume `sectionStartPages`.
  - OOXML: `continuous` changes section properties without starting a new page.

- **H-04 — Header/footer linked-to-previous inheritance missing** — Severity: **High**
  - Symptom: a section without `headerReference`/`footerReference` loses headers/footers instead of inheriting the previous section.
  - Code: `DocxHeaderFooterMapper.kt:52-56,68-101` creates stories only for explicit references; `LegacyBlockProjector.kt:263-276` never sets `linkedToPrevious`; `PrintHeaderFooterSelection.kt:26-30` has dead support for `linkedToPrevious` stories.
  - OOXML: absence of a reference means “link to previous”.

- **H-05 — Header/footer reservation is global and fixed-size** — Severity: **High**
  - Symptom: one tall header/footer story reserves space on every page/section; measurement uses plain text at 10 pt.
  - Code: `HeaderFooterPageBinder.kt:18-37` takes `maxOf` over all headers/footers; `PrintPaginator.kt:57-60,94-96` reserves with the same full lists for every section.
  - OOXML: each section/variant has its own stories and geometry.

- **H-06 — Header/footer stories flattened with default paragraph style** — Severity: **High**
  - Symptom: header/footer alignment, spacing, indents, tables and images are lost; fields refresh also rebuilds with `ParagraphStyle()`.
  - Code: `LegacyBlockProjector.kt:258-277` uses `tables.cellSpans` and `ParagraphStyle()`; `HeaderFooterPageBinder.kt:90-99` and `PrintFieldLayoutRefresher.kt:83-88` build layouts with default `ParagraphStyle()`.
  - OOXML: header/footer parts are full `w:hdr`/`w:ftr` stories with paragraphs/tables/drawings/fields.

- **H-07 — `w:pgNumType@w:fmt` and related section metadata dropped** — Severity: **Medium**
  - Symptom: page-number formats (`decimal`, `lowerRoman`, etc.), page-number placement, header/footer spacing/borders and note placement do not reach print.
  - Code: `DocxSectionProperties.kt:74` reads only `start`; `LegacySectionProjector.kt:18-52` does not map `pageNumberFormat`, `pageNumberPlacement`, `headerSpacing`, `footerSpacing`, `headerBorder`, `footerBorder`, `notePlacement`, or `backgroundImageResourceId`.
  - OOXML: `w:pgNumType@w:fmt` controls numeral format; `w:pgNumType` can also carry placement in Word extensions.

- **H-08 — Section enumeration can diverge for nested `w:sectPr`** — Severity: **Medium**
  - Symptom: `sectPr` inside SDTs/tables may be counted by `DocxBlockMapper` but not by `DocxHeaderFooterMapper.collectSections`, misaligning section indices/header scoping.
  - Code: `DocxHeaderFooterMapper.kt:31-39` scans only direct `body.w("p")`; `DocxBlockMapper.kt:87-99` counts every parsed paragraph `sectPr`.
  - OOXML: `w:sectPr` may appear in `w:pPr` wherever paragraphs are legal.

- **F-01 — Footnote/endnote bodies never printed** — Severity: **High**
  - Symptom: `w:footnoteReference`/`w:endnoteReference` render as superscript numbers but the note text never appears.
  - Code: `LegacySpanProjector.kt:132-144` emits note-reference spans; `PrintContentFilter.kt:18-26` drops `DocumentElement.Note`; `ElementLayoutFactory.kt:55-58` could lay out notes but nothing reaches it.
  - OOXML: footnotes/endnotes are separate parts referenced from the body and placed by section rules.

- **F-02 — Bookmark/field metadata collected then unused in flat projection** — Severity: **Medium**
  - Symptom: `LegacySpanResult.bookmarks`/`fields` are produced but no projector consumes them; flat model loses bookmark boundaries (rich model retains them for export).
  - Code: `LegacySpanProjector.kt:18-20,81-100,203`; `LegacyParagraphProjector.kt:81-112` uses only spans/hyperlink/drawings.
  - OOXML: `w:bookmarkStart/End` and field metadata are document structure, not just text.

- **F-03 — Comments parsed but not printed** — Severity: **Low**
  - Symptom: comment references/ranges do not produce printed comment text.
  - Code: `LegacySpanProjector.kt:146` ignores comment boundaries/references; `PrintContentFilter.kt:21-23` drops comments.
  - OOXML: comments are normally not printed unless markup/ balloons are enabled; keep as fidelity gap for review mode.

#### Drawings, media & units

- **D-01 — Inline drawings projected as block elements after the paragraph** — Severity: **High**
  - Symptom: `wp:inline` images/shapes are removed from the text line and emitted as separate block elements after the paragraph.
  - Code: `LegacySpanProjector.kt:168-195` appends drawings to `drawingsOut`; `LegacyParagraphProjector.kt:19-20,36` emits `paragraph + drawings`.
  - OOXML: `wp:inline` participates in the text line; only `wp:anchor` floats.

- **D-02 — Floating image wrap/position/z-order parsed but unused** — Severity: **High**
  - Symptom: `wp:anchor` position offsets, wrap mode/distances, `relativeHeight`, behind/in-front text are not honoured; images still consume flow height.
  - Code: `DocxDrawingFrameParser.kt:16-45,104-118` parses frame fields; `ImageFrameLayoutPolicy.kt:5-14` explicitly does not use wrap to shrink reserved height; no `wrapKind`/`wrapStyle`/`positionXPoints` consumer under `domain/pagination`.
  - OOXML: `wp:anchor` + `wp:wrap*`/`wp:position*`/`wp:extent` define floating layout.

- **D-03 — VML images lose authored frame geometry** — Severity: **High**
  - Symptom: `w:pict`/`v:imagedata` images render without `frameStyle` width/height/position.
  - Code: `DocxVmlMapper.kt:49-54` creates `InlineNode.Drawing` without `frameStyle`; `DocxDrawingFrameParser.vmlFrameStyle` exists but is only used for VML shapes/textboxes.
  - OOXML: VML `v:shape/@style` carries `width`/`height`/position for legacy pictures.

- **D-04 — `mc:AlternateContent` and SVG fallback not handled** — Severity: **Medium**
  - Symptom: content wrapped in `mc:AlternateContent`/`mc:Choice`/`mc:Fallback` may be skipped; `asvg:svgBlip` is not read.
  - Code: `Namespaces.kt:20` defines `Ns.MC` but no mapper matches it; `DocxDrawingMapper.kt:38-59` only reads `a:blip` `r:embed`/`r:link`.
  - OOXML: markup-compatibility wrappers and `a:extLst` SVG fallbacks are common in modern DOCX.

- **D-05 — Missing/corrupt media handling is placeholder-only** — Severity: **Low**
  - Symptom: undecodable images draw a placeholder box; external `r:link` images depend on materialization.
  - Code: `PrintImageRenderer.kt:104-124`; `ResourceCollector`/`materializeResources` path.
  - OOXML: `a:blip@r:link` may reference external targets; corrupt parts should degrade gracefully.

- **D-06 — Border `w:space` and VML length edge cases** — Severity: **Low**
  - Symptom: border spacing units and some VML style length units may be misinterpreted.
  - Code: `DocxBorderProperties.kt:37,77`; `DocxDrawingFrameParser.kt:123-126` uses `Units.parseOdfLength` for VML `width`/`height`.
  - OOXML: verify unit domains per attribute; VML often uses `pt`/`in`/`%`.

#### Error handling & performance

- **E-01 — Rich parser failure silently downgrades to legacy parser** — Severity: **High**
  - Symptom: a malformed-but-legacy-parseable DOCX opens with much weaker fidelity and no user-visible warning.
  - Code: `DocumentRepositoryFlowOps.kt:162-175` discards the rich `ParseResult`/diagnostics on failure and calls `createLegacyParser`.
  - OOXML: graceful degradation is good, but fidelity loss should be surfaced.

- **E-02 — Parse exceptions are converted to `Result` failure without structured diagnostics on fallback** — Severity: **Medium**
  - Symptom: `runCatching` in `DocxDocumentParser.parseWithReport` and `parseStream` can hide the original exception context.
  - Code: `DocxDocumentParser.kt:59-62`; `DocumentRepositoryFlowOps.kt:164-166`.
  - OOXML: diagnostic codes/`ParseErrorContext` exist and should be preserved.

- **E-03 — Full-document memory profile is mobile-risky** — Severity: **Medium**
  - Symptom: all ZIP entries are held as bytes, all `DocumentElement`s and all `PageModel`s are materialized for print.
  - Code: `OpcPackage.parse(entries: Map<String, ByteArray>)`; `LegacyElementAdapter().adapt(parsed)`; `PrintPaginator.paginate` returns `List<PageModel>`.
  - OOXML: real documents can be large; Android needs bounded decode/layout where possible.

### 4. Verification & testing playbook

Goal: prove OOXML fidelity without relying on manual “looks right” checks.

1. **Fixture corpus**
   - Build minimal `.docx` packages by hand or with `python-docx` plus raw XML injection for constructs python-docx cannot express (`hMerge` default, `pct`/`auto` table widths, `nextColumn`, `evenPage`/`oddPage`, `titlePg`, `fldChar` edge cases, `mc:AlternateContent`, VML `w:pict`, `w:sym`, complex fields, nested tables, header/footer inheritance).
   - Keep a manifest mapping each fixture to the OOXML elements/attributes it exercises and the expected behaviour.

2. **Reference rendering**
   - Render the same fixtures in LibreOffice Writer and/or Word; capture page PNGs/PDFs.
   - For automated checks prefer structural assertions over pixel diffs: parse `PageModel`/`PositionedElement` bounds, `StaticLayout` line counts, table `TableRenderLayout` widths/heights, header/footer selection, section page indices.

3. **Unit/JVM tests**
   - Add pure-Kotlin tests for `SectionFlowPolicy.pagesToSkip`, `DocxTableMapper` merge/width parsing, `DocxInlineContainerParser` field state machine, `LegacySpanProjector`/`LegacyParagraphProjector` break handling, `TableColumnWidthCalculator`/`TableLayoutBuilder`, `HeaderFooterVariantResolver`/`PrintHeaderFooterSelection`.
   - Use the existing test layout under `app/src/test` and Android-free model classes wherever possible.

4. **Instrumented/render tests**
   - For canvas output, add `androidTest` screenshots or `Robolectric`/instrumented tests around `CanvasPageView`/`PrintElementRenderer` for: list labels, paragraph borders, table borders/shading, image crop/flip, header/footer bands.
   - Verify `StaticLayout` output for mixed runs, underline/strike kinds, small caps, letter spacing, hidden text, RTL runs.

5. **Regression harness**
   - For every bug fixed, add a fixture + assertion before the fix, then keep it.
   - Track coverage by OOXML area in this file; do not mark an item fixed until a fixture demonstrates the expected layout/model output.

6. **Commands**
   - Compile: `./gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin`
   - Unit tests: `./gradlew :app:testDebugUnitTest`
   - Instrumented tests require a connected device/emulator (`app/src/androidTest`).

### 5. Prioritized action plan

**Phase 0 — Stop silent fidelity loss (quick, high value)**
- Surface rich-parser fallback/diagnostics in `DocumentRepositoryFlowOps.parseStream` (E-01/E-02).
- Fix `w:hMerge` default (`T-01`) and `w:sym` hex decoding (`R-01`).
- Stop printing `w:del`/`w:moveFrom` as normal text or mark them explicitly (`R-03`).

**Phase 1 — Pagination/section correctness**
- Implement `w:keepNext` enforcement in `ElementFlowPlacer` (P-01).
- Fix even/odd section-break parity using display page number, not raw index (H-02).
- Handle `nextColumn` and stop marking continuous breaks as section starts (H-01/H-03).
- Implement header/footer linked-to-previous inheritance and per-section reservation (H-04/H-05).

**Phase 2 — Tables**
- Model `tblW`/`tcW` types and `tblLayout` fixed/autofit; stop stretching auto tables (T-02/T-03).
- Honour `hRule`, multi-row `tblHeader`, and nested-table/cell-drawing projection (T-04/T-05/T-07).
- Apply numbering level indentation instead of fixed 36 pt (S-01).

**Phase 3 — Drawings & header/footer stories**
- Preserve inline-vs-anchored drawing semantics; implement wrap/position/z-order or explicitly degrade with diagnostics (D-01/D-02).
- Give VML images `frameStyle`; handle `mc:AlternateContent`/SVG fallback (D-03/D-04).
- Render header/footer stories as structured blocks with real paragraph styles; reserve per-section heights (H-06).

**Phase 4 — Text/run completeness**
- Complex-script props, strike/underline kinds, `w:position`, effects, ruby, negative indents, tab stops, paragraph borders/shading, bidi direction, hyphenation (R-04..R-09, P-02..P-06).
- Footnote/endnote layout or explicit unsupported state (F-01).

**Phase 5 — Hardening**
- Add the fixture corpus + assertions above; profile memory for large DOCX; audit strict-OOXML and malformed-package edge cases.

---

## Feature sections

- [Document lifecycle, files and app shell (WF-A/B)](features/lifecycle-and-shell.md)
- [Text editing, formatting and lists (WF-C..F)](features/editing-and-formatting.md)
- [Styles, tables, objects and page layout (WF-G..J)](features/structure-and-objects.md)
- [Headers/footers, references, review, search and insert (WF-K..O)](features/references-and-review.md)
- [Equations, mail merge, security, export, platform and quality (WF-P..U)](features/output-and-platform.md)
- [MVP feature checklist](features/mvp-checklist.md)
- [WF-I detailed implementation plan (WF-I10–WF-I23)](features/wf-i-detail.md)
