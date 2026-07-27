# PLAN.md — Native Android Kotlin rewrite of Bulwark Mobile

## 1. Context & goals

[Bulwark Mobile](https://github.com/bulwarkmail/native) is an Expo/React Native
(SDK 54) JMAP client for [Stalwart](https://stalw.art) mail servers: mail,
calendar, contacts, files, and Sieve filters. It works, but it carries
structural debt — a singleton JMAP client with per-account credential swapping
that forces race guards into every store, 1,400-line God-files, a WebView-heavy
UI, and an RN/Expo toolchain. This project rewrites it as a **native Android
Kotlin app** with clean architecture as the explicit top priority.

**Fixed decisions:**

- **Identity**: own app, package id `dev.kosslan.mail`, own GitHub repo and
  Releases feed for the sideload updater. License **AGPL-3.0-only** (the app
  derives from Bulwark's AGPL code and behavior).
- **Scope**: mail, calendar, contacts, Sieve
  filters, ~24 settings panes, multi-account (max 5) + unified inbox — phased
  so mail is daily-usable early.
- **Stack**: Kotlin 2.x (K2, KSP), Jetpack Compose (Material 3), Hilt, Room,
  OkHttp + kotlinx.serialization, WorkManager, Coroutines/Flow.
  minSdk 26, target/compile SDK 36.
- **Push**: FCM data messages via the existing bulwarkmail hosted relay
  (`https://notifications.relay.bulwarkmail.org`), same wire protocol,
  user-overridable relay URL.

**Non-goals**: S/MIME, plugins, custom user themes (all three are stubs in the
RN app — de-scoped), iOS, Play Store distribution, non-Stalwart server
certification.

**Known RN gaps fixed in this rewrite:**

- No compose draft autosave (RN only prompts "Discard draft?") → local draft
  autosave that survives process death.
- Calendar recurrence edit-scope (this / this-and-future / all) collapsed to
  "all" (TODO in RN) → implemented properly.
- Contacts/calendar caches are not per-account in RN (reset on switch) →
  per-account everywhere.
- Undo-send is an in-memory timer in RN → WorkManager-backed, survives death.

**Behavioral reference**: the RN source at `github.com/bulwarkmail/native`
(clone locally when porting begins; paths below are cited as
`bulwark-native/src/...`). Its vitest suites are **porting oracles** — see §9
and AGENTS.md.

## 2. Module structure

Multi-module, deliberately coarse: modules exist to enforce dependency
direction and keep pure logic JVM-testable, not to shard the UI.

```
app/                      wiring, MainActivity, NavHost, FirebaseMessagingService, deep links, DI root
build-logic/convention/   convention plugins (AndroidLibrary, KotlinJvm, ComposeFeature, Hilt)
core/common               (JVM) AppResult/AppError, dispatcher qualifiers, logging facade, clock
core/model                (JVM) cross-feature domain types (Account, MailboxNode, EmailSummary, …)
core/jmap                 (JVM) JMAP client, wire DTOs, session, auth, SSE, blobs, stalwart/ quirks pkg
core/database             Room entities/DAOs — one database file per account
core/datastore            settings DataStore (kotlinx.serialization JSON)
core/data                 repositories, AccountSessionManager, CredentialStore, SyncEngine,
                          outbox, push registration, @HiltWorker workers
core/ui                   M3 theme (light/dark palettes, density, font scale), design-system
                          composables, locked-down EmailWebView renderer
lib/sieve                 (JVM) Sieve parser/generator + @metadata round-trip
lib/vcard                 (JVM) vCard 3/4 <-> JSContact + duplicate detection
lib/jscalendar            (JVM) recurrence expansion, recurrence utils, calendar layout math, iCal parsing
lib/emailhtml             (JVM) HTML sanitizer, compose-html quoting, editor document builder
feature/auth              login (password / OAuth handoff / QR pairing), add account
feature/mail              list, thread, compose, search, scheduled, unified inbox, source view
feature/calendar          month/week/agenda, events, RSVP, tasks, subscriptions
feature/contacts          list/detail/edit/groups/import-export
feature/settings          ~24 panes incl. Sieve rule builder, account security, updater
tools/l10n                one-shot RN locales/*.json -> values-*/strings.xml converter
```

**Dependency rules** (enforced by the Gradle graph + Konsist tests; violations
fail CI):

- `lib/*`, `core/common`, `core/model` depend on nothing internal.
- `core/jmap` → `core/common` only. Never sees Room or Android.
- `core/database`, `core/datastore` → `core/model`, `core/common`.
- `core/data` → everything in `core/` + `lib/`. It is the **only** module that
  maps wire ↔ entity ↔ domain.
- `feature/*` → `core/ui`, `core/data`, `core/model`, `core/common`. Features
  never depend on each other, and never on `core/jmap` or `core/database`
  directly.
- `app` → all features + `core/data`.
- `lib/*` and `core/jmap` must compile without the Android SDK (their RN test
  suites become millisecond-fast plain JUnit runs, and Android types
  structurally cannot leak into protocol/logic code).

## 3. Layer conventions

- **One screen pattern everywhere**: stateless `XxxScreen(uiState, onEvent)` +
  Hilt `XxxViewModel` + immutable `XxxUiState` data class + sealed
  `XxxUiEvent`. One-shot effects (navigation, snackbars, intents) via
  `Channel<XxxEffect>` collected with `repeatOnLifecycle`. ViewModels observe
  repositories as `Flow` and `stateIn(viewModelScope, WhileSubscribed(5s), …)`;
  they never touch `core/jmap` types.
- **Navigation**: Compose Navigation with typed `@Serializable` routes, one
  nested graph per feature, assembled in `app/`. Top-level Mail, Calendar,
  Contacts, and Settings destinations are available from the Mailboxes menu.
  Deep links: notification taps (validated) and the OAuth callback scheme.
- **Errors — the boundary rule**: `core/jmap` throws typed exceptions
  (`AuthenticationException`, `NetworkException`, `RateLimitException`,
  `MethodErrorException`, `ProtocolException`). `core/data` is the exception
  firewall: public repository functions return `AppResult<T>`
  (`Success`/`Failure(AppError)`; `AppError` mirrors the exception taxonomy
  plus `Offline` and `Conflict`). Flows never throw to collectors. UI maps
  `AppError` → localized text via one `AppError.toUiMessage()` in `core/ui`.
- **Coroutines**: each signed-in account owns an `AccountSession` with its own
  `CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName(accountId))`
  — all sync, SSE, and outbox work for the account runs there; cancelling it on
  removal cleans everything up. `viewModelScope` for UI-initiated work only.
  Anything that must survive process death goes through WorkManager. No
  `GlobalScope`. Dispatchers injected via qualifiers, never named directly.

## 4. JMAP client (`core/jmap`)

- **Per-account client instances**, created by a factory and owned by
  `AccountSessionManager` in `core/data`. This is the primary structural fix
  over the RN singleton-with-credential-swapping, which forced
  `jmapClientServesActiveAccount` race guards into every store and made the
  unified inbox reimplement session discovery from scratch.
- **Request DSL** — typed `JmapMethod<Args, Response>` objects carrying wire
  name + required capability URNs; the builder assigns call ids, collects the
  `using` union, supports back-references:

  ```kotlin
  val resp = client.request {
      val q = call(EmailQuery, EmailQueryArgs(accountId, filter, sort, position, limit = 25, calculateTotal = true))
      call(EmailGet, EmailGetArgs(accountId, idsRef = q.ref("/ids"), properties = SUMMARY_PROPS))
  }
  ```

  A `MethodRegistry` maps method name → response serializer; an
  `["error", …]` tuple surfaces as `MethodErrorException` when the caller reads
  that slot. `Json`: `ignoreUnknownKeys = true`, `explicitNulls = false`.
  JSContact and JSCalendar bodies stay `JsonObject` passthrough inside
  otherwise-typed DTOs — do **not** fully type RFC 9553/8984; keeping them
  opaque was a working RN decision.
- **Auth**: sealed `Credentials` (Basic / Bearer token bundle).
  `AuthInterceptor` computes the header per request and proactively refreshes
  OAuth tokens within a 60s expiry leeway; an OkHttp `Authenticator` performs
  one reactive refresh-and-retry on 401. Refresh is `Mutex`-guarded
  single-flight. Rotated tokens are persisted via an injected callback so the
  client stays storage-agnostic.
- **mTLS**: `X509ExtendedKeyManager` over an Android KeyChain alias, wired into
  the per-account `OkHttpClient`. Replaces RN's `HttpsURLConnection` workaround
  and covers every request path (JMAP, blobs, SSE, relay) uniformly.
- **SSE**: okhttp-sse against `session.eventSourceUrl` (template values
  `{types}=*, {closeafter}=no, {ping}=30`), emitting `Flow<StateChange>`, with
  exponential-backoff reconnect. Foreground-only (ProcessLifecycleOwner) — no
  Android foreground service; FCM covers background. Fallback: 5s state-token
  polling (empty `Mailbox/get` + `Email/get`, diff `state`), as in RN.
- **`stalwart/` quirks package** — every server deviation is a named, KDoc'd
  unit applied at defined seams (session post-processing, request transform,
  response transform). The core client and method wrappers stay RFC-pure.

  | Unit | Quirk |
  |---|---|
  | `SessionUrlRewriter` | Stalwart self-reports container-internal origins in apiUrl/downloadUrl/uploadUrl/eventSourceUrl; rewrite the origin via string ops, preserving RFC 6570 `{templates}` |
  | `EmailFilterBuilder` | never merge a FilterCondition and FilterOperator into one object (Stalwart silently drops the operator's conditions); wrap in explicit `AND` |
  | `CalendarQueryAdapter` | `after`/`before` rejected on CalendarEvent/query → date filtering client-side; singular `inCalendar` conditions OR-ed (plural `inCalendars` fails the query) |
  | `JsCalendarRuleNormalizer` | singular `recurrenceRule`/`excludedRecurrenceRule` on the wire ↔ internal plural arrays, both directions; accept both shapes on read |
  | `FileNodeListStrategy` | `FileNode/get ids:null` instead of query (query omits folder nodes); request `shareWith`/`myRights` explicitly |
  | `FutureReleaseEnvelope` | schedule-send needs an explicit envelope with `mailFrom.parameters.HOLDFOR` |
  | `BlobUploadResponse` | tolerate flat and per-account-nested upload response shapes; always send explicit Content-Length |
  | `ContactSortShim` | ContactCard/query has no `sort` support → client-side sort |
  | `BodyLimits` | `maxBodyValueBytes = 512000`, `fetchAllBodyValues = true` on full Email/get |

  Each unit's KDoc cites the observed Stalwart behavior and the RN file it was
  ported from. Do not build a `ServerQuirks` abstraction now; this package
  becomes one only if a second server type is ever supported.

## 5. Persistence

- **One Room database file per account** (`mail_<sha256(accountId)>.db`),
  opened/closed by `AccountSessionManager`. Account removal =
  `deleteDatabase()`; no `accountId` column ceremony; cross-account leaks are
  structurally impossible. The unified inbox merges per-account inbox `Flow`s
  in `UnifiedInboxRepository` — reusing the normal per-account clients, unlike
  the RN version.
- **Tables**: `mailboxes`, `emails` (indexed threadId/receivedAt),
  `email_query_pages` (pagination pages + the splice target for queryChanges),
  `email_bodies` (LRU-evicted), `threads`, `outbox_ops`, `drafts` (autosave,
  ~3s dirty-debounce — new capability), `contact_cards` (+ extracted sort
  columns for A–Z sectioning), `address_books`, `calendars`, `calendar_events`
  (recurrence stored normalized-plural; expansion computed in memory by
  `lib/jscalendar`, never persisted), `file_nodes`, `identities`,
  `sieve_scripts`, `notified_emails` (push dedupe ring), `sync_state`
  (objectType → state/queryState token).
- **Blob content stays out of Room**: `cacheDir/blobs/<accountHash>/<blobId>`,
  LRU by the offline-cache settings caps; `CacheEvictionWorker` evicts blobs
  and `email_bodies` by the same policy.
- **Migrations**: `exportSchema = true` from the first commit, schemas
  committed. Cache tables may be rebuilt destructively *inside* a migration;
  `outbox_ops` and `drafts` are user data and always get real migrations. No
  `fallbackToDestructiveMigration`.
- **Settings**: single `DataStore<AppSettings>` with a kotlinx.serialization
  JSON serializer; `AppSettings` mirrors the ~70 RN fields as nested data
  classes (`ReadingSettings`, `ComposeSettings`, `SwipeSettings`, …);
  per-account overrides keyed by accountId inside the same object.
- **Credentials never enter Room or DataStore**: `CredentialStore` in
  `core/data` holds a per-account JSON blob (serverUrl, username, sealed
  credentials, OAuth bundle incl. tokenEndpoint/clientId, mTLS KeyChain alias)
  encrypted with an AndroidKeyStore AES-GCM key, ciphertext in an app-private
  file. Not the deprecated EncryptedSharedPreferences. Backup rules
  (`dataExtractionRules` / `fullBackupContent`) exclude the credential file and
  all databases. accountId = `username@host`, max 5 accounts (as in RN).

## 6. Sync engine (`core/data/sync`)

- Per-account `SyncEngine` owned by `AccountSession`. Sync passes serialized
  per object type through a `Mutex`. Triggers: app foreground, SSE
  `StateChange`, FCM message, 15-min WorkManager periodic (network-
  constrained), pull-to-refresh, post-outbox-flush.
- **`EmailDeltaSyncer`** — port of the `email-store.ts` state machine: one
  batched request `[Email/queryChanges, Email/changes, Email/get(#changed)]`;
  splice added/removed into `email_query_pages`; merge changed into `emails`;
  on `cannotCalculateChanges` or state mismatch → full first-page re-query.
  Room is the single source of truth — no in-memory snapshot layer; UI Flows
  update automatically. Oracle:
  `bulwark-native/src/stores/__tests__/email-store.test.ts` (search results
  never pollute the mailbox snapshot; incomplete windows fall back to full
  re-query — RN issues #6/#10 are pinned there).
- `MailboxSyncer`, `ContactSyncer`, `CalendarSyncer`, `FileSyncer` — same
  get/changes pattern; contacts and calendar become properly per-account.
- **Outbox** — RN semantics ported verbatim: three idempotent full-state
  primitives (`keywords`, `mailboxes`, `destroy`); last-write-wins coalescing
  per (emailId, kind); queued destroy is terminal; oldest-first replay;
  transient network error halts the flush; non-transient errors drop the op at
  5 attempts. `OutboxFlushWorker` (unique, network-constrained, backoff) plus
  opportunistic flush on connectivity regain. Online-and-unqueued ops run
  immediately with an optional richer batch (archive auto-foldering with
  year/month folder creation via creation-id refs, batch move).
- **Optimistic mutations**: repository writes target state to Room first, then
  apply-or-queue. Undo captures prior keyword/mailbox maps and enqueues the
  snapshot as a fresh op. **Undo-send**: submission delayed by
  `sendDelaySeconds` via `SendEmailWorker` with initial delay; cancel = undo;
  survives process death. **Scheduled send**: FUTURERELEASE `HOLDFOR`
  envelope, listed via `EmailSubmission/query`, cancelable.

## 7. Push + platform integration

- **FCM**: data-only messages. `onMessageReceived` does nothing but enqueue an
  expedited `NotificationFetchWorker` with the payload; `onNewToken` enqueues
  `PushRegistrationWorker` to re-register all accounts.
- **Relay protocol** (port of `bulwark-native/src/lib/push-notifications.ts`):
  `POST {relay}/api/push/register {subscriptionId: deviceClientId, fcmToken,
  accountLabel}` → JMAP `PushSubscription/set` with
  `url = {relay}/api/push/jmap/{dcid}`, `types [Email, EmailDelivery,
  Mailbox]`, 90-day expiry → poll `{relay}/api/push/verify/{dcid}` for the
  verification code → `PushSubscription/set {verificationCode}`. One FCM token,
  per-account dcid. **Stalwart rate-limits PushVerification to ~1/60s and
  always verifies the oldest unverified subscription** → registration is
  single-flight, per-account verifications are serialized, and stale
  subscriptions are reaped only when `{relay}/api/push/active/{dcid}` reports
  them dead. `PushRenewalWorker` extends expiry periodically. Teardown:
  destroy JMAP subscription + `DELETE {relay}/api/push/register/{dcid}`.
- **`NotificationFetchWorker`**: dcid → account, that account's `JmapClient`
  (per-account clients make this trivial), query newest unseen inbox mail,
  dedupe against `notified_emails`, build `NotificationCompat` grouped per
  account with a letter-avatar bitmap or fetched favicon (hard 1 MiB cap), tap
  = immutable `PendingIntent` to `MainActivity` with
  `{accountId, emailId, threadId, subject}` extras. `DeepLinkValidator` in
  `app/` rejects extras referencing unknown accounts or malformed ids
  (forged-intent defense, as in RN).
- **OAuth**: Custom Tabs to the webmail handoff URL, callback scheme
  `dev.kosslan.mail://oauth` with single-use `state`; token bundle persisted
  via `CredentialStore`. **QR pairing sign-in**: `zxing-android-embedded`
  (no GMS/ML Kit dependency), same payload parsing as RN.
## 8. Email rendering & compose editor

- **Rendering** — `EmailWebView` in `core/ui` (AndroidView-wrapped WebView),
  fixed hardening spec:
  - Input is **always** `lib/emailhtml` sanitizer output, loaded via
    `loadDataWithBaseURL(null, …)`.
  - `javaScriptEnabled = false` (the RN CSP meta stays in as
    belt-and-suspenders). File/content access off.
  - `shouldInterceptRequest` is the remote-content policy enforcement point
    (ask/block/allow + trusted senders + contacts); blocked requests get an
    empty response; `cid:` URIs served from the blob file cache (removes RN's
    2 MB data-URI cliff). Links → Custom Tabs after the confirmation policy.
  - In the thread pager, the WebView owns vertical scrolling for the body
    region (header collapse via nested scroll). Do **not** measure HTML height
    into Compose without JS — known interop tar pit. Prototype this in
    phase 2.
- **Compose editor** — WebView `contenteditable` port of
  `bulwark-native/src/lib/editor-html.ts` behind a `RichTextEditorController`
  interface (command set, `Flow<SelectionState>`, `suspend fun getHtml()`) so a
  Compose-native rich-text editor can be swapped in later without touching the
  screen. JS is enabled **only** here — content is app-generated; reply quotes
  are sanitized before insertion. Rationale: HTML round-trip fidelity for
  quoted replies/signatures is the hard requirement, and Compose rich-text
  libs still lose formatting on HTML import. Plain-text mode is an ordinary
  `TextField`. Draft autosave to the `drafts` table.

## 9. Pure-lib porting strategy

Fixed order per lib: **port types → port the vitest suite (red) → port the
implementation until green**. The suites are the spec; behavioral drift is a
porting bug even where the RN behavior looks improvable. Keep test names 1:1
with the vitest `describe/it` strings (JUnit 5 + kotest, FunSpec style) — they
double as a porting checklist.

| Target | Source (in `bulwark-native/src/`) | Notes |
|---|---|---|
| `lib/sieve` | `lib/sieve/{parser,generator,types}.ts` + `lib/sieve/__tests__/` incl. `fixtures/mixed-origins.sieve` (copied verbatim to test resources) | acceptance: byte-fidelity round-trip; foreign scripts (Roundcube/Nextcloud/…) survive edits untouched outside the managed `@metadata` block |
| `lib/vcard` | `lib/vcard.ts` (1,261 lines) + tests | JSContact stays JsonObject-typed except mapped fields |
| `lib/jscalendar` | `lib/recurrence-expansion.ts` (799) + `recurrence.ts`, `calendar-utils.ts`, `calendar-alerts.ts` + tests | `java.time` replaces JS date math — highest drift risk; add DST-boundary vectors |
| `lib/emailhtml` | `lib/email-html.ts` + `compose-html.ts` + `editor-html.ts` + tests | **port the regex sanitizer as-is — no jsoup substitution**; the exact allowlist/entity-decode semantics ARE the security spec |
| `core/model` / `core/common` | `lib/mailbox-tree.ts`, `download-filename.ts`, `date-format.ts`, `search-utils.ts`, `version-compare.ts` + tests | small utils |

**i18n**: `tools/l10n` converter for the 15 RN locales (~2.5k keys per
locale): nested keys → `snake_case` resource names, `{var}` → positional
`%1$s`, `_one`/`_other` → `<plurals>`; generates a key report so missing or
renamed keys fail loudly. Mechanical but review-heavy.

## 10. Roadmap

Each phase ends with a tagged internal build. Sizes assume one developer
driving AI agents.

| # | Phase | Size | Exit criteria |
|---|-------|------|---------------|
| 0 | **Scaffolding & quality rails** — module skeleton, `libs.versions.toml`, convention plugins, Spotless+ktlint, detekt(+compose-rules), Android Lint, Konsist, dependency-guard, GitHub Actions CI, M3 theme tokens + showcase screen | ~1w | `./gradlew check` green in CI; a deliberately misplaced import fails Konsist; formatting violation fails CI |
| 1 | **JMAP core + auth + accounts** — RFC 8620 envelopes/DSL, blobs, Basic/Bearer/OAuth refresh, mTLS, CredentialStore, password/OAuth/QR sign-in, account registry | 1.5–2w | sign in to a real Stalwart all three ways; session survives process death; jmap-client/blob/oauth oracles green; MockWebServer tests cover both blob-upload shapes |
| 2 | **Mailbox & email read path** — tree, query/pagination, thread view, WebView render, attachments, drawer nav | 2–3w | **v0.1**: read-only daily-usable; date-format/download-filename/sanitizer oracles green; Paparazzi goldens (list, thread; light+dark); login→inbox→thread UI test |
| 3 | **Sync engine & offline** — delta sync, offline body cache, outbox + optimistic ops + undo, WorkManager | 2–3w | **v0.2**: airplane-mode script passes (read cached, star/move/delete offline, reconnect, converge); email-store/outbox oracles green vs in-memory fake JMAP server; `cannotCalculateChanges` fallback fixture test |
| 4 | **Compose & send** — quoting, rich text, identities, attachments, **draft autosave**, scheduled/undo send, templates | 2–3w | **v0.3**, daily-drivable: kill-app-mid-compose recovery test; compose-html/editor-html/identity oracles green |
| 5 | **Push** — relay registration choreography, per-account channels, notification actions | ~1w | new mail notifies with app killed on a real device; reaping/starvation/single-flight tests ported |
| 6 | **Updater & release pipeline** (deliberately early — closes the dogfood loop) — GH releases check, streamed SHA-256 verify, install; tag→sign→SHA256SUMS→release CI | ~1w | **v0.4**: device self-updates N→N+1; tampered APK rejected |
| 7 | **Multi-account & unified inbox** — switcher, per-account isolation, aggregation, purge-on-remove | ~1w | two live accounts; unified inbox attributes correctly; removal leaves no rows (DAO test) |
| 8 | **Calendar** — 8a read: views, client-side expansion, alerts; 8b write: CRUD, **proper recurrence scopes (this/following/all)**, RSVP, tasks, iCal import + subscriptions, birthday calendar | 3–4w | recurrence-expansion/calendar-utils/calendar-alerts/api-calendar oracles green; "this and future" series split verified against dockerized Stalwart; RSVP round-trip |
| 9 | **Contacts** — JSContact CRUD, groups, vCard import/export, compose autocomplete | 1.5–2w | vcard + api-contacts oracles green; vCard round-trip on real exported cards |
| 11 | **Filters / Sieve** — lib port first (full oracle suite + fixtures), visual rule builder, raw editor, vacation | 1.5–2w | parse∘generate is identity on every fixture incl. `mixed-origins.sieve`; foreign scripts survive edits untouched; script activates and files mail on Stalwart |
| 12 | **Settings long-tail & account security** — remaining panes; `urn:stalwart:jmap` x:* methods capability-gated (password change, TOTP, app passwords, API keys) | ~2w | pane-by-pane parity checklist vs RN signed off; capability-gating test (absent capability → notice, no crash); golden per pane |
| 13 | **i18n full pass** — converter run, language picker, HardcodedText/MissingTranslation as errors, de/ja layout QA | ~1w | 15 locales selectable and rendering; lint green |
| 14 | **Hardening & v1.0** — mXSS corpus vs sanitizer, WebView/intent/updater attack cases, secrets audit, Baseline Profiles + Macrobenchmark (<1.5s cold start budget), StrictMode sweep, TalkBack pass, final parity audit | 1–2w | **v1.0**: benchmark regression gates in CI; security checklist filed in repo; self-update from v0.x verified |

Total ≈ 5–7 months of focused effort. Mail is daily-drivable after phase 4
(~2 months); everything after ships incrementally through the updater.

## 11. Testing strategy

- **Porting-oracle rule** (the backbone): any lib ported from the RN app gets
  its vitest suite translated *first* — same test names, same fixture data —
  red before the port starts, green when done. Mapping in §9, plus:
  `api/__tests__/*` → `core/jmap` MockWebServer tests;
  `stores/__tests__/{email-store, outbox-store, …}` → `core/data` sync
  state-machine tests.
- **Pyramid**:
  1. Pure-JVM unit tests (the bulk): JUnit 5 + kotest + coroutines-test +
     Turbine. Property test for Sieve (parse∘generate = id over fixtures).
  2. Room DAO tests (Robolectric, in-memory): per-account isolation, purge on
     removal, `MigrationTestHelper` per schema bump.
  3. JMAP client tests vs recorded fixtures (MockWebServer; fixtures captured
     from the docker harness, committed). **Every Stalwart quirk gets a named,
     fixture-backed regression test** (e.g.
     `calendarQuery_usesSingularInCalendar`,
     `emailQueryChanges_cannotCalculateChanges_fallsBackToFullQuery`) so an
     agent "fixing" a workaround breaks a test whose name explains itself.
  4. Sync-engine state-machine tests vs an in-memory fake JMAP server (fake
     clock, `cannotCalculateChanges`/truncated-window simulation, Turbine).
     Aim for exhaustive coverage — highest-risk logic in the app.
  5. Compose UI tests for critical flows (Robolectric on PR; same tests on a
     Gradle-managed `aosp-atd` emulator nightly): login, inbox→thread, swipe +
     undo, compose→autosave→restore, offline banner, account switch.
  6. Paparazzi screenshot goldens (JVM, PR-time): main screens ×
     light/dark × default/1.5x font. `verifyPaparazzi` on PR;
     re-record only in an explicit commit.
  7. Integration suite vs dockerized Stalwart (`docker/docker-compose.yml` +
     seed script, 2 test accounts): sign-in, delta-sync convergence, Sieve
     round-trip, recurrence split, RSVP, file share. Nightly + on-demand; the
     same harness records fixtures and doubles as the dev environment
     (mirrors the self-hosted production setup).
- **CI (GitHub Actions)**: PR = one `./gradlew check`
  (spotless→detekt→lint→Konsist→JVM tests) + `assembleDebug`, target <15 min.
  Nightly = emulator suite + Stalwart integration + benchmarks. Tag `v*` =
  full suite → `assembleRelease` → sign → `SHA256SUMS` → GitHub release (the
  checksum asset is load-bearing — the in-app updater verifies against it).

## 12. Quality tooling

- **Spotless + ktlint** (official Kotlin style;
  `ktlint_function_naming_ignore_when_annotated_with = Composable`).
  `spotlessApply` is the only sanctioned formatter.
- **detekt**: default rulesets minus formatting; tightened complexity
  (LongMethod 60, LargeClass 600, LongParameterList 8 w/ Composable
  exemption); exceptions rules on (SwallowedException,
  TooGenericExceptionCaught); all coroutines rules on (GlobalCoroutineUsage,
  InjectDispatcher, …); potential-bugs on. **No baseline file**; `@Suppress`
  requires a justification comment.
- **compose-rules** detekt plugin (modifier-as-first-optional-param, no
  mutable params, remember-missing, naming) — makes the Compose conventions
  machine-checked.
- **Android Lint**: `warningsAsErrors`, `HardcodedText`/`SetTextI18n` as
  errors from phase 2, `MissingTranslation` error from phase 13.
- **Konsist**: the dependency rules in §2 + ViewModel conventions (naming,
  location, single `StateFlow<UiState>`, injected dispatchers) + "no
  `android.` imports in `lib/*`/`core/jmap`".
- **Compiler**: `allWarningsAsErrors` project-wide; `explicitApi()` on
  `lib/*` and `core/*`.
- **Dependencies**: `gradle/libs.versions.toml` only; **dependency-guard**
  baselines per module — any new dependency shows up as an explicit baseline
  diff in the PR, operationalizing "no new deps without justification" for
  agent-authored changes.

## 13. Risk register

1. **WebView-in-Compose scroll interop** in the thread pager — prototype in
   phase 2 before committing to the layout.
2. **Recurrence scope editing** (this/following/all via recurrenceOverrides +
   UNTIL-split) — the hardest net-new feature; verify against Stalwart early
   in 8b.
3. **PushVerification rate limiting** — never run verifications in parallel;
   serialize multi-account setup.
4. **`java.time` vs JS date drift** in recurrence expansion — keep the RN test
   vectors authoritative, add DST-boundary cases.
5. **Undo-send under Doze** — WorkManager initial delay is inexact; acceptable
   seconds-scale slop for undo, verify scheduled send is server-side
   (FUTURERELEASE) and unaffected.
