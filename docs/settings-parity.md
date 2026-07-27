# Settings parity checklist

Phase 12 comparison against
`bulwark-native/src/screens/SettingsScreen.tsx` and its
`src/components/settings/*` panes. Checked 2026-07-24.

| RN pane | Native Android location | Status |
|---|---|---|
| Account | Account switcher plus Account security account summary | Equivalent |
| Language | Language, region & inbox | Complete |
| Notifications | Notifications | Complete |
| Appearance | Appearance | Complete |
| Layout | Layout & actions | Complete |
| Reading | Reading | Complete |
| Composing | Composing | Complete |
| Identities | Composer identity picker backed by JMAP Identity | Equivalent workflow |
| Vacation Responder | Mail filters, Vacation responder section | Complete |
| Filters & Rules | Mail filters | Complete |
| Templates | Composer Templates section | Equivalent workflow |
| Folders | Mailbox drawer and folder actions | Equivalent workflow |
| Keywords & Labels | Mail message actions | Equivalent workflow |
| Downloads | Downloads & offline | Complete |
| Security | Account security | Complete and capability-gated |
| S/MIME Encryption | — | Excluded by the project non-goals |
| Content & Senders | Content & senders | Complete |
| Calendar | Calendar | Complete |
| Contacts | Contacts | Complete |
| Sidebar Apps | Native Calendar and Contacts destinations | Replaced by first-class native features; there is no embedded-web-app sidebar |
| About & Data | About & data plus Downloads & offline | Complete for native storage and cache preferences |
| Themes | — | Excluded by the project non-goals |
| Plugins | — | Excluded by the project non-goals |
| Updates | App updates | Complete |
| Debug | — | The RN screen marks this unimplemented; no parity work required |

## Persisted preference coverage

The single JSON DataStore covers every persisted RN setting that remains in
scope:

- global language/region, unified inbox, theme, font scale, and display density;
- per-account privacy, composing, reading, swipe, archive, contacts, calendar,
  notifications, downloads, offline cache, and filter UI state;
- all defaults match `DEFAULT_PERSISTED` in the RN settings store.

Credentials, server objects, and cached content are deliberately not written
to settings DataStore. Credentials remain in `CredentialStore`; identities,
templates, folders, keywords, and vacation state stay in their owning
repositories.

## Phase 12 sign-off

- [x] Settings survive process death through a single serialized DataStore.
- [x] Per-account settings resolve over global defaults atomically.
- [x] Material 3 panes expose every in-scope persisted field.
- [x] Global theme, text scale, and display density apply at the app root.
- [x] Stalwart account security is capability-gated.
- [x] Password, app-password, and API-key changes round-trip against live Stalwart.
- [x] Every phase 12 pane has light and dark Paparazzi coverage.
- [x] Language selection and translated resources cover all 15 supported locales.
