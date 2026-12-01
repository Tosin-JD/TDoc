# 0006. Use validated edit hints for incremental pagination

Status: Accepted
Date: 2026-11-30

## Context

Full repagination on every keystroke is wasteful. The editor already knows the
exact block index it mutated, but a stale or misaligned index must never let a
prefix page be reused incorrectly.

## Decision

`EditorSession.applyMutation()` publishes `editIndex`. The layout request passes
that index to `LayoutEngine.updateAfterEdit()`. `PaginationChangeDetector`
accepts the hint but only uses it when it equals the first differing index;
otherwise it falls back to the content diff. `IncrementalPaginator` remains the
dirty-region splice implementation.

## Consequences

- Positive: incremental updates are the primary editing path without trusting
  unvalidated UI state.
- Negative / trade-offs: insert/delete, section changes and parity/line-number
  contexts still force full pagination.
