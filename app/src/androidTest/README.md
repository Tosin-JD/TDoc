# Instrumented editor-flow tests (TODOU12)

These tests exercise the Compose editor against manual fakes (no Hilt graph).
Only files under `app/src/androidTest/` were added by this task; production
sources, build files and docs were not changed.

## Files added

- `testing/EditorTestHarness.kt` — reusable fake repository / recents DAO /
  clipboard / preferences / `EditorViewModel` / `ThemeViewModel` factory. Each
  harness uses a unique `SharedPreferences` name (`System.nanoTime()`) so tests
  can run in parallel. Includes an in-memory byte format for seeded documents.
- `ui/editor/EditorOpenEditSaveReopenTest.kt` — open → edit → save → reopen,
  asserting text and bold survive the round trip.
- `ui/editor/EditorUndoRedoFlowTest.kt` — typed text + bold undone twice and
  redone through the toolbar, including enabled/disabled states.
- `ui/editor/EditorFormattingFlowTest.kt` — character, paragraph and list
  formatting through toolbar/commands, verified after save.
- `ui/editor/EditorFindReplaceFlowTest.kt` — overflow-menu entry point and the
  current no-op search query behaviour.
- `ui/editor/EditorInsertFlowTest.kt` — table button, break/image/object insert
  commands, and undo.
- `ui/editor/EditorFileActionsFlowTest.kt` — Save As, Export, plain-text paste,
  large-document load and print-page state.
- `ui/components/EditorFormatSheetTest.kt` — Save As / Export format pickers.
- `data/writer/PackageValidationAndroidTest.kt` — DOCX/ODT package validation on
  the real Android JAXP implementation (regression for the unsupported
  secure-processing feature).
- This README.

## Run on a device or emulator

A connected device or emulator is required — instrumented tests cannot run on
the JVM. From the repository root:

```bash
./gradlew :app:connectedDebugAndroidTest
```

To run only the new editor-flow suites:

```bash
./gradlew :app:connectedDebugAndroidTest \
  --tests 'com.tosin.docprocessor.ui.editor.Editor*Test' \
  --tests 'com.tosin.docprocessor.ui.components.EditorFormatSheetTest'
```

Use an API 26+ device/emulator (the app's `minSdk` is 26). The tests use only
stable `androidx.compose.ui.test` APIs and no experimental opt-ins.

## Compile without a device

```bash
./gradlew :app:compileDebugAndroidTestKotlin
```

This checks that all test sources compile but does not execute them.

## Known production gaps (reported as blockers, not invented)

- Find/replace: `EditorMoreMenu` exposes "Find and replace", but `EditorScreen`
  does not wire the callback and `EditorViewModel.updateSearchQuery` is a stub.
  Match count, next/previous, replace-one/all and go-to-page cannot be tested
  end-to-end until that production UI lands.
- Share/print output: the editor has no share launcher; `PrintHelper` exists but
  is not wired into the editor screen. Only print page-state tracking is tested.
- Clipboard image, external file drop and inbound-intent flows have no
  production seam in the editor today; only the `ClipboardGateway` text/HTML
  paste path is testable.
