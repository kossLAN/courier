# v1.0 behavioral parity audit

Last audited: 2026-07-24

The React Native application is the behavioral oracle, not a UI-style source.
The native application intentionally follows Material 3 and the module
boundaries in `PLAN.md`.

| Surface | Native coverage and evidence | Status |
|---|---|---|
| Authentication and accounts | Password, OAuth/webmail handoff, QR pairing, mTLS alias, Keystore credentials, process restore, max-five account registry | Implementation complete; external-provider sign-off pending |
| Mail read | Mailbox tree, query/pagination, thread bodies, sanitized HTML/plain text, CID and remote images, attachment open/download | Complete |
| Offline and mutations | Per-account Room cache, delta sync, optimistic outbox, undo, convergence/fallback tests, WorkManager scheduling | Complete |
| Compose and send | Recipients, identity, HTML editor, quoting, attachments, autosave/restore, templates, scheduled and undo send | Complete |
| Push | FCM relay, per-account single-flight registration, serialized verification, dead-subscription reaping, notification deep links/actions | Implementation complete; device sign-off pending |
| Updater | Stable release selection, streamed checksum verification, private cache, PackageInstaller, update settings UI, signed release workflow | Device sign-off pending |
| Multi-account | Account switching, isolated databases/sessions, unified inbox attribution, purge-on-remove | Implementation complete; two-live-account sign-off pending |
| Calendar | Views, client recurrence expansion, CRUD, this/following/all scopes, RSVP/scheduling, tasks, iCal subscriptions, birthdays | Complete |
| Contacts | JSContact CRUD, groups/address books, vCard import/export, compose autocomplete, client-side sorting | Complete |
| Sieve | Full library port and fixtures, managed/external preservation, visual rules, raw editor, vacation, activation | Complete |
| Settings and security | Appearance, behavior, notifications, privacy, storage, diagnostics, update, language, capability-gated password/TOTP/app-password/API-key controls | Complete |
| Localization | RN key conversion, native ownership, 15 selectable locales, hardcoded/missing translation lint, de/ja goldens | Complete |
| Accessibility | Semantics/lint, large-font goldens, API 35 auth/mail critical-flow suite, manual TalkBack script | Device sign-off pending |
| Performance | Compiled Baseline Profile, release-like Macrobenchmark, 1.5 s median TTID CI gate | Device measurement pending |

The settings pane-by-pane detail is in `docs/settings-parity.md`. Deliberate
non-goals remain S/MIME, plugins, custom user themes, iOS, Play Store
distribution, and certification against non-Stalwart servers.

No source `TODO`, `FIXME`, or not-implemented stub remains outside the RN note
in `PLAN.md`. The remaining v1.0 sign-off work requires external service
configuration, production credentials, or physical-device evidence:

- complete live OAuth, QR-pairing, and mTLS sign-in handshakes;
- receive and act on a new-mail FCM notification with the app killed;
- exercise switching, unified attribution, and removal with two live accounts;
- median cold start at or below 1.5 seconds;
- complete TalkBack focus-order and StrictMode interaction sweeps;
- a production-key-signed v0.x to v1.0 self-update through the in-app flow.
