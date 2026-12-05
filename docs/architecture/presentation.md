# Presentation layer (canvas renderer)

TODO2 replaced the per-line Compose `Text` tree on print pages with a single
canvas paint pass. The presentation layer has three distinct responsibilities:

| Concern | Owner | Notes |
|---|---|---|
| Page geometry + retained measurement | `domain/pagination` → `PageModel` / `RenderableElement` | `StaticLayout`s are measured off the main thread and cached by `LayoutCacheKey`. |
| Non-edited paint pass | `ui/editor/layouts/print/CanvasPageView` + `core/rendering/CanvasBlockPainter` | One `Canvas` draws text, tables, images, equations, selection highlights, caret, line numbers and borders. |
| Active block editing | `PageActiveEditorHost` → `ThumbTextField` | Text input still goes through the thumb-friendly editor; no raw `BasicTextField` was introduced. |
| Selection | Document-level layer (`ui/editor/selection/`) over `ThumbTextField` / `SelectionContainer` | Per-surface registries (`SelectionSurfaceRegistry` mobile, `PrintSurfaceRegistry` print) feed `DocumentSelectionController`; each field mirrors its local selection into `activeSelection` for commands. See [selection architecture](selection.md). |

`PrintElementRenderer` is no longer a page-view dependency. It remains the
typed backend for rich objects inside the canvas pass and for PDF/print export,
so authored OOXML/ODF fidelity is unchanged.

Edit mode uses one document-level selection system in both layouts (TODO10):
mobile paragraphs/headings/cells register Compose `TextLayoutResult`
geometry; print fragments register retained `StaticLayout` metrics through
`PrintSurfaceRegistry`. `DocumentSelectionController` turns surface hits
into `DocumentSelection` values that copy/cut/format consume regardless of
which surface produced them; each `ThumbTextField` mirrors its local
selection for the caret. Preview mode still uses `SelectionContainer`.
See [selection architecture](selection.md).

Page numbers remain in the existing page chrome (`Text` with
`MaterialTheme.typography.labelSmall`) because they are outside the page surface;
the canvas owns page content, not the surrounding label.

See the [architecture diagram](../assets/canvas-rendering.mmd) and
[canvas rendering overview](canvas-rendering.md).
