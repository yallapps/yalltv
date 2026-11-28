# Development guide

## Environment

- JDK 17 or newer (CI uses Temurin 21). Gradle is provided by the wrapper (8.14.3).
- Android SDK: platform `android-35`, build-tools 35, platform-tools. Point to it with `local.properties`
  (`sdk.dir=...`, escape `:` and `\` on Windows: `sdk.dir=C\:/Users/<you>/AppData/Local/Android/Sdk`)
  or the `ANDROID_HOME` environment variable. Android Studio sets this up automatically.

## Everyday commands

```bash
./gradlew assembleDebug                                     # debug APK -> app/build/outputs/apk/debug/
./gradlew unitTest                                         # every unit test (JVM + Robolectric)
./gradlew :app:lintDebug                                    # lint for all modules (checkDependencies)
./gradlew :app:assembleRelease                              # R8-minified release APK
./gradlew :core:security:connectedDebugAndroidTest          # Keystore tests, needs a device/emulator
```

The debug build installs as `com.yallapps.yalltv.debug`, next to a release build.

## Running on Android TV

1. Create a TV emulator (Android Studio › Device Manager › *Television*, or
   `avdmanager create avd -n YallTV -k "system-images;android-36;android-tv;x86_64" -d tv_1080p`).
2. `./gradlew :app:installDebug`, then launch **YallTV** from the TV home screen (banner in the apps row).
3. Navigate with the D-pad: Left opens the side drawer, Center selects, Back returns Home then exits.

On a physical Android TV / Google TV device enable *Developer options › USB/Network debugging* and
`adb connect <tv-ip>:5555`.

### Forcing a form factor (debug builds only)

```bash
adb shell am start -n com.yallapps.yalltv.debug/com.yallapps.yalltv.MainActivity --es yalltv.formFactor tv
adb shell am start -n com.yallapps.yalltv.debug/com.yallapps.yalltv.MainActivity --es yalltv.formFactor mobile
```

The override is ignored in release builds.

## Versioning & releases

- `gradle.properties`: `yalltv.versionName` (SemVer). The release workflow computes `versionCode` from the
  tag: `(X*10000 + Y*100 + Z) * 100 + (N for vX.Y.Z-rcN, 99 for a stable vX.Y.Z)`.
- Update `CHANGELOG.md` (the version's section becomes the release notes and the in-app update notes),
  commit, then push a tag `vX.Y.Z` (stable) or `vX.Y.Z-rcN` (test build). The **Release** workflow checks
  that the tag matches `versionName`, runs tests + lint, builds the signed R8 APK, refuses it unless it is
  signed by the pinned release certificate, publishes a GitHub release in this repository
  (`yalltv-<version>.apk`, `yalltv.apk`, `SHA256SUMS.txt`), then writes `yalltv/latest.json` (stable) and
  `yalltv/beta.json` (always) on yallapps.github.io through the `yallapps-bot` GitHub App.

### In-app updates

Release builds read `https://yallapps.github.io/yalltv/latest.json` (test builds: `beta.json`) once a day,
or when the user selects Settings › Updates › Check for updates. A newer `versionCode` is offered; the APK
is downloaded from GitHub Releases into the app cache, its SHA-256 is checked against the manifest, then the
system installer is opened (Android asks once to allow installs from YallTV). Debug builds never check.
The daily check can be turned off; it sends nothing but the request itself.

### Signing

Never commit a keystore or password (`.gitignore` blocks `*.jks`, `*.keystore`, `keystore.properties`).
The build reads, from the environment:

| Variable | Meaning |
|---|---|
| `YALLTV_KEYSTORE_PATH` | Path to the release keystore |
| `YALLTV_KEYSTORE_PASSWORD` | Keystore password |
| `YALLTV_KEY_ALIAS` | Key alias |
| `YALLTV_KEY_PASSWORD` | Key password |

In GitHub, store the keystore as the base64 secret `YALLTV_KEYSTORE_BASE64` plus the three password/alias
secrets. Without them the release workflow fails; a local release build is produced **unsigned**.

### Donation links

YallTV is free; the *Support YallTV* page shows voluntary donation links set at build time (never
hard-coded). The build accepts only an `https://` address on the expected host and fails otherwise.

| Gradle property | Environment variable | Accepted hosts |
|---|---|---|
| `yalltv.support.kofiUrl` | `YALLTV_SUPPORT_KOFI_URL` | `ko-fi.com` |
| `yalltv.support.paypalUrl` | `YALLTV_SUPPORT_PAYPAL_URL` | `paypal.me`, `paypal.com` |

In GitHub, set them as repository **variables** (not secrets) of the same name. Empty means the page
shows "coming soon" instead of a link. External donation links suit sideloaded builds; a Google Play
build must not link to an external payment page (use Play Billing or no link).

## Conventions

- Kotlin official style, 120 columns (`.editorconfig`). English for code, comments and resource keys.
- Every user-visible string is a resource, translated in `values/` (English) and `values-fr/` (French).
- Inject dispatchers (`@Dispatcher(YallDispatcher.IO)`) and `Clock`; never hard-code them.
- Never log URLs or credentials without `Redactor.redact(...)`.
- New dependency → add it to `gradle/libs.versions.toml`, check compatibility with the current set, justify it in the PR.
- Tests use synthetic data only (`example.invalid` hosts, fake credentials). Never real provider URLs or accounts.
