# 0001. Use Jetpack Compose for the UI

Status: Accepted
Date: 2026-11-30 (retrospective)

## Context

TDoc needs a highly interactive document editor with gesture-driven selection,
zoom/pan, theme-aware colours and many configuration sheets. The codebase began
with Jetpack Compose and already centralises editable text in
`ui/editor/renderer/ThumbTextField`.

## Decision

Keep Jetpack Compose as the UI toolkit. Use `Canvas` for the print page paint
pass and Compose composables for chrome, controls, sheets and the single active
`ThumbTextField` editor host.

## Consequences

- Positive: one declarative state model, direct theme integration, and a single
  draw scope for thousands of laid-out lines.
- Negative / trade-offs: Compose text composables are too heavy for a full page
  of text, so pagination must retain Android `StaticLayout` objects and the page
  must paint them directly.

## Alternatives considered

- Traditional Android Views — rejected: would duplicate the existing Compose
  state/sheet/gesture infrastructure.
