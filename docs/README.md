# TDoc documentation

TDoc is an Android document viewer/editor (package `com.tosin.docprocessor`) built with
Kotlin, Jetpack Compose, and Hilt. It parses and writes DOCX, ODT, DOC, PDF, RTF,
HTML, and TXT, renders print-style paginated layouts, and supports editing,
templates, SAF file management, and crash-recovery drafts.

## Build & test quick reference

From `AGENTS.md`:

- Compile: `./gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin`
- Unit tests: `./gradlew :app:testDebugUnitTest`
- Instrumented tests (`app/src/androidTest`) require a connected device/emulator.

## Index

### Architecture

- [architecture/overview.md](architecture/overview.md) — modules, package layout,
  MVVM/clean-architecture boundaries, dependency direction.
- [architecture/document-pipeline.md](architecture/document-pipeline.md) — how a file
  enters via SAF, gets parsed into a document model, laid out, rendered, and saved.
- [architecture/canvas-rendering.md](architecture/canvas-rendering.md) — immutable blocks,
  background measurement and the single canvas paint pass.
- [architecture/presentation.md](architecture/presentation.md) — canvas vs. active-editor
  responsibilities in `ui/editor/layouts/print`.
- [assets/canvas-rendering.mmd](assets/canvas-rendering.mmd) — Mermaid pipeline diagram.
- [architecture/adr/README.md](architecture/adr/README.md) — ADR convention and template.

### Features

- [features/README.md](features/README.md) — feature map tied to code and the
  `zz_plan/features.md` checklist.
- [features/parsing-and-formats.md](features/parsing-and-formats.md)
- [features/editor-and-rendering.md](features/editor-and-rendering.md)
- [features/pagination.md](features/pagination.md)
- [features/file-operations.md](features/file-operations.md)

### Testing

- [testing/test-strategy.md](testing/test-strategy.md) — unit vs. instrumented tests,
  conformance/round-trip fixtures, how to run them.

### Troubleshooting

- [troubleshooting/common-issues.md](troubleshooting/common-issues.md) — malformed
  files, format detection pitfalls, performance notes.

### Pre-existing docs (not part of this structure)

- `docs/profiling.md`, `docs/pagination-calibration.md`, `docs/TODO2.md`
- Root planning files: `TODO1.md`, `TODOO2.md`, `TODOO3.md`, `PERF_NOTES.md`,
  `parser_progress.md`, `render_progress.md`, `zz_plan/features.md`
- `skills/` — repo-local skill notes for parser/rendering work areas.

## Key terms

| Term | Meaning |
|---|---|
| `DocumentElement` | Parser/writer-facing element hierarchy (`Paragraph`, `Table`, …) in `domain/model`. |
| `DocumentBlock` | Immutable sealed interface consumed by pagination/rendering; `DocumentElement` implements it. |
| `RenderableElement` | Alias of `PositionedElement`: an immutable block plus geometry and a retained `StaticLayout`. |
| `CanvasPageView` / `CanvasBlockPainter` | Single-canvas page paint path that replaces per-line Compose `Text` nodes. |
| `SelectionState` | Flattened selection/caret snapshot passed from `EditorViewModel` into the canvas pass. |
| `ParsedDocument` | Rich root aggregate (`blocks: List<BlockNode>`, styles, sections, header/footers, notes, diagnostics) in `domain/document/model`. |
| `ParseResult` | Parser output carrying `ParsedDocument` + diagnostics. |
| `DocumentParser` | Per-format parse interface (`data/parser`), two flavors: legacy `parse()` → `List<DocumentElement>` and `parseWithReport()` → `ParseResult`. |
| `ParserFactory` / `WriterFactory` | Hilt-injected factories selecting parser/writer by MIME type. |
| `DocumentFormatResolver` | Sniffs real format from MIME, extension, ZIP magic, ODF `mimetype` entry. |
| `EditorViewModel` / `EditorSession` | Editor state + all document mutations; composables never mutate `documentElements` directly. |
| `ThumbTextField` | Mandatory text-input composable for editable surfaces (thumb-friendly handles). |
| `PrintPaginator` / `IncrementalPaginator` / `LayoutEngine` | `domain/pagination` layout pipeline producing positioned pages. |
| `DocumentWriter` | Per-format writer interface (`data/writer`) with `warnings` for fidelity loss. |
| SAF | Storage Access Framework — how the app reads/writes user-picked files (`android.net.Uri`). |
| WF-xxx | Work-flow item IDs used throughout `zz_plan/features.md` and code comments. |
