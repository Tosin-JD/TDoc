# 0004. Run pagination off the main thread without a typing debounce

Status: Accepted
Date: 2026-11-30

## Context

`StaticLayout` measurement is expensive. The editor previously coalesced layout
requests with a 100 ms delay, which added visible lag after each keystroke.

## Decision

`LayoutCoordinator.requestLayout()` cancels superseded jobs, guards publication
with a generation counter and runs `LayoutEngine.update*` inside
`withContext(Dispatchers.Default)`. Results are published to `layoutPages` back
on the caller/main dispatcher. The default debounce is now `0`; tests may still
set a positive value explicitly.

## Consequences

- Positive: no arbitrary typing delay; stale pages are discarded by generation.
- Negative / trade-offs: very fast typing can start multiple passes, so the
  cancellation and generation checks are correctness-critical.
