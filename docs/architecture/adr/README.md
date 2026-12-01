# Architecture Decision Records

ADRs capture *why* a significant design choice was made, so future changes don't
silently undo it. Keep them short and factual.

## Conventions

- One file per decision: `NNNN-short-kebab-title.md`, numbered sequentially
  (`0001-…`, `0002-…`).
- Status line at top: `Proposed` | `Accepted` | `Superseded by NNNN` | `Deprecated`.
- Sections: **Context**, **Decision**, **Consequences** (good and bad),
  optional **Alternatives considered**.
- Ground decisions in real code (class/package names). If a decision is later
  reversed, don't rewrite history — add a new ADR that supersedes the old one
  and update the old file's status.
- Good ADR candidates here: dual parser contract (`parse` vs.
  `parseWithReport`), flat `DocumentElement` vs. rich `ParsedDocument`/`BlockNode`
  models, pure-Kotlin parsers (no Apache POI), Hilt DI layout, SAF-only file I/O,
  thumb-optimized text input (`ThumbTextField`).

## Template

```markdown
# NNNN. Title

Status: Accepted
Date: YYYY-MM-DD

## Context
What forces or constraints motivated this decision?

## Decision
What was decided, and where does it live in the code?

## Consequences
- Positive: …
- Negative / trade-offs: …

## Alternatives considered
- Option A — why rejected.
```

## Index

| ADR | Title | Status |
|---|---|---|
| [0001](0001-use-jetpack-compose.md) | Use Jetpack Compose for the UI | Accepted (retrospective) |
| [0002](0002-choose-udf-over-mvvm.md) | Choose unidirectional data flow over split MVVM state | Accepted (retrospective) |
| [0003](0003-use-immutable-block-list.md) | Use an immutable block-list contract for pagination and rendering | Accepted |
| [0004](0004-use-background-pagination.md) | Run pagination off the main thread without a typing debounce | Accepted |
| [0005](0005-use-canvas-rendering.md) | Paint print pages in a single canvas pass | Accepted |
| [0006](0006-use-incremental-pagination.md) | Use validated edit hints for incremental pagination | Accepted |
