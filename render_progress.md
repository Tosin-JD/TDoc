# Render Progress — WYSIWYG page rendering checklist

Purpose: a single checklist of everything needed to render DOCX/ODT documents
WYSIWYG — correct page count, page geometry (width/height/margins), font size,
font style, spacing and every other layout-relevant element — with the current
status marked, what remains, and the recommended order to approach it.

Status derived from the actual implementation of the rendering pipeline:

```
ParseResult.content (LegacyElementAdapter)
  → EditorViewModel.documentElements
  → PrintLayout ── PrintPaginator (domain/pagination) ── TextMeasurer (StaticLayout)
  → PageView (Canvas) ── PrintElementRenderer
```

Companion file: `parser_progress.md` (element *parsing* coverage). Items marked
"(parser)" there block rendering here — fix the parser first.

## Legend

| Mark | Meaning |
|------|---------|
| ✅ | Implemented and wired into the render path |
| 🟡 | Partially implemented — the note says what is missing |
| ❌ | Not implemented |
| ➖ | Out of scope by requirement (kept for completeness) |

---

## Overall progress

**Combined: 54 ✅ / 17 🟡 / 58 ❌ out of 129 applicable entries (~42 % complete, ≈ 49 % counting partials).**

| Area | ✅ | 🟡 | ❌ | Rows | Highlights |
|---|---|---|---|---|---|
| A. Page geometry | 3 | 2 | 5 | 10 | Engine ready, but **document page setup never reaches it** (R1) |
| B. Pagination & page count | 10 | 2 | 7 | 19 | Engine strong; count not exposed, inline page breaks lost |
| C. Typography | 5 | 3 | 6 (+1 ➖) | 15 | Sizes/styles work; half-points, caps, hidden text missing |
| D. Paragraph layout | 5 | 1 | 5 | 11 | First-line/hanging indents not applied |
| E. Lists | 2 | 1 | 2 | 5 | Print view draws no bullets/numbers |
| F. Tables | 3 | 1 | 9 | 13 | Weakest area: merges, grid, cell styles all missing |
| G. Images & shapes | 5 | 3 | 4 | 12 | Inline images good; floating/wrap/rotation missing |
| H. Headers & footers | 4 | 1 | 4 | 9 | Attach + reserve works; rich content & page numbers missing |
| I. Non-content flow | 2 | 0 | 3 | 5 | Annotation stubs pollute page 1 |
| J. Page view UI | 4 | 1 | 5 | 10 | No zoom, no "Page x of Y", no current-page tracking |
| K. Edit fidelity | 2 | 1 | 3 | 6 | Edits strip run formatting |
| L. Infrastructure | 6 | 1 | 1 | 8 | Strong: caches, unit conversion, shared math |
| M. Tests & verification | 3 | 0 | 4 | 7 | No end-to-end pagination test yet |

Remaining work items are consolidated as **R1–R28** below, then ordered by
recommended precedence in *Recommended order of precedence*. Parser-side
blockers are cross-referenced to **F1–F28** in `parser_progress.md`.


---

## Progress details

- [Page geometry, pagination and text metrics](docs/progress/render/pagination.md)
- [Rendered content, print output and verification](docs/progress/render/printing.md)
- [Page-view state, edit fidelity and phase boundary](docs/progress/render/state.md)

