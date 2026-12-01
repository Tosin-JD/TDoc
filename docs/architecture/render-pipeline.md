# Print rendering pipeline

This page explains how a parsed document becomes the pages you see in **Print**
view: where the page rectangle comes from, how content is measured and cut into
pages, how each page is painted, and how editing fits in. It is written for
someone opening the codebase for the first time; it deliberately avoids the
status-table style used in `docs/progress/render/`.

If you only remember one thing, remember this:

> **Parsing decides *what* is in the document. Pagination decides *where* it
> goes. Painting only draws what pagination already measured.**

Nothing in the render path re-flows text while painting, and nothing in the
render path mutates the document.

---

## 1. Two views, one document

TDoc can show the same document in two different layouts (`ViewMode` in
`domain/model/ViewMode.kt`):

| View | Composable | What it does |
|---|---|---|
| **Mobile** (`ViewMode.MOBILE`) | `ui/editor/layouts/MobileLayout` | Reflowing view. Blocks are Compose nodes sized to the device width. |
| **Print** (`ViewMode.PRINT`) | `ui/editor/layouts/print/PrintLayout` | Fixed-page WYSIWYG view. Pages are paginated once, then painted on a canvas. |

The rest of this guide is about **Print** view, because that is where the
pagination and measurement machinery lives. Both views share the same
typography policies (`DocumentTextStyleMapper`, `TextFlowResolver`,
`DocumentTextColorResolver`), so a font size means the same thing in both.

Print view is also the source for PDF/export: `PrintExport` paginates with the
same engine and paints with the same renderers.

---

## 2. The pipeline at a glance

```
 file bytes
    │  data/parser (DOCX/ODT/…)
    ▼
 ParsedDocument                     rich, format-faithful block tree
    │  LegacyElementAdapter          ← "the projection gap"
    ▼
 List<DocumentElement>              flat, render-facing model
    │  EditorViewModel.documentElements
    ▼
 LayoutCoordinator                  background coroutine, owns the page list
    │  LayoutEngine → PrintPaginator
    ▼
 List<PageModel>                    pages of positioned, pre-measured blocks
    │  PrintLayout (LazyColumn)
    ▼
 CanvasPageView                     one Canvas per sheet
    │  CanvasBlockPainter
    ▼
 pixels                             StaticLayout.draw / typed print painters
```

Each arrow is a stable boundary:

| Stage | Type | Lives in |
|---|---|---|
| Parse | `ParsedDocument` | `data/parser` |
| Project | `DocumentElement` | `data/parser/common/legacy` |
| Coordinate | `LayoutEngine.Snapshot` | `domain/pagination/LayoutEngine.kt` |
| Paginate | `PageModel`, `PositionedElement` | `domain/pagination` |
| Paint | `DrawScope` | `core/rendering`, `ui/editor/layouts/print` |
| Render contract | `PageRenderer<T>` | `domain/rendering/PageRenderer.kt` |

`PageRenderer<T>` exists so the domain can describe "draw this page onto some
target" without importing Android or Compose types. The Compose canvas is one
implementation; export/PDF is another.

---

## 3. Stage 1 — projecting the parsed document

The parser produces a **rich** model (`ParsedDocument`) that tries to preserve
everything the file said: runs, styles, sections, tables with merged cells,
notes, drawings, fields, theme colours, and so on.

The layout engine and painters, however, consume a **flat** model:
`List<DocumentElement>` (`domain/model/DocumentElement.kt`). There is a
deliberate bridge between the two:

```
ParsedDocument ──LegacyElementAdapter──▶ List<DocumentElement>
```

`LegacyElementAdapter` delegates to small projectors under
`data/parser/common/legacy/` (`LegacyParagraphProjector`,
`LegacySectionProjector`, `LegacyTableProjector`, …). This is the single most
important thing to understand when something "doesn't render":

> If a property is parsed but **not projected** by the adapter, the renderer
> cannot see it, and the page will look wrong even though the parser is
> correct.

This is why rendering work often starts in `data/parser/common/legacy/` rather
than in the canvas code. The rich model is the source of truth; the flat model
is the renderer's working set.

Two conventions live at this boundary:

- **List labels** are not baked into spans by the parser. They are prepended at
  measure/paint time by `Paragraph.renderSpans()` (see
  `domain/pagination/ParagraphRenderSpans.kt`), so a bullet is measured and
  drawn exactly like the text that follows it.
- **Non-content elements** (metadata, comments, notes, bookmarks, bare fields)
  are filtered out of the body stream by `PrintContentFilter` and by the
  adapter, so page 1 does not start with debug-looking rows.

The adapter also emits `DocumentElement.Section` markers in the body. They are
not drawn; they tell the paginator where page geometry and header/footer
variants change.

---

## 4. Stage 2 — who asks for a layout, and when

Pagination is owned by `LayoutCoordinator`
(`ui/editor/LayoutCoordinator.kt`), not by the composable. `PrintLayout` only
observes `viewModel.layoutPages` and reports what the user is looking at.

A layout pass is requested when:

- a document is opened or the layout engine is attached,
- the document is mutated (`EditorSession.onMutation`),
- the light/dark theme changes (colours feed into measured layouts),
- the caller forces it (`requestLayout(force = true)`).

Inside a pass:

1. The current element list is wrapped in a `DocumentData`.
2. Page dimensions are resolved from the document's first `Section`
   (`SectionResolver`); if there is none, `PageDimensions.Default` (A4) is used.
3. A **generation counter** is incremented and the previous job cancelled.
   When the coroutine resumes, a stale generation simply returns. This is why
   the coordinator does not need a debounce.
4. `LayoutEngine.update` / `updateAfterEdit` runs on `Dispatchers.Default` and
   returns a `Snapshot(pages, estimatedPageCount, isFinal)`.

`DefaultLayoutEngine` makes one optimisation decision:

- If `PaginationChangeDetector` says the edit was a same-size tail change, the
  document has a single leading section, and there is no line numbering or
  page-parity header variant, it delegates to `IncrementalPaginator`, which
  reuses the pages before the edit and re-paginates the suffix.
- Otherwise it runs `PrintPaginator` over the whole document.

Finally the coordinator publishes only a **window** of pages around the visible
range (`PageWindowPolicy`, default prefetch) to `layoutPages`. The full snapshot
stays available for export and field/index work. `PrintLayout` renders
fixed-size placeholders for pages outside the window so scroll geometry never
jumps while a page is being produced or evicted.

Thread rule: pagination is CPU- and text-heavy, so it never runs on the main
thread. Painting only consumes the finished `PageModel` snapshot.

---

## 5. Stage 3 — page geometry

A page is defined by `PageDimensions`
(`domain/model/layout/PageDimensions.kt`), always in **points**:

| Field | Meaning |
|---|---|
| `width`, `height` | Sheet size (A4 default: 595.27 × 841.89 pt) |
| `marginLeft/Top/Right/Bottom` | Text margins |
| `headerEdgePt`, `footerEdgePt` | Distance from the sheet edge to header/footer content |
| `headerHeight`, `footerHeight` | Space reserved by the measured header/footer stories |

Everything else is derived from those values:

```
printableWidth  = width − marginLeft − marginRight
bodyTop         = max(marginTop, headerEdgePt + headerHeight)
bodyBottom      = min(height − marginBottom, height − footerEdgePt − footerHeight)
bodyHeight      = bodyBottom − bodyTop
bodyRect        = the content rectangle (headers/footers live outside it)
headerRect      = between the sheet edge and marginTop
footerRect      = between marginBottom and the sheet edge
```

`SectionResolver` converts a parsed section from **twips** to points
(1 inch = 1440 twips = 72 pt), swaps width/height for landscape, adds the gutter
to the left margin, and carries through column count, page borders, line
numbering, document grid, vertical alignment and header/footer variant flags.

Mid-document sections are handled by `PrintPaginator` itself: it reads
`DocumentElement.Section` markers, asks `SectionFlowPolicy` what the break type
means (`CONTINUOUS`, `NEXT_PAGE`, `EVEN_PAGE`, `ODD_PAGE`), flushes or pads
pages accordingly, and replaces `currentDimensions` for everything after it.

---

## 6. Stage 4 — how content becomes pages

`PrintPaginator` is intentionally an orchestrator; each collaborator does one
job. The pass looks like this:

1. **Split the content streams.** `PrintContentFilter` separates header and
   footer stories from the body and drops non-content elements.
2. **Reserve header/footer bands.** `HeaderFooterPageBinder.reserve` measures
   the tallest header and footer stories and shrinks the body box before any
   body content is placed.
3. **Walk the body once.** For each element:
   - **Section marker:** apply geometry/break transition, continue after it.
   - **Page/column break:** advance the flow without placing anything.
   - **Ordinary block:** `ElementFlowPlacer` places it (details below).
4. **Flush the last page** and run **field refresh**
   (`PrintFieldLayoutRefresher`), which evaluates PAGE / NUMPAGES / SECTION /
   other fields per finished page and rebuilds only the affected layouts.

### Placing one block

`ElementFlowPlacer.place` is the heart of pagination:

```
height = measure(element)
space  = bodyHeight − (currentY − bodyTop)

if height <= space:
    place at currentY; currentY += height
else if element must not split, or it is oversized:
    start a new page (or advance the flow); place whole
else:
    split at the last line/row that fits; place part 1; carry part 2 forward
```

The invariants that make this predictable:

- **Measurement is done once per block per width**, and the same measured
  object is later painted. Measurement and drawing cannot disagree.
- **Split fragments remember where they came from.** A paragraph split across
  pages becomes two `PositionedElement`s sharing one `logicalElementId`, with
  `fragmentIndex`, `charStart`/`charEnd` and `isFragment = true`. That metadata
  is what lets an edit on page 3 write back into the right characters of the
  logical block.
- **Flow rules come from `FlowController`:**
  - widows/orphans (`adjustSplitPointForRules`),
  - atomic elements (`shouldNotSplit`: images, framed objects, page breaks, and
    paragraphs with keep-lines-together),
  - oversized blocks moved to their own page (>90 % of the body),
  - explicit page breaks and `pageBreakBefore`.
- **Tables split by row**, and continuation pages repeat the header row.
  `ElementSplitter` also splits the table's presentation model so borders and
  merges stay correct across the break.

### What a finished page contains

`PageFinalizer` turns the accumulated elements into a `PageModel`:

- applies vertical alignment (`center` / `both`) to the body,
- attaches line numbers (`LineNumberMark`) when the section enables them,
- selects and attaches the winning header and footer stories
  (`PrintHeaderFooterSelection`: default, first-page and even/odd variants),
- records `displayPageNumber`, which is not always `index + 1` because a
  section can restart or continue numbering.

A `PageModel` therefore holds everything a painter needs and nothing it has to
compute: dimensions, body elements, header elements, footer elements, line
numbers and the authored page number.

### Measurement details worth knowing

`ElementMeasurer` is the height oracle. `LayoutRegistry` caches heights per
element id and content, so unchanged blocks are not re-measured on every edit.
Heights are composed in points:

- paragraph = space-before + measured text + space-after (with document-grid
  pitch snapping when a grid is defined),
- heading = measured plain text at `PrintHeadingFont` size,
- table = `TableLayoutBuilder` total height,
- image = scaled display height + optional caption,
- framed object = authored frame box, grown if its label needs more room.

---

## 7. Stage 5 — text measurement, and why measure == draw

Text is measured with Android's `StaticLayout`, wrapped by `TextMeasurer`
(`domain/pagination/TextMeasurer.kt`) and `TextLayoutBuilder`:

```
List<TextSpan> + ParagraphStyle + widthPt
    → TextLayoutBuilder (fonts, spacing, alignment, indents, justification)
    → StaticLayout
    → height in points (for pagination) AND the layout object itself (for paint)
```

The crucial detail: the `StaticLayout` built for measurement is **retained** on
the positioned element as `LayoutResult.TextLayout`. `CanvasBlockPainter`
paints that exact object. So:

- page count and pixel positions cannot drift apart,
- typing does not rebuild Compose text nodes,
- a change to measurement rules automatically changes what is drawn.

Units:

- **Points (pt)** everywhere in the domain and in `PageModel` geometry.
- **Pixels (px)** only at the Android boundary, via `UnitConverter`.
- **Twips** only in parsed DOCX section/style values (`SectionResolver`).
- **EMU** only in drawing metadata (914400 EMU = 1 inch).

`UnitConverter` also rounds conversions to avoid sub-pixel jitter between
measurement and paint.

---

## 8. Stage 6 — painting a page

`PrintLayout` owns the scroll container. It renders a `LazyColumn` of page
slots, applies pinch/double-tap zoom, and reports the visible range and current
page back to the ViewModel. Pages outside the retained window get a
fixed-aspect placeholder.

`CanvasPageView` draws one sheet:

1. A `Surface` with the page aspect ratio, shadow and optional authored border.
2. One `Canvas`, scaled to fit the available width (times the authored print
   scale).
3. In order:
   - header elements,
   - body elements, **clipped to `bodyRect`** so content can never spill into
     the margins,
   - footer elements,
   - selection highlight rectangles and the caret,
   - object handles, line numbers and page borders when enabled.
4. A "Page *n* of *N*" label under the sheet.
5. In edit mode, **one** active element is replaced by a real text field
   (`PageActiveEditorHost` → `ThumbTextField`). Everything else stays canvas.

`CanvasBlockPainter` has a fast path: for `Paragraph` and `SectionHeader` it
draws the retained `StaticLayout` directly. Everything else (images, tables,
equations, shapes, charts, …) is delegated to `PrintElementRenderer` and its
typed painters under `core/rendering/print/`. That keeps authored borders,
shading, media and table structure faithful without a second layout system.
`PrintElementRenderer` is also what export/PDF uses, so screen and export share
their object drawing.

Edit flow, in one line: tap → `setActiveEditingElement` → the block is painted
by the text field instead of the canvas → each commit calls
`updateParagraphFragment` → the ViewModel replaces the logical block → a new
layout pass runs → the canvas repaints.

---

## 9. Code map

| If you need to understand… | Start here |
|---|---|
| Flat render model | `domain/model/DocumentElement.kt` |
| Rich → flat projection | `data/parser/common/LegacyElementAdapter.kt`, `data/parser/common/legacy/` |
| Layout ownership, threading, page window | `ui/editor/LayoutCoordinator.kt` |
| Full vs incremental pagination | `domain/pagination/LayoutEngine.kt`, `IncrementalPaginator.kt` |
| Pagination orchestration | `domain/pagination/PrintPaginator.kt` |
| One block's placement / splitting | `ElementFlowPlacer.kt`, `ElementSplitter.kt`, `FlowController.kt` |
| Page geometry | `PageDimensions.kt`, `SectionResolver.kt` |
| Text measurement | `TextMeasurer.kt`, `TextLayoutBuilder.kt`, `core/text/` |
| Header/footer bands | `HeaderFooterPageBinder.kt`, `PrintHeaderFooterSelection.kt` |
| Field values per page | `PrintFieldLayoutRefresher.kt`, `FieldEvaluator` |
| Page assembly | `PageFinalizer.kt`, `PageModel.kt` |
| Canvas paint | `ui/editor/layouts/print/CanvasPageView.kt`, `core/rendering/CanvasBlockPainter.kt` |
| Object painters | `core/rendering/PrintElementRenderer.kt`, `core/rendering/print/` |
| Render/export contract | `domain/rendering/PageRenderer.kt` |

There is also a long doc comment inside
`domain/pagination/PaginationEngineDocumentation.kt` that explains the engine
layer in prose; it is older than this page but still useful for the "why".

---

## 10. Recipes for common changes

**"The document's page size/margins are ignored."**
Check, in order: the parser emits a `Section` with `PageStyle`;
`LegacySectionProjector` projects it; `LayoutCoordinator.dimensionsFor` sees it;
`PrintPaginator` applies per-section transitions. Any missing arrow means the
default A4 geometry is used.

**"The page count is wrong."**
Page count is a consequence, not a setting. Compare measurement inputs against
the file: font size (half-points count), line spacing, first-line/hanging
indent, space before/after, header/footer reservation, inline page breaks,
table row heights. Then check that the same document in Word/LibreOffice breaks
at the same place.

**"A parsed feature is invisible in Print view."**
Most likely the projection gap: add the field to the flat model and set it in
the relevant `Legacy*Projector`, then use it in `ElementMeasurer` (height) and
`ElementLayoutFactory`/`PrintElementRenderer` (pixels). A feature that changes
height must be added to both, or page count and paint will disagree.

**"Text is in the right place but looks wrong."**
Look at `TextLayoutBuilder` / `SpannableTextBuilder` (fonts, spans, colour,
caps, hidden text) and `PrintTextRenderer` (paint). If the mobile view is
correct and print is not, compare how each consumes the same `TextSpan`.

**"I need to add a new block type."**
Add a `DocumentElement` variant, a projector branch, a height in
`ElementMeasurer`, a `LayoutResult` in `ElementLayoutFactory`, and a painter in
`PrintElementRenderer` (or the canvas fast path). Update `FlowController`
(`shouldNotSplit`) if it must stay on one page.

---

## 11. Debugging pagination

- `LayoutEngine.stats()` reports how many full vs incremental runs happened.
  If a small edit triggers a full run, `PaginationChangeDetector` or
  `isIncrementalSafe` rejected it.
- `FlowController.describeBreakReason(element, reason)` turns a break into an
  English explanation (explicit break, atomic element, widow/orphan, …).
- Unit tests can drive the pure flow engine without a device:
  `./gradlew :app:testDebugUnitTest --tests "*Pagination*"`.
  Golden tests (`PrintPaginatorGoldenTest`, `IncrementalPaginatorGoldenTest`,
  `LargeDocumentPaginationStressTest`) serialize pages with
  `PageSnapshotSerializer`; set `-Dtdoc.updateGolden=true` to print fresh
  snapshots.
- Instrumented tests that need real `StaticLayout`/fonts live under
  `app/src/androidTest` and require a device.

Remember the measure/draw invariant when debugging: if you change how something
is measured, verify the painted output uses the same path.

---

## 12. Current boundaries and known gaps

This page describes the architecture, not a promise that every document feature
is done. The main boundaries you will still hit today:

- Fonts are mapped to generic families (`FontFamilyResolver`); there are no
  bundled document fonts, so Calibri/Arial metrics can differ from Word.
- Floating/anchored images with text wrap, image rotation, and multi-column
  page flow are parsed but not laid out.
- Footnotes render as body text rather than in a page-bottom note area;
  comments are not shown as margin annotations.
- Multi-section geometry is applied by the paginator, but visual parity against
  Word still depends on the typography gaps above.

For the row-by-row status matrix, remaining work items (R1–R28) and the
recommended order, see:

- [Render progress index](../progress/render/README.md)
- [Page geometry, pagination and text metrics](../progress/render/pagination.md)
- [Content rendering, print output and verification](../progress/render/printing.md)
- [Page-view state, edit fidelity and phase boundary](../progress/render/state.md)

Those files are a working snapshot. When code and table disagree, trust the
code and update the table.

---

## 13. Glossary

| Term | Meaning |
|---|---|
| **Point (pt)** | 1/72 inch. The unit of the layout domain and `PageModel`. |
| **Twip** | 1/1440 inch. How DOCX stores sizes; converted by `SectionResolver`. |
| **EMU** | English Metric Unit, 914400 per inch. Used by drawing metadata. |
| **`ParsedDocument`** | Rich parser output: blocks, styles, sections, notes, diagnostics. |
| **`DocumentElement`** | Flat, render-facing element type. Implements `DocumentBlock`. |
| **`DocumentBlock`** | Immutable sealed interface consumed by pagination/rendering. |
| **Projection gap** | Data present in the rich model but dropped by `LegacyElementAdapter`, so the renderer never sees it. |
| **`PageDimensions`** | Page box and margins in points, plus derived body/header/footer rects. |
| **`PageModel`** | One finished sheet: dimensions, body/header/footer elements, page number, line numbers. |
| **`PositionedElement` / `RenderableElement`** | A block plus its page bounds (points) and retained `LayoutResult`. |
| **`LayoutResult`** | Measured payload: `TextLayout` (a `StaticLayout`), `TableLayout`, `ImageLayout`, `ObjectLayout`, or `Empty`. |
| **Fragment** | One page's slice of a block split across pages; carries `logicalElementId`, `fragmentIndex`, `charStart`/`charEnd`. |
| **`LayoutEngine`** | Domain boundary between document data and pages; full or incremental. |
| **`PrintPaginator`** | The full-document pagination algorithm (orchestrator + collaborators). |
| **`IncrementalPaginator`** | Reuses unchanged prefix pages and re-paginates the suffix after an edit. |
| **Widow / orphan** | A single line left at the bottom / top of a page; suppressed by `FlowController`. |
| **Body rect** | The clipped content rectangle inside the margins. |
| **Field refresh** | Post-layout pass that evaluates PAGE/NUMPAGES and similar fields per page. |
