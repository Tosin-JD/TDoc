# Selection architecture

TDoc edit mode uses **only the framework-default selection**: each editable
surface is a `ThumbTextField` (`BasicTextField`), which provides the caret,
selection highlight and drag handles. Preview mode uses
`SelectionContainer`, which provides the same default selection for
read-only text. There is no custom selection overlay, handle, gesture
controller or native selection-painting view (see TODO1).

```
Compose pointer/key event
        ▼
ThumbTextField / SelectionContainer   (Compose default selection)
        ▼
EditorViewModel          (activeSelection, pendingFocusElementId, mutations)
        ▼
SelectionToolbar / commands           (copy, cut, format, expand-to-word…)
```

## Selection state

`EditorUiState.activeSelection` (`DocumentSelection`) remains the document
model of the selection. Each field mirrors its local `TextFieldValue`
selection into it through `onSelectionChange`/`reportMobileSelection`, and
`fieldSelectionFor`/`selectionSlice` project document-level selections back
onto a field (print fragments subtract their `charStart` base; mobile
paragraphs add back the list-label prefix). Commands, `SelectionSerializer`
and the floating `SelectionToolbar` consume the flat selection unchanged.

`DocumentSelection.Parts` (multi-block ranges) can still be produced
programmatically — e.g. select-all expansion or restored state — and is
still handled by serializers and commands, but no gesture creates it.

## What was removed (TODO1)

- `ui/editor/selection/` — `SelectionSurfaceRegistry`,
  `SelectionHandleOverlay`, `SelectionHighlightOverlay`,
  `CrossSelectionGesture`.
- `ui/editor/SelectionDragController.kt` and
  `LocalSelectionDragController`.
- `ui/editor/renderer/RendererSelectionSupport.kt` and the controller
  helpers in `layouts/print/PrintEditorSelectionSupport.kt`.
- `ui/editor/input/` native editing surface (`DocumentEditingView`,
  `DocumentEditingAndroidView`, `NativeDocumentEditHost`,
  `DocumentGestureController`, `NativeSelectionOverlay`,
  `DocumentKeyController`, `DocumentKeyboardController`). Table cells now
  edit through `TableCellTextEditor`, a `ThumbTextField`.
- Orphaned domain helpers: `SelectionCatalog`, `TextFlowSelectionPolicy`,
  `TextFlowGeometry`, `RichLayoutSelectionBridge`.

`FlatAuthorityAuditTest` fails the build if any of those tokens reappear
in `app/src/main`.

## Consequences

- Selection and handle dragging are confined to a single field, exactly
  like a normal text field. Cross-block selection gestures and cross-block
  caret steps no longer exist.
- Arrow keys move the caret only inside the focused field.
- The kept pieces of `ui/editor/input/` are not selection code:
  `NativeDocumentTransactions` (`splitNativeBlock`/`mergeNativeBlock`
  block transactions) and the print-page accessibility anchor/delegate.

## Print layout

Print edit fragments (`ActiveParagraphEditor`, `ActiveHeaderEditor`) are
`ThumbTextField`s with the same default selection. The read-only print
preview keeps `PrintSelectionEngine` for page-canvas selection; that path
is unchanged.
