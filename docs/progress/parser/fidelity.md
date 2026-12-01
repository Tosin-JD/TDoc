# Parser Progress — Conformance, fidelity and precedence

[Back to parser progress](../../parser_progress.md)

### Round-trip & conformance coverage (WF-U9/U10/U13)

Test-only fidelity coverage now lives in `app/src/test`:

- `DocxRoundTripFidelityTest` / `OdtRoundTripFidelityTest` — feature-group
  matrices (runs, styles, lists, tables, frames/images, sections, review and
  opaque parts). Each case walks `write → parse → adapt → write → parse`,
  validating package invariants and classifying losses with the shared
  `RoundTripDiff`. Accepted losses are listed in a shrinking registry in each
  matrix; any new loss fails the test.
- `ParserConformanceTest` — parameterized over the self-generated, license-clean
  corpus in `app/src/test/resources/conformance/` plus in-memory hostile/edge
  cases. Expected results are readable `ConformanceSummary` JSON under
  `expected/`; `SOURCES.md` records generator version and SHA-256 per file.
  A per-file pass/fail report is written to `app/build/conformance-report.txt`.
- Regenerate baselines with `-Dtdoc.updateConformance=true` (or
  `TDOC_UPDATE_CONFORMANCE=true`) after a reviewed parser change; regenerate the
  corpus itself with `-Dtdoc.writeConformanceFixtures=true`.

Any loss observed in the matrices is either fixed or recorded with a reason in
the shrinking registry in the corresponding test file; unregistered losses fail
the matrix rather than being silently dropped.

---

## Resolved wave scope (F7–F28)

The original gap descriptions below are retained as historical acceptance
scope, not as open work. The parser implementations and regression coverage
are tracked in `TODO2b.md` and `TODO2c.md`.

**Structural fidelity:**

1. **F7** DOCX text boxes (`w:txbxContent`, VML `v:textbox`) → Opaque instead of `BlockNode.TextBox` (B).
2. **F8** ODT **inline** frames containing text boxes → Opaque (only block frames work) (B).
3. **F9** DOCX cell margins (`w:tcMar`, `w:tblCellMar`) and `w:hMerge` not parsed (G).
4. **F10** ODT cell margins/`fo:padding` handling is wrong (reuses border values); cell width not read (G).
5. **F11** ODT tracked changes (`text:tracked-changes`, `text:change*`) → Opaque instead of `Revision` nodes (B, C).
6. **F12** DOCX block-level `w:moveFrom`/`w:moveTo`, and format-change revisions (`w:rPrChange`/`w:pPrChange`) in both formats (B, C).
7. **F13** DOCX table style from `styles.xml` only reads shading — borders, banding rows missing (G).
8. **F14** Frame position/wrap/z-order never populated (`FrameStyle.positionX/Y`, `wrapStyle`, `zOrder`) (C).
9. **F15** ODT table caption/description, row-span `CONTINUE` propagation, cell text direction (G).

**Page/section completeness:**

10. **F16** ODT master-page ↔ content binding (per-section geometry) (H).
11. **F17** DOCX `sectPr` extras: `w:pgBorders`, `w:lnNumType`, column widths, note placement, `w:vAlign` (H).
12. **F18** Theme font resolution (`theme1.xml`) for `asciiTheme` fonts (D, L).
13. **F19** Header/footer field evaluation (PAGE/NUMPAGES/…) (I).
14. **F20** ODT `keep-together`, tab strokes, writing direction; default tab stop (E, K).
15. **F21** Page background color/image (H).

**Advanced / rare (lowest urgency):**

16. **F22** TOC/index entry + title extraction — DOCX TOC is only a `Field`; ODT `IndexBlock.entries` empty (B).
17. **F23** Charts: render or at least a structured (non-Opaque) node (C).
18. **F24** SmartArt / diagrams (C).
19. **F25** Embedded OLE objects (`w:object`, `draw:ole`) (C).
20. **F26** Figure/caption extraction into `Figure.caption` (M).
21. **F27** ODT `text:ruby`, definition lists, `text:start`/`restart` list overrides (C, F).
22. **F28** Graceful encrypted-DOCX detection; glossary document; `w:altChunk` merge (A, B).

---

## Recommended order of precedence

Work in **waves**. Each wave is shippable on its own and is ordered by
"how badly does this corrupt a real document today". Within a wave, do the
items top-down.

### Wave 1 — Correctness of visible content ✅ **done** (implemented in `TODO2a.md`)

| # | Item | Why first |
|---|---|---|
| ✅ 1 | **F1 + F2** ODT `%1` substitution + sequential numbering in both formats | Ordered lists currently display garbage / all "1." |
| ✅ 2 | **F3** DOCX nested list hierarchy (`ilvl` → nested `ListBlock`) | Every multi-level Word list renders flat |
| ✅ 3 | **F4 + F6** ODT grid columns, repeated rows, row heights | Table layout has no column geometry at all |
| ✅ 4 | **F5** ODT text fields → `InlineNode.Field` | Page numbers/refs silently vanish, also fixes header/footer content |

### Wave 2 — Structural fidelity
Elements that appear often in real documents and currently degrade to Opaque.

| # | Item | Why second |
|---|---|---|
| 5 | **F7 + F8** Text boxes (DOCX `txbxContent`, ODT inline frames) | Common in real docs; `BlockNode.TextBox` already exists |
| 6 | **F11 + F12** Tracked changes → `Revision` nodes (both formats) | `RevisionKind` already modelled; ODF currently Opaque |
| 7 | **F9 + F10 + F13 + F15** Table completion: cell margins, `hMerge`, table style borders/banding, ODT caption + row-span propagation | Table rendering is a core docx-processor feature |
| 8 | **F14** Frame position/wrap/z-order | Needed before layout can honour floating content |

### Wave 3 — Page & section completeness

| # | Item | Why third |
|---|---|---|
| 9 | **F16** ODT master-page ↔ content binding | Unblocks correct multi-page ODT rendering (matches the `TODO1.md` multi-section follow-up) |
| 10 | **F17** DOCX `sectPr` extras (page borders, line numbering, column widths, note placement) | Pagination metadata |
| 11 | **F19** Header/footer field evaluation | Page numbers in margins |
| 12 | **F18** Theme font resolution | Font fidelity once everything else is stable |
| 13 | **F20 + F21** ODT keep-together/tabs/direction, page background | Polish of pagination behaviour |

### Wave 4 — Advanced / rare constructs (last)

| # | Item |
|---|---|
| 14 | **F22** TOC/index entry extraction (both formats) |
| 15 | **F26** Caption extraction |
| 16 | **F23 + F24 + F25** Charts, SmartArt, OLE objects |
| 17 | **F27 + F28** ODF ruby/definition lists/list restarts; encrypted DOCX, glossary, altChunk merge |

### Rules of engagement for every item

1. **Add a fixture first** — a minimal `.docx`/`.odt` (or inline XML in the
   existing test style) exercising the element, asserted against
   `DocxRichParserTest` / `OdtRichParserTest`.
2. **Map to the existing model** before inventing new types — most gaps
   (`TextBox`, `Revision`, `Field`, `Figure.caption`, `FrameStyle.wrapStyle`,
   `CellStyle.margins`, `ListStyle.levels`) already have slots waiting.
3. **Never regress the Opaque guarantee** — if an element stays unparsed it
   must still be captured as `Opaque` with a diagnostic, never dropped.
4. **Tick the row in this file** and bump the counts in *Overall progress*
   when an item moves to ✅.

## Phase boundary (WF-U4)

`DocumentRepositoryImpl` is the only component that materializes image
resources and produces `ParsedDocument`/`ParseResult`. The layout phase receives
a `DocumentData` snapshot plus an injected `LayoutEngine`; it never performs IO
or sees parser diagnostics. `EditorViewModel` owns layout triggering and keeps
the resulting `PageModel` snapshots outside `EditorUiState`.
