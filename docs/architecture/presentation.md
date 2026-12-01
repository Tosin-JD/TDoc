# Presentation layer (canvas renderer)

TODO2 replaced the per-line Compose `Text` tree on print pages with a single
canvas paint pass. The presentation layer has three distinct responsibilities:

| Concern | Owner | Notes |
|---|---|---|
| Page geometry + retained measurement | `domain/pagination` → `PageModel` / `RenderableElement` | `StaticLayout`s are measured off the main thread and cached by `LayoutCacheKey`. |
| Non-edited paint pass | `ui/editor/layouts/print/CanvasPageView` + `core/rendering/CanvasBlockPainter` | One `Canvas` draws text, tables, images, equations, selection highlights, caret, line numbers and borders. |
| Active block editing | `PageActiveEditorHost` → `ThumbTextField` | Text input still goes through the thumb-friendly editor; no raw `BasicTextField` was introduced. |
| Shared selection geometry | `domain/editor/TextFlowSelectionPolicy` + `ui/editor/selection/SelectionSurfaceRegistry` | Mobile reflowing fields and print canvas fragments project their `TextLayoutResult`/`StaticLayout` geometry into the same content-offset model. |

`PrintElementRenderer` is no longer a page-view dependency. It remains the
typed backend for rich objects inside the canvas pass and for PDF/print export,
so authored OOXML/ODF fidelity is unchanged.

Mobile edit surfaces and print canvas fragments share the document selection
policy, but they do not share a single painter: the mobile
`SelectionHighlightOverlay` draws over the `LazyColumn`, while the print
`CanvasPageView` draws selection rectangles inside the page canvas. Both resolve
highlights and caret steps through `TextFlowSelectionPolicy`, so copy/cut/
delete/format keep consuming the same `DocumentSelection.Range` / `Parts`
values. Cross-page print selection is still limited to one `PageView`; see
[selection architecture](selection.md).

Page numbers remain in the existing page chrome (`Text` with
`MaterialTheme.typography.labelSmall`) because they are outside the page surface;
the canvas owns page content, not the surrounding label.

See the [architecture diagram](../assets/canvas-rendering.mmd) and
[canvas rendering overview](canvas-rendering.md).
