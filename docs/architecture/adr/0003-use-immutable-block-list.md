# 0003. Use an immutable block-list contract for pagination and rendering

Status: Accepted
Date: 2026-11-30

## Context

The editor's parser output (`DocumentElement`) has 23 nested data-class variants
and about 1,800 references across parsers, writers, edit policies, tests and
UI. A full replacement with a second sealed hierarchy would require a
200+ file rewrite and risks losing authored OOXML/ODF metadata on round-trip.

## Decision

Introduce `domain/model/DocumentBlock` as the immutable sealed interface consumed
by pagination and rendering. `DocumentElement` remains the raw parser/writer
model and implements `DocumentBlock` without changing its nested names.
`DocumentData.content` is typed `List<DocumentBlock>`; `DocumentData.elements`
is the lossless legacy projection for exporters and edit commands.
`DocumentBlockMapper`, `TextStyleModel` and `TableRowModel` form the adapter
boundary.

## Consequences

- Positive: layout/render APIs can depend on a stable `id`-bearing contract;
  edits are immutable copies; no nested-name churn or parser regression.
- Negative / trade-offs: the two models are not fully decoupled yet — every
  current `DocumentBlock` is also a `DocumentElement`, so `elements` projection
  uses a checked cast. A true independent hierarchy remains a follow-up.

## Alternatives considered

- `typealias DocumentElement = DocumentBlock` — rejected: Kotlin type aliases
  cannot expose nested classifiers, so `DocumentElement.Paragraph` call sites
  would all break.
- Duplicate sealed hierarchy with mapping — rejected for this migration as too
  broad and risky for round-trip fidelity.
