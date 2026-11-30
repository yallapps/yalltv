# YallTV roadmap — feature parity

Goal: bring YallTV to the feature level of comparable open-source IPTV players (reference: Ultra TV, MIT), on
**Android TV and Android mobile first**. Desktop, Samsung (Tizen) and LG (webOS) are a separate decision, later.

## Ground rules

- **Private by default.** Anything that contacts a third-party service (metadata, ratings, subtitles, tracking,
  sport, cloud sync) is **off by default**, switched on per feature in Settings › Online services, with a plain
  sentence saying what is sent and to whom. With every switch off, the README privacy promise stays true.
- **No YallApps server unless unavoidable.** Prefer local-network solutions (phone ↔ TV) and the user's own keys
  or accounts. API keys never ship in the APK in clear.
- Each lot ships on its own: tests, ADR in `docs/architecture.md`, CHANGELOG entry, screenshots.

Legend: 🟢 local only · 🟡 optional online service (opt-in) · 🔴 needs a backend

## Phase 6 — Live TV and player

| Lot | Feature | Type | Notes |
|---|---|---|---|
| 6.1 | ✅ **Replay / catch-up** from the guide (Xtream `tv_archive`, M3U `catchup` attributes) | 🟢 | Done (ADR-023); start-over from the live player still to do |
| 6.2 | ✅ **Live pause (timeshift)**: circular disk buffer for MPEG-TS | 🟢 | Size and location in Settings; off on low-storage devices |
| 6.3 | ✅ Number zapping, **last channel** key, 20 recent channels, Channel +/− keys | 🟢 | |
| 6.4 | ✅ **Quality badges** (SD, HD, FHD, 4K, HEVC…) to tell apart same-name channels | 🟢 | Parsed from names and stream info |
| 6.5 | ✅ Channel **video preview** in the list, OK goes full screen without reloading | 🟢 | Disabled on low-tier devices |
| 6.6 | ✅ **Sleep timer** (30 / 60 / 90 min, end of programme) | 🟢 | |
| 6.7 | 🟡 **Reminders** ✅ and **scheduled recordings** from the guide | 🟢 | WorkManager; recordings to app storage |
| 6.8 | **Second engine: LibVLC** (Auto / ExoPlayer / VLC), automatic fallback, per-channel memory; decoding Auto / HW / SW | 🟢 | LGPL; adds native libs → per-ABI APKs to keep size down |
| 6.9 | ✅ **Adaptive profile**: device tier (RAM, cores, HW codecs) and network quality drive buffer, max resolution, effects | 🟢 | On phones, cap resolution to the UI size, not the physical panel |

## Phase 7 — Android TV integration, interface and sources

| Lot | Feature | Type | Notes |
|---|---|---|---|
| 7.1 | 🟡 **Google TV / Android TV home** (Watch Next ✅; Favourites / New releases channels to do): “Continue watching” (Watch Next), Favourites and New releases channels, `yalltv://` deep links | 🟢 | TV provider API |
| 7.2 | 🟡 **Voice and global search** (voice + Search key ✅; system-wide search to do) (Search / mic keys, system search) | 🟢 | |
| 7.3 | ✅ **Themes**: Light, Dark, **Black (OLED)**, Automatic; **accent colour**, **text size**, 12 / 24 h clock, time zone | 🟢 | |
| 7.4 | ✅ **Home rows**: show / hide / reorder; rotating “Featured”; filters (sort, decade, rating); genres detected automatically | 🟢 | |
| 7.5 | ✅ **Simple mode**: six large tiles, per profile | 🟢 | |
| 7.6 | 🟡 **Languages**: Arabic (RTL) ✅, Spanish | 🟢 | Site already has `ar` |
| 7.7 | ✅ **Stalker / Ministra portals** (MAC address): live TV · ⏳ portal VOD, series and guide | 🟢 | |
| 7.8 | ✅ **Subscription info** (Xtream: status, expiry, connections) | 🟢 | |
| 7.9 | ✅ **Hidden categories never loaded** (not stored, not indexed) · ⏳ categories by language | 🟢 | Faster import |
| 7.10 | ✅ **Custom DNS** (Google, Cloudflare, Quad9, DoH) with fallback · ⏳ custom resolver | 🟢 | |
| 7.11 | ✅ **Memory & storage** screen, memory-saving mode for modest boxes · ⏳ typo-tolerant search (FTS) | 🟢 | |
| 7.12 | ✅ **Custom XMLTV guide** per source (replace / complete) and additional guide for channels without programmes | 🟢 / 🟡 | Free public guides are opt-in |

## Phase 8 — Downloads and personal libraries

| Lot | Feature | Type | Notes |
|---|---|---|---|
| 8.1 | ✅ **Downloads**: movies, episodes, whole seasons; queue, pause / resume / retry, Wi-Fi only; offline screen | 🟢 | Media3 DownloadManager |
| 8.2 | ✅ **Jellyfin / Emby** libraries, resume synced with the server · ⏳ LAN discovery, transcoding | 🟢 | User's own server |
| 8.3 | **Plex** (link by code at plex.tv/link) | 🟡 | Talks to plex.tv |
| 8.4 | ✅ **NAS (SMB)** share browsing | 🟢 | |

## Phase 9 — Phone companion (local network, no account)

| Lot | Feature | Type | Notes |
|---|---|---|---|
| 9.1 | ✅ **Send a playlist from the phone**: TV shows a QR code, a local page receives M3U links and Xtream accounts (Stalker with 7.7) | 🟢 | Done (ADR-024); LAN only, one-time key |
| 9.2 | ✅ **Phone remote and search** over the LAN, off by default, protected by a key | 🟢 | |

## Phase 10 — Optional online services (all opt-in)

| Lot | Feature | Type | Notes |
|---|---|---|---|
| 10.1 | **Rich details**: TMDB (poster, plot, cast, trailer), Fanart.tv logos and backdrops, TVmaze next episode | 🟡 | Key handling to decide: user key or a key proxy (🔴) |
| 10.2 | **Ratings**: IMDb / Rotten Tomatoes (OMDb), actor and director pages | 🟡 | Same key question |
| 10.3 | **Skip intro / recap / next episode** (TheIntroDB, no key) | 🟡 | |
| 10.4 | **Online subtitles** (OpenSubtitles) and advanced subtitle style | 🟡 | Style part is 🟢 and can ship earlier |
| 10.5 | **Tracking**: Trakt or Simkl (OAuth + PKCE), watchlist, recommendations, scrobbling | 🟡 | Device-code login on TV |
| 10.6 | **Sport**: live scores, fixtures, standings, no-spoiler mode | 🟡 / 🔴 | Several free providers; most need a key proxy |
| 10.7 | **Cloud sync** of profiles, favourites, history, resume points | 🔴 | Needs a backend; the Phase 3 sync architecture (consent, scopes, merge) is ready for a transport |

## Open decisions

- **API keys for 🟡 services**: ask the user for their own key, or run a small YallApps key proxy (🔴, and a change
  to the privacy text). To settle before Phase 10.
- **Cloud sync backend**: provider, hosting cost, data retention. To settle before 10.7.
- **Other platforms** (Windows, Mac, Linux, Tizen, webOS): Compose Multiplatform vs a separate web app. After
  Phase 9.
