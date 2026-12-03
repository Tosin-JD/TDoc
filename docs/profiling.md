# Profiling methodology (WF-U15 / WF-U16)

## Status

Harness implemented; **no measurements have been taken in this repository yet**.
There is no device/emulator in the development environment used to add the
`:benchmark` module, so all numbers below are templates. Do not copy them into
release notes as results.

## 1. What the benchmark module is, and is not

`:benchmark` is an **Android library** module. It is deliberately self-contained:

- It does **not** depend on `:app`. An Android application cannot be consumed as
  a library dependency, and adding app-side hooks was outside the scope of this
  work.
- Macrobenchmark drives the **installed release build** of
  `com.tosin.docprocessor` as an external target package (`packageName` on
  `measureRepeated`). UiAutomator is used for foreground and scroll assertions.
- `BenchmarkFixtures` generates seeded text and minimal ZIP containers with
  `java.util.zip`. These are deterministic timing payloads, **not valid
  DOCX/ODT files** and not output of the production writers.
- Consequently:
  - **Real app metrics**: cold/warm startup, time to first frame, and dropped
    frames during print-layout scrolling.
  - **Harness-only metrics**: per-edit latency, full vs incremental pagination
    estimates, and fixture save/re-open time (median + p95 via `System.nanoTime()`).
  - **Stage timings exist but are unmeasured**: production `parse`, `layout`,
    and `write` stages are timed in-app by `core/perf/StageTimer` (wired into
    `DocumentLifecycle`/`DocumentSaveAs`/`FileManipulation` and
    `LayoutCoordinator`) and exercised on-device by
    `app/src/androidTest/.../perf/StageTimingInstrumentedTest.kt`, which logs
    per-stage count/median/p95 under `TDocBenchmark`. No run has been recorded
    yet, and a true production export-to-URI round trip is still harness-only.

The correctness assertions that *are* enforced:

| Harness | Assertion |
|---|---|
| `OpenDocumentBenchmark` | Target app reaches foreground; fixture element count/hash consistent. |
| `EditBenchmark` | 1,000 paragraphs appended; final text hash matches fixture; undo stack depth matches; full and incremental page estimates agree at every edit. |
| `SaveExportBenchmark` | Written bytes re-open as a ZIP; manifest element count/hash match; output size unchanged. |
| `PowerSampler` scenarios | Workload completed and at least two power samples collected. |

## 2. Stable APIs and build configuration

- `androidx.benchmark:benchmark-macro-junit4:1.5.0` (stable catalog entry
  `androidx-benchmark-macro-junit4`). No `@OptIn`, no experimental benchmark
  flags, no custom `ExperimentalConfig`.
- `MacrobenchmarkRule` is imported from `androidx.benchmark.macro.junit4`.
- `CompilationMode.DEFAULT`, `StartupMode.COLD` / `WARM`, `StartupTimingMetric`,
  and `FrameTimingMetric` are the only metric/config APIs used.
- `minSdk = 26`, `compileSdk = 36`, release-like `testBuildType = "release"`.
  Library build types have no `debuggable` DSL property in AGP 9, so the
  generated androidTest APK is made non-debuggable through
  `androidComponents.beforeVariants { it.androidTest?.debuggable = false }`.
- Power sampling uses `ACTION_BATTERY_CHANGED`, `PowerManager.currentThermalStatus`
  on API 29+, and `ActivityManager.memoryClass` / `Build` for device metadata.
  Receivers are unregistered and scheduled work cancelled in `finally` blocks.
- No document-processing dependency (no POI, docx4j, etc.) was added.

## 3. Device preparation

1. Use a **physical low-end device** as the primary target (2 GB-class RAM,
   Android 8/API 26 or later). Emulators are acceptable only as a smoke test and
   their power/thermal numbers must be labelled **non-representative**.
2. Install a **release-signed** build of the app. The repository's `release`
   build type has no signing configuration, so `app-release-unsigned.apk` cannot
   be installed directly; produce a signed release APK via your normal release
   pipeline / Android Studio signing before benchmarking.
3. Disable battery saver, force a fixed screen brightness, enable Airplane Mode
   (unless a network scenario is being measured), and close background apps.
4. Let the device cool to room temperature. If the device reports elevated
   thermal status at the start, stop, wait for cooldown, and rerun; never compare
   a throttled run with a cool run.
5. Keep the device on battery for battery-delta runs. If it must be plugged in,
   record `chargingSamples` and treat `batteryDelta` as **not representative**.

## 4. Commands

```bash
# Build (no device needed)
./gradlew :benchmark:assembleDebug \
          :benchmark:compileReleaseAndroidTestKotlin \
          :benchmark:testReleaseUnitTest

# Install a signed release build of :app first (see step 2 above), then:
./gradlew :benchmark:connectedReleaseAndroidTest

# Single classes / scenarios, e.g.:
./gradlew :benchmark:connectedReleaseAndroidTest \
  --tests 'com.tosin.docprocessor.benchmark.OpenDocumentBenchmarkTest'

# JVM-only checks (fast, no device):
./gradlew :benchmark:testReleaseUnitTest
```

Macrobenchmark results are emitted to Logcat under `TDocBenchmark` and to the
instrumentation output / `benchmark/build/outputs/`. Capture with:

```bash
adb logcat -s TDocBenchmark:I | tee benchmark-run-$(date +%Y%m%d-%H%M%S).log
```

`testBuildType = "release"` means the connected task is
`:benchmark:connectedReleaseAndroidTest` (not `connectedDebugAndroidTest`).

## 5. Result template (copy into PERF_NOTES.md)

| Field | Value |
|---|---|
| Date / commit | YYYY-MM-DD, `<sha>` |
| Device / profile | e.g. `detected-api26-1792MB-arm64-v8a`; nearest `LOW_END_API_26` |
| OS / API / ABI | e.g. Android 8.1 / 26 / arm64-v8a |
| RAM class / battery health | `ActivityManager.memoryClass` MB / note if degraded |
| Target app build | signed release, version `<v>` |
| Benchmark build | `:benchmark` release, macro 1.5.0 |
| Thermal at start / max | `THERMAL_STATUS_*` or N/A (API < 29) |
| Charging samples / representative? | n / yes-or-no |
| Scenario | cold open / warm open / scroll / edit / save / power / idle |
| Fixture | `medium-500` / `large-1000` / `large_document-10000` |
| Median / p95 | ms (from Logcat or Macrobenchmark output) |
| Startup time (if applicable) | ms, from `StartupTimingMetric` |
| Dropped frames / frame duration | from `FrameTimingMetric` |
| Battery delta | % (end − start), or N/A |
| Observations | noise, throttling, UI surprises, assertion failures |

Record **ranges across several runs**, not a single best number. Flag any run
where an assertion failed as invalid rather than reporting its timing.

## 6. Thermal-throttled repeat (manual)

1. Run the scenario once and note max thermal status.
2. If max status is above `THERMAL_STATUS_NONE`, put the device aside until it
   cools; do not run a "cool" comparison immediately.
3. Repeat after cooldown and record both runs separately with the starting
   thermal status. Never average throttled and cool runs together.

## 7. Wake-lock / background-work audit (manual, not yet performed)

No device was available in this environment, so no audit results exist yet.
On a device, after an export / benchmark run, check:

```bash
adb shell dumpsys power | grep -i 'wake lock'
adb shell dumpsys activity services com.tosin.docprocessor
adb shell dumpsys jobscheduler | grep -i com.tosin.docprocessor
```

Expected: no partial wake lock held by `com.tosin.docprocessor` after work
finishes, no unnecessary foreground service, and export/WorkManager jobs finish
promptly with constraints. Record findings here. Fix only concrete leaks, and
do so through the existing ViewModel/WorkManager paths rather than profiling
code. The benchmark harness itself takes no wake locks.

## 8. Release review checklist (qualitative; no CI numeric gate)

- [ ] No sustained max thermal status during a two-minute edit/scroll session.
- [ ] Battery delta is not materially worse than the idle control under the same
      conditions; charging runs are excluded from this comparison.
- [ ] Cold-open and frame-metric regressions are investigated before release.
      Suggested review trigger: >15% median regression on the same device/build,
      but this is a human review prompt, not an automated gate.
- [ ] Wake-lock and background-work audit shows no leaks.
- [ ] Results in PERF_NOTES.md include device, OS, build, fixture, and range.
- [ ] Emulator results are explicitly marked non-representative.

## 9. Known limitations / follow-ups

- `StageTimingInstrumentedTest` now covers production `parse` / `layout` /
  `write` stage samples via `core/perf/StageTimer`; it still needs a device
  run before medians/p95 can be quoted, and incremental-vs-full paginate
  split timing is not separately instrumented.
- Once production timing is stable, consider a baseline profile generated from
  these traces and re-measured each release (optional phase 2).
- `PowerProfileBenchmark.IDLE` only sleeps for a few seconds; it is a short
  drift control, not a long battery-life study.
