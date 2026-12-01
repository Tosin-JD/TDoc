# Pagination calibration and golden workflow

## Golden tiers

1. **JVM goldens (default CI)**: `PrintPaginatorGoldenTest` and
   `IncrementalPaginatorGoldenTest` use deterministic element lists and a fake
   paginator. They assert page count, page indices, display numbers, geometry and
   stable keys via `PageSnapshotSerializer`. No device or real font is required.
2. **Device visual goldens (opt-in)**: intended for `PaginationVisualGoldenTest`
   under `app/src/androidTest`. Baselines must be generated on the same device
   profile (API level, emulator image, font set) and are never compared across
   profiles.

## Updating a JVM golden

```bash
./gradlew :app:testDebugUnitTest \
  --tests 'com.tosin.docprocessor.domain.pagination.PrintPaginatorGoldenTest' \
  -Dtdoc.updateGolden=true
```

The test prints the new snapshot instead of failing. Review the diff before
pasting it back into the test source. A page-count change must be justified in
the commit message.

## Word / LibreOffice calibration

No external tool is part of CI. When comparing against Word or LibreOffice,
record the exact app version, OS, page geometry and font substitution state.

| Fixture | TDoc pages | Word pages | LibreOffice pages | Notes |
|---|---:|---:|---:|---|
| blank | 1 | not measured | not measured | Baseline |
| five paragraphs (fake measurement) | 3 | n/a | n/a | Fake paginator, not a Word comparison |

Results from real documents must be appended here only after they are actually
observed; do not record estimates as measurements.
