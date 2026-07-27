# v1.0 security checklist

Last audited: 2026-07-23

## Email content

- [x] Sanitizer strips active namespaces and browser mutation surfaces:
  `script`, `style`, SVG, MathML, forms, frames, templates, and event handlers.
- [x] Fixture-backed mXSS corpus includes reduced DOMPurify and SonarSource
  namespace-confusion payloads.
- [x] URI normalization covers quoted and unquoted attributes, numeric and
  named entity obfuscation, ASCII control characters, and scheme allowlisting.
- [x] `srcset` is removed instead of attempting error-prone candidate parsing.
- [x] Data images are restricted to inert raster media types; SVG data
  documents are rejected.
- [x] Reader WebView disables JavaScript, file/content access, DOM storage,
  databases, geolocation, mixed content, and legacy file-URL bridges.
- [x] Reader request interception serves only raster `cid:` resources, permits
  sanitized raster data images, and blocks local or active schemes.
- [x] Remote HTTP(S) resources receive an empty response unless the user has
  explicitly allowed remote content for the thread.
- [x] Link navigation is always intercepted and only HTTP(S), mail, telephone,
  and SMS links reach the external-link confirmation flow.
- [x] The fixed document CSP denies scripts, frames, forms, base-URI changes,
  and all non-required resource classes.

Regression entry points:

```text
lib/emailhtml/src/test/resources/mxss/corpus.tsv
lib/emailhtml/src/test/kotlin/.../EmailHtmlSanitizerTest.kt
core/ui/src/test/kotlin/.../EmailWebViewTest.kt
```

## Intents and authentication

- [x] Only the exact package callback and the RN-compatible webmail callback
  authorities are accepted; userinfo, ports, query parameters, and alternate
  paths are rejected before reaching the authentication screen.
- [x] Webmail credentials stay in the URI fragment and require a
  cryptographically random, matching, single-use state.
- [x] Forged and malformed callbacks do not consume a pending valid handoff.
- [x] Callback decoding maps malformed percent encoding to a typed failure
  instead of throwing.
- [x] Notification deep links require a currently connected account and
  bounded printable JMAP identifiers.
- [x] `MainActivity` is the only exported app component. Push services, locale
  metadata service, update receiver, and WorkManager provider are not exported.
- [x] The update status receiver accepts only the private install-status action
  and Android's `STATUS_PENDING_USER_ACTION` confirmation payload.

## Updates and release

- [x] Release metadata must remain on the canonical GitHub API origin after
  redirects.
- [x] Exactly one trusted APK and one `SHA256SUMS` asset are accepted.
- [x] Asset hosts, TLS, names, release/prerelease state, metadata size, checksum
  shape, APK size, and redirect destinations are bounded and validated.
- [x] APK download is streamed to private storage and the partial file is
  deleted on truncation, overflow, ambiguity, network failure, or digest
  mismatch.
- [x] The verified SHA-256 digest is retained and recomputed immediately before
  staging, rejecting same-size cache replacement.
- [x] Android `PackageInstaller` targets this package, requires user action,
  and enforces the installed application's signing identity.
- [x] Tag release CI verifies the APK signature and publishes the checksum
  asset consumed by the updater.
- [x] Hermetic repository coverage verifies a v0.9.9 installation selecting,
  downloading, and hashing a v1.0.0 release.
- [ ] On-device v0.x to v1.0 user-confirmed self-update. This requires two
  releases signed by the production key and is the remaining release-device
  check; JVM tests cannot substitute for Android's confirmation UI.

## Secrets and local data

- [x] Credentials are persisted only through `CredentialStore` in an
  Android-Keystore-encrypted private file.
- [x] Room and DataStore contain no passwords, bearer tokens, private keys, or
  client-certificate material.
- [x] Android backup is disabled and explicit extraction/backup rules exclude
  app data.
- [x] Release secrets are materialized only in the CI temporary directory,
  permission-restricted, and deleted in an `always()` cleanup step.
- [x] Keystores, Google service configuration, PEM keys, and common provider
  token forms are rejected by the source audit:

```bash
bash tools/security/audit-secrets.sh
```

The 2026-07-23 source audit passed.

## Runtime diagnostics

- [x] Debuggable builds enable full thread and VM StrictMode detection with
  logged violations. Release and benchmark builds do not install StrictMode
  policies.
- [x] CI keeps lint warnings as errors, dependency boundaries enforced, and
  dependency graphs guarded.
- [ ] Final device StrictMode interaction sweep across login, inbox/thread,
  compose, calendar, contacts, files, filters, settings, and update. No Android
  device is attached to the current build host.
