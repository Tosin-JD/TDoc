# Common issues & debugging

Starter guide for failures and edge cases. Add entries as you hit them.

## Malformed / unsupported files

- **Wrong format detected**: SAF providers often report
  `application/octet-stream` or `null`. `DocumentFormatResolver`
  (`data/parser/DocumentFormatResolver.kt`) sniffs extension, ZIP magic, OOXML
  entries (`word/document.xml`), the ODF `mimetype` entry, `%PDF-` magic
  (1024-byte scan window for junk prefixes), CFB magic, and HTML signatures.
  If detection is wrong, check which signal wins in that function first.
- **ODF non-text files** (calc/impress) share the ODT container; the `mimetype`
  entry distinguishes them — only `application/vnd.oasis.opendocument.text*`
  types are readable.
- **Corrupt archives**: `data/parser/recovery` and `validation` packages handle
  degraded parses; `ParseResult.diagnostics` / `ParsedDocument.diagnostics`
  carry `ParseDiagnostic`s surfaced via `DiagnosticsPolicy`.
- **Binary rejected as text**: `PlainTextDecoder` rejects binary content for
  TXT/MD.
- **Zip-bomb / unsafe packages**: `OfficePackageSafety` (`data/parser/util`).

## Editing & state bugs

- **Edits not persisting / lost on reopen**: mutations must go through
  `EditorViewModel` and call `syncDocumentState(hasUnsavedChanges = true)`.
  Direct `documentElements` mutation from a composable will be overwritten.
- **Autosave/draft issues**: `AutosaveCoordinator` + `AutosavePolicy` write via
  `DraftRepository`; recovery UI is `DraftRecoveryDialog` /
  `DraftRecoveryViewModel`; use cases in `domain/usecase`.
- **Text with unexpected line breaks**: `TextSpan.text` `\n` is a *soft* break
  only (`ParagraphBreakPolicy`); block boundaries are paragraph breaks.
- **Duplicate export content**: `DocumentElement.Paragraph.richBlock` +
  `exportSuppressed` — display-only projections must stay `exportSuppressed`
  or blocks serialize twice (WF-L6–L15).

## Rendering & pagination

- **Layout differs between preview and print**: mobile uses
  `MobileContentPolicy`; print/WYSIWYG path is `ui/editor/layouts/print` +
  `domain/pagination` (`PrintPaginator`, `IncrementalPaginator`).
- **Tables render unstyled**: `DocumentElement.Table.presentation` is null on
  legacy paths — renderers intentionally fall back to transparent output; the
  rich model comes from `TablePresentationResolver`.
- **Performance**: see `docs/pagination-calibration.md`, `PERF_NOTES.md`,
  `docs/profiling.md`; `MeasurementCacheKey` caches text measurement;
  `PageWindowPolicy` windows large documents.

## Crashes & diagnostics

- Crash reporting: `TDocCrashHandler`, `LocalFileCrashReporter`,
  `CrashReportingParseDiagnosticsReporter`, `DiagnosticRedactor`
  (`data/diagnostics`); settings UI in `ui/settings`.
- Reproduce parser crashes with fixtures under `app/src/test/resources`
  (`conformance/`, `rtf/`) via `ConformanceRunner`.

## Build / test issues

- Instrumented tests need a device/emulator (`app/src/androidTest`).
- If `compileDebugAndroidTestKotlin` fails but unit compile passes, check for
  missing Android-only fakes — `FakeUri` lives in `app/src/test/java/android/net`.
