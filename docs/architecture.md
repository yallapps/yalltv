# YallTV architecture

## Overview

Pragmatic Clean Architecture + MVVM, one Gradle module per responsibility, convention plugins to keep
build files short. Business logic is written once and shared by the TV and mobile presentations.

```
app ───────────────► feature:* ──────► domain ◄────── core:data ──► core:database (Room)
 │  (TV shell,          │ (ViewModel     (models,         │        ──► core:datastore (prefs)
 │   mobile shell,      │  + tv/ and     repositories,    │        ──► core:security (Keystore)
 │   NavHost, DI root)  │  mobile/       use cases,       │
 │                      │  screens)      policies)        │
 └──────────────────────┴──► core:designsystem (tokens, TV + mobile components)
                               core:common (dispatchers, clock, form factor)   core:testing (fakes, rules)
```

| Module | Type | Responsibility |
|---|---|---|
| `app` | Android app | Single APK for TV + mobile, `MainActivity`, form-factor detection, TV drawer shell, mobile bar/rail shell, navigation graph, Hilt root |
| `feature:home`, `live`, `movies`, `series`, `search`, `settings` | Android lib | One feature each: shared ViewModel + `tv/` and `mobile/` screens, type-safe route. `live` also hosts the programme guide |
| `feature:profiles` | Android lib | Profile picker and management, parental controls, per-profile personalisation |
| `domain` | Kotlin/JVM | Models, repository interfaces, use cases. No Android dependency |
| `feature:sources` | Android lib | Source list (sync and guide status, diagnostics, refresh/delete), add-source form (M3U link/file, Xtream), per-source guide settings |
| `feature:player` | Android lib | Full-screen players: live (zapping, remote keys) and VOD (resume, seeking, next episode); tracks, aspect, error recovery |
| `core:data` | Android lib | Repository implementations, import pipeline (`DefaultSourceSyncManager`), guide sync (`DefaultEpgSyncManager`), playback resolver, Hilt bindings |
| `core:database` | Android lib | Room database v7 (sources, categories, channels, movies, series, episodes, guide, profiles and their personal data, parental locks, personalisation, guide mappings; schemas in `core/database/schemas`) |
| `data:epg` | Kotlin/JVM | Streaming XMLTV parser (XmlPullParser API, gzip detection, time window, timezone offsets) |
| `core:network` | Android lib | Shared OkHttp client, HTTPS→HTTP redirect guard |
| `core:player` | Android lib | Media3 player factory, playback error classification, retry policy, track helpers |
| `data:playlist` | Kotlin/JVM | Streaming M3U/M3U8 parser with diagnostics |
| `data:xtream` | Kotlin/JVM | Xtream Codes compatible API client (OkHttp + kotlinx.serialization) |
| `core:datastore` | Android lib | Non-sensitive preferences (Preferences DataStore) |
| `core:security` | Android lib | Keystore AES-GCM cipher, encrypted `SecureStore`, URL validation, log redaction |
| `core:designsystem` | Android lib | Colour/type/spacing tokens, `YallMobileTheme`, `YallTvTheme`, reusable components, icon set |
| `core:common` | Kotlin/JVM | Dispatcher qualifiers, `Clock`, `FormFactor`, `AppBuildInfo` |
| `core:testing` | Kotlin/JVM | Fakes for every repository, `MainDispatcherRule`, in-memory DataStore |
| `build-logic` | Included build | Convention plugins: `yalltv.android.{application,library,compose,feature,hilt,room}`, `yalltv.jvm.library` |

Dependency rules: features never depend on each other or on `core:data`; `domain` has no Android
dependency; only `app` (and tests) see every module. Versions live in `gradle/libs.versions.toml` only.

## Decisions (ADR log)

### ADR-001 — One APK for TV and mobile, presentation split by package
**Decision.** A single `app` module and APK (`leanback` and `touchscreen` declared *not required*). The form
factor is resolved once at launch (`UiModeManager` television mode or `FEATURE_LEANBACK`) and the activity
composes either `TvApp` (TV Material, side drawer, D-pad focus) or `MobileApp` (Material 3, bottom bar on
compact widths, navigation rail from 600dp). Each feature exposes one ViewModel and two screen packages.
**Why.** One APK to distribute, zero duplicated business logic; TV and mobile UIs stay
genuinely different (not a scaled-down TV UI). **Alternative rejected.** Two application modules: doubles
release/signing work and invites logic duplication. Can still be split later without touching features.

### ADR-003 — Secrets: Android Keystore + encrypted DataStore
**Decision.** Credentials (Xtream username/password) are encrypted with AES-256-GCM using a
non-exportable Keystore key (`KeystoreSecretCipher`) and stored in a dedicated DataStore (`SecureStore`),
one entry per field, referenced from Room by an opaque `credential_ref`. Room and the preferences file
never contain secrets. Undecryptable entries (key lost after reinstall/restore) are purged and treated as
"credentials needed again". **Why not `EncryptedSharedPreferences`.** Deprecated by AndroidX.
**Backups.** `allowBackup=false` plus backup/data-extraction rules excluding everything: secrets and
playlists never leave the device (they would be unreadable elsewhere anyway).

### ADR-004 — Defensive input handling
`UrlValidator` accepts only `http`/`https` URLs with a host and valid port, flags plain HTTP (UI should warn;
many providers are HTTP-only, so it is allowed) and flags embedded credentials. `Redactor` masks user-info,
credential query parameters and Xtream stream paths (`/live/<user>/<pass>/`) before anything is logged.
Release builds strip `Log.v/d/i` with R8.

### ADR-005 — Network access and cleartext
`INTERNET` is the only permission (files are opened through the system document picker, no storage
permission). Cleartext HTTP is allowed by the network security config because many providers only
serve HTTP and YallTV plays the user's own sources. Mitigations: URLs are never downgraded, HTTPS→HTTP
redirects are rejected (`HttpsDowngradeGuard`), only system CAs are trusted, no logging interceptor.

### ADR-007 — Xtream client without Retrofit
The server URL is user-supplied and the API is four GET endpoints whose JSON varies wildly between
panels (numbers as strings, objects instead of arrays, HTTP 200 errors). A small OkHttp +
kotlinx.serialization `JsonElement` client with defensive accessors is simpler and more robust than
Retrofit with typed DTOs, and avoids two dependencies. The stream list is decoded as a sequence so
30k+ entries never sit in memory as one tree.

### ADR-008 — Generation-based, atomic imports
Each source has an `active_generation`. An import writes rows to generation N+1 in batches of 500,
then a single transaction switches the source to N+1 and deletes N. Readers always join on the
active generation, so users keep browsing the previous content during an import, and a failed or
cancelled import (or a process kill) never leaves a half-imported list. Favorites and history are
keyed by a **stable key** (stream URL for M3U, `xtream:<id>` for Xtream), so they survive re-imports.
Duplicate entries are rejected by a unique index and counted in the import report.

### ADR-009 — Xtream credentials are never part of stored URLs
Xtream channels are stored with their stream id and container extension only; the playable URL
(which embeds username/password) is built by `PlaybackResolver` at play time from the Keystore-
encrypted credentials and is never logged or persisted. Credentials are validated against the
server before a source is saved. M3U links are stored as entered (the user may have pasted a link
containing credentials); they live only in the private, non-backed-up database and are shown redacted.

### ADR-010 — Player ownership and recovery
`PlayerViewModel` owns the ExoPlayer and releases it in `onCleared`; the stream is stopped (not just
paused) when the app goes to background. Errors are classified (`PlaybackErrorClassifier`): network
and server errors are retried automatically up to 3 times with 1s/2s/4s backoff, `BEHIND_LIVE_WINDOW`
resumes at the live edge, unsupported formats are reported immediately without retry — YallTV never
claims it can play a codec the device lacks. Hardware decoders are preferred with automatic fallback.

### ADR-006 — Test strategy
JVM tests by default (fast, CI-friendly): domain and security logic in plain JUnit; Room DAO, Compose
components and full app navigation (real `MainActivity` + Hilt graph, storage swapped through
`@TestInstallIn`) under Robolectric. TV interactions are tested the way users perform them — focus +
`DPAD_CENTER` — because TV Material surfaces react to keys, not touch. Keystore crypto needs real
hardware-backed providers, so it is covered by an instrumented test (`core:security/src/androidTest`).
DataStore-backed code is tested with an in-memory `DataStore` (file-backed DataStore cannot atomically
replace files on Windows hosts). Only synthetic data is used (`example.invalid` hosts).

## Design system

Dark premium theme with one signature accent, **Saffron `#F5B83D`**, on deep ink surfaces
(`#0B0E14` → `#252C3A`). Components read semantic tokens (`YallTheme.colors.accent`, `surfaceElevated`,
`focusRing`…), never raw colours. TV typography is a larger scale (never below 14sp). TV components show a
Saffron focus ring and a 5% zoom; **Reduce motion** (Settings) disables zoom and decorative animation app-wide.
Overscan-safe padding (48dp × 27dp) is applied to every TV screen.

Components: `YallLogo`/`YallMark`, `EmptyState`, `ErrorState`, `LoadingIndicator`, `ScreenHeader`,
`SectionLabel`, `YallToggleIndicator`, `LibrarySectionScreen`; mobile `YallButton`, `YallCard`,
`YallTextField`, `YallConfirmDialog`; TV `TvButton`, `TvFocusCard`, `TvListRow`, `TvToggleRow`,
`TvConfirmDialog` (initial focus on the safe action), `TvSectionTitle`, `TvIcon`.

### ADR-015 — VOD catalogues and resume points
Movies and series get their own tables (not channel rows with a kind) because they have different
fields, screens and queries. They follow the playlist generation switch. Resume points are keyed by
`(source, content type, stable key)` — the stream URL for playlists, `xtream-vod:`/`xtream-ep:` ids for
Xtream — so they survive re-imports and lazy episode reloads. Completed at 95 %, offered from 30 s.
Xtream episodes and movie details are fetched lazily (one request per opened title) to keep imports fast.

### ADR-016 — XMLTV guide storage
Guides are parsed in streaming mode and stored per source with their own generation, switched in one
transaction; a failed refresh keeps the previous guide. Only now-6 h … now+8 days is kept and a source is
capped at 2 M programmes. Times are stored in UTC epoch milliseconds (XMLTV offsets applied at parse
time) and displayed in the device timezone. Channels are matched by `tvg-id` (case-insensitive), then by
normalized display name; matching is redone after every playlist import and guide refresh.
Guide location priority: user link/file → Xtream `xmltv.php` → playlist `url-tvg`. The Xtream guide URL
contains credentials: it is built on demand and never stored or logged.

### ADR-017 — Profiles through a session table
The active profile lives in a single-row `app_session` table and every personal query (favorites,
history, resume points, category layout, settings) reads it with a sub-select. Switching profile is
one UPDATE and Room re-emits every observed list by itself; no repository needs a profile parameter.
Data written before profiles existed belongs to the default profile (id 1). SQLite before API 30 has
no upsert, so session updates are "insert or ignore" + "update" in one transaction.

### ADR-018 — Parental controls
The PIN (4 digits) is stored as salt + PBKDF2-HMAC-SHA1 (available on API 24) inside the
Keystore-encrypted store; 5 wrong attempts lock entry for 60 s. A successful PIN unlocks for 15 min,
until the app goes to background or a kids profile is opened. Restricted = manually locked category
(keyed by source + type + remote key, so locks survive re-imports) or adult-looking name while the
adult filter is on. Kids profiles never see restricted content (filtered in SQL everywhere: lists,
search, guide, continue watching). Other profiles see it but playback needs the PIN, enforced in the
playback resolver, not only in the UI. Without a PIN, restrictions only hide content in kids profiles
(the settings screen says so). Leaving a kids profile, or managing profiles from it, needs the PIN.

### ADR-019 — Smart guide matching
Matching order: tvg-id → exact normalized name → tolerant match key (country prefix, quality/codec
tags, brackets and punctuation removed, "+1" kept) → manual mapping, which always wins. Manual choices
are stored by (source, stable key) so they survive re-imports and guide refreshes.

### ADR-020 — Diagnostics and synchronisation boundaries
Diagnostics are computed locally; the stream check downloads the first bytes of at most 20 streams
through the playback resolver (parental rules apply) and never displays or logs URLs.
Synchronisation is an architecture only (`domain/sync`): opt-in consent per scope, no scope for
sources, credentials or the PIN, portable keys, last-writer-wins with tombstones. No transport is
implemented and nothing is presented to users as synced.

### ADR-021 — Free, donation-supported edition
**Decision.** YallTV ships free with every feature and is supported by voluntary donations (Ko-fi,
PayPal). There is no account, no device identifier, no ads, no analytics and no call to YallApps: the app
only talks to the user's own sources and guides. Donation links are build-time configuration validated by
Gradle (HTTPS, expected host). Distribution is a signed APK outside Google Play, where external donation
links are allowed; a Play Store build would need Play Billing for donations or no link at all. Donations
never unlock anything. The source code is public under GPL-3.0.

### ADR-022 — In-app updates from the YallApps site
**Decision.** Release builds check a static manifest on GitHub Pages (`yalltv/latest.json`, `beta.json` for
test builds) at most once a day and on demand, download the APK from GitHub Releases into the app cache,
verify its SHA-256 against the manifest and hand it to the system installer through a `FileProvider`
(`REQUEST_INSTALL_PACKAGES`). Only HTTPS downloads under `github.com/yallapps/` are accepted; Android itself
refuses an update signed by another key. The check sends no identifier and can be turned off. One shared
`UpdateCoordinator` (application scope) drives the startup prompt and the Settings row.

### ADR-023 — Replay (catch-up)
**Decision.** Replay settings are read at import and stored per channel (`catchup_type`, `catchup_days`,
`catchup_source`, database v8). Xtream panels announce them with `tv_archive` / `tv_archive_duration`; M3U
playlists with `catchup` / `catchup-type`, `catchup-days` (or `tvg-rec` / `timeshift`) and `catchup-source`,
on the entry or as `#EXTM3U` defaults. Supported schemes follow Kodi IPTV Simple: `default` (full template),
`append`, `shift`, `flussonic` and `xc`. Like live URLs, replay URLs are built only at play time
(`PlaybackResolver.resolveCatchup`), so Xtream credentials are never stored. Xtream `timeshift` times are
written in the panel's zone (`server_info.timezone`, read when the replay starts; device zone as fallback).
The guide now keeps 7 days of past programmes (`Catchup.MAX_DAYS`); past days are only offered for channels
with replay. A programme is replayable once started and while inside the channel's window. Replays play in
the movie player (seek, no resume point, no next episode). No third-party service is involved.

### ADR-024 — Send a source from the phone over the local network
**Decision.** The TV runs a tiny HTTP server (`core:companion`, plain `ServerSocket`, no dependency) only while the
"Send from my phone" screen is open. It binds to the device's private IPv4 address (never all interfaces), uses a random
128-bit one-time key in the URL shown as a QR code, accepts requests of at most 16 KB, stops after the first added
source, after 10 minutes or after 20 wrong keys, and answers with strict security headers (CSP, no-store,
no-referrer). The phone page posts the form; the TV adds the source through `SourceRepository` exactly like the
on-screen form (same validation, credentials encrypted). Nothing goes through the internet or a YallApps server.
Traffic stays on the local network but is plain HTTP: the page says to use it on a trusted Wi-Fi.

### ADR-025 — Themes, accent colours and text size
**Decision.** Appearance stays token-based: `yallColors(mode, dark, accent)` builds the `YallColors` set for Midnight
(dark, default), Black (true black for OLED, lifted surfaces) and Light (accent shades chosen for 4.5:1 contrast on
light surfaces); Automatic follows the device. The text size multiplies every `YallTypography` style (0.9 to 1.3).
Components keep reading semantic tokens only; the few hard-coded whites left are on artwork, video or brand
surfaces where they are correct in every theme. Preferences are device-wide (DataStore), not per profile.

### ADR-026 — Simple mode per profile, stored in DataStore
**Decision.** Simple mode replaces Home with six large tiles for the profiles that turn it on. The set of profile ids
lives in the device DataStore (`simple_mode_profiles`) rather than in the Room profile settings, to avoid a schema
migration for one flag; ids of deleted profiles are harmless leftovers. Settings stays reachable from the tiles, so
the mode can always be turned off.

### ADR-027 — TV home screen "Continue watching" through Watch Next
**Decision.** `core:tvhome` mirrors the active profile's continue-watching list (resumable movies and episodes) into
the framework TV provider's Watch Next table (TvContract, API 26, no extra library), keyed by an internal id so rows are updated in place
and removed once finished or gone. Each row opens `yalltv://play/<movie|episode>/<id>`, handled by `MainActivity`
and played through the normal VOD route (parental rules apply in the resolver). It runs only on TV devices with
Android 8+, and failures of the provider are ignored. Google is moving this row to the Engage SDK; Watch Next stays
the dependency-free option until that is worth adopting.

### ADR-028 — Programme reminders
**Decision.** Reminders live in private SharedPreferences (`core:reminders`). Each one gets an inexact `AlarmManager`
window (no exact-alarm permission) whose receiver posts a notification that opens `yalltv://play/live/<channel>`;
alarms are set again after a reboot. Android TV hides most notifications, so while the app runs a 15-second ticker
emits due reminders and an app-wide prompt offers to watch the channel. The notification permission (Android 13+)
is asked when the first reminder is set.

### ADR-029 — Offline downloads with Media3
**Decision.** Movies are downloaded with Media3's `DownloadManager` (progressive files and HLS) into one
app-private `SimpleCache` that is never evicted, run by a `DownloadService` foreground service (dataSync) with
Media3's progress notification, on unmetered networks only. Titles and posters travel in the request data so the
Downloads screen works offline. The VOD player still resolves the content first (parental rules), then plays a
completed download from the cache instead of the network. The resolved URL can embed Xtream credentials; it stays in
Media3's app-private download index, like the credentials themselves stay in app storage.

### ADR-030 — Live pause with a circular disk buffer
**Decision.** Pausing an MPEG-TS live channel stops the player's own connection (many providers allow a single one)
and records the stream with OkHttp into fixed-size chunk files in the app cache; the oldest chunks are deleted past
the size chosen in Settings, and the size is capped to the free space minus a reserve (no pause below 64 MB).
Playing again plays the recording through a blocking, sequential `DataSource` (a progressive TS source with no known
length), so playback stays behind live until Back to live, a channel change or leaving the player, which all delete the
recording. HLS keeps using the server's live window. Seeking inside the buffer is not offered: TS has no index, and
the chunk timestamps only give the delay shown to the user.

### ADR-031 — Channel preview handed over to the full-screen player
**Decision.** On TV, the Live TV list previews the focused channel (after 800 ms on it) with its own ExoPlayer, owned
by `LiveViewModel` and released when the list leaves the screen or the app goes to the background. OK on the
previewed channel puts that player, with its resolved source, in the singleton `PlayerHandoff`; the full-screen
`PlayerViewModel` takes it instead of creating a player, so the stream keeps its connection (providers often allow one)
and nothing reloads. A player that nobody takes is released at the next hand-off. Previews are off on low-RAM devices
(`isLowRamDevice` or under 1.5 GB), where a second decoder and stream would hurt playback.

### ADR-032 — Home rows per profile, genres from category names
**Decision.** The Home layout (which rows, in what order) is a per-profile `HomeLayout` stored in DataStore as
"profileId|ROW,-HIDDEN_ROW,…", so no database migration is needed and rows added later appear at the end. Discovery
rows (new, top rated, genres, Featured) query only rows the profile shows, and never suggest items of locked, adult or
hidden categories, even for profiles that may open them: Home is often seen by the whole household. Providers rarely
give genres, so `GenreDetector` reads them from category names (whole-word keywords in several languages, Arabic with
or without the article); the three genres with the most movies get a row. On TV the stage rotates through the title to
resume and the featured titles every 8 s with a single layout, so the focused button keeps D-pad focus.

### ADR-033 — Categories hidden in every profile are not imported
**Decision.** At import, `DefaultSourceSyncManager` reads the categories of the source hidden by every profile
(`category_prefs`, keyed by remote key so the choice survives re-imports) and stores the category row but none of its
channels, movies or series. Keeping the row lets the layout editor show it as "not loaded"; showing it again triggers a
refresh of its source. A category that any profile still shows is imported as usual, so hiding never takes content
away from another profile.

### ADR-034 — Switchable DNS-over-HTTPS with device fallback
**Decision.** The shared OkHttp client (imports, APIs, images, playback, downloads) resolves names through
`SwitchableDns`, which uses the device DNS or DNS-over-HTTPS from Cloudflare, Google or Quad9 (okhttp-dnsoverhttps,
bootstrap IPs so no DNS is needed to reach them, a small separate client to avoid recursion). The choice is a device
preference applied at runtime by `DnsPreferenceApplier`; an empty answer or failure falls back to the device DNS, so a
blocked resolver never takes the app offline. Custom DoH URLs are left for later.

### ADR-035 — Additional guide completes, never replaces
**Decision.** A source may have an additional XMLTV address (stored per source in DataStore, so no migration). Each
refresh parses the main guide first, then the additional one into the same generation, keeping only channels whose id,
normalized name and match key the main guide does not cover with programmes; main-guide channels without programmes are
dropped so matching picks the additional entry. The additional guide is best effort: failures never fail the refresh.

### ADR-036 — Stalker portals: live channels, links resolved at play time
**Decision.** A new `data:stalker` module talks to Stalker / Ministra middleware like a MAG box: it tries
`portal.php` then `stalker_portal/server/load.php`, handshakes for a token and checks the profile of the MAC
address. The MAC is the subscriber's secret, so it goes to the encrypted credential store and never into logs or the
database. Import stores genres as categories and each channel's opaque play command (prefixed `stalker-cmd:`) in
`stream_url`; the playback resolver opens a fresh session and calls `create_link` for every playback, because portal
links expire. Portal VOD, series and the portal's own guide are left for later; a custom XMLTV guide works as for any
source.

### ADR-037 — Phone remote over the local network
**Decision.** `LanPhoneRemoteService` reuses the companion HTTP code: bound to the private IPv4 address only, on port
8765 when free (so a bookmark keeps working), behind a random 128-bit key kept in the encrypted credential store until
the user renews it; 20 wrong keys stop it until the next start. It runs only while the activity is started and the
setting (off by default) is on. Buttons arrive as `RemoteKey` values that `MainActivity` replays as key presses in its
own window, so focus, back and player shortcuts behave exactly as with the TV remote and nothing reaches other apps;
search text waits in the service until the Search screen takes it. Plain HTTP on the LAN, stated on the setting.

### ADR-038 — Adaptive profile from device tier and network
**Decision.** `DeviceProfile` (core:player, exposed as the domain `DeviceCapabilities`) classifies the device once:
modest (low-RAM flag, under 1.5 GB or two cores), powerful (3 GB and six cores or more), standard otherwise. Modest devices
get the memory-saving buffers, a 1080p cap, reduced motion and no previews. On phones every new player is capped to the
app's display size (not the panel's native resolution) and to 720p on a metered network, through the track selector's
maximum video size, so adaptive streams pick a smaller variant instead of decoding pixels nobody sees.

### ADR-039 — Jellyfin / Emby as a source
**Decision.** `data:jellyfin` speaks the REST API both servers share. Adding a server signs in once with the password,
which is then forgotten: only the user id and access token are stored, encrypted. An import maps each library to a
category and stores movies, series and all episodes (so series need no lazy loading), with `jellyfin-item:<id>` as
the stream placeholder; the resolver builds the direct-play URL with the token at play time, keeping it out of the
database. The server's watch state becomes the active profile's resume points at each import, and local progress is
reported back (every 30 s per item at most, and when finished), best effort when offline. LAN discovery and server-side
transcoding are left for later.

### ADR-040 — SMB shares with jcifs-ng and a player data source
**Decision.** `data:smb` wraps jcifs-ng (LGPL-2.1, SMB 2.0.2 to 3.1.1; R8 keeps its classes). An import walks the
share breadth-first (6 levels, 20,000 files at most) and stores video files as movies, or as episodes when the name
reads "Show S01E02", one category per folder. Playback URLs look like `smb://src<id>@host/share/path`: the source id
replaces the credentials, which `SmbDataSource` (a Media3 `BaseDataSource` with seeking) reads from the encrypted store
when the file opens, so no password travels in a URL or reaches logs. Downloads and live pause do not apply to shares.
