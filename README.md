# Courier

Courier is a native Android JMAP client for Stalwart servers. It is a
ground-up Kotlin and Jetpack Compose rewrite of
[`bulwarkmail/native`](https://github.com/bulwarkmail/native), with
offline-first storage and strict per-account isolation.

The v1 implementation covers the roadmap's in-scope product surfaces. Final
external-service and physical-device sign-off evidence is tracked in
[`docs/parity-audit.md`](docs/parity-audit.md). [`PLAN.md`](PLAN.md) is the
architecture and implementation roadmap, and [`AGENTS.md`](AGENTS.md) contains
the rules that apply to every change.

## Build

Install JDK 17 and Android SDK 36, then run:

```shell
./gradlew check
./gradlew assembleDebug
```

`check` is the required local and CI gate. Spotless is the only supported
formatter:

```shell
./gradlew spotlessApply
```

The generated debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk`.

Receiving hosted-relay push notifications additionally requires the matching
Firebase Android client metadata; see
[`docs/firebase-push.md`](docs/firebase-push.md).

Tagged releases are signed and published with the checksum consumed by the
in-app updater; see [`docs/releasing.md`](docs/releasing.md).

## License

Copyright (C) 2026 Bulwark Mail contributors.

This project is licensed under the
[GNU Affero General Public License v3.0 only](LICENSE), identified by
`AGPL-3.0-only`.
