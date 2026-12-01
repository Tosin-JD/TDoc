# Pagination & layout

## Pipeline

`domain/pagination` converts document elements into positioned pages:

- Entry points: `PrintPaginator`, `IncrementalPaginator`, `LayoutEngine`,
  `PaginationEngineFactory`, `Paginator` interface.
- Supporting pieces: `ElementMeasurer`, `ElementLayoutFactory`,
  `PositionedElementFactory`, `ElementFlowPlacer`, `ElementSplitter`,
  `PageFinalizer`, `PaginationState`, `LayoutRegistry`, `FlowNavigator`,
  `PaginationChangeDetector`, `PageWindowPolicy`, `PageCountEstimator`.
- Policies: `SectionResolver`, `ColumnLayoutPolicy`, `SpacingResolver`,
  `IndentationResolver`, `TextSpanSplitPolicy`, `ImageScaleCalculator`,
  `ImageFrameLayoutPolicy`, `ObjectFrameLayoutPolicy`,
  `HeaderFooterVariantResolver`, `HeaderFooterLayoutPolicy`,
  `PrintHeaderFooterSelection`, `PrintFieldSubstitution`,
  `PrintFieldLayoutRefresher`, `PrintContentFilter`, `PrintHeadingFont`,
  `UnitConverter`, `PaginationEngineDocumentation` (in-code docs).
- Tables: `TableLayoutBuilder`, `TableCellLayoutBuilder`,
  `TableColumnWidthCalculator`, `TableMergeResolver` (+ `pagination/table`).
- `domain/rendering/table` — `TablePresentationResolver` produces the resolved
  table presentation stored on `DocumentElement.Table.presentation`; renderers
  fall back to transparent/no-style output when absent (legacy paths).

## UI side

- `ui/editor/layouts/` — chooses layout strategy; `MobileContentPolicy` adapts
  for phones; `layouts/print` hosts WYSIWYG print-layout code.
- `core/rendering/print/` — `PrintPaintSupport`, `PrintTableGeometry` etc. for
  print-accurate drawing; `ui/print/` has `PdfPageRenderer`, `PdfExporter`,
  `DocumentPrintAdapter` for PDF/print output.

## Perf notes

- See `docs/pagination-calibration.md` and `PERF_NOTES.md` for measurement notes.
- `MeasurementCacheKey` (`core/text`) caches text measurement.
- `PageWindowPolicy` suggests windowed pagination for large docs; stress test:
  `LargeDocumentPaginationStressTest`, `PaginationFixtures`,
  `LargeDocumentFactory` (`app/src/test/.../testing/`).
