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
  `MobileLayout`/`MobileCanvasLayout` host per-paragraph `ThumbTextField`s;
  print fragment editors are `ThumbTextField`s too.
- Selection in edit mode is the Compose default inside each `ThumbTextField`
  (caret, highlight, drag handles). There is no custom selection overlay or
  gesture controller — see [selection architecture](../architecture/selection.md).
- `ui/components/` — formatting sheets, toolbars, table/picture/object widgets,
  dialogs (`EditorToolbar`, `FormattingToolbar`, `CharacterFormatSheet`,
  `ParagraphFormatSheet`, `TableWidget`, `DocumentImage`, `EquationView`, …).

## Editing model

- `domain/editor` — pure policies/commands: `DocumentEditCommands`,
  selection (`DocumentSelection`, `SelectionGranularityPolicy`,
  `WordBoundaryPolicy`, `SelectionDeletePolicy`, `CrossSelectionPolicy`),
  paste (`PastePolicies`, `PasteMode`), lists (`ListFormatPolicy`,
  `ListNumberingPolicy`), tables (`TableCellEditPolicy`), notes
  (`NoteEditPolicy`), revisions (`RevisionEditPolicy`), autosave
  (`AutosavePolicy`, `AutosaveCoordinator`), history (`EditHistory`).
- `domain/formatting` — `CharacterFormat`, `ParagraphFormat`,
  `CharacterStylePolicy`, `ListTemplate`, `CaseTransformPolicy`.
- `domain/style` — `StyleInheritancePolicy`, `NextParagraphStylePolicy`.

## Selection

Editable blocks remain separate `ThumbTextField`s and selection is the
Compose default inside each field — there is no cross-block selection
machinery (removed in TODO1):

- `DocumentSelection` / `activeSelection` remains the document-level
  selection model consumed by copy/cut/format commands and the selection
  toolbar; each field mirrors its local selection into it.
- Preview mode is untouched: `SelectionContainer` still owns read-only
  selection across sibling blocks.

See [selection architecture](../architecture/selection.md) for details.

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
