# Courier

Courier is a native Android JMAP client for Stalwart servers. It is a
ground-up Kotlin and Jetpack Compose rewrite of
[Bulwark](https://github.com/bulwarkmail/native), with
offline-first storage and strict per-account isolation.

## Build

Install JDK 17 and Android SDK 36, then run:

```shell
./gradlew check
./gradlew assembleDebug
```

```shell
./gradlew spotlessApply
```

The generated debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk`.

## License

Copyright (C) 2026 Courier contributors.

This project is licensed under the
[GNU Affero General Public License v3.0 only](LICENSE), identified by
`AGPL-3.0-only`.
