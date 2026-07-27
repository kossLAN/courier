# Dependency decisions

## Phase 6 updater UI dependencies

`feature/settings` declares Activity Compose and Lifecycle Compose directly
for the unknown-app-sources result contract and its route-level ViewModel
collection. These are existing AndroidX dependencies already used by the app
and other feature modules; no new third-party library was added. GitHub release
JSON uses the existing kotlinx.serialization stack, networking uses the
existing OkHttp client, and installation uses the platform `PackageInstaller`.

All coordinates are centralized in `gradle/libs.versions.toml`. Runtime
dependencies are guarded per module by committed Dependency Guard baselines.
Any future dependency addition must update the affected baseline and explain
why an existing Kotlin, AndroidX, or project API is insufficient.

The phase-zero dependencies have these roles:

- Android Gradle Plugin and Kotlin provide the Android/K2 build.
- Compose BOM, UI, Material 3, tooling previews, and Activity Compose provide
  the fixed native UI stack and the theme showcase.
- Hilt and KSP establish the dependency-injection convention used by app,
  data, and feature modules.
- Spotless with ktlint is the sole formatter.
- detekt and compose-rules enforce Kotlin, coroutine, complexity, and Compose
  conventions.
- Konsist enforces source dependency boundaries that the Gradle graph cannot
  express.
- Dependency Guard makes every production dependency graph change explicit.
- JUnit Jupiter and Kotest establish the pure-JVM test platform required by the
  porting-oracle strategy.
- OkHttp is the JMAP, blob, and session-discovery transport. MockWebServer is
  its protocol-test peer and is test-only.
- kotlinx.serialization provides typed JMAP envelopes while retaining
  `JsonObject` passthrough fields for JSContact and JSCalendar.
- kotlinx.coroutines makes OkHttp calls cancellable and main-safe without
  introducing Android dependencies into `core/jmap`.
- Room provides the per-account offline cache. Its KSP compiler and schema
  export plugin keep SQL verification incremental and commit each schema for
  migration tests; Room is confined to `core/database`.
- AndroidX Test Core, Room Testing, and Robolectric are test-only dependencies
  used to validate DAOs and migrations on the JVM without requiring a device.
  JUnit 4 and JUnit Vintage are test-only compatibility pieces because
  Robolectric's supported runner is JUnit 4 while the repository otherwise
  executes tests on the JUnit Platform.
- `core/ui` depends on the in-repository `lib/emailhtml` sanitizer so the
  hardened email WebView can sanitize at its final rendering boundary rather
  than trusting feature callers.
- Paparazzi 2.0.0-alpha05 is the current upstream release compatible with the
  repository's pre-AGP-9 toolchain and Compose 1.11 generation. It provides
  deterministic JVM screenshot verification for the Phase 2 inbox and thread
  surfaces.
- WorkManager persists the Phase 3 periodic sync and outbox replay triggers
  across process death and device reboot while enforcing Android's network
  constraints and retry backoff. AndroidX Hilt Work supplies the official
  assisted-injection bridge so workers reuse the account-session graph instead
  of constructing parallel clients or databases.
- Firebase Messaging is the Android transport required by the existing hosted
  push relay. Only data messages are accepted by the service; all JMAP and
  notification work is transferred to an expedited WorkManager request.
- AndroidX Core supplies `NotificationCompat`, immutable intent helpers, and
  notification permission checks across supported Android versions.
- AndroidX Benchmark Macro, the Baseline Profile Gradle plugin, AndroidX Test
  Runner/JUnit, and UI Automator are confined to the `benchmark` test module.
  They generate startup profile rules and measure the release-like app from a
  separate process; none ship as application runtime code.
- Navigation Compose 2.9.8 is the stable AndroidX navigation release used for
  serializable, type-safe destinations and process-restorable feature graphs.
  It replaces activity-local Boolean destination state and is required by the
  architecture fixed in `PLAN.md`.
- OkHttp SSE uses the authenticated per-account OkHttp transport for foreground
  JMAP state-change events. AndroidX Lifecycle Process exposes whether the app
  process is foregrounded so those long-lived streams and their five-second
  state-token fallback stop when the app is backgrounded.
- The app declares kotlinx.coroutines directly because its favicon loader owns
  an injected I/O dispatcher; it does not rely on a transitive coroutine
  dependency from another Android library.
