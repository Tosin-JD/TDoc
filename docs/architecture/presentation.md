# Presentation layer (canvas renderer)

TODO2 replaced the per-line Compose `Text` tree on print pages with a single
canvas paint pass. The presentation layer has three distinct responsibilities:

| Concern | Owner | Notes |
|---|---|---|
| Page geometry + retained measurement | `domain/pagination` → `PageModel` / `RenderableElement` | `StaticLayout`s are measured off the main thread and cached by `LayoutCacheKey`. |
| Non-edited paint pass | `ui/editor/layouts/print/CanvasPageView` + `core/rendering/CanvasBlockPainter` | One `Canvas` draws text, tables, images, equations, selection highlights, caret, line numbers and borders. |
| Active block editing | `PageActiveEditorHost` → `ThumbTextField` | Text input still goes through the thumb-friendly editor; no raw `BasicTextField` was introduced. |
| Selection | Framework default (`ThumbTextField` / `SelectionContainer`) | Each editable field owns its caret, highlight and drag handles; `activeSelection` mirrors the focused field for commands. See [selection architecture](selection.md). |

`PrintElementRenderer` is no longer a page-view dependency. It remains the
typed backend for rich objects inside the canvas pass and for PDF/print export,
so authored OOXML/ODF fidelity is unchanged.

Edit mode uses the same default selection in both layouts: mobile
`ThumbTextField`s and print fragment editors each own their selection, and
preview mode uses `SelectionContainer`. Copy/cut/delete/format consume the
same `DocumentSelection.Range` / `Parts` values regardless of which field
produced them. See [selection architecture](selection.md).

Page numbers remain in the existing page chrome (`Text` with
`MaterialTheme.typography.labelSmall`) because they are outside the page surface;
the canvas owns page content, not the surrounding label.

See the [architecture diagram](../assets/canvas-rendering.mmd) and
[canvas rendering overview](canvas-rendering.md).
