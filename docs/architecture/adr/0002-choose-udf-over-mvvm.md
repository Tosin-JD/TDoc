# 0002. Choose unidirectional data flow over split MVVM state

Status: Accepted
Date: 2026-11-30 (retrospective)

## Context

Document edits can originate from canvas gestures, `ThumbTextField`, menus,
sheets and keyboard commands. Allowing those surfaces to mutate a shared model
directly makes undo, autosave and pagination ordering unpredictable.

## Decision

`EditorSession` owns `documentElements` and exposes one `applyMutation()` funnel.
`EditorViewModel` publishes immutable `EditorUiState` via `StateFlow` and receives
user intents as explicit method calls. Derived flows (`layoutPages`,
`selectionState`, `editIndex`) are projections of the session state.

## Consequences

- Positive: every mutation is recorded for undo, synced for autosave, and
  publishes a validated `editIndex` for incremental pagination.
- Negative / trade-offs: commands must be routed through the ViewModel instead
  of editing local composable state.

## Alternatives considered

- Multiple ViewModels owning slices of the document — rejected: would split the
  single mutation funnel and make stale-page bugs hard to diagnose.
