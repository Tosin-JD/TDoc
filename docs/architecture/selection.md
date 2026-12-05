# Selection architecture

TDoc has **one document-level selection system** (restored in TODO10,
phases A–E) layered around per-surface text fields. There is no second
selection implementation; `FlatAuthorityAuditTest` fails the build if the
legacy TODO1 tokens reappear or if selection geometry code mutates
document state.

```
Compose pointer/key event
        ▼
Surface hit-test                 (registry: mobile Compose | print StaticLayout)
        ▼
DocumentSelectionController      (domain/editor — anchor/focus → DocumentSelection)
        ▼
EditorViewModel.setActiveSelection
        ▼
Per-surface editors              (ThumbTextField mirrors local selection;
                                  fieldSelectionFor/selectionSlice project
                                  document selection back onto the field)
        ▼
SelectionToolbar / serializers   (copy, cut, format, expand-to-word…)
```

## Authorities

- **Editing authority:** rich `ParsedDocument` (see `FlatAuthorityAuditTest`).
- **Rendering authority:** flat `documentElements` projection.
- **Text-input host:** every editable surface is a `ThumbTextField`
  (`BasicTextField` wrapper) — the audit test enforces the call-site
  inventory.
- **Selection geometry:** `ui/editor/selection/` is the only place
  selection geometry lives. It is read-only — it never assigns
  `documentElements` or calls mutation helpers.

## Surface registries (geometry only)

| Surface | Registry | Layout truth | Coordinates |
|---|---|---|---|
| Mobile paragraph/heading/cell | `SelectionSurfaceRegistry` | Compose `TextLayoutResult` | root px |
| Print fragment | `PrintSurfaceRegistry` | Android `StaticLayout` (retained by paginator) | root px via `PageFrame` |

Both feed the same `DocumentSelectionController`. Measurement ownership
per TODO10E E.3: mobile uses one Compose engine end-to-end; print keeps
`StaticLayout` as paint/selection owner while the `BasicTextField` owns
only the caret. Divergence beyond `SelectionGeometryTolerance`
(2px height / 1px line / 1.5px x / 2px caret) is a defect, not a licence.

`PrintSurfaceRegistry.TextMetrics` is the minimal metric interface over
`StaticLayout`; offset mapping goes through
`PrintFragmentResolver.layoutOffsetToDocument` (single authority — do not
duplicate flat↔fragment math elsewhere).

## Cell-scoped selection (TODO10D)

Table cells carry their own selection state
(`EditorUiState.tableCellSelection: TableCellRange`) rather than a
`DocumentSelection`. Arbitration lives in `SelectionCommands`: document
selections, `setActiveEditingElement`, `focusCaretAt` and
`collapseSelection` clear the cell selection; cell commands win while the
cell selection resolves to editable grid cells. Cell surfaces register in
`SelectionSurfaceRegistry` under `"cell:$tableId:$row:$col"` keys and are
excluded from document-level `hitTest`/`surface()` until cross-cell
selection lands (extension point documented in `NestedTableSelection` KDoc).

Cell copy/cut/delete serialize through `TableCellSelectionPolicy`
(same-cell styled slice; multi-cell row-major plain text interim).

## What was removed

- TODO1's first custom selection layer (`SelectionDragController`,
  `SelectionHandleOverlay`, `SelectionHighlightOverlay`,
  `crossSelectionDrag`, `DocumentEditingView`, gesture/native-overlay
  controllers) — permanently; the audit test guards the tokens.
- TODO10F dead code: `MobileLayoutSnapshot`, `DocumentLayoutSnapshot`,
  `DocumentLayoutFragment`, `DocumentLayoutProjection` (zero consumers).

## Consequences

- Document-level gestures (drag, shift+arrow, select-all) work across
  blocks and print page seams; per-field `TextFieldValue` selection is
  only the local mirror.
- Print selection projects through retained `StaticLayout` metrics —
  scroll/zoom re-derive rects via `PageFrame` updates, never re-layout.
- Cell text is edited in `TableCellTextEditor` (a `ThumbTextField`);
  document Select-All still excludes cell text (accepted limitation).

## Print layout

Print edit fragments (`ActiveParagraphEditor`, `ActiveHeaderEditor`) are
`ThumbTextField`s whose local selection mirrors into the document
selection. The read-only print preview keeps `PrintSelectionEngine` for
page-canvas selection on the same registry contracts.
