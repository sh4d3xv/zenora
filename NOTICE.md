# NOTICE — third-party code and licenses

ZENORA is licensed under the **GNU General Public License, version 3**
(`LICENSE`). This file records every project whose code was adapted, as
required by GPL-3.0 §5, and the changes ZENORA made.

## Reference projects

### BitChord

- Repository: https://github.com/kushagrasinghx/BitChord
- License: GPL-3.0
- Audited commit: `a085ac6fa7690f017f10ad49a22992c68061cd5f` (2026-11-29)

Adapted in ZENORA:

| ZENORA file | Origin | Changes |
| --- | --- | --- |
| `data/lyrics/format/EnhancedLrcParser.kt` | `shared/.../lyrics/EnhancedLrc.kt` | Rewritten for ZENORA's `LyricLine`/`LyricWord` model; added multi-timestamp handling and HTML entity decoding; no Android/JVM-specific dependencies. |
| `data/lyrics/format/TtmlParser.kt` | `shared/.../lyrics/TtmlLyrics.kt` | Reimplemented as a small, hardened TTML reader for `<p>`/`<span>` timing; entity decoding and role filtering preserved. |
| `data/provider/BetterLyricsProvider.kt` | `shared/.../lyrics/BetterLyrics.kt` | Ported to OkHttp/Gson; endpoint and TTML response handling preserved; integrated with ZENORA provider contract and cache. |
| `data/provider/SimpMusicLyricsProvider.kt` | `shared/.../lyrics/SimpMusicLyrics.kt` | Ported to OkHttp/Gson; video-id keyed lookup and enhanced-LRC response parsing preserved; adds region/403 graceful fallback. |
| `data/provider/BiniLyricsProvider.kt` | `shared/.../lyrics/BiniLyrics.kt` | Ported to OkHttp/Gson; name/ISRC search and TTML document fetch preserved. |
| `data/provider/LrcRedLyricsProvider.kt` | `shared/.../lyrics/LrcRed.kt` | Ported to OkHttp/Gson; ISRC document URLs, search and version/duration matching preserved. |
| `data/provider/LyricsPlusProvider.kt` | `shared/.../lyrics/LyricsPlus.kt` | Ported mirror race and syllable merging; reduced to the lyric path and ZENORA's model. |
| `data/provider/UnisonLyricsProvider.kt` | `shared/.../lyrics/Unison.kt` | Ported to OkHttp/Gson; TTML/LRC/plain shape detection preserved. |
| `data/provider/KuGouLyricsProvider.kt` | `shared/.../lyrics/KuGou.kt` | Ported hash/candidate/download flow, credit stripping and instrumental-notice detection. |
| `data/provider/MegalobizLyricsProvider.kt` | `shared/.../lyrics/Megalobiz.kt` | Ported the defensive HTML scrape and LRC parsing. |
| `playback/PlaybackService.kt` | `AndroidAutoMediaLibrary` | Browse-tree concept (root, songs, playlists, artists, albums) reimplemented with Media3 `MediaLibraryService` and ZENORA's Room repository; no BitChord UI or service code copied. |
| `playback/ChunkedDataSource.kt` | `playback/ChunkedDataSource.kt` | Ported the bounded-range reader that keeps googlevideo at line rate; ZENORA's copy drops BitChord's resolver feedback loop, logs refusals and uses a fixed 1 MB range. See `ZENORA_INTEGRATION_PROGRESS.md` §1.5.0 for the measurements. |

### Metrolist

- Repository: https://github.com/MetrolistGroup/Metrolist
- License: GPL-3.0
- Audited commit: `c7924a6ee3036f4a17797e0b64d665aa09c41691` (2026-12-01)

Adapted in ZENORA:

| ZENORA file | Origin | Changes |
| --- | --- | --- |
| `data/lyrics/LyricsModels.kt` | `shared/.../model/Lyrics.kt` | Reduced to the fields ZENORA needs (text, start, end, background, line-timed). |
| `data/lyrics/romanization/Romanizer.kt` | `shared/.../api/lyrics/romanizer/LyricsRomanizer.kt` | Implemented with Android ICU `Transliterator` instead of the `glyphmind` dictionary engine, to avoid a large native dependency. Provider-supplied romanization takes priority. |
| `data/backup/BackupRepository.kt` | `shared/.../backup/` | Backup/restore concept and merge behaviour inspired by Metrolist's backup package; reimplemented for ZENORA's Room schema and DataStore settings. No backup schema or secret handling was copied. |
| `data/playlistimport/PlaylistFileParser.kt` | `shared/.../playlistimport/` | M3U/CSV interchange concept only; parser rewritten around ZENORA's `TrackEntity` lookup and its own export format. No importer UI or service-specific credentials copied. |
| `data/audio/EqualizerPresets.kt` | `shared/.../equalizer/EqualizerProfiles.kt` | Preset intent adapted to anchor-point frequency curves that interpolate onto the device's real band count, instead of fixed per-band arrays. |
| `data/audio/AutoEqProfile.kt` | `shared/.../equalizer/` | AutoEQ `ParametricEQ.txt` interchange reimplemented with an RBJ biquad evaluator; no fixed band layout or third-party profile data bundled. |

## NewPipeExtractor

- Repository: https://github.com/TeamNewPipe/NewPipeExtractor
- License: GPL-3.0
- Version: `v0.27.1` (JitPack)

Used as a library, not copied into the source tree:

| ZENORA file | Purpose |
| --- | --- |
| `data/remote/ytmusic/YouTubeStreamResolver.kt` | Primary stream resolver: turns a YouTube video id into a short-lived audio URL that serves the whole track. A direct InnerTube request stays as the fast fallback. |
| `playback/YouTubeDataSourceFactory.kt` | Resolves `zenora-yt://` placeholders at playback time and wraps the fetch in `playback/ChunkedDataSource.kt`; URLs are never persisted. |

`v0.27.1` pulls `org.jsoup:jsoup:1.24.1` (MIT) and
`com.google.protobuf:protobuf-javalite:4.36.2` (BSD-3-Clause) transitively; both
are used unmodified.

No extractor configuration, `po_token` solver or Google API key from BitChord or
Metrolist is used.

## Explicitly not copied

- Spotify cookie/session harvesting (`sp_dc`), partner GraphQL endpoints and
  client tokens.
- YouTube stream extractors, `po_token`/BotGuard solvers and hard-coded Google
  API keys from the reference repositories.
- The BitChord/Metrolist Compose UI, iconography, themes and assets.
- Any signing key, keystore, API secret or owner credential.

## Third-party libraries

Runtime dependencies and their licenses are declared in
`app/build.gradle.kts`; all are Apache-2.0, MIT, BSD or GPL-compatible. The
GPL-3.0 text is included verbatim in `LICENSE`.

## Source availability

ZENORA is distributed as source together with its APK. The complete
corresponding source for any distributed build is this repository at the
matching tag.
