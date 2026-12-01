# Render Progress — Content rendering, print output and verification

[Back to render progress](../../render_progress.md)

### Fidelity coverage feeding rendering (WF-U9/U10/U13)

The new DOCX/ODT round-trip matrices assert that text, run/paragraph style
signatures, structural markers and package parts survive `write → parse →
write`; this protects the `ParseResult.content` → `PrintPaginator` inputs from
silent regressions. The shared corpus runner also emits
`app/build/conformance-report.txt` with per-file results. Page-count/pagination
parity is still a later phase (WF-U11 golden pagination); layout differences are
represented by `LossKind.LAYOUT_LOSS` in `RoundTripDiff` but are not yet
measured by these tests.

## E. Lists

| Element / feature | Status | Notes |
|---|---|---|
| List label (bullet/number) in **mobile** view | ✅ | `DocumentTextStyleMapper` prepends `listLabel` |
| List label in **print/WYSIWYG** view | ❌ | `TextMeasurer.buildParagraphLayout` builds only from `spans` — bullets/numbers are **invisible in print preview** (measurement matches, but nothing is drawn). The edit overlay does prepend it, so preview and edit disagree |
| Marker text (bullet glyph, "1.") supplied by parser | ✅ | numbering resolver (see parser_progress F) |
| Sequential numbering per item (1, 2, 3…) | ❌ | Parser numbering state is implemented; print rendering still needs to draw the resolved markers. |
| Nested list structure/hierarchy | 🟡 | Nested list blocks are parsed; legacy/render projection still flattens their hierarchy. |

## F. Tables

| Element / feature | Status | Notes |
|---|---|---|
| Grid lines, outer border | 🟡 | Only document-authored borders paint now (`insideH`/`insideV`, `tblBorders`, cell borders); no theme grid fallback |
| Table split across pages with header repeat | ✅ | See B |
| Header-row bold | ❌ | Removed: header rows no longer receive synthetic bold/type styling |
| Column widths from document grid (`w:tblGrid`) | ✅ | `gridColumnWidthsPt` feeds both mobile `TableColumnSizer` preferred widths and print layout |
| Cell merge rendering (`gridSpan`, `vMerge`, `hMerge`) | ✅ | `TablePresentationResolver` normalizes the dense grid; mobile `DocumentTable` and print both honour spans/covered cells |
| Document border styles/colors/shading | ✅ | `TablePresentationResolver` resolves cell > `tblStylePr` region > table precedence incl. explicit `nil`; shared by mobile and print |
| Row heights from document (`w:trHeight`) | 🟡 | Honoured as minimums in print layout; mobile sizes rows to content |
| Cell margins/padding from document | ✅ | Resolved per-side (`tcMar`/`tblCellMar`/ODF `fo:padding*`) and applied on mobile and print |
| Per-cell run formatting (fonts, sizes, colors in cells) | ✅ | Rich `TextSpan`s render via `AnnotatedStringMappers` on mobile and `StaticLayout` on print |
| Cell horizontal/vertical alignment from document | ✅ | `w:vAlign`/paragraph alignment resolved into the presentation model |
| Table width/alignment from document (`tblW`, `jc`) | 🟡 | Width captured in the presentation; both renderers still fill the available area |
| Nested tables | ❌ | Flattened to text by `plainText()` |
| Table caption/description rendering | ❌ | Stored in metadata only |

## G. Images, drawings & shapes

| Element / feature | Status | Notes |
|---|---|---|
| Embedded images decoded and drawn at intrinsic size | ✅ | Resources materialized to cache files; `BitmapFactory` draw |
| Never upscale / never distort / height cap | ✅ | `ImageScaleCalculator`, tested (9 cases) |
| Intrinsic size (px → pt at 0.75) for layout | ✅ | `BitmapImageDimensionsProvider` (bounds-only decode) |
| Alt text + caption under image | ✅ | Caption laid out + drawn; shared `ImageLayoutConfig` |
| Missing-image placeholder box | ✅ | Crossed rectangle, never silent |
| Horizontal placement of image | 🟡 | Always centered in the body column; Word places inline images at the current text position |
| Floating/anchored images with text wrap | ❌ | Parser supplies position/wrap/z-order; renderer still treats images as flow items and does not honor those values. |
| Image rotation | ❌ | Parsed into `FrameStyle.rotationDegrees`, renderer ignores it |
| Drawing/shape extent (size of non-image drawings) | 🟡 | `measureDrawing` reads `widthEmu/heightEmu`, but `LegacyElementAdapter` never fills them → default 200pt box + text placeholder |
| Text boxes (`w:txbxContent`, `draw:text-box`) | ❌ | Parser preserves nested box blocks and geometry; legacy/render projection still flattens them into flow text. |
| Charts / SmartArt / OLE objects | ❌ | Parser preserves opaque XML plus descriptive metadata; rendering remains placeholder-only. |
| VML legacy pictures | 🟡 | Parsed as images (parser ✅); rendering works only after resource materialization |

## H. Headers & footers

| Element / feature | Status | Notes |
|---|---|---|
| Header/footer stories attached to every page | ✅ | `PrintPaginator.attachHeaderFooter` |
| Body area reserved so content never overlaps | ✅ | Header/footer height subtracted from `bodyHeight` |
| Variant selection: default / first-page / even-odd | ✅ | `resolveHeaderForPage` (first page of section, `pageIndex % 2`) |
| Header/footer separator line drawn | ✅ | Thin rule under header / above footer |
| Header/footer distance from page edge | ❌ | Reservation measured from text, header anchored at `marginTop` (see A) |
| Rich header/footer content (tables, images, styled runs) | ❌ | `LegacyElementAdapter` flattens stories to plain text; rendered at hardcoded 10pt |
| Section-scoped header/footer assignment | 🟡 | Deduped globally; first/even variants resolved document-wide, not per section reference |
| Field evaluation in headers/footers (PAGE, NUMPAGES, STYLEREF) | ❌ | Pure `FieldEvaluator` exists; rendering has not yet supplied page/section context or invoked it. |
| Footer page-number rendering ("Page 3 of 10") | ❌ | Not present anywhere |

## I. Non-content elements in the flow

| Element / feature | Status | Notes |
|---|---|---|
| Header/footer elements excluded from body flow | ✅ | Filtered before pagination |
| Metadata / comments / notes / bookmarks / fields excluded from print flow | ❌ | `LegacyElementAdapter` puts a Metadata line, comment lines and note lines **before the document body**; `PrintPaginator` lays them out as ~10pt text — page 1 of every WYSIWYG preview starts with "DOCX Metadata: …" and "comment by …" rows that are not in the real document |
| Notes rendered in a footnote area at page bottom | ❌ | Rendered as in-flow text lines (positioned at document top today) |
| Comments shown as annotations (margin/balloon), not body text | ❌ | Same |
| Unsupported/opaque constructs shown as labeled placeholder | ✅ | `EmbeddedObject` → "Unsupported: …" surface in mobile; text stub in print |

## L. Infrastructure

| Element / feature | Status | Notes |
|---|---|---|
| Strict point/pixel/inch conversion standards | ✅ | `UnitConverter` (1in = 72pt; density-aware), tested round-trip |
| Measured-height cache per element | ✅ | `LayoutRegistry` |
| Typeface cache | ✅ | `AndroidTypefaceMapper` |
| Single source of truth for line-height math | ✅ | `TextFlowResolver` shared by Compose mapper and Canvas measurer, tested |
| Shared image scaling rules (widget ↔ paginator) | ✅ | `ImageScaleCalculator` |
| Pagination off the main thread | ✅ | `produceState` + `Dispatchers.Default` |
| Bundled/mapped document fonts (typeface files) | ❌ | Required for cross-device metric parity with Word/LibreOffice |
| Eager full-document pagination (memory/time for 500+ pages) | 🟡 | Whole document paginates before first frame; no streaming/incremental wiring (see B) |

## M. Tests & verification

| Element / feature | Status | Notes |
|---|---|---|
| Unit tests: page dimensions, section, spacing, indentation | ✅ | `PageDimensionsTest`, `SectionResolverTest`, `SpacingResolverTest`, `IndentationResolverTest` |
| Unit tests: flow rules, image scaling, line-height, fonts, justification | ✅ | `FlowControllerTest`, `ImageScaleCalculatorTest`, `TextFlowResolverTest`, `FontFamilyResolverTest`, `TextLayoutDecisionsTest`, `DocumentTextColorResolverTest`, `DocumentTextStyleMapperTest` |
| Table UI tests | ✅ | `TableUiMapperTest`, `TableColumnSizerTest` |
| **End-to-end pagination test (paginate a document, assert N pages + positions)** | ❌ | No `PrintPaginatorTest` exists |
| Page-count regression fixtures (DOCX/ODT golden files) | ❌ | — |
| Visual/golden screenshot comparison per page | ❌ | — |
| Calibration against Word/LibreOffice export (same doc, same page breaks) | ❌ | The defining WYSIWYG acceptance test |

## What remains (aggregated) — tables, images and verification

**R13 — R18: tables & images:**

13. **R13** Column widths from `tblGrid`/ODF column styles into the legacy
    model (F).
14. **R14** Cell merges (`gridSpan`/`vMerge`/`hMerge`) rendered as merged
    regions (F).
15. **R15** Document table styling: border colors/styles, shading, cell
    margins, row heights, per-cell run formats, cell alignment (F).
16. **R16** Image placement: inline-at-position vs centered, rotation, wrap
    around floating images (G).
17. **R17** Drawing extent (`widthEmu/heightEmu`) carried through
    `LegacyElementAdapter` → real shape sizes (G).
18. **R18** Text boxes rendered as positioned boxes (depends on parser F7/F8)
    (G).

**R25 — R28: verification:**

25. **R25** `PrintPaginatorTest` end-to-end (assert page count + element
    positions for fixture documents) (M).
26. **R26** Golden page fixtures for DOCX + ODT (M).
27. **R27** Calibration pass against Word/LibreOffice exports — same document,
    same page breaks (M).
28. **R28** Wire `IncrementalPaginator`/`PaginationEngineFactory` for large
    documents (B, L).

---

## Recommended order of precedence — continued

### Wave 3 — Tables & images (dominant height consumers after text)

| # | Item | Why third |
|---|---|---|
| 12 | **R13** Grid column widths | Table heights/line wraps wrong without real columns |
| 13 | **R15** Document table styling + cell formats/alignment/margins | Core table fidelity |
| 14 | **R14** Cell merges | Structure, not just skin |
| 15 | **R16 + R17** Image placement, rotation, drawing extent | Second-biggest layout contributor |

### Wave 4 — Sections, headers/footers, page furniture

| # | Item | Why fourth |
|---|---|---|
| 16 | **R19** Multi-section geometry + landscape both formats | Completes Wave-1 item R1 |
| 17 | **R12** Rich header/footer content + edge distances | Visible on every page |
| 18 | **R20** Footer "Page x of y" + field evaluation | Needs correct section/page numbers first |
| 19 | **R18** Text boxes (after parser F7/F8) | Depends on parser work |

### Wave 6 — Prove it (never skip)

| # | Item |
|---|---|
| 24 | **R25** `PrintPaginatorTest` — assert page counts and positions for fixtures |
| 25 | **R26** Golden DOCX/ODT page fixtures |
| 26 | **R27** Calibration vs Word/LibreOffice export (same doc ⇒ same breaks) |
| 27 | **R28** Wire incremental pagination for large documents |

