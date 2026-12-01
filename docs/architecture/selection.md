# Selection architecture

TDoc keeps one editable field per block, but caret movement and selection
gestures behave like one continuous text flow. The flow has three tiers.

```
Compose pointer/key event
        ▼
UI adapter + controller  (SelectionSurfaceRegistry, SelectionDragController)
        ▼
Domain policy            (TextFlowSelectionPolicy, CrossSelectionPolicy)
        ▼
EditorViewModel          (activeSelection, pendingFocusElementId, mutations)
        ▼
Overlay / tools          (SelectionHighlightOverlay, SelectionToolbar)
```

## 1. Domain policy (`domain/editor`)

`TextFlowGeometry.kt` defines Android/Compose-free DTOs: `SelectionPoint`,
`SelectionRect`, `LineBox`, `SelectableSurface`, `SelectionAnchor` and `TextHit`.
`TextFlowSelectionPolicy` uses them to:

- resolve a root-coordinate point to a measured surface;
- compute per-line highlight rectangles and the collapsed caret rectangle;
- step a collapsed caret across text surfaces in document order;
- normalize document ranges before they reach existing policies.

All offsets are **content offsets**. A paragraph's rendered list label (`"1. "`,
`"• "`) lives in the field but not in the content; conversion uses
`ParagraphSplitPolicy`. Soft `\n` inside `TextSpan.text` remains part of the
block's content; block boundaries are never encoded as newlines.

`CrossSelectionPolicy` remains the flat-offset source of truth. It produces
`DocumentSelection.Range` for one block and `DocumentSelection.Parts` for
several. `SelectionDeletePolicy`, `SelectionSerializer`, format commands and
undo/redo already consume those types.

## 2. UI adapter and controller (`ui/editor`)

`SelectionSurfaceRegistry` is the only place that knows Compose geometry. It
retains, per unique `surfaceKey`:

- root bounds from `onGloballyPositioned`;
- line boxes from `TextLayoutResult`;
- logical `elementId`, document index and `DocumentSelection.Kind`;
- field ↔ content offset mapping, including list-label prefixes and print
  fragment bases.

A `surfaceKey` is not a document identity: several print fragments of one
logical paragraph may share an `elementId` but have distinct keys. The registry
unregisters keys on `DisposableEffect` disposal so `LazyColumn` recycling and
print recomposition cannot leave stale geometry behind.

`SelectionDragController` owns transient gesture state. It:

- starts a word selection from a long press;
- extends a caret or range drag using precise surface hit testing;
- emits `Range` / `Parts` through `viewModel.setActiveSelection`;
- requests focus only when a collapsed drag ends in another block;
- handles arrow keys at block boundaries via `moveCaret`, leaving intra-field
  keys to the focused `BasicTextField`.

`CrossSelectionGesture` attaches the parent long-press detector and edge
auto-scroll; `ThumbTextField` reports its own `TextLayoutResult`, arrow keys and
handle drags into the same controller. No other composable creates a raw
`BasicTextField`.

## 3. Painting and state

In edit mode `SelectionHighlightOverlay` is the single painter for selection
backgrounds and the collapsed caret. It reads registry geometry and translates
root rectangles into its container. `ThumbTextField` makes its own selection
background/caret colour transparent while a document selection is active, so
focused and unfocused blocks do not get double-darkened highlights or duplicate
native handles. The custom thumb-friendly handles and app-level
`SelectionToolbar` remain the only selection affordances.

Preview mode is unchanged: `SelectionContainer` owns read-only selection across
sibling blocks and the edit-mode overlay is not composed.

## Print layout

Print editors register the same surfaces with keys derived from
`pageIndex`, `fragmentIndex` and `charStart`. The canvas paint pass resolves
highlights through the same domain policy. Cross-page selection in the
read-only `PrintSelectionEngine` is still confined to one `PageView`; the
roadmap keeps WF-C32 marked partial until that limitation is removed.
