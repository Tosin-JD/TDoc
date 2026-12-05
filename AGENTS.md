# TDoc agent notes

## Build & test

- Compile: `./gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin`
- Unit tests: `./gradlew :app:testDebugUnitTest`
- Instrumented tests (`app/src/androidTest`) require a connected device/emulator.

## Editing conventions

- All editable text surfaces must go through `ui/editor/renderer/ThumbTextField`
  (BasicTextField + thumb-friendly caret/selection handles). Do not add raw
  `BasicTextField`/`TextField` editors under `ui/editor`.
- All document mutations funnel through `EditorViewModel` into
  `documentElements` + `syncDocumentState(hasUnsavedChanges = true)`; never
  mutate `documentElements` from composables.
- `TextSpan.text` may contain `\n` only as a soft line break
  (`ParagraphBreakPolicy`); block boundaries are paragraph breaks.

## Dependencies

- Do not add Apache POI (`org.apache.poi:*`, including poi-ooxml and
  poi-scratchpad) or any other document-processing library as a
  dependency. All format parsing is implemented in pure Kotlin under
  `data/parser/`.
- Selection geometry lives only in `ui/editor/selection/` (+ print adapters
  under `ui/editor/layouts/print/`); it is read-only — never mutate
  `documentElements` there. Document selection state is
  `EditorUiState.activeSelection`; cell text uses `tableCellSelection`.
