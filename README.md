<p align="center">
  <img src="docs/brand/icon.svg" alt="YallTV" width="112" />
</p>

<h1 align="center">YallTV</h1>

<p align="center">
  <strong>Your content. Your screen. Your experience.</strong><br />
  Free, open-source media player for Android TV, Google TV, Fire TV, phones and tablets —
  no ads, no account, no analytics, built for the remote.
</p>

<p align="center">
  <a href="https://github.com/yallapps/yalltv/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/yallapps/yalltv/actions/workflows/ci.yml/badge.svg" /></a>
  <a href="https://github.com/yallapps/yalltv/releases"><img alt="Release" src="https://img.shields.io/github/v/release/yallapps/yalltv?include_prereleases&label=release" /></a>
  <a href="LICENSE"><img alt="GPL-3.0 licence" src="https://img.shields.io/badge/licence-GPL--3.0-8b6cff" /></a>
  <img alt="Android 7.0+" src="https://img.shields.io/badge/Android-7.0%2B-3ddc84?logo=android&logoColor=white" />
  <a href="https://ko-fi.com/yallapps"><img alt="Support on Ko-fi" src="https://img.shields.io/badge/Ko--fi-support-ff5e5b?logo=ko-fi&logoColor=white" /></a>
</p>

<p align="center">
  <a href="https://yallapps.github.io/yalltv/">Website</a> ·
  <a href="https://github.com/yallapps/yalltv/releases/latest/download/yalltv.apk">Download the APK</a> ·
  <a href="https://github.com/yallapps/yalltv/releases">Releases</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

---

YallTV plays content from **your own, legally authorised sources**: M3U / M3U8 playlists (link or file),
Xtream Codes compatible servers and XMLTV programme guides. The interface is native on both the TV (remote and
D-pad) and the phone (touch).

> YallTV does not provide, host, sell or suggest any channel, subscription, playlist or content.
> It ships with no preloaded sources and does not circumvent DRM or access restrictions.

## Download

**One APK for every device** (Android 7.0 or later): the same file installs on a TV, a box, a phone or a tablet,
and YallTV picks the right interface by itself.

| Device | How to install |
|---|---|
| **Android TV, Google TV, Fire TV, Android boxes** | Install the **Downloader** app from your TV's store, then enter **`yallapps.github.io/yalltv/android`** (see [Install on a TV](#install-on-a-tv)) |
| **Android phones and tablets** | [**Download `yalltv.apk`**](https://github.com/yallapps/yalltv/releases/latest/download/yalltv.apk), open it and allow the install |
| **Test builds (beta)** | [yallapps.github.io/yalltv/beta](https://yallapps.github.io/yalltv/beta/) — newest features, may contain bugs |

Both links always point to the latest stable version:

| | Link |
|---|---|
| Short link (easy to type on a TV) | `yallapps.github.io/yalltv/android` |
| Direct APK | `https://github.com/yallapps/yalltv/releases/latest/download/yalltv.apk` |

**Automatic updates** afterwards: once a day YallTV checks for a new version, downloads it, verifies its SHA-256 and
hands it to the Android installer. Your sources, favourites and settings are kept. You can turn this off in
Settings › Updates.

Each release also lists `SHA256SUMS.txt` and the SHA-256 of the signing certificate, so you can check the APK you
downloaded.

### Install on a TV

1. On the TV, install **Downloader** (by AFTVnews) from the Google Play Store or the Amazon Appstore.
2. Allow Downloader to install apps: Settings › Apps › Security / Device preferences › *Install unknown apps*
   (Fire TV: Settings › My Fire TV › Developer options).
3. Open Downloader, type **`yallapps.github.io/yalltv/android`** and confirm. Install, then open **YallTV** from the apps row.

## Screenshots

> Rendered with an **entirely fictional catalogue**: made-up channels, programmes and titles.
> YallTV provides no content.

<p align="center">
  <img src="docs/screenshots/tv/home.png" alt="Home" width="48%" />
  <img src="docs/screenshots/tv/guide.png" alt="Programme guide" width="48%" />
  <img src="docs/screenshots/tv/live-player.png" alt="Live TV player" width="48%" />
  <img src="docs/screenshots/tv/sources.png" alt="Sources" width="48%" />
</p>

## Features

- **Sources:** M3U / M3U8 playlists by link or local file, Xtream Codes accounts (checked against the server
  before saving). Streaming import that copes with very large playlists, with a clear summary (channels,
  movies, series, duplicates, invalid entries) and per-source diagnostics.
- **Live TV:** categories, favourites, now / next with progress, channel up / down from the remote, picture
  format, automatic reconnection.
- **Programme guide (XMLTV):** remote link (gzip supported) or local file, guide detected from the playlist or the
  Xtream server, 8 days, refresh every 12 h, **smart channel matching** (“FR | Channel HD” = “Channel”) and manual
  guide-channel choice.
- **Movies and series:** catalogues by category, details (plot, year, duration, rating), seasons and episodes,
  per-episode progress, “Continue S1 E2”, next episode with a countdown.
- **Resume and history:** resume points for movies and episodes, “Continue watching” on Home.
- **Search** across channels, categories, movies, series and programmes.
- **Profiles:** up to 6, each with its own favourites, history and resume points; “Who's watching?” at start.
- **Parental controls:** PIN, locked categories, restricted adult categories, kids profiles.
- **Personalisation per profile:** hide and reorder categories, preferred audio and subtitle languages, start
  screen.
- **Two native interfaces:** a 10-foot UI built for the remote on TV, a touch UI on phones and tablets.
- **Private by design:** credentials encrypted with the Android Keystore, nothing sent to YallApps.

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

---

## For developers

### Quick start

Requirements: JDK 17+ (21 recommended), Android SDK with platform 35. Android Studio works out of the box.

```bash
./gradlew assembleDebug                                    # build the debug APK
./gradlew unitTest                                        # all unit tests
./gradlew :app:lintDebug                                   # lint, every module
./gradlew :app:installDebug                                # install on a connected device / emulator
```

See [docs/development.md](docs/development.md) for environment setup, running on Android TV, the debug
form-factor override, signing and releases.

### Documentation

- [Architecture & decisions](docs/architecture.md)
- [Development guide](docs/development.md)
- [Changelog](CHANGELOG.md)

### Tech stack

Kotlin · Jetpack Compose · Compose for TV (`tv-material`) · Material 3 · Navigation Compose (type-safe) ·
Hilt · Room · DataStore · Coroutines/Flow · Android Keystore · JUnit4 · MockK · Turbine · Robolectric ·
GitHub Actions · Media3 (ExoPlayer, HLS) · OkHttp · Paging 3 · Coil.

### Status

| Phase | Scope | State |
|---|---|---|
| 0 — Foundation | Architecture, design system, TV & mobile shells, navigation, DI, persistence, security, CI | ✅ Done |
| 1 — IPTV MVP | M3U import, Xtream Codes, sources, live TV, favorites, search, Media3 player | ✅ Done |
| 2 — Media experience | Movies, series, XMLTV EPG, guide, history, resume | ✅ Done |
| 3 — Smart features | Profiles, diagnostics, smart EPG matching, QR pairing, parental controls | ✅ Done (sync: architecture only) |
| 4 — Free edition | Every feature free, no account, no ads, no analytics; voluntary donations (Ko-fi, PayPal) | ✅ Done |
| 5 — Production readiness | Device/remote testing, performance, security & accessibility reviews | Planned |

## License

YallTV is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License v3.0](LICENSE). The YallTV name and logo are not covered by this license: forks
must use their own name and icon. Bundled fonts are under the SIL Open Font License, see
[third-party notices](docs/third-party-notices.md).
