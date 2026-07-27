# Accessibility audit

Last audited: 2026-07-23

## Automated coverage

- Material 3 components provide platform roles, focus behavior, minimum touch
  targets, scalable typography, and theme contrast foundations.
- User-visible actions use `Button`, `TextButton`, Material selection controls,
  or explicit Compose semantics; decorative icons use null content
  descriptions only when an adjacent label names the same action.
- Critical screens have light/dark Paparazzi coverage, and settings additionally
  cover German and Japanese layout expansion.
- `TalkBackSmokeTest` launches the unauthenticated or authenticated startup
  destination on the nightly physical device and fails for a clickable
  accessibility node with neither text nor a content description, including
  descendant labels.
- Android lint remains warnings-as-errors for content descriptions, touch
  targets, and other accessibility diagnostics.

## Manual TalkBack script

Run on the physical release device with animation scale at the user default and
TalkBack enabled:

1. Sign in with password and return through the webmail callback flow.
2. Read the drawer, account switcher, inbox rows, thread header/body controls,
   attachments, external-link warning, and reply actions in focus order.
3. Compose recipients, subject, rich body, attachments, draft restore, send,
   undo send, and scheduled-send controls.
4. Navigate calendar month/day/event editing and recurrence scope; verify dates
   and selection state are announced.
5. Navigate contacts, files, filter rules/raw editor, vacation, every settings
   pane, language selection, and account-security dialogs.
6. Verify loading, errors, offline status, snackbars, destructive
   confirmations, and update progress are announced without trapping focus.
7. Repeat the main path at the largest supported font size and in both themes.

The automated startup label gate is implemented. A complete manual TalkBack
focus-order pass still requires the release device; no device is attached to
the current build host.
