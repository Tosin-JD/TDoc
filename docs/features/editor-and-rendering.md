# Editor & rendering

## Structure

- `ui/editor/` — editor screen state and orchestration:
  - `EditorViewModel.kt` — single mutation funnel; `documentElements` is backed
    by `EditorSession.documentElementsState`.
  - `EditorSession.kt`, `DocumentLifecycle.kt`, `DocumentOpenFlow.kt` — session
    state, open/save lifecycle, draft restore, macro-open gate.
  - Command/policy helpers: `IndexCommands`, `BlockEditCommands`,
    `HistoryCommands`, `DiagnosticsAndSecurity`, etc.
- `ui/editor/renderer/` — element → Compose rendering:
  - `DocumentElementRenderer.kt`, `AnnotatedStringMappers.kt`,
    `DocumentTextStyleMapper.kt`, `model/ParagraphTextModel.kt`.
  - `ThumbTextField.kt` — **mandatory** editable text field (AGENTS.md).
- `ui/editor/layouts/` — mobile vs. print layout policies
  (`MobileContentPolicy`, `print/PrintLayoutWysiwyg*` tests exist).
  `MobileLayout` hosts the shared selection overlay and long-press drag detector;
  print editors register unique fragment surfaces through the same registry.
- `ui/editor/SelectionDragController.kt` — UI gesture state machine. It turns
  caret/range drags and arrow keys into document selections or focus requests;
  it never mutates documents.
- `ui/editor/selection/` — Compose ↔ domain selection adapter:
  `SelectionSurfaceRegistry` retains per-field layout geometry,
  `CrossSelectionGesture` handles parent long-press drags/edge auto-scroll, and
  `SelectionHighlightOverlay` paints edit-mode highlights and the caret in one
  canvas.
- `ui/components/` — formatting sheets, toolbars, table/picture/object widgets,
  dialogs (`EditorToolbar`, `FormattingToolbar`, `CharacterFormatSheet`,
  `ParagraphFormatSheet`, `TableWidget`, `DocumentImage`, `EquationView`, …).

## Editing model

- `domain/editor` — pure policies/commands: `DocumentEditCommands`,
  selection (`DocumentSelection`, `SelectionGranularityPolicy`,
  `WordBoundaryPolicy`, `SelectionDeletePolicy`, `CrossSelectionPolicy`,
  `TextFlowGeometry`, `TextFlowSelectionPolicy`),
  paste (`PastePolicies`, `PasteMode`), lists (`ListFormatPolicy`,
  `ListNumberingPolicy`), tables (`TableCellEditPolicy`), notes
  (`NoteEditPolicy`), revisions (`RevisionEditPolicy`), autosave
  (`AutosavePolicy`, `AutosaveCoordinator`), history (`EditHistory`).
- `domain/formatting` — `CharacterFormat`, `ParagraphFormat`,
  `CharacterStylePolicy`, `ListTemplate`, `CaseTransformPolicy`.
- `domain/style` — `StyleInheritancePolicy`, `NextParagraphStylePolicy`.

## Continuous text flow

Editable blocks remain separate `ThumbTextField`s, but caret and selection
gestures behave as one logical flow:

- `TextFlowGeometry` / `TextFlowSelectionPolicy` are pure Kotlin geometry DTOs
  and policies for hit testing, highlight rectangles and cross-block caret
  steps. All offsets are content offsets; list-label prefixes are excluded.
- `SelectionSurfaceRegistry` adapts Compose `TextLayoutResult`, root bounds and
  list-label offsets into those DTOs. Each live field has a unique `surfaceKey`
  so print fragments of one logical element do not collide.
- `SelectionDragController` owns transient gesture state, emits
  `DocumentSelection.Range` / `Parts`, and requests focus through
  `EditorViewModel.focusCaretAt` when a collapsed caret lands in another block.
- In edit mode `SelectionHighlightOverlay` is the single painter of selection
  backgrounds and the collapsed caret; `ThumbTextField` hides its own native
  selection/caret colour while a document selection is active. Custom thumb
  handles and the platform toolbar suppression remain unchanged.
- Preview mode is untouched: `SelectionContainer` still owns read-only
  selection across sibling blocks.

See [selection architecture](../architecture/selection.md) for the full flow.

## Rules (AGENTS.md)

- Composables never mutate `documentElements`; all changes go through
  `EditorViewModel` → `documentElements` + `syncDocumentState(hasUnsavedChanges = true)`.
- Editable text uses `ThumbTextField` only — no raw `BasicTextField`/`TextField`
  under `ui/editor`.
- `TextSpan.text` `\n` = soft line break only (`ParagraphBreakPolicy`); block
  boundaries are paragraph breaks.

## Not yet implemented (per `zz_plan/features.md`)

Find/replace, word count, hyperlink insert/navigation, horizontal rule,
footnote/endnote + comment editing UI, track-changes accept/reject, style
create/modify/delete UI, mail-merge execution.
