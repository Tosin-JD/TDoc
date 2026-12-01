# Architecture overview

## Modules

- `app/` — the entire application (`com.tosin.docprocessor`): UI, domain logic, data
  layer, parsers, writers, tests. Single-module app despite internal layering.
- `benchmark/` — benchmark sourceset (`src/androidTest`, `src/test`, `src/main`).
  Purpose [TODO: verify — check `benchmark/build.gradle.kts` for what it measures].

## Package map (`app/src/main/java/com/tosin.docprocessor`)

| Package | Role |
|---|---|
| `ui/` | Jetpack Compose screens and `ViewModel`s. Subpackages: `home`, `editor` (+ `editor/renderer`, `editor/layouts`), `browser`, `draft`, `settings`, `print`, `about`, `help`, `components`, `theme`. Entry: `ui/AppRoot.kt`. |
| `domain/` | Pure-Kotlin business logic, no Android deps. Subpackages: `model` (`DocumentBlock`, `DocumentElement`, `DocumentData`, `SelectionState`, `TextStyleModel`, `TableRowModel`, …), `document/model` (`ParsedDocument`, `BlockNode`, styles), `editor` (edit/selection/paste policies), `pagination` (+ block layout cache/measurer), `rendering/table`, `security` (activecontent, encryption, signature, irm, restriction, inspection), `style`, `theme`, `typography`, `layout` (`PageModel`, `RenderableElement`, `LayoutResult`), `print`, `export` (+ `export/pdf`), `mailmerge`, `equation`, `packaging`, `draft`, `home`, `browser`, `formatting`, `usecase`, `document` (policies like `ExportDocumentPolicy`). |
| `data/` | Android-bound implementations. `parser/` (per-format: `docx`, `odt`, `doc`, `rtf`, `html`, `pdf`, `text`, plus `common`, `internal`, `recovery`, `util`, `validation`, `exception`), `writer/` (`docx`, `odt`, `rtf`, `html`, `txt`, `common`), `repository/` (`DocumentRepository`, `ThemeRepository`, browser repo), `local/` (`dao`, `entities`, preferences), `draft/`, `diagnostics/`, `templates/`, `clipboard/`, `mailmerge/`. |
| `core/` | Shared primitives: `color`, `text` (measurement caches), `rendering` (image loading/decoding, `print/` paint support). |
| `di/` | Hilt modules: `AppModule.kt`, `LayoutModule.kt`. App entry: `MainActivity.kt`, `TDocApplication.kt`. |

## Dependency direction

Intended flow (consistent with the package contents; formal enforcement rules
[TODO: verify — no ArchUnit/consistency tests found]):

```
ui  →  domain  ←  data
```

- `ui` observes `ViewModel`s, which call `domain` policies/use cases and `data`
  repositories.
- `data/parser` and `data/writer` translate between file bytes and
  `domain.document.model.ParsedDocument` / `domain.model.DocumentElement`.
- `domain` must stay free of Android framework types — `ParsedDocument` is
  documented as "Pure; no Android/XML types."

## State & data flow (editor)

1. `EditorViewModel` delegates document state to `EditorSession`
   (`documentElementsState` backs the `documentElements` property).
2. All mutations go through `EditorViewModel` helpers that apply
   `domain/editor` commands/policies (`DocumentEditCommands`, `*Policy` classes)
   and call `syncDocumentState(hasUnsavedChanges = true)` — see `AGENTS.md`.
3. Print pages render through `CanvasPageView` → `CanvasBlockPainter`, which
   paints retained `StaticLayout`s in one canvas pass. Editable blocks still use
   `renderer/ThumbTextField`; composables must not mutate `documentElements`.
   See [canvas rendering](canvas-rendering.md).
4. Persistence/SAF I/O goes through `DocumentRepository`
   (`data/repository/DocumentRepository.kt`), drafts through
   `data/draft/DraftRepository`, recents through `data/local/dao`.

## Conventions enforced by `AGENTS.md`

- Editable text surfaces use `ui/editor/renderer/ThumbTextField` only.
- Document mutations funnel through `EditorViewModel` → `documentElements` +
  `syncDocumentState(hasUnsavedChanges = true)`.
- `TextSpan.text` may contain `\n` only as a soft line break
  (`ParagraphBreakPolicy`); block boundaries are paragraph breaks.
- No Apache POI or other document-processing libraries — all format parsing is
  pure Kotlin under `data/parser/`.
