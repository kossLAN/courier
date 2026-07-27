# AGENTS.md

Guidance for AI agents and humans working on this codebase. Follow it. When a
rule here conflicts with your instinct, the rule wins; if the rule is wrong,
change the rule in a dedicated PR, not silently.

## What this is

Native Android (Kotlin/Jetpack Compose) JMAP client for Stalwart servers:
mail, calendar, contacts, files, and Sieve filters. Multi-account (max 5),
offline-first with an optimistic outbox, FCM push via a relay, sideloaded with
a self-updater from GitHub Releases. Package id `dev.kosslan.mail`.
License AGPL-3.0-only. It is a ground-up rewrite of an Expo/React Native app
([bulwarkmail/native](https://github.com/bulwarkmail/native)); the RN code is
the **behavioral** reference, not the style reference. See PLAN.md for the
full architecture and roadmap.

**Non-goals:** S/MIME, plugins, custom user themes (deliberately de-scoped),
iOS, Play Store distribution, non-Stalwart server certification.

## Commands

    ./gradlew check              # everything: format, detekt, lint, konsist, all JVM tests
    ./gradlew spotlessApply      # fix formatting (the only sanctioned formatter)
    ./gradlew test               # JVM unit tests (incl. Robolectric + Paparazzi verify)
    ./gradlew :lib:sieve:test    # one module's tests (fastest loop)
    ./gradlew recordPaparazzi    # re-record screenshot goldens (own commit, explain why)
    ./gradlew integrationTest    # needs `docker compose -f docker/docker-compose.yml up -d`
    ./gradlew assembleDebug      # installable debug APK

Run `./gradlew check` before declaring any task done. Do not push code that
fails it.

## Architecture map

    app/             wiring, MainActivity, NavHost, FCM service, deep links, DI root. Thin.
    core/common      AppResult/AppError, dispatchers, clock, logging. Pure JVM.
    core/model       cross-feature domain types. Pure JVM.
    core/jmap        JMAP protocol + OkHttp + auth + mTLS + stalwart/ quirks. Pure JVM, no android.*
    core/database    Room, one DB file per account. Entities/DAOs internal to its API surface.
    core/datastore   settings DataStore.
    core/data        repositories, AccountSessionManager, CredentialStore, sync engine,
                     outbox, push registration, workers. The hardest code lives here.
    core/ui          theme tokens, design-system composables, EmailWebView.
    lib/*            pure-JVM ported libraries: sieve, vcard, jscalendar, emailhtml.
    feature/*        auth, mail, calendar, contacts, files, settings.

Rules (Konsist-enforced — violations fail CI):

- Features depend on `core/ui`, `core/data`, `core/model`, `core/common`
  only. Never on other features, never on `core/jmap` or `core/database`.
- Features never import `okhttp3` or `androidx.room`. They talk to repository
  interfaces exposed by `core/data`.
- Wire DTOs stay in `core/jmap`; Room entities stay in `core/database`; only
  `core/data` maps wire ↔ entity ↔ domain. Never let a DTO reach a composable.
- `lib/*` and `core/jmap` must compile without the Android SDK.

Where things go: new server method → `core/jmap`. New table → `core/database`
+ migration + migration test. New screen → its feature module. Pure logic
with an RN counterpart → the matching `lib/*`. Shared visual component →
`core/ui`, only once two features need it.

## Structure and reuse

These rules adapt the useful structural practices from
[Proton Mail Android](https://github.com/ProtonMail/android-mail) (reviewed at
`372655c`): feature ownership, explicit layer boundaries, narrow UI models,
grouped Compose actions, ADRs, automated checks, and review-sized changes.
Proton is a reference, not a template. This project's module map and stricter
file-size limits remain authoritative; do not copy Proton-specific services,
branding, or module proliferation.

### Organize by ownership

- Organize feature code by user flow, then responsibility. For example,
  `feature/mail` should converge on packages such as `inbox/`, `thread/`,
  `compose/`, `scheduled/`, and `navigation/`, with each flow owning its
  route, screen, state, ViewModel, and private UI pieces. Do not keep growing
  a flat feature package.
- Create packages because a cohesive group exists, not to pre-build an empty
  architecture. A package named `utils`, `helpers`, `misc`, or `common` is a
  warning that ownership has not been decided.
- `app` composes features and owns process-level Android entry points. It must
  not absorb feature behavior. Feature presentation stays in `feature/*`;
  protocol, persistence, and repository behavior stay in their mapped core
  modules.
- Keep dependency direction visible: UI state may depend on domain models;
  domain code must not depend on UI models. Network DTOs and database entities
  are mapped at their existing boundaries, not opportunistically in a screen.
- Mirror production packages in tests. Keep fixtures and test builders beside
  the layer whose vocabulary they use; promote them to shared test support only
  when multiple modules consume them.
- Default to `private` or `internal`. Expose the smallest feature surface
  needed by navigation or another allowed consumer. Do not re-export an entire
  module to save a few imports.

### Deduplication and abstraction threshold

- Search the owning module before adding a model, mapper, formatter, component,
  or extension. Prefer extending the existing owner over creating a parallel
  implementation with slightly different naming.
- A business rule, protocol normalization, security decision, date/address
  formatter, or domain-to-UI mapping has one canonical implementation. If the
  same decision appears in a second place, centralize it in the narrowest
  owning layer and test it there.
- Do not abstract coincidentally similar UI. Generalize after two real callers
  need the same behavior or visual contract, not because a second caller might
  exist later. Shared components must accept domain-neutral inputs and must not
  know feature repositories or ViewModels.
- **Avoid single-use helper functions.** A private helper called from only one
  production site should normally be inlined when it merely renames an
  expression, forwards parameters, or hides a short branch. Extraction is
  justified only when it creates a real boundary: independently testable
  logic, resource/lifecycle ownership, a security or protocol invariant,
  required Compose recomposition scope, or compliance with the function-size
  limits. The reason must be obvious from the name and responsibility.
- Do not replace duplication with indirection that is harder to read. Avoid
  one-line forwarding use cases, repositories, mappers, controllers, and
  wrappers. A use case earns a type when it owns policy, combines sources,
  coordinates a transaction, or is reused. A mapper earns a type when it
  defines a layer boundary or has independently testable rules.
- Do not create speculative interfaces. Interfaces are for architectural
  boundaries, multiple implementations, or meaningful test substitution—not
  for every class. Repository interfaces remain required at the `core/data`
  boundary.
- Prefer direct Kotlin and standard-library operations over micro-abstractions.
  Extensions must describe a natural operation on their receiver, live beside
  the owning concept, and be reused; they are not a way to disguise unrelated
  utility code.
- Keep constants and design tokens canonical. Do not repeat dimensions,
  animation timings, MIME names, mailbox roles, or JMAP property strings across
  files. Put them in the narrowest existing owner, not a global constants bag.
- Delete obsolete paths after a migration. Compatibility adapters require a
  named caller, an exit condition, and a test; "might still be used" is not a
  reason to retain duplicate behavior.

### File and API shape

- One file has one primary reason to change. Keep a primary type with its small
  sealed hierarchy, closely related value types, or private implementation
  details; do not enforce one declaration per file when it scatters a single
  concept.
- Name files after the behavior or primary type they own. Avoid generic files
  such as `Helpers.kt`, `Extensions.kt`, `Components.kt`, or `Models.kt`.
  Names like `CalendarWriteMappers.kt` are acceptable only for a cohesive set
  of mappings at one explicit boundary.
- Split by responsibility, not by line-count theater. Moving a single-use
  helper to another file does not improve structure. When a file approaches
  the size ceiling, extract a cohesive state machine, mapper, controller, or
  reusable UI component with its own tests.
- Keep constructors and public functions narrow. If a class needs a long list
  of unrelated dependencies, its ownership is too broad. If several values
  always travel together and form a domain concept, model that concept; do not
  introduce parameter bags solely to shorten a signature.
- Significant dependency-direction, persistence, sync, security, or
  cross-feature decisions get a short ADR under `docs/adr/`. Record context,
  decision, alternatives, and consequences. Small implementation choices do
  not need an ADR.
- Keep changes reviewable. Aim for no more than roughly 500 changed production
  lines per logical change. Split larger work by independently testable
  behavior, never into partially working architectural layers. Generated code,
  fixtures, migrations, and intentional formatting are excluded from the
  guideline.

## Code conventions

- Formatting is ktlint via Spotless. Never hand-format against it; never
  disable a rule inline.
- `allWarningsAsErrors` is on. Fix warnings, don't suppress. Any `@Suppress`
  needs a same-line comment saying why.
- **Size guideline:** files ≤ ~400 lines, functions ≤ ~60 lines, composables
  ≤ ~100 lines (detekt enforces the hard ceilings). If you're about to blow
  past it, split by responsibility *before* writing more. The RN app's
  1,400-line store files are the anti-pattern this repo exists to avoid.
- **Errors:** repository functions return typed results (`AppError` sealed
  hierarchy in `core/common`) — no exceptions across module boundaries for
  expected failures (network down, auth expired, server rejection).
  Exceptions are for bugs. Never swallow: map it or log-and-map.
- **Coroutines:** inject dispatchers (never hardcode `Dispatchers.IO`); no
  `GlobalScope`; suspend functions for one-shot, `Flow` for streams, never
  both for the same thing; `viewModelScope` in ViewModels, worker scope in
  workers, the per-account `AccountSession` scope for sync/SSE/outbox.
  Room and OkHttp calls are main-safe by construction — do not wrap DAO calls
  in `withContext(IO)`.
- **Compose:** stateless composables + state hoisting. A composable takes a
  UiState (or slice) and callbacks; only route-level `*Route` entry functions
  touch a ViewModel, navigation controller, or effect collection. `*Screen`
  functions are stateless and previewable. `Modifier` is the first optional
  parameter. No business logic or domain mapping in composables. When a
  composable needs three or more related callbacks, prefer one typed event
  sink or a nested `Actions` contract; do not create an action wrapper for one
  or two callbacks. Every nontrivial composable gets a `@Preview` (light +
  dark).
- **ViewModels:** one per screen, expose a single `StateFlow<XxxUiState>`
  (immutable data class) + a one-shot effects channel. No Android framework
  types (Context, View) in ViewModels.
- **Naming:** `XxxRepository` (interface, core) / `DefaultXxxRepository`
  (impl), `XxxDao`, `XxxEntity` (Room), `XxxDto` (wire), plain domain names
  for models. Composables are PascalCase nouns.
- **KDoc:** required on all public API of `core/*` and `lib/*` (explicit API
  mode is on there), and on any code whose *reason* isn't obvious — especially
  every Stalwart workaround (see below). Don't KDoc self-evident code.
- Strings: user-visible text goes in `strings.xml` from day one. Hardcoded
  literals fail lint. Plurals use `<plurals>`, never `if (n == 1)`.

## Testing requirements

- **Porting-oracle rule:** any library ported from the RN app
  (`bulwark-native/src/lib`, `src/api`, `src/stores` behaviors) must have its
  vitest suite translated to JUnit *first* — same test names, same fixture
  data — red before porting, green after. Never port a lib and "add tests
  later". Fixtures (e.g. `.sieve` files) are copied verbatim into
  `src/test/resources`.
- New logic in `core/data` (sync/outbox), `core/jmap`, `lib/*`: unit tests
  are mandatory, in the same PR.
- Every Room schema change ships a migration + `MigrationTestHelper` test.
- Every Stalwart quirk handled in code gets a fixture-backed regression test
  whose name states the quirk.
- Bug fixes start with a failing test reproducing the bug.
- UI: critical-flow Compose tests and Paparazzi goldens exist for main
  screens; if your change alters a golden intentionally, re-record in a
  separate commit and say why in the message.

## Stalwart protocol gotchas — DO NOT "FIX" THESE

This app targets Stalwart, which deviates from JMAP RFCs/drafts in known
ways. The code contains deliberate workarounds, isolated in
`core/jmap`'s `stalwart/` package, each commented at the site and covered by
a regression test. If one looks wrong, check the test name and this list
before touching it.

- **Session URLs:** Stalwart self-reports container-internal origins in
  apiUrl/downloadUrl/uploadUrl/eventSourceUrl. We rewrite the origin with
  string operations, preserving the RFC 6570 `{templates}` intact.
- **Email filters:** never merge a FilterCondition and a FilterOperator into
  one object — Stalwart silently drops the operator's conditions. Wrap in an
  explicit `AND`.
- **Calendar filters:** use singular `inCalendar` conditions (one id each),
  OR-ed. The plural `inCalendars` fails the whole query with
  `unsupportedFilter`. `after`/`before` are rejected too — date filtering is
  client-side.
- **Recurrence properties:** Stalwart (JSCalendar 2.0) uses singular
  `recurrenceRule` / `excludedRecurrenceRule`. Requesting the RFC 8984 plural
  names returns nothing and repeating events vanish. Normalize to plural
  arrays on read (accept both shapes), write back singular; empty list becomes
  explicit `null` so "remove recurrence" round-trips.
- **Recurrence expansion:** synthetic ids from server-side expansion are NOT
  mutable. We fetch raw events and expand occurrences client-side
  (`lib/jscalendar`).
- **Time zones:** always send the device IANA `timeZone` argument on
  CalendarEvent query/get; otherwise Stalwart interprets floating events and
  LocalDateTime filters as UTC.
- **Calendar admin:** `isDefault` is read-only — set the default via the
  `onSuccessSetIsDefault` request argument. Deleting a non-empty calendar
  needs `onDestroyRemoveEvents`.
- **Scheduling:** pass `sendSchedulingMessages` on event create/update/delete
  with participants so iMIP mail goes out; RSVP = JSON-Pointer patch of the
  participant's `participationStatus` (mind `~0`/`~1` escaping). Participants
  may carry `calendarAddress` (a `mailto:` URI) instead of `sendTo`.
- **Contacts:** ContactCard/query does not support `sort`. Sort client-side.
- **Blob upload:** the response is either flat `{blobId,…}` or nested
  `{[accountId]: {blobId,…}}` depending on Stalwart version. Parse both.
  Always send an explicit Content-Length (no chunked encoding) — Stalwart
  behind nginx rejects chunked uploads.
- **Files:** list with `FileNode/get ids:null`, never `FileNode/query` — the
  query omits folder nodes and folders become invisible. Request
  `shareWith`/`myRights` explicitly. A folder is a FileNode with
  `blobId: null`; the old "empty-blob directory" trick is a legacy bug — do
  not use it. Stalwart v0.16.7 returns an explicit `type: null` for those
  folders; normalize it to the default binary media type on read. Shared
  accounts sometimes advertise no capabilities; gate features tolerantly.
- **Push:** Stalwart emits ONE PushVerification per account per ~60s, always
  for the oldest unverified subscription — stale subscriptions starve new
  ones forever. Registration must be single-flight, per-account verifications
  serialized, and stale subscriptions reaped by `deviceClientId` only when
  the relay's `/api/push/active/{id}` reports them dead. You cannot read a
  subscription's verified state or URL back over JMAP.
- **Sieve:** scripts live on the RFC 9661 sieve account; fall back to the
  mail account id when none is advertised (Stalwart reuses the same id).
  Bulwark-authored scripts carry an `@metadata` JSON block; foreign scripts
  (Roundcube/Nextcloud/hand-edited) are parsed best-effort into read-only
  external rules or preserved opaquely — NEVER rewrite content outside the
  managed block. Stalwart also generates metadata-less vacation-only scripts;
  the parser detects them specially. The server-managed `vacation` script is
  only mutable via `VacationResponse/set`.
- **Stalwart extensions:** account security (password change, app passwords,
  API keys, TOTP) uses `x:*` methods under the `urn:stalwart:jmap`
  capability. Stalwart v1.0 may advertise that capability only inside the
  signed-in account's `accountCapabilities`, not the session-global map; gate
  on either location.

New quirk discovered? Isolate it in the `stalwart/` package (or the relevant
lib) behind a well-named unit, comment the *why* with the Stalwart version,
add a fixture regression test, and append it to this list.

## Definition of done — every change

- [ ] `./gradlew check` passes locally (format, detekt, lint, konsist, tests)
- [ ] New/changed logic has tests (see Testing requirements)
- [ ] No new warnings, no unexplained `@Suppress`
- [ ] New abstractions own real policy, a real boundary, or multiple callers;
      single-use forwarding helpers are inlined
- [ ] Touched code stays in its owning flow and layer; no new generic utility
      bags or parallel implementations
- [ ] User-visible strings externalized; plurals via `<plurals>`
- [ ] Screens checked in light AND dark theme (previews or screenshots)
- [ ] DB changes have a migration + test
- [ ] Stalwart workarounds commented + regression-tested
- [ ] Commit message says what and why; goldens re-recorded separately

## Do NOT

- Add a dependency without updating the dependency-guard baseline and stating
  the justification in the PR/commit. Prefer stdlib/AndroidX over new deps.
- Suppress lint/detekt without an inline reason comment.
- Commit secrets, keystores, tokens, or real account fixtures. Fixture data
  must be synthetic.
- "Simplify" a Stalwart workaround, the push registration choreography, the
  Sieve external-rules preservation, or the sync/outbox semantics — they
  encode server behavior, not style preferences. Tests name them; read the
  test before touching the code.
- Weaken the mail HTML sanitizer or WebView settings (JS stays off in the
  reader, network loads gated by the remote-content setting, navigation
  intercepted). Any sanitizer change requires running the mXSS corpus tests.
- Create God-files. Split before 400 lines, not after 1,400.
- Bypass repositories: no `okhttp3`/Room imports in feature modules.
- Store credentials anywhere but `CredentialStore` (Keystore-encrypted file);
  never in Room, DataStore, or logs.
- Edit locale files other than `values/strings.xml` by hand — translations
  are imported via `tools/l10n`.
