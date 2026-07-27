# Localization

The app supports the 15 locale catalogs inherited from the React Native
client: English, Czech, German, Spanish, French, Italian, Japanese, Korean,
Latvian, Dutch, Polish, Portuguese, Russian, Ukrainian, and Simplified
Chinese.

## Regenerating resources

Only base `values/strings.xml` files are edited by hand. Generate every
`values-*` resource file from the captured React Native locale catalogs:

```sh
./gradlew :tools:l10n:run \
  --args='--source ./captures/bulwark-native --output ./app/src/main/res --native-root . --report ./tools/l10n/generated-report.md --allow-source-drift true' \
  --no-configuration-cache
```

Omit `--allow-source-drift true` for the strict audit. The converter then fails
if any source locale has missing or stale keys. The opt-in drift mode preserves
the full report and uses English for a missing value, so a generated resource
never disappears silently.

The converter:

- flattens nested JSON keys to Android `snake_case` names;
- converts named placeholders to positional Android placeholders;
- combines `_one` and `_other` keys into Android plurals;
- reuses an RN translation for matching native copy;
- writes native translations beside the module that owns each base string; and
- writes the complete RN-only corpus in the app module.

`HardcodedText` and `MissingTranslation` are explicit lint errors. German and
Japanese settings snapshots provide the phase-13 long-text and non-Latin layout
checks.

The complete RN reference corpus also contains future, currently unused keys
and ICU messages that do not map one-to-one to Android formatting. Its
generated file carries narrowly listed source-corpus lint exceptions. Those
exceptions do not include `HardcodedText` or `MissingTranslation`, and they do
not apply to native module resources.

## Dependency justification

`tools/l10n` and `core/model` use the existing Kotlin serialization stack to
parse locale JSON and persist typed settings respectively. AppCompat 1.7.1 is
used only for Android's supported per-app locale bridge on API levels where the
platform locale manager is unavailable. These additions are recorded in the
Dependency Guard baselines.
