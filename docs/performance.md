# Startup performance

The `benchmark` module owns the release-like Macrobenchmark and Baseline
Profile generator. The app's `benchmark` variant is non-debuggable, uses the
release dependency graph, and is signed with the debug key only so local and CI
devices can install it.

## Baseline Profile

`app/src/main/baseline-prof.txt` contains a reviewed startup seed for the
application, activity, root ViewModel/theme, and authenticated or
unauthenticated first destination. AndroidX library profiles are merged into
the APK automatically.

Regenerate the app-owned rules on a connected release device:

```bash
./gradlew :app:generateBaselineProfile
```

The generated rules must replace the startup seed after review. Profile
generation includes startup profile rules so the Baseline Profile plugin can
also optimize dex layout.

## Cold-start regression gate

`ColdStartupBenchmark` measures ten cold starts with the Baseline Profile
required. Nightly CI runs the benchmark on a physical device registered with
the `android-benchmark` self-hosted label. Android's benchmark JSON and Perfetto
traces are archived on every run.

The build fails when the slowest reported median
`timeToInitialDisplayMs` exceeds 1,500 ms:

```bash
python3 tools/benchmark/verify_benchmark_budget.py \
  --budget-ms 1500 path/to/*benchmarkData.json
```

The parser has a source-level unit test and deliberately ignores unrelated
metric medians.

Android recommends physical hardware for actionable measurements because an
emulator shares host resources. This checkout can assemble both benchmark APKs
and confirms the Baseline Profile is compiled into the app. The API 35
Gradle-managed device covers functional critical flows, but the current host
has no physical Android device, so it cannot produce a trustworthy timing
number.
