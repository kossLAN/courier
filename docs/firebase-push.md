# Firebase push setup

The hosted Bulwark relay sends data-only messages through the Firebase project
that owns its service credentials. A local or release build needs an Android
Firebase client registered with this exact package:

```text
dev.kosslan.mail
```

Download that client's `google-services.json` and place it at:

```text
app/google-services.json
```

The file is intentionally ignored. CI or release automation should materialize
it before Gradle configuration. The Google Services plugin is applied only when
the file exists, so ordinary builds and tests remain available without Firebase
credentials; those builds cannot acquire an FCM token or receive relay pushes.

Firebase Messaging 25 uses the Firebase Installation ID (FID) as the
per-installation delivery identifier. The app enables that mode, forwards every
`onRegistered` update through the relay's existing `fcmToken` wire field, and
lets the SDK refresh registration automatically.

Do not copy the React Native application's old Firebase file unless it contains
a client whose Android package is exactly `dev.kosslan.mail`. Firebase selects
configuration by package name.

## Real-device verification

1. Build and install an APK that includes the correct Firebase client config.
2. Sign in to a Stalwart account and grant notification permission.
3. Confirm relay registration and JMAP push verification complete.
4. Force-stop or swipe away the app, send new unseen inbox mail, and confirm a
   notification appears.
5. Tap it and confirm the app opens the matching account and thread.
6. Repeat with a second account to verify channel and group isolation.
