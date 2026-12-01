# 0005. Paint print pages in a single canvas pass

Status: Accepted
Date: 2026-11-30

## Context

A page can contain thousands of text lines. Composing one `Text` per line makes
typing and scrolling stutter.

## Decision

`CanvasPageView` owns one Compose `Canvas`. `CanvasBlockPainter` paints text
directly from the pre-measured `StaticLayout` carried by `RenderableElement`
(`drawIntoCanvas` + `nativeCanvas.translate/draw`). Selection rectangles and the
caret are drawn in the same pass. Rich objects (images, tables, equations,
charts, media) still delegate to the typed print painters so authored fidelity
is preserved; `PrintElementRenderer` remains for PDF/print export.

## Consequences

- Positive: text content is painted, never composed; measurement results from
  pagination are reused; theme/selection stay in one draw pass.
- Negative / trade-offs: `PrintElementRenderer` is still an internal backend for
  non-text blocks, so the page view no longer calls it directly but the print
  paint helpers remain shared with export.
