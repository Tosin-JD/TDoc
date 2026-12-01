# TDoc agent skills

This repository stores the modular skill collection in `skills/<skill-name>/SKILL.md`. The root `SKILL.md` is an existing ODT parser skill and remains untouched. `.agents` is not writable in the current workspace; this index and the skills directory provide a discoverable repo-local convention. Every skill can be loaded alone; use this guide to combine skills.

## Categories and skill index

### DOCX and OOXML engineering

- `ooxml-architecture` — OPC, OOXML variants, namespaces and package vocabulary.
- `docx-parser` — secure package/XML parsing and semantic extraction.
- `docx-serialization` — valid DOCX generation and package integrity.
- `docx-relationships` — internal/external relationship graph and resources.
- `docx-styles` — defaults, style inheritance, themes and cascade.
- `docx-numbering` — abstract/concrete numbering and list behavior.
- `docx-tables` — table structure, grid, merges and properties.
- `docx-advanced-features` — sections, headers/footers, fields, revisions and objects.

### Document model and editing

- `document-model-design` — platform-independent tree, node identity and transformations.
- `document-editing` — mutation semantics and edit transactions.
- `document-commands` — command validation, composition and atomicity.
- `text-selection-and-cursor` — positions, ranges and navigation.
- `undo-redo-engine` — reversible history and grouping.
- `document-clipboard` — internal and system clipboard formats.
- `document-search` — search, replacement and navigation.
- `document-serialization-integrity` — unknown data and round-trip preservation.

### Rendering engine

- `document-rendering` — model/layout/draw pipeline and invalidation.
- `text-layout-engine` — shaping, measurement, Unicode and line breaking.
- `typography-engine` — fonts, metrics and character presentation.
- `paragraph-layout` — paragraph geometry, spacing and break constraints.
- `page-layout-engine` — sections, geometry and pagination.
- `table-layout-engine` — row/cell measurement and page splitting.
- `document-graphics` — images, shapes and floating objects.
- `android-canvas-rendering` — Android drawing backend.

### Android editor experience

- `android-document-editor-ui` — editing UI, toolbars and modes.
- `android-input-handling` — keyboard, IME, stylus, touch and pointer.
- `android-document-navigation` — page modes, scrolling and zoom.
- `android-document-performance` — large documents, background work and profiling.
- `android-accessibility` — semantics, navigation and accessible interaction.
- `adaptive-editor-layout` — phones, tablets, foldables and resizable windows.

### Testing and engineering

- `docx-compatibility-testing` — Word, LibreOffice, Google Docs and other producers.
- `document-roundtrip-testing` — open/parse/save/reopen comparisons.
- `document-rendering-testing` — golden layout and image regression tests.
- `kotlin-architecture` — idiomatic Kotlin boundaries and API design.
- `kotlin-performance` — profiling, memory and concurrency.
- `docx-security` — hostile ZIP/XML and resource limits.

### Workflow skills

- `docx-feature-implementation` — feature delivery workflow.
- `docx-bug-investigation` — root-cause investigation.
- `docx-architecture-review` — focused architecture review.
- `docx-test-document-generation` — fixture matrix and reproducible test inputs.

See [ARCHITECTURE.md](ARCHITECTURE.md) for shared constraints and [REFERENCES.md](REFERENCES.md) for primary sources.

## Activation guide

- Open a DOCX: `ooxml-architecture`, `docx-parser`, `docx-relationships`, `document-model-design`, `docx-styles`, `docx-security`.
- Save a DOCX: `docx-serialization`, `docx-relationships`, `document-serialization-integrity`, `document-roundtrip-testing`.
- Render a document: `document-rendering`, `text-layout-engine`, `typography-engine`, `paragraph-layout`, `page-layout-engine`, `android-canvas-rendering`, `document-rendering-testing`.
- Implement tables: `docx-tables`, `table-layout-engine`, `document-model-design`, `document-editing`, `docx-serialization`, `document-roundtrip-testing`.
- Implement text editing: `document-editing`, `document-commands`, `text-selection-and-cursor`, `undo-redo-engine`, `document-model-design`.
- Add DOCX lists: `docx-numbering`, `docx-styles`, `document-model-design`, `docx-parser`, `docx-serialization`, `docx-compatibility-testing`.
- Improve performance: `kotlin-performance`, `android-document-performance`, `document-rendering`, `text-layout-engine`; first establish a profile and correctness baseline.
- Investigate fidelity loss: `docx-bug-investigation`, `docx-parser`, `docx-serialization`, `docx-relationships`, `document-serialization-integrity`, `document-roundtrip-testing`, `docx-compatibility-testing`.

For cross-category work, start with the workflow skill, inspect the existing implementation, then load only the technical skills for affected boundaries plus a suitable testing skill. Keep specification facts, observed producer behavior, and product policy separately recorded.

## Dependency map

```mermaid
flowchart LR
  OA[ooxml-architecture] --> P[docx-parser]
  OA --> R[docx-relationships]
  P --> M[document-model-design]
  S[docx-styles] --> P
  N[docx-numbering] --> P
  T[docx-tables] --> P
  P --> I[document-serialization-integrity]
  M --> E[document-editing]
  E --> C[document-commands] --> U[undo-redo-engine]
  X[text-selection-and-cursor] --> E
  M --> L[document-rendering]
  L --> TL[text-layout-engine] --> PL[paragraph-layout] --> PG[page-layout-engine]
  PG --> AT[android-canvas-rendering]
  T --> TB[table-layout-engine] --> PG
  G[document-graphics] --> L
  M --> W[docx-serialization]
  R --> W
  I --> W
  W --> RT[document-roundtrip-testing]
  L --> VT[document-rendering-testing]
  F[docx-feature-implementation] --> M
  B[docx-bug-investigation] --> RT
  AR[docx-architecture-review] --> M
  FD[docx-test-document-generation] --> RT
```

## Recommended implementation roadmap

1. Establish package inventory, secure ZIP/XML handling, diagnostics, and fixtures.
2. Define/verify semantic model and opaque preservation contracts.
3. Stabilize styles, relationships, numbering, tables, and section parsing.
4. Validate writer package structure and round-trip integrity.
5. Build deterministic text/paragraph layout and pagination with golden tests.
6. Add graphics and complex features incrementally, with compatibility fixtures.
7. Integrate Android drawing and editing interactions through replaceable adapters.
8. Profile representative large documents and optimize measured bottlenecks.

## Compatibility-sensitive features

Styles and theme inheritance; numbering restarts/overrides; section boundaries and header/footer inheritance; field results versus instructions; tracked changes; merged/nested tables; floating drawing anchors and wrap; Strict OOXML namespaces; AlternateContent and unknown extensions; external hyperlinks; relationships with unusual targets; font fallback and bidirectional shaping; page breaks, widow/orphan and keep constraints. Compare output in actual target applications: rendering engines differ, and pixel identity is not a universal OOXML requirement.
