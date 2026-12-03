# ZENORA — PHASE 1 PROJECT AUDIT

Tanggal audit : 2026-12-02
Project aktif : `ZENORA-source/`
Versi source  : 1.2.0 (versionCode 3)
Package       : `com.zenora.music`
Status audit  : SELESAI — belum ada source yang diubah

---

## 1. Ringkasan eksekutif

ZENORA 1.2.0 adalah aplikasi Android single-module yang sudah matang untuk
library lokal, playback Media3, lyrics line-level, terjemahan lyrics, Last.fm,
dan pembacaan katalog Spotify/YouTube Music. Audit tidak menemukan blocker
build. Baseline unit test berhasil: **41 test, 0 failure, 0 error, 0 skip**.

Kesenjangan utama terhadap target master prompt bukan pada fitur dasar, tetapi
pada:

1. Belum ada abstraksi provider musik terpadu (`MusicProvider`); provider masih
   tersebar di repository masing-masing.
2. Track eksternal memakai ID berprefiks (`spotify:`, `youtube:`) tanpa kolom
   provider ID eksplisit di Room.
3. Lyrics baru mendukung line-level; belum ada word-level, romanization, dan
   cache terjemahan/romanization.
4. Sinkronisasi playlist impor menghapus lalu membuat ulang playlist (ID lokal
   berubah), dan impor Spotify belum memakai pagination penuh.
5. Queue playback belum dipersistenkan setelah proses/service mati.
6. Dynamic color berdasarkan artwork belum ada; warna aksen masih manual.
7. Dock navigasi belum translucent/blur seperti target Liquid Glass.

Tidak ditemukan dummy data pada jalur fitur final. Placeholder yang ada hanya
state loading ("Loading YouTube Music charts…").

---

## 2. Inventaris source dan build

### 2.1 Ukuran source

| Area | File `.kt` | Baris |
| --- | ---: | ---: |
| `app/src/main` | 82 | 11.919 |
| `app/src/test` | 10 | 539 |
| **Total** | **92** | **12.458** |

### 2.2 Sebaran paket utama

| Paket | File | Baris | Isi |
| --- | ---: | ---: | --- |
| `ui/screens` | 17 | 4.696 | Home, Discover, Search, Library, Player, Profile, Settings, Detail |
| `ui/components` | 6 | 1.243 | Glass surface, artwork, track row, mini player, island, waveform |
| `data/remote` | 8 | 1.022 | YouTube Music client/parser/models, Spotify API, Spotify embed, config |
| `data/lyrics` | 10 | 762 | LRC parser, LRCLIB, lyrics.ovh, cache repository, translation |
| `data/repository` | 6 | 707 | Music, Playlist, Spotify, Spotify public, YouTube, YT Music |
| `data/local` | 6 | 657 | Room entities, DAO, database, mapper |
| `playback` | 3 | 588 | MediaSessionService, MediaController wrapper, equalizer bridge |
| `data/provider` | 6 | 332 | Interface lyrics, matcher, registry, 3 adapter |
| `data/scrobble` | 4 | 352 | Last.fm client, auth, rules, observer |
| `data/auth` | 2 | 278 | Spotify PKCE, encrypted token store |
| `ui/theme` | 3 | 274 | Warna, tipografi, skema terang/gelap/OLED |
| `domain` | 2 | 81 | `Track`, `Album`, `Artist`, `Playlist`, stats, `ScanState` |

### 2.3 Toolchain dan dependency

- AGP 8.7.3, Gradle 8.10.2, Kotlin 2.0.21, KSP 2.0.21-1.0.28, JDK 21.
- compileSdk 35, targetSdk 35, minSdk 26.
- Compose BOM 2024.12.01, Material 3, Navigation Compose 2.8.5.
- Hilt 2.52, Room 2.6.1, DataStore 1.1.1.
- Media3 1.5.0 (exoplayer, session, common, ui).
- Coil 2.7.0, Retrofit 2.11.0 + Gson, OkHttp 4.12.0, Browser 1.8.0,
  security-crypto 1.1.0-alpha06.
- Unit test: JUnit 4.13.2, coroutines-test 1.9.0.

Tidak ada Ktor, kotlinx.serialization, Room 3, Haze, Palette, innertubex,
NewPipeExtractor, atau QuickJS di ZENORA.

### 2.4 Verifikasi baseline yang dijalankan

| Pemeriksaan | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **BUILD SUCCESSFUL in 5m 51s** |
| Total test | 41, 0 failure, 0 error, 0 skip |
| Kompilasi main + test | Berhasil (task unit test mengompilasi debug source set) |
| APK baseline 1.2.0 | 27.332.406 byte, SHA-256 `8b1d9a72…889b70` (cocok dengan report) |
| Source berubah selama audit | 0 file |

Test suite: `PlaylistExportTest` (4), `LrcParserTest` (5),
`LanguageCodesTest` (3), `TranslationJsonTest` (4), `LyricsMatcherTest` (5),
`SpotifyEmbedParserTest` (3), `YtMusicParserTest` (4),
`LastFmSignatureTest` (2), `ScrobbleRulesTest` (6), `FormattersTest` (5).

Catatan: `assembleDebug` belum dijalankan ulang pada audit ini. APK 1.2.0 yang
ada adalah artefak build sebelumnya dan hash-nya terverifikasi.

---

## 3. Arsitektur aktual

Pola: single-module, MVVM, `StateFlow`, Hilt, satu repository per sumber data,
Compose Material 3.

```
MainActivity (Compose host, deep link Spotify + Last.fm)
└── ZenoraRoot
    ├── NavHost root: main, player, settings, playlist/{id},
    │                  album/{name}, artist/{name}, genre/{name}
    └── MainShell
        ├── 5 tab: Home, Discover, Search, Library, Profile
        ├── MiniPlayer
        ├── NowPlayingIsland
        └── NavHost tab
```

### 3.1 Alur data

- Room (`zenora.db`, v2) → DAO → `MusicRepository` / `PlaylistRepository` →
  ViewModel → Compose.
- MediaStore scan → `LocalMusicScanner` → `tracks` (source `LOCAL`).
- UI → `PlaybackConnection` (MediaController) → `PlaybackService`
  (ExoPlayer + MediaSession) → notification/lock screen.
- Lyrics: `PlayerViewModel` → `LyricsRepository` → cache Room / provider chain
  (`YtMusicLyricsProvider`, `LrclibLyricsProvider`, `LyricsOvhProvider`).
- Katalog eksternal: `YtMusicRepository`, `SpotifyRepository`,
  `SpotifyPublicRepository` menyimpan metadata dengan `playable = false`.

### 3.2 Titik masuk penting

| File | Peran |
| --- | --- |
| `MainActivity.kt` | Compose host, izin notifikasi, callback `zenora://spotify-callback` dan `zenora://lastfm` |
| `ZenoraApp.kt` | `@HiltAndroidApp`, start `ScrobbleManager` |
| `di/AppModule.kt` | Room, DAO, Gson, OkHttp, Retrofit Spotify |
| `ui/ZenoraRoot.kt` | Root + tab navigation, mini player, island |
| `playback/PlaybackService.kt` | `MediaSessionService` + ExoPlayer tunggal |
| `playback/PlaybackConnection.kt` | Kontrol UI, state, auto radio, sleep timer |

---

## 4. Database Room

Versi: **2**, `exportSchema = true`, schema `1.json` dan `2.json` tersedia.
Migrasi `1 → 2` additif. Tidak ada `fallbackToDestructiveMigration()`.

### 4.1 Tabel

| Tabel | Primary key | Catatan |
| --- | --- | --- |
| `tracks` | `id TEXT` | Index `source`, `album`, `artist`; `source` = `LOCAL`/`SPOTIFY`/`YOUTUBE`; `playable` boolean; `externalUrl` |
| `favorites` | `trackId TEXT` | Tidak ada foreign key; favorit bisa menunjuk track yang sudah dihapus |
| `history` | `id` auto | Index `trackId`, `playedAt` |
| `playlists` | `id` auto | `source`, `remoteId`, `isImported` |
| `playlist_tracks` | `(playlistId, trackId)` | FK cascade ke playlist dan track; `position` |
| `lyrics_cache` | `trackKey TEXT` | Provider, synced LRC, plain, offset, fetchedAt |
| `catalog_cache` | `key TEXT` | JSON mentah + expiry |

### 4.2 Kekuatan

- Data lokal, favorit, history, playlist tidak disentuh migrasi 1→2.
- ID track stabil untuk data yang sudah ada.
- Cache katalog dan lyrics terpisah dari data pengguna.
- Query rekap album/artist/genre/stats sudah tersedia.

### 4.3 Risiko data

1. **Provider ID tidak eksplisit.** ID track eksternal dibentuk dari prefiks
   string (`spotify:$id`, `youtube:$videoId`). Tidak ada kolom `providerId`
   atau `providerType`, sehingga deduplikasi dan migrasi provider bergantung
   pada format string.
2. **Sinkronisasi playlist impor menghapus lalu membuat ulang.**
   `SpotifyRepository.importLibrary()` memanggil `playlistDao.deleteBySource`
   lalu `insertPlaylist`; `YtMusicRepository.importPlaylist()` menghapus
   playlist dengan `remoteId` yang sama lalu membuat baris baru. Akibatnya
   `playlists.id` berubah setiap impor dan referensi eksternal ke ID lama
   hilang.
3. **Track yatim.** Saat disconnect/import ulang, track metadata lama tidak
   dihapus; favorit/history dapat menunjuk track yang tidak lagi ada di
   playlist mana pun. Ini bukan korupsi, tetapi perlu kebijakan pembersihan.
4. **Cache tidak pernah dipangkas.** `LyricsDao.deleteOlderThan()` dan
   `CatalogCacheDao.deleteExpired()` ada, tetapi tidak dipanggil dari mana pun.
   Cache akan tumbuh tanpa batas.
5. **Favorit tanpa FK.** Menghapus track tidak otomatis menghapus favorit.
   Saat ini `deleteById` tidak dipanggil untuk track eksternal, jadi belum
   menjadi masalah nyata.

---

## 5. Navigasi dan layar

- Root route: `main`, `player`, `settings`, `playlist/{playlistId}`,
  `album/{album}`, `artist/{artist}`, `genre/{genre}`.
- Tab: Home, Discover, Search, Library, Profile.
- Mini player tampil di atas bottom navigation jika ada track aktif.
- Now-playing island di bawah status bar, dapat diaktifkan/dimatikan.
- Full player: artwork besar, progress, kontrol, queue bottom sheet,
  lyrics sheet.
- Detail layar memakai ViewModel sendiri dan `PlaybackConnection` untuk play.
- `PlaylistDetailScreen` menerima `onPlayTrack` kosong dari root, tetapi
  implementasi memakai `viewModel.play()`; bukan bug yang terlihat.

Tidak ada deep link untuk `spotify:`/`music.youtube.com` selain input teks di
Search. Belum ada navigasi "buka di aplikasi sumber" yang terpusat.

---

## 6. Playback

### 6.1 Implementasi

- Satu `ExoPlayer` di dalam `PlaybackService` (`MediaSessionService`).
- `MediaController` di proses UI melalui `PlaybackConnection`.
- Audio attributes music, handle audio becoming noisy, wake mode network.
- Media notification memakai `DefaultMediaNotificationProvider` + ikon
  `ic_notification`; lock-screen/Bluetooth memakai MediaSession.
- Playback parameters (speed, pitch) dan skip-silence reaktif dari DataStore.
- Queue, shuffle, repeat off/all/one, seek, previous (kembali ke awal jika
  posisi > 4 detik), sleep timer, auto radio lokal.
- `onTaskRemoved` menghentikan service jika tidak playing/kosong.

### 6.2 Kekuatan

- Hanya satu engine playback; tidak ada engine kedua.
- Remote track (`playable = false`) difilter dari queue dan memunculkan pesan
  "Metadata only — open this item in its source app."
- Auto radio tidak mengarang stream URL.

### 6.3 Kesenjangan

1. **Queue tidak persisten.** Tidak ada penyimpanan queue/index/posisi;
   setelah proses mati, queue hilang. Target meminta playback state
   persistence.
2. **Provider track hilang saat rekonstruksi.** `PlaybackConnection.toTrack()`
   selalu membuat `Track` dengan `source = LOCAL`, sehingga track yang
   direkonstruksi dari MediaItem kehilangan identitas provider.
3. **Tidak ada resolver sumber playback.** Belum ada kontrak yang memisahkan
   "track lokal punya URI" dari "track katalog hanya bisa dibuka eksternal".
4. **Tidak ada penanganan error per-track** selain pesan state; tidak ada retry
   atau skip otomatis.
5. **Artwork notification** bergantung pada `artworkUri`; belum ada cache
   artwork lokal/disk khusus notification.

---

## 7. Status integrasi provider

### 7.1 Spotify — akun (resmi)

- OAuth 2.0 Authorization Code + PKCE melalui Custom Tabs.
- Client ID owner-level dari `local.properties`, BuildConfig, atau backend
  `/config`. Tidak ada client secret di APK.
- Token di `EncryptedSharedPreferences`; refresh token; disconnect.
- Impor playlist dan liked songs ke Room sebagai metadata (`playable = false`).
- Batas: playlist 50, track playlist 100, liked 50; belum ada pagination
  `next`. `SpotifyApi` sudah menyediakan `offset`.
- `disconnect()` menghapus playlist `source = SPOTIFY`, tetapi tidak
  membersihkan track/favorit.
- Tidak ada playback audio Spotify, dan memang tidak boleh diklaim: Web API
  tidak menyediakan streaming.

### 7.2 Spotify — publik (tanpa login)

- Embed payload `https://open.spotify.com/embed/{type}/{id}` → `__NEXT_DATA__`.
- Track, album, playlist, artist; track/album/playlist hingga 50 item.
- Cache 6 jam di `catalog_cache`.
- Impor menyimpan track satu per satu (`upsertAll(listOf(track))`) di loop.
- Tidak ada rate-limit/backoff eksplisit selain OkHttp timeout.

### 7.3 YouTube Music

- `music.youtube.com/youtubei/v1` dengan public web key.
- Search, charts (`FEmusic_charts`), browse playlist/album.
- `clientVersion` dibentuk dari tanggal berjalan (`1.YYYYMMDD.01.00`), rawan
  berubah sewaktu-waktu.
- Cache 10–30 menit.
- Playback eksternal: membuka `music.youtube.com` atau aplikasi terpasang.
- Impor playlist menghapus lalu membuat ulang playlist; track diekstrak dari
  halaman browse, belum ada continuation/pagination.
- Tidak ada login/akun YouTube, tidak ada stream extraction, tidak ada
  po_token/solver.

### 7.4 Lyrics

- Model line-level: `LyricLine(text, startMs, endMs)`.
- Parser LRC mendukung multi-timestamp, `[offset:]`, dan plain fallback.
- Provider: YouTube Music timed, LRCLIB, lyrics.ovh.
- Registry berurutan (bukan paralel), timeout 12 detik per provider,
  deduplikasi request in-flight, diagnostik per attempt.
- Cache Room per `trackKey`, offset manual ±15 detik, refresh manual.
- Terjemahan DeepL/OpenAI-compatible, per-line untuk timed lyrics, cache tidak
  ada (selalu request ulang), key di EncryptedSharedPreferences.
- **Belum ada word-level, romanization, pemilihan/urutan provider oleh user,
  cache terjemahan, atau TTL cache lyrics.**

### 7.5 Last.fm

- API 2.0 resmi, signature MD5, auth via `zenora://lastfm`, session key
  terenkripsi, now-playing + scrobble dengan aturan 30 detik/half-track/4
  menit. Observer dimulai dari `ZenoraApp`.

---

## 8. UI/UX

### 8.1 Yang sudah sesuai arah Apple Music / Liquid Glass

- `glassSurface()` dengan gradient translusen dan border tipis.
- `AmbientBackground` memakai `Modifier.blur(90.dp)`.
- Artwork besar, tipografi terkendali, kartu rounded, layout editorial.
- Mini player dan now-playing island.
- Full-screen player, lyrics sheet, queue sheet.
- Light/dark/OLED, empat aksen.
- Tidak memakai aset/logo Apple.

### 8.2 Kesenjangan visual

1. **Dynamic color dari artwork belum ada.** Warna aksen hanya pilihan manual
   (`CYAN`, `VIOLET`, `BLUE`, `SILVER`); tidak ada ekstraksi palette artwork.
2. **Dock navigasi belum translucent.** `NavigationBar` memakai background
   solid `colorScheme.background`, `tonalElevation = 0.dp`; belum ada blur
   atau glass di belakang dock.
3. **Blur hanya di background ambient.** Belum ada glass blur nyata di dock,
   mini player, atau sheet (glass saat ini gradient + alpha, bukan blur).
4. **Responsif** belum eksplisit memakai window size class; layout mengandalkan
   padding/scroll.
5. **Word-level lyrics animation** belum ada; highlight hanya per baris.

---

## 9. Komponen yang bisa digunakan kembali

Komponen ZENORA yang harus dipertahankan dan dipakai ulang:

- `ui/components/Common.kt` — `glassSurface`, `GlassCard`, `SectionHeader`,
  `ZenoraButton`, `Artwork`, `FilterPill`, `EmptyState`.
- `ui/components/MiniPlayer.kt`, `NowPlayingIsland.kt`, `Waveform.kt`,
  `AmbientBackground.kt`, `TrackComponents.kt`.
- `playback/PlaybackService.kt` + `PlaybackConnection.kt` sebagai satu-satunya
  playback engine.
- `data/local` Room + `Mappers.kt` + DAO yang ada.
- `data/provider/LyricsProvider` + `LyricsProviderRegistry` sebagai titik
  ekstensi lyrics.
- `data/auth/SpotifyAuthManager` + `TokenStore` (PKCE resmi) — jangan diganti
  dengan cookie/WebView.
- `data/remote/ytmusic` sebagai isolasi provider YouTube.
- `data/lyrics/translation` sebagai kontrak terjemahan.
- `ui/theme` sebagai dasar warna/tipografi.

---

## 10. Temuan audit (severity)

| # | Severity | Temuan | Bukti |
| --- | --- | --- | --- |
| F1 | P1 | Tidak ada abstraksi `MusicProvider` terpadu | Tidak ada file `MusicProvider.kt`; provider tersebar di 6 repository |
| F2 | P1 | Provider ID track tidak eksplisit di Room | `TrackEntity` hanya punya `source`; ID berprefiks di `SpotifyRepository.kt:153`, `YtMusicRepository.kt:102` |
| F3 | P1 | Lyrics line-level saja; tidak ada word-level/romanization/cache terjemahan | `LyricsModels.kt:3-7`; `LyricsTranslationRepository` tidak menyimpan hasil |
| F4 | P1 | Queue playback tidak persisten | Tidak ada tabel/DataStore queue; `PlaybackConnection.playQueue` hanya state memori |
| F5 | P1 | Impor playlist menghapus lalu membuat ulang, ID lokal berubah | `SpotifyRepository.kt:69`, `YtMusicRepository.kt:67`, `SpotifyPublicRepository.kt:51` |
| F6 | P2 | Impor Spotify belum pagination penuh | `SpotifyRepository.kt:65,75,108` hanya satu halaman |
| F7 | P2 | Dynamic color artwork belum ada | `ui/theme/Theme.kt` hanya aksen manual; tidak ada Palette |
| F8 | P2 | Dock belum translucent/blur | `ZenoraRoot.kt:184-187` |
| F9 | P2 | Cache lyrics/katalog tidak pernah dipangkas | `LyricsDao.deleteOlderThan`/`CatalogCacheDao.deleteExpired` tanpa pemanggil |
| F10 | P2 | Track hasil rekonstruksi kehilangan source provider | `PlaybackConnection.kt:313-331` selalu `TrackSource.LOCAL` |
| F11 | P2 | Client version YouTube Music berbasis tanggal | `YtMusicClient.kt:36-39` |
| F12 | P2 | Impor track publik satu per satu | `SpotifyPublicRepository.kt:66-77` |
| F13 | P3 | `disconnect()` Spotify tidak membersihkan track/favorit yatim | `SpotifyRepository.kt:51-55` |
| F14 | P3 | Tidak ada rate-limit/backoff eksplisit untuk endpoint katalog | `YtMusicClient.post`, `SpotifyPublicClient` |
| F15 | P3 | Tidak ada window size class/responsive eksplisit | `ui` memakai padding/scroll manual |

Tidak ada temuan P0 (blocker build/data loss) pada kondisi saat ini.

---

## 11. Matriks target vs kondisi aktual

| Target master prompt | Status | Keterangan |
| --- | --- | --- |
| Apple Music-inspired + Liquid Glass | Sebagian | Glass surface, blur ambient, artwork besar; dock belum translucent, dynamic artwork color belum ada |
| Translucent navigation dock | Belum | `NavigationBar` solid |
| Mini player + full-screen Now Playing | Ya | `MiniPlayer`, `NowPlayingIsland`, `PlayerScreen` |
| Lyrics screen | Ya | `LyricsSheet`, highlight per baris, offset, auto-scroll |
| Responsive layout | Sebagian | Scroll/padding; belum window size class |
| Spotify authentication | Ya (kondisional) | PKCE resmi; butuh Client ID owner |
| Spotify playlist/liked songs | Ya (metadata) | Impor ke Room, `playable = false` |
| Spotify track/album/artist metadata | Ya | Web API + embed publik |
| Spotify playback | Tidak (dan tidak diklaim) | Web API tidak menyediakan streaming |
| YouTube Music search | Ya | `youtubei/v1` publik |
| YouTube Music artist/album browsing | Sebagian | `browse` ada; detail UI masih lokal |
| Playlist import | Ya | Spotify + YouTube; ada masalah ID/sync |
| YouTube lyrics + translation/romanization | Sebagian | Timed lyrics ya; romanization belum |
| Playback integration YouTube | Eksternal | Membuka aplikasi/situs resmi |
| Provider authentication YouTube | Tidak | Tidak diperlukan untuk baca publik |
| `MusicProvider` abstraction | Belum | Harus ditambahkan |
| `LocalMusicProvider` | Belum eksplisit | Logika ada di `MusicRepository` |
| `SpotifyProvider` | Belum eksplisit | Logika ada di 2 repository |
| `YouTubeMusicProvider` | Belum eksplisit | Logika ada di `YtMusicRepository` |
| Room aman, tanpa destructive migration | Ya | v2, migrasi 1→2 additif |
| Provider ID track | Belum eksplisit | Hanya prefiks ID |
| Sinkronisasi tanpa duplikasi | Sebagian | Remote ID dicek, tetapi delete/recreate |
| Synchronized lyrics | Ya | LRC line-level |
| Word-level lyrics | Belum | Perlu model + parser + UI |
| Translation | Ya | DeepL/OpenAI-compatible, per-line |
| Romanization | Belum | Perlu provider/ICU/AI |
| Lyrics caching | Ya (dasar) | Room; belum TTL/pemangkasan |
| Manual lyrics refresh | Ya | `loadLyrics(refresh = true)` |
| Satu playback engine | Ya | Media3/ExoPlayer tunggal |
| Background/notification/lock-screen | Ya (kode) | Belum diuji runtime |
| Queue/repeat/shuffle/seek | Ya | Kecuali persistensi queue |
| Audio focus | Ya | ExoPlayer audio attributes |
| Playback state persistence | Belum | Tidak ada penyimpanan queue/posisi |

---

## 12. Batasan yang harus dipertahankan

1. Jangan mengubah package `com.zenora.music` dan nama aplikasi `ZENORA`.
2. Jangan menghapus Room, library lokal, favorit, history, playlist lokal,
   navigasi, playback, atau settings yang ada.
3. Jangan memakai destructive migration.
4. Jangan mengganti desain Apple Music-inspired dengan UI BitChord/Metrolist.
5. Jangan menyalin kredensial/API key/secret. Audit Phase 2 menemukan Google
   API key hardcoded di kedua repo referensi; key tersebut **tidak boleh**
   disalin.
6. Jangan mengklaim integrasi berhasil sebelum diuji.
7. Jangan commit/push tanpa izin.
8. Jangan membuat dua playback engine aktif.

---

## 13. Kesimpulan Phase 1

Project berada pada kondisi buildable dan stabil secara unit test. Pekerjaan
integrasi harus bersifat **additive dan bertahap**, dimulai dari fondasi
provider + migrasi database v3, lalu lyrics v2, lalu sinkronisasi provider,
lalu polish UI/playback. Detail rencana ada di
`ZENORA_INTEGRATION_PLAN.md`.

**Source ZENORA tidak diubah selama Phase 1.**
