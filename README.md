# YallTV

**Your content. Your screen. Your experience.**

YallTV is a free, open-source media player by **YallApps** for Android TV / Google TV (first) and Android phones and tablets.
Users play content from **their own, legally authorised sources** (M3U/M3U8 playlists, Xtream Codes compatible
servers, XMLTV guides).

> YallTV does not provide, host, sell or suggest any channel, subscription, playlist or content.
> It ships with no preloaded sources and does not circumvent DRM or access restrictions.

## Status

| Phase | Scope | State |
|---|---|---|
| 0 — Foundation | Architecture, design system, TV & mobile shells, navigation, DI, persistence, security, CI | ✅ Done |
| 1 — IPTV MVP | M3U import, Xtream Codes, sources, live TV, favorites, search, Media3 player | ✅ Done |
| 2 — Media experience | Movies, series, XMLTV EPG, guide, history, resume | ✅ Done |
| 3 — Smart features | Profiles, diagnostics, smart EPG matching, QR pairing, parental controls | ✅ Done (sync: architecture only) |
| 4 — Free edition | Every feature free, no account, no ads, no analytics; voluntary donations (Ko-fi, PayPal) | ✅ Done |
| 5 — Production readiness | Device/remote testing, performance, security & accessibility reviews | Planned |

## Quick start

Requirements: JDK 17+ (21 recommended), Android SDK with platform 35. Android Studio works out of the box.

```bash
./gradlew assembleDebug                                    # build the debug APK
./gradlew unitTest                                        # all unit tests
./gradlew :app:lintDebug                                   # lint, every module
./gradlew :app:installDebug                                # install on a connected device / emulator
```

See [docs/development.md](docs/development.md) for environment setup, running on Android TV, the debug
form-factor override, signing and releases.

## Documentation

- [Architecture & decisions](docs/architecture.md)
- [Development guide](docs/development.md)
- [Changelog](CHANGELOG.md)

## Tech stack

Kotlin · Jetpack Compose · Compose for TV (`tv-material`) · Material 3 · Navigation Compose (type-safe) ·
Hilt · Room · DataStore · Coroutines/Flow · Android Keystore · JUnit4 · MockK · Turbine · Robolectric ·
GitHub Actions · Media3 (ExoPlayer, HLS) · OkHttp · Paging 3 · Coil.

## Privacy

No account, no ads, no analytics. YallTV only connects to the sources and guides you add: your playlist
links and Xtream credentials go to your provider and nowhere else. Credentials are encrypted on the device
with the Android Keystore. Nothing is sent to YallApps. The only other request is an optional daily read of a
public file on yallapps.github.io to look for updates (Settings › Updates).

## Support the project

YallTV is free, with no ads and no subscription. If you enjoy it, a voluntary donation
helps pay for development time: [ko-fi.com/yallapps](https://ko-fi.com/yallapps), also in the app (Settings ›
Support YallTV). Donations unlock nothing.

## Feedback

Found a bug or have an idea? Please open an [issue](https://github.com/yallapps/yalltv/issues) and check
existing ones first.

## License

YallTV is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License v3.0](LICENSE). The YallTV name and logo are not covered by this license: forks
must use their own name and icon. Bundled fonts are under the SIL Open Font License, see
[third-party notices](docs/third-party-notices.md).
