# Test strategy

## Layout

- `app/src/test/java/com/tosin/docprocessor/` — JVM unit tests (~214 files).
  Mirrors the main package tree: `data/parser/**`, `data/writer/**`,
  `domain/**`, `ui/**` (ViewModel tests), `core/**`, plus a shared
  `testing/` helper package.
- `app/src/androidTest/java/com/tosin/docprocessor/` — instrumented tests
  (~24 files): UI flows (`ui/editor/Editor*FlowTest`, `EditorScreenTest`),
  components, settings, PDF rendering, print paginator behaviour. Requires a
  connected device/emulator.
- `benchmark/` — separate module with its own `src/test` and `src/androidTest`.
  Scope [TODO: verify].
- Fixtures: `app/src/test/resources/conformance`, `app/src/test/resources/rtf`.

## How tests are organized

- **Parser tests** live next to each format:
  `data/parser/docx/*Test`, `data/parser/odt/Odt*Test`, `data/parser/rtf/*Test`,
  plus cross-format `DocumentFormatResolverTest`, `ObjectImportTest`.
- **Writer tests**: `data/writer/docx/Docx*Test` (round-trip fidelity,
  serialization contract, opaque parts, numbering plan).
- **Domain policy tests**: one test class per policy under `domain/**`
  (e.g. `domain/editor/*PolicyTest`, `domain/pagination/*Test`).
- **ViewModel tests**: `ui/editor/EditorViewModel*Test` split by concern
  (Editing, Selection, Clipboard, Autosave, Layout, FileActions, Open, Create,
  List) with shared `EditorViewModelTestSupport`; `ui/home/*Test`,
  `ui/browser/BrowserViewModelTest`, `ui/theme/*Test`.
- **UI state tests**: `*ScreenStateTest`, `*FilterTest` etc. for pure state logic.

## Shared test infrastructure (`app/src/test/.../testing/`)

- `ConformanceRunner`, `ConformanceFixtureGenerator(+Test)`, `ConformanceSummary`
  — fixture-driven conformance checks.
- `RoundTripDiff`, `DeterministicZip`, `PageSnapshotSerializer` — round-trip and
  snapshot comparison utilities.
- `LargeDocumentFactory`, `PaginationFixtures` — stress/fixture builders.
- `FakeSharedPreferences`, `FakeUri` (`android/net`) — JVM fakes for Android types.
- androidTest side: `testing/EditorTestHarness.kt` — shared instrumented editor
  harness.

## Running

```bash
./gradlew :app:testDebugUnitTest                 # all unit tests
./gradlew :app:compileDebugUnitTestKotlin        # compile only
./gradlew :app:compileDebugAndroidTestKotlin     # compile instrumented tests
# instrumented: connect device/emulator, then e.g.
./gradlew :app:connectedDebugAndroidTest         # [TODO: verify exact task name]
```

## Conventions to follow when adding tests

- Name tests after the class under test: `<Class>Test.kt` in the mirrored package.
- Parser/writer changes should include a round-trip or fixture test
  (`DocxRoundTripFidelityTest`, `RtfRoundTripTest` are the pattern).
- Pure domain policies get plain JUnit tests — no Android dependencies.
- ViewModel tests use `EditorViewModelTestSupport`-style fakes rather than Robolectric
  [verify whether Robolectric is used — grep for `Robolectric` before assuming].
