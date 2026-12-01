# Canvas rendering architecture

TODO2 moved the print editor to a three-tier pipeline. Each tier has one
source-of-truth type, so a keystroke does not rebuild Compose text nodes.

```
DocumentBlock (immutable)
        │  EditorSession.applyMutation → editIndex
        ▼
LayoutEngine / PrintPaginator (Dispatchers.Default)
        │  StaticLayout + geometry → RenderableElement
        ▼
PageModel → CanvasPageView → CanvasBlockPainter → canvas.draw
```

A Mermaid version of this pipeline lives in
[`docs/assets/canvas-rendering.mmd`](../assets/canvas-rendering.mmd).

## 1. Immutable block model

- `domain/model/DocumentBlock` is the sealed interface consumed by layout and
  rendering. `DocumentElement` is the parser/writer projection and implements it,
  preserving all nested variant names (`Paragraph`, `Table`, `Image`, …).
- `DocumentData.content: List<DocumentBlock>`; `DocumentData.elements` is the
  legacy cast-back view for exporters and edit policies.
- `DocumentBlockMapper`, `TextStyleModel` and `TableRowModel` are the adapter
  boundary. Block payloads remain immutable (`val` only).

## 2. Background measurement

- `LayoutCoordinator.requestLayout()` cancels stale jobs, increments a generation
  and runs `LayoutEngine.update` / `updateAfterEdit` on `Dispatchers.Default`.
- `BlockTextMeasurer.measureBlock()` caches `StaticLayout` under
  `LayoutCacheKey(elementId, styleHash, viewportWidthPt)` via `BlockLayoutCache`.
- `PageModel.elements` is `List<RenderableElement>` (a `PositionedElement` alias)
  and exposes `renderableElements`, `block`, `layout`, geometry and `tableCells`.
- Editing publishes `editIndex`; `PaginationChangeDetector` validates the hint
  against the content diff before letting `IncrementalPaginator` splice pages.

## 3. Canvas paint pass

- `ui/editor/layouts/print/CanvasPageView` replaces `PageView` in `PrintLayout`.
  It collects `selectionState` and renders each `PageModel` in one `Canvas`.
- `core/rendering/CanvasBlockPainter.paint()` draws paragraph and section-header
  text straight from the retained `StaticLayout`. Rich objects delegate to the
  typed print painters to preserve authored borders/shading/media fidelity;
  `PrintElementRenderer` stays available for PDF/export.
- Selection highlights, the collapsed caret, line numbers, object handles and
  page borders are `drawRect`/`drawLine`/`drawText` operations in the same pass.
- Editable blocks still use `ui/editor/renderer/ThumbTextField` through
  `PageActiveEditorHost`; only the non-edited paint path is canvas-only.
- Print fragments register with `SelectionSurfaceRegistry` under unique
  `surfaceKey`s derived from page/fragment offsets. They share
  `TextFlowSelectionPolicy` with the mobile fields for caret steps and
  highlight rectangles; `PrintSelectionEngine` still limits read-only
  cross-page drags to one `PageView`.

## Verification

- `./gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin`
- `./gradlew :app:testDebugUnitTest`
- Instrumented tests under `app/src/androidTest` require a connected device.
- FPS profiling and Word visual comparison remain manual device checks.
