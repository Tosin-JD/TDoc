# Render Progress — Page-view state, edit fidelity and phase boundary

[Back to render progress](../../render_progress.md)

## J. Page view UI (the sheet itself)

| Element / feature | Status | Notes |
|---|---|---|
| Correct aspect-ratio page sheet with shadow | ✅ | `PageView` `aspectRatio(width/height)` |
| Content clipped to the body rectangle | ✅ | `clipRect(bodyRect)` around body elements; headers/footers outside clip |
| pt → px conversion with sub-pixel jitter prevention | ✅ | `UnitConverter` rounds to 0.5px, round-trip tested |
| Lazy list of pages | ✅ | `LazyColumn` keyed by page index |
| Zoom / pinch-to-zoom | ❌ | Fixed `PRINT_PREVIEW_SCALE = 0.82f` + 760.dp width cap |
| Actual-size (100%) view mode | ❌ | No way to view at true print scale |
| "Page x of Y" indicator | ❌ | — |
| Scroll-position → current page reporting | ❌ | — |
| Dark mode paper/ink | 🟡 | Paper turns dark (`0xFF202124`) instead of staying white with black ink; text color adjusted for readability. Decide: true WYSIWYG wants white paper always |
| Page footers drawn on the sheet | ❌ | No "Page n of N" footer on sheets |

## K. Edit-mode fidelity

| Element / feature | Status | Notes |
|---|---|---|
| Edit overlay positioned from measured bounds | ✅ | `EditablePrintOverlay` offsets TextField by `bounds × scale` |
| Paragraph + heading editing wired to ViewModel | ✅ | `updateParagraphById` / `updateSectionHeaderById` |
| **Edits preserve run formatting (sizes, bold, …)** | ❌ | `updateParagraph` collapses the paragraph to a **single plain `TextSpan`** and `toAnnotatedString()` drops all span styles — one keystroke strips all formatting (this is also parser-problem G5 in TODO1) |
| Edit text rendered with document metrics | ❌ | TextField uses `MaterialTheme.typography` — edit view never matches the canvas |
| Undo / redo | ❌ | Stubs in ViewModel |
| Canvas ↔ overlay pixel parity | 🟡 | Positions match; TextField's internal padding/baseline differ from `StaticLayout` draw |

## What remains (aggregated) — page furniture and UI

**R19 — R24: page/section completeness & UI:**

19. **R19** Multi-section geometry switching live (depends on R1) + landscape
    verification for both formats (A).
20. **R20** Footer page numbers + field evaluation (PAGE/NUMPAGES) (H).
21. **R21** Zoom, actual-size mode, current-page tracking, "Page x of Y"
    pill (J).
22. **R22** Decide dark-mode paper policy (white paper + black ink = true
    WYSIWYG) (J).
23. **R23** Edit round-trip preserving run styles; edit text uses document
    metrics (K).
24. **R24** Bundled fonts for metric parity with Word/LibreOffice (C, L).


## Recommended order of precedence — continued

### Wave 5 — Page view UX & edit fidelity

| # | Item | Why fifth |
|---|---|---|
| 20 | **R21** Zoom / actual size / current page tracking | UX on top of a correct engine |
| 21 | **R22** Dark-mode paper policy (white paper, black ink) | One-line decision + token change |
| 22 | **R23** Edit round-trip preserving run styles | Stops edits destroying formatting |
| 23 | **R24** Bundled fonts | Largest remaining metric-parity lever; heavier lift |

## Phase boundary (WF-U4/U7)

`PageRenderer<in T>` in `domain/rendering` is the render-phase contract; it
consumes only `PageModel` and a generic target. `EditorViewModel` owns
pagination and exposes a sparse page window. `PrintLayout` renders that window
and uses fixed-dimension placeholders for pages still being generated, so it
never constructs a paginator, measurer, or renderer of its own.
