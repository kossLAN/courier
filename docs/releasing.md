# Android release pipeline

Pushing a stable semantic-version tag such as `v0.4.1` runs
`.github/workflows/release.yml`. Before signing, the workflow requires the API
35 managed-device critical flows, the Dockerized Stalwart integration suite,
and the 1.5-second cold-start gate on the physical benchmark runner. It then
runs the full source quality gate, builds the release APK with the tag-derived
`versionName` and `versionCode`, verifies the APK signature, creates
`SHA256SUMS`, and publishes both files in one GitHub Release.

Configure these GitHub Actions secrets before tagging:

- `ANDROID_SIGNING_KEY_BASE64`: base64 of the release JKS file
- `ANDROID_SIGNING_STORE_PASSWORD`
- `ANDROID_SIGNING_KEY_ALIAS`
- `ANDROID_SIGNING_KEY_PASSWORD`
- `FIREBASE_GOOGLE_SERVICES_JSON_BASE64`: base64 of the Firebase Android
  client metadata for package `dev.kosslan.mail`

The signing key is the long-term Android update identity. Back it up outside
GitHub and never replace it for later versions: Android rejects updates signed
by a different key. The workflow writes both credential files only inside the
ephemeral runner and removes them in an `always()` step.

The in-app updater reads the latest public release from
`bulwarkmail/android-mail`. It accepts exactly one safely named APK and one
`SHA256SUMS` asset, streams the APK into private cache with a 256 MiB ceiling,
and compares the digest before opening an Android `PackageInstaller` session.
Do not rename or omit the checksum asset.
