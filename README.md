# ZENORA

**MUSIC WITHOUT LIMITS** — a local-first Android music player with optional
Spotify and YouTube Music catalogue integrations, built by **AK0NG**.

[![Android CI & Pages](https://github.com/sh4d3xv/zenora/actions/workflows/deploy.yml/badge.svg)](https://github.com/sh4d3xv/zenora/actions/workflows/deploy.yml)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)

**Live progress dashboard:** https://sh4d3xv.github.io/zenora/

- Package: `com.zenora.music`
- Version: **2.2.2** (versionCode 17) — Liquid Glass premium, home-screen widget, shared track actions, playlist reorder, quick picks & forgotten favourites, pause-on-mute, skip-on-error, Listening Replay, play history, universal playlist import, dynamic artwork colours, interface fonts, player cover styles, ListenBrainz, content filters, per-network quality, crossfade, stats for nerds
- minSdk 26 · targetSdk 35 · compileSdk 35
- Kotlin 2.0.21 · Jetpack Compose (Material 3) · Media3 1.5.0 · Room 2.6.1 ·
  Hilt 2.52 · DataStore · OkHttp

---

## 1. What it does

| Area | Implementation |
| --- | --- |
| Local library | MediaStore scan → Room (`tracks`, `favorites`, `history`, `playlists`, `playlist_tracks`) |
| Playback | ExoPlayer inside a `MediaSessionService`; `MediaController` in the UI process |
| Playback tuning | Speed 0.5–2×, pitch 0.85–1.15×, skip-silence, sleep timer, crossfade 0–12 s, pause-on-mute, skip-on-error |
| Home-screen widget | Compact artwork widget with play/pause/prev/next routed to the existing Media3 service |
| Track actions | Shared sheet: play next, add to queue, start radio, favourite, add to playlist, open album/artist, share |
| Playlist editing | Reorder tracks up/down; save the live queue as a new playlist |
| Home shelves | Quick picks and forgotten favourites alongside recent, favourites and moods |
| Listening Replay | Month / year / all-time recap from the local play log: minutes, plays, top artists, tracks, albums and genres, with a plain-text share sheet |
| Play history | Full local play log, newest first, with Today/Yesterday timestamps, tap-to-play and clear |
| Streaming quality | Separate Wi-Fi / mobile ceilings (Saver, Balanced, High) applied by the YouTube resolver |
| Content filters | Optional explicit / AI-generated / family-friendly filtering of the public YouTube Music catalogue |
| Library | Live search and Title/Artist/Album/Recent sorting on the Songs tab |
| Stats for nerds | Player dialog with source, provider, format, codec, bitrate, sample rate, channels and buffer |
| Liquid Glass | Animated aurora backdrop, artwork tint with Ken Burns drift, palette-derived accent colours, floating dock, press feedback, six accents |
| Player cover | Glass / Vinyl (spins while playing) / Minimal presentation |
| Type & theme | System / light / dark, six accent colours, OLED pure-black, four interface font families |
| Auto radio | When the queue ends, appends more local tracks by the same artist or genre |
| Background playback | Foreground media service + media notification + lock-screen/Bluetooth transport controls |
| Android Auto | `MediaLibraryService` browse tree (songs, favorites, playlists, artists, albums, recent) with the same provider-aware MediaItem mapper as the phone UI |
| Queue | `setMediaItems` with playlist, shuffle, repeat off/all/one |
| Equalizer / visualizer | `android.media.audiofx` bound to the live audio session, plus 10 interpolated presets that adapt to the device band layout and AutoEQ `ParametricEQ.txt` import |
| Playlist import | JSON (Metrolist/RiMusic/InnerTune-style dumps), M3U/M3U8, CSV/semicolon/TSV, plain text and YouTube/YouTube Music playlist URLs through the Storage Access Framework or Search, matched by YouTube id, location then title/artist |
| Playlist sharing | M3U export through the Android share sheet |
| Stats | Play history → top tracks, top artists, total plays, listening time |
| Search | Local Room search + live YouTube Music search + Spotify link import |
| Theme | System / light / dark, six accent colors, OLED pure-black mode |
| Now-playing island | In-app expandable pill synced to the MediaSession state |
| Lyrics | Provider chain: SimpMusic → BetterLyrics → BiniLyrics → lrc.red → LyricsPlus → Unison → KuGou → Megalobiz → YouTube Music → LRCLIB → lyrics.ovh, Room cache, word highlight, auto-scroll, ±0.5 s offset |
| Lyrics translation | Optional DeepL or OpenAI-compatible translation, per-line aligned, keys encrypted on device |
| Romanization | On-device ICU transliteration (Han/kana/Hangul/Cyrillic/Arabic/Greek/Thai), cached per line |
| Backup | JSON export/restore of library, favorites, history, playlists and settings through the Storage Access Framework |
| Last.fm | Official API scrobbling with 50%/4-minute rule and "now playing" updates |
| ListenBrainz | User-token scrobbling (now playing + completed listens), token encrypted on device |
| Spotify (account) | OAuth 2.0 PKCE; imports playlist and saved-track **metadata**; tokens refresh and can be disconnected |
| Spotify (public) | Link resolution for track/album/playlist/artist via the public embed payload, 30 s preview URL, playlist import |
| YouTube Music | Public catalogue search, charts, editorial home, moods & genres, playlist browse; tracks play **inside ZENORA** through Media3 |
| Backend (optional) | Supabase Edge Functions for `/config` and a server-side YouTube Data API proxy |
| Providers | `MusicProvider` abstraction + `ProviderRegistry`; local, Spotify and YouTube adapters |

YouTube catalogue items are playable in-app: the queue keeps only the video id
and a short-lived media URL is resolved at open time. Spotify items stay
metadata-only (the public preview URL is used when one exists); tapping a
metadata-only row reports that it is unavailable instead of opening another
app. Nothing is downloaded, stored or decrypted.

---

## 2. Architecture

```
app/src/main/java/com/zenora/music/
├── MainActivity.kt              Compose host, deep links (Spotify + Last.fm)
├── ZenoraApp.kt                 @HiltAndroidApp, starts the scrobble observer
├── di/AppModule.kt              Room, OkHttp, Retrofit (Spotify), Gson, DAOs
├── domain/
│   ├── ScanState.kt
│   ├── model/Models.kt          Track, Album, Artist, Playlist, stats rows
│   └── provider/                MusicProvider, ProviderType, registry, adapters
├── data/
│   ├── local/                   Room entities/DAOs (schema v2), database, mappers
│   ├── media/LocalMusicScanner.kt   MediaStore query → TrackEntity
│   ├── prefs/SettingsRepository.kt  DataStore: theme, playback, translation, Last.fm
│   ├── auth/                    Spotify PKCE + EncryptedSharedPreferences token store
│   ├── export/PlaylistExport.kt M3U/CSV generation and CSV parsing
│   ├── provider/                LyricsProvider interface, matcher, registry,
│   │                            YouTube Music / LRCLIB / lyrics.ovh adapters
│   ├── scrobble/                Last.fm client, auth repository, scrobble rules,
│   │                            playback observer
│   ├── remote/
│   │   ├── IntegrationConfig.kt BuildConfig → backend `/config` client id
│   │   ├── spotify/             Official Web API (Retrofit) for account data
│   │   ├── spotifypublic/       Embed payload parser + client (no login)
│   │   └── ytmusic/             YouTube Music public client, parser, models
│   ├── lyrics/                  LRC parser, LRCLIB client, cache, translation
│   └── repository/              Music, Playlist, Spotify, SpotifyPublic, YtMusic
├── playback/
│   ├── PlaybackService.kt       MediaSessionService; applies speed/pitch/skip-silence
│   ├── PlaybackConnection.kt    MediaController wrapper → PlayerUiState, auto radio
│   └── PlaybackBridge.kt        Equalizer/visualizer for the in-process session
└── ui/
    ├── ZenoraRoot.kt            Root NavHost, tab shell, mini player, island overlay
    ├── theme/                   Color, Type, Theme (light + dark, accent-driven)
    ├── components/              Surfaces, artwork, rows, mini player, island, waveform
    └── screens/                 home, discover, search, library, player, profile,
                                 settings, detail (playlist/album/artist/genre)
```

Pattern: MVVM with `StateFlow`, one repository per data source, Hilt
throughout, lifecycle-aware collection (`collectAsStateWithLifecycle`).

---

## 3. Integrations

### 3.1 Spotify — account features (official Web API)

- Authorization Code + PKCE through Custom Tabs. No client secret is stored.
- The **Client ID is owner-level**: `zenora.spotifyClientId` in
  `local.properties`, or `BuildConfig.ZENORA_SPOTIFY_CLIENT_ID`, or the
  backend `/config` document. Users never paste credentials.
- Tokens live in `EncryptedSharedPreferences`; expired access tokens are
  refreshed with the stored refresh token; "Disconnect" clears both.
- Import writes playlist and saved-track metadata into Room. Tracks stay
  `playable = false` and open in Spotify.
- If no Client ID is available the UI shows "Spotify is not configured in this
  build" and the connect action returns a clear error — it never pretends to
  connect.

### 3.2 Spotify — public catalogue (no login)

Spotify's anonymous token endpoint rejects third-party use (HTTP 400,
"usage of this endpoint is not permitted"), so ZENORA reads the same public
metadata the official embed player serves:

- `https://open.spotify.com/embed/{type}/{id}` → `__NEXT_DATA__` JSON.
- Supports track, album, playlist and artist links (`open.spotify.com/...` and
  `spotify:type:id`).
- Track: title, artists, artwork, duration, 30-second preview URL.
- Playlist/album: up to 50 public tracks (Spotify's embed limit).
- Results are cached for 6 hours in Room (`catalog_cache`).
- Imported items are metadata-only, exactly like the account path.

### 3.3 YouTube Music — public catalogue (no API key)

- `music.youtube.com/youtubei/v1` with the fixed public web-player key that
  ships inside the site itself (not an owner secret).
- Search (`search`), charts (`browse` with `FEmusic_charts`), playlist and album
  browse (`browse`).
- Playback is internal. `YouTubeStreamResolver` uses NewPipeExtractor
  v0.27.1 for a full-length audio URL and falls back to a direct InnerTube
  `player` request. `playback/ChunkedDataSource.kt` serves the media as 1 MB
  ranges, because googlevideo paces an open-ended read to ~36 kB/s.
- URLs are signed and short-lived; only the video id is stored.
- Responses are cached in Room (`catalog_cache`, 10–30 min TTL).

### 3.4 Last.fm — official API

- Application key/secret are owner-level (`zenora.lastfmApiKey`,
  `zenora.lastfmSecret`); users never type them.
- Authorisation uses Last.fm's own web page and returns to `zenora://lastfm`.
  Only the resulting session key is stored, encrypted.
- `track.updateNowPlaying` once per track; `track.scrobble` at most once per
  play, after half the track or four minutes, whichever is shorter.
- Network failures are silent: scrobbling never interrupts playback.

### 3.5 Optional backend

`backend/supabase/` contains deployable Edge Functions:

- `GET /config` — publishes the Spotify client id (public by design).
- `GET /youtube?mode=trending|search|artist` — server-side official Data API
  proxy so an API key never ships in the APK. Rate limited and cached.

See `backend/README.md`.

---

## 4. Lyrics

Resolution order, all legitimate providers:

1. Room cache (instant, offline, keeps the user's offset).
2. YouTube Music timed lyrics (`next` → `MPLYt…` browse id → Android Music
   client response with `timedLyricsData`).
3. LRCLIB (`https://lrclib.net/api/search`), an open, key-less, community
   database that serves synchronized LRC.
4. lyrics.ovh plain text, used only when no timed source matched.

Every provider implements `LyricsProvider` (`id`, `label`, `official`,
`fetch`). `LyricsProviderRegistry` applies a 12-second per-provider timeout,
deduplicates identical in-flight requests, and returns an outcome that records
each attempt so the UI can explain failures. No lyric site is scraped.

The fullscreen player shows the current line highlighted, auto-scrolls with
`LazyListState`, supports a ±0.5 s manual offset (persisted per track), and
shows an explicit unavailable state when nothing matches.

Translation is opt-in. The user chooses DeepL or any OpenAI-compatible
endpoint, a target language, and supplies their own key. Keys and the custom
base URL are stored in `EncryptedSharedPreferences`; the translation request is
made directly from the device. Timed lyrics are translated line by line and
kept aligned with the original timeline; plain lyrics are translated as a
block. Nothing is translated unless the user taps **Translate**.

---

## 5. UI

- Apple Music-inspired editorial layout: compact ZENORA header, large artwork,
  rounded cards, restrained typography (largest style 40 sp), minimal borders,
  generous but not empty spacing.
- Light and dark palettes, plus OLED pure black. No Apple assets, logos or
  typefaces are used.
- Liquid Glass surfaces now use a light top edge plus a soft shadow instead of a
  flat translucent fill, so panels keep depth in both themes without a costly
  backdrop blur.
- Text tokens derive from `onBackground` / `onSurfaceVariant`; captions and
  durations no longer use the hairline `outline` colour. Status-bar and
  navigation-bar icons follow the active theme.
- Touch targets: quick actions 56 dp, icon buttons and filter/preset chips
  48 dp.
- Home sections: Featured albums, Made for you (library-derived), Recently
  played, Trending (YouTube Music), Recommended playlists, Popular artists.
- One compact permission banner, shown only while the audio permission is
  actually missing. No duplicate permission buttons.
- Now-playing island: in-app pill under the status bar with artwork, title,
  artist, animated waveform, play/pause, next, expand/collapse and progress.
  It is not a system status-bar replacement, and tab content starts below it.
- Persistent mini player above the bottom navigation.
- Playlist detail can share an M3U through any installed app.

---

## 6. Build

```bash
export ANDROID_HOME=$HOME/tools/android-sdk
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Optional properties (`local.properties` or `-P`):

```properties
zenora.backendUrl=https://<project-ref>.supabase.co/functions/v1
zenora.spotifyClientId=<spotify client id>
zenora.lastfmApiKey=<last.fm api key>
zenora.lastfmSecret=<last.fm shared secret>
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

Room schema v3 adds provider ids, word-level lyric fields and
`playback_state` with additive `1→2` and `2→3` migrations; destructive
fallback is not enabled.

---

## 7. Verification (2.2.2)

| Check | Result |
| --- | --- |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| `:app:testDebugUnitTest` | 153 tests, 0 failures |
| Room migrations | `tools/validate_room_migrations.py` — v1→v2→v3 matches exported schema, sample rows preserved |
| APK | 29,407,268 bytes |
| SHA-256 | `0718bd663b5f426f6b18a109f317169b398506cac974240e0a167cd5c7e37170` |
| Badging | `com.zenora.music`, versionCode 17, versionName 2.2.2, minSdk 26, targetSdk 35 |
| Signature | APK Signature Scheme v2, Android Debug certificate |

Unit coverage includes the LRC/Enhanced-LRC/TTML parsers, YouTube Music
parser, Spotify embed parser, lyric matching and provider helpers (KuGou
credits, lrc.red matching, LyricsPlus syllable merge), backup round-trip
(now including the AutoEQ profile), universal playlist parsing (M3U, CSV/TSV,
JSON and plain text), YouTube playlist URL parsing, pause-on-mute policy,
Replay period boundaries and chart aggregation, history timestamps, equalizer
preset interpolation/clamping, AutoEQ profile parsing and biquad response,
scrobble rules, Last.fm request signing, ListenBrainz payloads, YouTube
content filtering, audio-quality ceiling selection, fade curve, translation
JSON parsing, language-code mapping, playlist export/CSV round-trip,
formatters, restored-queue index remapping and ordered search history.

The Room migration check is also part of CI (`.github/workflows/deploy.yml`),
so an entity change without a matching migration fails the build.

---

## 8. Known limits (2.2.2)

- No Supabase project, Spotify app, Last.fm application or YouTube key was
  available while building, so the backend ships as deployable code and the
  Spotify account, Last.fm and official YouTube Data API paths were **not**
  verified against live credentials.
- Spotify public metadata depends on the embed payload; Spotify can change it.
  When that happens the UI reports the failure instead of inventing data.
- YouTube Music endpoints are unofficial; they can change without notice. They
  are isolated in `data/remote/ytmusic` so an official implementation can
  replace them.
- Spotify playlist import is capped at 50 tracks (embed limit).
- Lyrics translation requires a user-supplied provider key; no translation is
  bundled and none is enabled by default.
- Auto radio is local-only: it extends the queue with matching local files. It
  does not fabricate stream URLs.
- YouTube Music playback uses NewPipeExtractor inside the YouTube provider. Some
  videos require a `po_token` or are region-blocked; those tracks fail with a
  playback message instead of playing. Stream URLs are never persisted.
- Romanization uses on-device ICU and is not verified on real CJK text in this build.
- Backup/restore is covered by model tests; SAF file I/O is not verified on a device.
- Playlist import parsers are unit-tested; the SAF picker and matching against a
  real library are not verified on a device.
- Equalizer presets are unit-tested for interpolation and clamping; applying them
  to a real `android.media.audiofx.Equalizer` is not verified on a device.
- AutoEQ import is unit-tested for parsing and biquad response; the SAF picker and
  applying a profile to a live audio session are not verified on a device. Only
  peaking and low/high-shelf filters are applied; other filter types are ignored.
- The Android Auto / Assistant browse tree compiles and uses Media3
  `MediaLibraryService`, but it was not tested on a head unit, Automotive
  emulator or with Google Assistant.
- Runtime playback (online YouTube >1 min, seek, pause/resume, next, queue,
  offline error, recovery) and local playback were verified on a physical
  device for 1.5.1. For 1.5.2, device MediaSession validation confirmed
  play/pause/next and YouTube history persistence (a streamed track now gets a
  `tracks` row: history 50→53, tracks 86→87). The favorite button, lyrics,
  equalizer, sleep timer and headset/Bluetooth were not re-run on device
  because the device was locked during validation.
- The 2.2.2 UI is compile- and test-verified only. Screenshot-level checks on
  the physical device were intentionally not run because the owner restricted
  device control; light/dark appearance, the four fonts, the vinyl cover, the
  home-screen widget, pause-on-mute and skip-on-error should be reviewed
  manually.
- Crossfade in 2.2.2 is a fade-out/fade-in on the single Media3 player, not a
  true two-decoder overlap. Overlap needs a second ExoPlayer and a MediaSession
  handoff, which cannot be verified without a device.
- ListenBrainz is verified by unit tests for the payload and token flow; it was
  not exercised against a live account because no token was available.
- Replay is computed on demand from the local `history` table; it does not sync
  across devices and its period window is fixed when the screen opens.
- Podcasts, downloads, listening-together, music recognition and alarms are not
  implemented in 2.2.2. The home-screen widget controls playback only; it does
  not browse the library.

---

## 9. Integration roadmap (1.4.3)

| Step | Scope | Status |
| --- | --- | --- |
| 1 | `MusicProvider` abstraction, provider columns, Room v3 additive migration | Done |
| 2 | Word-level lyrics model + Enhanced LRC / TTML parsers | Done |
| 3 | SimpMusic + BetterLyrics providers, parallel priority registry | Done |
| 4 | Translation cache + word highlight UI (romanization pending) | Done |
| 5 | Idempotent playlist sync + pagination | Done |
| 6 | Playback state persistence + provider-aware MediaItem | Done |
| 7 | YouTube Music stream resolver (provider-isolated) | Done |
| 8 | Dynamic artwork color + translucent glass dock | Done |
| 9 | Six additional lyric sources + on-device romanization | Done |
| 10 | JSON backup & merge restore | Done |
| 11 | M3U/CSV playlist import + device-adaptive equalizer presets | Done |
| 12 | AutoEQ `ParametricEQ.txt` import + persistent profile | Done |
| 13 | Android Auto / Assistant `MediaLibraryService` browse tree | Done |

Progress is tracked in `ZENORA_INTEGRATION_PROGRESS.md` and the GitHub Pages
dashboard, which is regenerated by CI on every push.

---

## 10. License

ZENORA is free software under the **GNU General Public License v3.0**
(`LICENSE`). Parts of the lyrics parsing and provider layer are adapted from
BitChord and Metrolist (both GPL-3.0); every adapted file and change is listed
in `NOTICE.md`. No credential, signing key or API secret from those projects
was copied. The complete corresponding source is this repository.

---

**ZENORA — MUSIC WITHOUT LIMITS · CREATED BY AK0NG**
