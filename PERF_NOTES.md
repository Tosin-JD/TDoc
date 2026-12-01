# Performance Notes

## Phase P0 - Completed

### P0-1: Native TextMeasurer using Paint
- **Status**: Implemented
- **Changes**: Added TypefaceResolver, TextPaintCache, NativeTextMeasurer; extended TextMeasurer with measureWidth and caching
- **Expected**: Faster text measurement vs Compose TextMeasurer; **not yet measured** (no reproducible benchmark results exist in this repository)
- **Acceptance**: Infrastructure ready

### P0-2: Single editable overlay
- **Status**: Implemented (single BasicTextField/TextFieldState overlay)
- **Changes**: Created EditableTextOverlay, replaced EditablePrintOverlay usage in PageView
- **Expected**: Reduced memory/composition nodes, better IME support
- **Acceptance**: Implemented

### P0-3: Pages state without flicker
- **Status**: Implemented
- **Changes**: Replaced produceState with mutableStateOf + LaunchedEffect + delay debounce (200ms)
- **Expected**: No flicker during pagination
- **Acceptance**: Implemented

### P0-4: Stable LazyColumn keys
- **Status**: Implemented
- **Changes**: Added stableKey/documentFingerprint to PageModel, use stableKey in LazyColumn items
- **Expected**: No full re-renders on reflow
- **Acceptance**: Implemented

### P0-5: Clip via DrawScope.clipRect
- **Status**: Implemented
- **Changes**: Replaced nativeCanvas clip with clipRect, added try/catch around render
- **Expected**: Leak-safe clipping
- **Acceptance**: Implemented

### P0-6: Consistent scaling
- **Status**: Implemented
- **Changes**: Created PageScaler, added isDarkMode support to PageView/PrintLayout, consistent scaling logic
- **Expected**: No margin inconsistencies
- **Acceptance**: Implemented

### P0-7: Font fallback / CJK
- **Status**: Infrastructure added
- **Changes**: TypefaceResolver with fallback support
- **Expected**: CJK support ready
- **Acceptance**: Pending font assets

## Phase P0 Summary
- **Files added**: TypefaceResolver.kt, TextPaintCache.kt, NativeTextMeasurer.kt, EditableTextOverlay.kt, PageScaler.kt
- **Files modified**: TextMeasurer.kt, PageModel.kt, PageView.kt, PrintLayout.kt
- **Tests added**: None for the P0 changes; benchmark harness now lives in `:benchmark` (see below)
- **Build**: Main app compilation was not re-verified in this environment; the new `:benchmark` module compiles and its JVM tests pass
- **Next**: Phase P1

## Benchmarks (WF-U15 / WF-U16)

The `:benchmark` module was added with stable `androidx.benchmark:benchmark-macro-junit4`
and a self-contained deterministic fixture generator. Methodology, boundaries,
device setup, and the wake-lock/thermal audit checklist are in
[docs/profiling.md](docs/profiling.md).

### Commands

```bash
# Build / host-side checks (no device needed)
./gradlew :benchmark:assembleDebug :benchmark:testReleaseUnitTest

# Device runs (require a signed release build of :app installed)
./gradlew :benchmark:connectedReleaseAndroidTest
```

### Results template — NOT YET MEASURED

| Scenario | Device / OS / API | Fixture | Median | p95 | Startup / frames | Battery Δ | Max thermal | Notes |
|---|---|---|---|---|---|---|---|---|
| cold open | — | medium-500 | — | — | — | — | — | pending device |
| warm open | — | large_document-10000 | — | — | — | — | — | pending device |
| scroll frames | — | large_document-10000 | — | — | — | — | — | pending device |
| edit (1,000 paragraphs) | — | large-1000 | — | — | harness-only | — | — | pending device |
| save/re-open ODT & DOCX | — | medium-500 / large_document-10000 | — | — | harness-only | — | — | pending device |
| idle control | — | — | — | — | — | — | — | pending device |

All prior "expected" performance figures in this file are design expectations,
not measurements. No speedup, battery delta, or thermal value is claimed here.

### Regression review trigger (manual, not a CI gate)

- Investigate a >15% median regression for the same scenario on the same
  device/build; review qualitative thermal and wake-lock findings from
  `docs/profiling.md` at release time.
- Emulator numbers, if any, must be marked non-representative.
