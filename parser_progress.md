# Parser Progress — DOCX & ODT element coverage

Purpose: a single checklist of every element/feature the docx processor needs to
parse, with the current status marked, what remains, and the recommended order
to approach the remaining work.

Status derived from the actual implementation in
`app/src/main/java/com/tosin/docprocessor/data/parser/` (rich parser producing
`ParsedDocument` / `BlockNode` / `InlineNode`).

## Legend

| Mark | Meaning |
|------|---------|
| ✅ | Parsed into the rich model and reachable from `ParsedDocument` |
| 🟡 | Partially parsed — the note says what is missing |
| ❌ | Not parsed — dropped, or captured only as an `Opaque` placeholder |
| — | Not applicable to this format |

Legend for tables: **DOCX** = `data/parser/docx/`, **ODT** = `data/parser/odt/`.

---

## Overall progress

**Wave completion:** F7–F28 are implemented; the aggregate inventory below is
the pre-wave baseline and its numeric rollup has not been recounted.

| Format | ✅ Done | 🟡 Partial | ❌ Remaining | Applicable total | Progress |
|---|---|---|---|---|---|
| DOCX | 119 | 7 | 19 | 145 | **82 %** (≈ 84 % counting partials) |
| ODT | 100 | 11 | 25 | 136 | **74 %** (≈ 78 % counting partials) |

F1–F6 are complete in `TODO2a.md`; F7–F15 are complete in `TODO2b.md`, and
F16–F28 are complete in `TODO2c.md`. Items below are retained as a coverage
reference; the individual stale gap notes are updated in the applicable rows.


## Progress details

- [Element/feature coverage by parser and format](docs/progress/parser/by-format.md)
- [Conformance, fidelity, wave scope and precedence](docs/progress/parser/fidelity.md)

