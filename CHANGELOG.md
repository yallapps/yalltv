# Changelog

All notable changes to YallTV are documented here. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
versioning: [SemVer](https://semver.org/).

## [Unreleased]

### Added
- **TV home screen integration** (Android TV / Google TV, Android 8+): movies and episodes you are watching appear
  in the home screen's Continue watching / Play next row and open straight in the player. Finished titles are
  removed. The list is written to the TV's own provider on the device; nothing leaves it.
- **Voice search**: a mic button in Search opens the system speech recognizer (Google TV, phones); on TV the
  remote's Search key opens YallTV search from any screen.
- **Reminders** from the guide: OK (or a tap) on an upcoming programme sets a reminder, marked with a bell.
  When it starts, YallTV offers to watch it if the app is open, and phones also get a notification.
- **Downloads** of movies, episodes and whole seasons (Download on a movie, an episode or a season, then Settings › Downloads): saved on the device over Wi-Fi or
  Ethernet with a progress notification, paused, resumed or deleted, and played without a connection.
- **Live pause**: pausing a live channel keeps recording it to the device; play picks up where you paused, with
  how far behind live you are shown, and Back to live returns to the broadcast. Buffer size (up to 512 MB, 1 GB or
  2 GB, or off) in Settings › Live pause; it is skipped when the device lacks free space. HLS channels pause natively.
- **Channel preview** (TV): staying on a channel in Live TV plays it in a preview window beside the list, and OK
  continues it full screen without reconnecting. Off on low-memory devices.
- **Home rows**: Home now suggests new movies, top rated movies and series, and rows for the genres found in your
  category names; on TV a rotating "Featured" stage presents titles. Each profile shows, hides and reorders its rows
  in Personalization › Home rows. Locked, adult and hidden categories are never suggested.
- **Sort and filters** in Movies and Series: provider order, name, newest or best rated first; years by decade;
  minimum rating. The choice stays when you change category.
- **Hidden categories are not loaded**: a category hidden in every profile (Personalization › Categories) is skipped
  at the next import, so large playlists import faster and take less space. Showing it again reloads the source.
- **DNS** (Settings): resolve names with Cloudflare, Google or Quad9 over encrypted DNS-over-HTTPS when your internet
  provider blocks a source; the device DNS takes over if the chosen resolver fails.
- **Memory & storage** (Settings): space used by the library, logos and posters, downloads and temporary files, with
  clean-up buttons, and a memory-saving mode for modest boxes (no channel previews, shorter playback buffers).
- **Additional guide** per source (Sources › Guide): a second XMLTV address fills the channels the main guide leaves
  without programmes, without replacing any.
- **Stalker / Ministra portals**: add a portal with its address and the MAC address registered with your provider;
  live channels and their genres are imported, and each playback asks the portal for a fresh link. The MAC address is
  stored encrypted like a password.
- **Phone remote** (Settings, off by default): scan a code to use a phone on the same Wi-Fi as a remote (arrows, OK,
  back, play / pause, channels) and as a keyboard for Search, while YallTV is open.
- **Adaptive profile**: modest devices get shorter buffers, pictures up to Full HD, lighter animations and no channel
  previews; on phones the picture is capped to the screen size, and to 720p on mobile data. Settings › Memory & storage
  shows the profile in use.
- **Jellyfin / Emby**: add your own server with its address, username and password; its movies and series appear
  in YallTV, play directly from the server, and resume points go both ways (what you watch here shows up on the server).
- **Network shares (SMB)**: add a shared folder of a NAS or computer (SMB 2/3, user or guest); its video files appear
  as movies, and "Show S01E02" files as series, each folder as a category, and play straight from the share.

### Fixed
- **Required updates are enforced.** When the YallApps site marks the installed build as no longer supported
  (`minSupportedVersionCode`), the update prompt says so, has no *Later* button, and is shown again even if an
  earlier prompt for the same version was postponed. Previously this field was ignored.

## [0.6.0] — First public release

### Changed
- **YallTV is free and open source** (GPL-3.0). Every feature works for everyone: no trial, no subscription,
  no account and no locked screen.
- **Nothing is sent to YallApps.** No device registration, no ads, no analytics: the app only connects to the
  user's own sources and guides. Settings › Privacy says so.
- Home: a "Support YallTV" tile; on phones an "Add a source" button appears on the welcome card while no
  source exists.
- The guide keeps the last 7 days of programmes (previously 6 hours) so they can be replayed; past days appear
  for channels with replay. Database v8 (automatic migration): replay settings per channel. Sources must be
  refreshed once to pick up their replay settings.

### Added
- **Support YallTV** page (Home tile and Settings): explains the donation model; Ko-fi and PayPal links as
  QR codes on TV (scan with a phone) and buttons on mobile. Links come from the build configuration and are
  validated (HTTPS, expected host only); none configured = "coming soon". Donations unlock nothing.
- **In-app updates:** once a day (can be turned off in Settings › Updates) YallTV reads a public file on
  yallapps.github.io; a new version is offered, downloaded, checked against its SHA-256 and installed with
  the system installer. Your sources, favorites and settings are kept.
- **Replay (catch-up)** from the programme guide, for channels whose provider keeps an archive: Xtream panels
  (`tv_archive`) and M3U playlists (`catchup`, `catchup-days`, `catchup-source`; `default`, `append`, `shift`,
  `flussonic` and `xc` schemes). Replayable programmes carry a replay icon; on TV, OK on a finished programme
  replays it, on mobile a tap does. Replays play with the movie player (seek ±10 s, progress bar).
- **Send from my phone** (TV): Add a source › Send from my phone shows a QR code; scan it with a phone on the same
  Wi-Fi, type the playlist link or Xtream account on the phone, and the source is added on the TV. The page is
  served by the TV on the local network only, with a one-time key, and closes after the first source or 10 minutes.
- **Number zapping** in the live player: type a channel number with the remote (it opens after a short pause or
  with OK), and the **last channel** key goes back to the previous channel.
- **Quality badges** (SD, HD, FHD, 4K, 8K, HEVC) read from channel names, in channel lists and the player.
- **Sleep timer** in the live player: 30, 60 or 90 minutes, then playback pauses.
- **Subscription details** for Xtream accounts in Sources › Diagnostics: status, expiry date, connections in use
  and trial flag, asked live from the provider (nothing stored).
- **Themes** in Settings › Display: Midnight (dark), Black for OLED screens, Light, or Automatic (follows the
  device); five **accent colours** (violet, blue, teal, amber, rose); four **text sizes**.
- **Simple mode** per profile (Settings › Personalisation): Home shows six large tiles only (live TV, guide,
  movies, series, search, settings).
- **Arabic** translation with a right-to-left layout. On Android 13 and later, Settings › Apps › YallTV › Language
  lets you choose English, French or Arabic for YallTV alone.

### Fixed
- TV: focus no longer jumps to the Home tab after "Refresh" on a source.
- A refresh requested right after an import finished is no longer ignored.

## [0.5.0] — Phase 3: smart features

### Added
- **Profiles:** up to 6 profiles with their own favorites, history and resume points (sources are
  shared); "Who's watching?" at start when several exist; colour, name, kids flag; profile chip on Home.
- **Parental controls:** 4-digit PIN (hashed, throttled), locked categories, "restrict adult categories"
  (name-based detection), kids profiles that never see restricted content, PIN to play restricted
  content elsewhere, PIN to leave a kids profile; remote-friendly PIN pad (D-pad and number keys).
- **Personalisation per profile:** hide and reorder categories, preferred audio/subtitle languages,
  automatic subtitles, picture format, start screen.
- **Smart guide matching:** tolerant matching ("FR | Channel HD" = "Channel") and manual guide-channel
  choice from the Guide screen, kept across refreshes.
- **Source diagnostics:** last import report, content statistics and an on-demand check of up to 20
  streams.
- Synchronisation architecture (consent, scopes, deterministic merge) — not active, no transport yet.

### Changed
- Database v7 (automatic migrations from v3): profiles, session, parental locks, personalisation,
  guide match keys and mappings, import reports. Existing personal data moves to the default profile.

## [0.4.0] — Phase 2: media experience

### Added
- **Movies:** catalogue by category (poster grid; TV two-pane, mobile chips), details with plot, year,
  duration and rating (fetched on demand from Xtream panels), Play / Resume / Start over.
- **Series:** catalogue, details with seasons and episodes, per-episode progress, "Continue S1 E2".
  Xtream episodes load when a series is opened (cached 24 h, retry on failure); playlist episodes are
  grouped at import from their names (`S01E02`, `1x02`, `Season 1 Episode 2`, …).
- **Programme guide (XMLTV):** remote link (gzip supported) or local file, automatic guide from the
  playlist `url-tvg` or the Xtream server, custom guide per source, refresh every 12 h or on demand,
  streaming parser (constant memory, 2 M programme cap, window now-6 h … now+8 days), channel mapping by
  `tvg-id` then display name, per-programme timezone offsets shown in the device timezone.
- Guide screen (channels × local day, 8 days), now/next with progress in Live TV, upcoming programmes in search.
- **Watch history and resume:** resume points for movies and episodes (saved every 10 s, on pause, in
  background and on exit; completed at 95 %), Home "Continue watching", next episode with a 10 s countdown.
- VOD player: ±10 s seeking (remote Left/Right, rewind/fast-forward keys, buttons), mobile seek bar.
- Unified search over channels, categories, movies, series and programmes.

### Changed
- M3U imports put movies and series in their own catalogues instead of the channel table.
- Database v3 (automatic migration from v2): movies, series, episodes, playback progress, guide channels
  and programmes. Resume points use stable keys and survive re-imports.
- Failed or partial guide refreshes keep the previous guide (same generation switch as playlists).

## [0.2.0] — Phase 1: IPTV MVP

### Added
- Sources: add an M3U/M3U8 playlist by link or local file, or an Xtream Codes account (validated
  against the server before saving); list with live import progress, diagnostics, refresh, stop and delete.
- Smart import: streaming parser for large playlists, EXTINF attributes, EXTGRP, VLC/Kodi header options,
  EPG URL detection, duplicate and invalid entry detection, movies/episodes kept for Phase 2, clear summary.
- Atomic imports: previous content stays visible during an import and is kept on failure or cancellation.
- Live TV: categories, favorites, recently watched, paged channel lists with logos; TV two-pane layout
  (long-press OK for favorites) and mobile chips layout.
- Unified search across channels and categories, accent- and case-insensitive.
- Media3 player: HLS and other formats supported by the device, channel up/down (D-pad, CH+/CH-),
  play/pause, audio and subtitle track selection, fit/stretch/zoom, automatic retry with backoff,
  explicit messages for unsupported formats, access denied or unavailable streams.
- Home: “Add a source” call to action and recently watched row; Settings: “Manage sources”.
- Database v2 with tested automatic migration from v1.

### Security
- Xtream passwords never stored in URLs or the database; playback URLs built at play time from
  Keystore-encrypted credentials. HTTPS→HTTP redirects refused. INTERNET is the only permission.

## [0.1.0] — Phase 0: Foundation

### Added
- Multi-module Android project (Kotlin 2.1, AGP 8.10, Compose) with `build-logic` convention plugins and a
  single version catalog.
- One APK for Android TV / Google TV and phones/tablets, with automatic form-factor detection.
- Android TV shell: collapsible side drawer, D-pad focus handling, overscan-safe layouts, launcher banner.
- Mobile shell: bottom navigation bar on compact screens, navigation rail on tablets / large screens.
- Type-safe navigation between Home, Live TV, Movies, Series, Search and Settings.
- YallTV design system: Saffron-on-ink dark theme, TV and mobile typography scales, reusable components
  (buttons, cards, focus cards, list/toggle rows, dialogs, empty/error/loading states, logo, icon set).
- Settings: *Reduce motion* preference, current plan, privacy summary, *Delete all local data*, about/legal notice.
- Local persistence foundation: Room database (exported schemas) and Preferences DataStore.
- Security foundation: Android Keystore AES-256-GCM encryption, encrypted credential store, URL validation,
  log redaction, no backup or device transfer of app data, no permissions requested.
- Provider-independent entitlement model (Free / verified Premium) — free tier only for now, no client-side unlock.
- 61 unit tests (JVM + Robolectric), GitHub Actions CI (build, tests, lint, R8 release) and tag-based release workflow.
- English and French translations.
