# ZENORA — SOURCE AUDIT (PHASE 2) & INTEGRATION PLAN (PHASE 3)

Tanggal             : 2026-12-02
Target source       : `ZENORA-source/` versi 1.2.0
Referensi           : BitChord, Metrolist (keduanya GPL-3.0)
Status              : audit + rencana selesai; **belum ada source ZENORA yang diubah**

---

## 1. Ringkasan keputusan

Rekomendasi utama: **jangan port modul utuh** dari BitChord/Metrolist. Kedua
project memakai toolchain jauh lebih baru (Kotlin 2.3/2.4, compileSdk 36/37,
Gradle 8.11/9.9, Room 3, Ktor, innertubex/NewPipe) dan arsitektur yang berbeda.
Yang layak diadaptasi adalah **komponen kecil yang mandiri**:

1. Format dan parser lyrics word-level (Enhanced LRC, TTML, karaoke LRC).
2. Endpoint/provider lyrics key-less yang menambah cakupan.
3. Pola pemilihan provider: paralel, prioritas, prefer word-synced.
4. Pola cache lyrics/terjemahan dan romanization.
5. Ide dynamic color dari artwork.

Yang **tidak boleh/tidak perlu** diadaptasi:

- Login Spotify via WebView cookie `sp_dc` + endpoint partner GraphQL.
  ZENORA sudah memakai OAuth PKCE resmi yang lebih aman dan sesuai ketentuan.
- Stream extraction YouTube (NewPipe/innertubex, po_token, QuickJS/BotGuard).
  Berisiko ToS, GPL, dan menambah native/JS payload besar.
- UI BitChord/Metrolist (Haze, Expressive, layout besar). UI ZENORA tetap.
- Dependency Ktor, kotlinx.serialization, Room 3, Haze, innertubex.
- Google API key hardcoded yang ditemukan di kedua repo.

Keputusan yang membutuhkan persetujuan owner ada di bagian 7:
**lisensi GPL-3.0** dan **apakah playback YouTube internal diaktifkan**.

---

## 2. Audit source referensi

### 2.1 BitChord

- Commit audit: `a085ac6fa7690f017f10ad49a22992c68061cd5f` (2026-11-29).
- Lisensi: GPL-3.0 (`LICENSE`).
- 825 file Kotlin; modul `app`, `shared`, `sharedUi`, `tv`, `wearos`, `web`,
  `backend`.
- Toolchain: Kotlin 2.3.20, compileSdk 37, targetSdk 36, Gradle 8.11.1.
- Spotify:
  - Login WebView ke `accounts.spotify.com`, mengambil cookie `sp_dc`.
  - Token canvas dari `clienttoken.spotify.com`, query ke
    `api-partner.spotify.com/pathfinder/v1|v2/query`.
  - Impor playlist via embed untuk halaman pertama, lalu partner GraphQL.
  - **Tidak diadaptasi**: cookie session, partner GraphQL, client token.
- YouTube:
  - `data/innertube` + NewPipeExtractor, `po_token` generator, stream resolver.
  - **Tidak diadaptasi**: stream extraction dan solver.
- Lyrics (paling relevan):
  - `EnhancedLrc.kt` (104 baris): parser A2 LRC word-level.
  - `LyricLine.kt` (653 baris): model kata/silabel, `charsSungAt`, duet.
  - `TtmlLyrics.kt` (308 baris): parser TTML Apple Music, hardening XML.
  - `ProviderLyrics.kt` (127 baris): unwrap JSON/TTML/LRC/karaoke.
  - `BetterLyrics.kt` (59 baris): endpoint key-less
    `https://lyrics-api.boidu.dev/getLyrics`, hasil TTML.
  - `SimpMusicLyrics.kt` (65 baris): endpoint berdasarkan `videoId`, word-level.
  - `LyricsPlus.kt` (228 baris): mirror komunitas, syllable.
  - `LrcLib.kt` (219 baris): LRCLIB + parser LRC.
  - `LyricsSource.kt` (134 baris): daftar provider, label, word-synced,
    urutan default, provider tersembunyi.
  - `LyricsRepository.kt` (320 baris): semua provider diminta paralel,
    prioritas tidak didahului hasil provider rendah, prefer word-synced,
    cache dokumen per lookup, provider yang dimatikan tidak dihubungi.
  - `LyricsTranslation.kt` + `docs/LYRICS_TRANSLATION.md`: batching 3.500
    karakter, delimiter private-use, dua request paralel, timing dipertahankan.
- Dependency yang terlihat: OkHttp, kotlinx.serialization, Compose, Media3
  1.11, Haze, Palette, Coil 3, Ktor. Untuk ZENORA hanya OkHttp/Gson yang cocok.

### 2.2 Metrolist

- Commit audit: `c7924a6ee3036f4a17797e0b64d665aa09c41691` (2026-12-01).
- Lisensi: GPL-3.0.
- 1.709 file Kotlin; KMP (`shared`, `androidApp`, `desktopApp`, `iosApp`).
- Toolchain: Kotlin 2.4.21, Gradle 9.9.2, Room 3.0.3, Ktor 3.6.2,
  Media3 1.12.0-rc01, compileSdk 37.
- YouTube Music:
  - Hampir seluruh API didelegasikan ke library `innertubex`
    (`com.github.MetrolistGroup.innertubex`), termasuk search/browse/player.
  - Playback memakai Media3 + stream resolver + po_token/BotGuard.
  - **Tidak diadaptasi**: innertubex, po_token, stream resolver, Room 3, Ktor.
- Spotify:
  - Impor playlist memakai cookie `sp_dc` (`SpotifySessionCookie.kt`).
  - **Tidak diadaptasi**.
- Lyrics (paling relevan):
  - `model/Lyrics.kt` (222 baris): `WordTimestamp`, `LyricsEntry` dengan
    `words`, `translatedText`, `romanizedText`, `romanizedWords`,
    `backgroundText`, `agent`, `songPart`.
  - `api/lyrics/LyricsClient.kt` (198 baris): daftar provider dan urutan.
  - Provider: `LrcLibLyricsProvider`, `KuGouLyricsProvider`,
    `SimpMusicLyricsProvider`, `PaxsenixLyricsProvider`,
    `BetterLyricsProvider`, `LrcredLyricsProvider`, `LyprioLyricsProvider`,
    `YouTubeLyricsProvider`, `YouTubeSubtitleLyricsProvider`.
  - `LrcTiming.kt` (48 baris): offset untuk line + word.
  - `romanizer/LyricsRomanizer.kt` (124 baris): bergantung pada library
    `meow.nyx.glyphmind` + download dictionary.
  - UI word animation sangat besar (`LyricsView.kt` ±99 KB,
    `Expressive.kt` ±61 KB, `WordAnimationUtils.kt` ±77 KB). **Tidak diadaptasi
    utuh**; ZENORA akan memakai animasi ringan sendiri.
  - `LyricsTranslationClient` mendukung terjemahan + romanization via AI,
    termasuk `romanizedLines` dan `romanizedWordsPerLine`.
- Dependency baru yang dibutuhkan jika mengadaptasi penuh: innertubex, Ktor,
  kotlinx.serialization, glyphmind, Room 3 — **tidak kompatibel** dengan
  toolchain ZENORA saat ini.

### 2.3 Kesesuaian dengan ZENORA

| Aspek | BitChord | Metrolist | ZENORA 1.2.0 | Kesimpulan |
| --- | --- | --- | --- | --- |
| Bahasa | Kotlin/JVM | Kotlin Multiplatform | Kotlin/Android | Hanya file JVM murni yang mudah diadaptasi |
| Kotlin | 2.3.20 | 2.4.21 | 2.0.21 | Source-level copy, bukan modul |
| Compose | BOM 2026 | Compose 1.13 | BOM 2024.12 | Jangan port UI |
| compileSdk | 37 | 37 | 35 | Perlu penyesuaian API |
| Room | versi baru | Room 3 | Room 2.6.1 | Jangan port entity/DAO |
| HTTP | OkHttp/Gson + Ktor | Ktor | OkHttp/Gson | Rewrite provider ke OkHttp/Gson |
| Playback | Media3 + stream | Media3 + stream | Media3 lokal | Jangan port stream resolver |
| Spotify | Cookie/partner | Cookie | OAuth PKCE resmi | Pertahankan ZENORA |
| Lyrics | Sangat kaya | Sangat kaya | Line-level | Adaptasi format/parser/provider terpilih |
| UI | Haze/Expressive | Expressive | Glass Apple Music | Pertahankan ZENORA |

---

## 3. Arsitektur integrasi yang diusulkan

Prinsip: **additive**, tidak mengganti database/UI/playback yang ada.

```
domain/
├── model/Models.kt                  + providerId, ProviderType
└── provider/
    ├── MusicProvider.kt             kontrak baru
    ├── ProviderCapability.kt        LOCAL_PLAYBACK, EXTERNAL_PLAYBACK,
    │                                ACCOUNT, SEARCH, BROWSE, PLAYLIST_IMPORT,
    │                                LYRICS
    ├── ProviderRegistry.kt          map ProviderType -> MusicProvider
    ├── LocalMusicProvider.kt        adapter MusicRepository
    ├── SpotifyProvider.kt           adapter SpotifyRepository +
    │                                SpotifyPublicRepository
    └── YouTubeMusicProvider.kt      adapter YtMusicRepository

data/lyrics/
├── model/                           LyricLine + LyricWord + dokumen
├── format/
│   ├── LrcParser.kt                 dipertahankan, ditambah word tag
│   ├── EnhancedLrcParser.kt         adaptasi konsep BitChord
│   ├── TtmlParser.kt                parser TTML minimal (span + begin/end)
│   └── KaraokeLrcParser.kt          opsional (QRC/YRC)
├── cache/                           cache dokumen + terjemahan + romanization
└── romanize/
    ├── LyricsRomanizer.kt           provider-supplied + Android ICU
    └── AiRomanizer.kt               opsional via OpenAI-compatible

data/provider/
├── LyricsProvider.kt                dipertahankan
├── LyricsProviderRegistry.kt        diubah: paralel + prioritas + word-synced
├── LyricsProviderOrderStore.kt      preferensi user (DataStore)
├── YtMusicLyricsProvider.kt         dipertahankan
├── LrclibLyricsProvider.kt          dipertahankan
├── LyricsOvhProvider.kt             dipertahankan
├── SimpMusicLyricsProvider.kt       baru (videoId, word-level)
├── BetterLyricsProvider.kt          baru (TTML key-less)
└── KuGouLyricsProvider.kt           opsional (line-level, non-English)
```

Tidak menambah Gradle module baru. Alasan: single-module sudah stabil,
penambahan module memperbesar risiko build dan tidak memberi manfaat nyata
untuk ukuran project ini. "Modul" di sini adalah paket logis dengan batas
kontrak yang jelas.

---

## 4. Rencana database v3 (additive)

### 4.1 Perubahan tabel

`tracks` — tambah:

| Kolom | Tipe | Null | Keterangan |
| --- | --- | --- | --- |
| `providerId` | TEXT | ya | ID asli upstream (`videoId`, Spotify track id) |
| `providerType` | TEXT | ya | `LOCAL`, `SPOTIFY`, `YOUTUBE` |

Backfill migrasi 2→3:
- `providerType = source`
- `providerId = substr(id, 8)` untuk `spotify:...`
- `providerId = substr(id, 9)` untuk `youtube:...`
- `providerId = NULL` untuk lokal.

ID utama tidak diubah, sehingga favorit, history, playlist, dan queue lama
tetap valid.

`playlists` — tambah:

| Kolom | Tipe | Null | Keterangan |
| --- | --- | --- | --- |
| `providerType` | TEXT | ya | sumber playlist |
| `providerId` | TEXT | ya | ID upstream stabil |

`remoteId` lama tetap dipertahankan untuk kompatibilitas; `providerId`
menjadi sumber kebenaran baru.

`lyrics_cache` — tambah:

| Kolom | Tipe | Null | Keterangan |
| --- | --- | --- | --- |
| `wordsJson` | TEXT | ya | daftar `LyricWord` per baris (JSON) |
| `romanizationJson` | TEXT | ya | romanization per baris/kata |
| `translationJson` | TEXT | ya | terjemahan per baris + bahasa |
| `language` | TEXT | ya | bahasa sumber |
| `translationLanguage` | TEXT | ya | bahasa target |
| `translationProvider` | TEXT | ya | `deepl`/`openai`/`ai` |
| `translatedAt` | INTEGER | ya | waktu cache terjemahan |
| `format` | TEXT | ya | `lrc`, `enhanced_lrc`, `ttml`, `plain` |
| `expiresAt` | INTEGER | ya | TTL opsional; 0 = tidak kedaluwarsa |

Tabel baru `playback_state`:

| Kolom | Tipe | Keterangan |
| --- | --- | --- |
| `id` | INTEGER PK | selalu 1 (single row) |
| `queueJson` | TEXT | daftar track + metadata |
| `queueIndex` | INTEGER | indeks aktif |
| `positionMs` | INTEGER | posisi terakhir |
| `shuffle` | INTEGER | boolean |
| `repeatMode` | INTEGER | Media3 repeat mode |
| `updatedAt` | INTEGER | timestamp |

Migrasi 2→3 hanya `ALTER TABLE ... ADD COLUMN` dan `CREATE TABLE`. Tidak ada
drop/rename. `fallbackToDestructiveMigration` tetap tidak diaktifkan.

### 4.2 Deduplikasi dan sinkronisasi

- Import playlist: cari `playlists.providerType + providerId`; jika ada,
  `UPDATE` metadata dan diff `playlist_tracks` (tambah/hapus/geser posisi),
  bukan delete/recreate.
- Track: `id` tetap stabil; `providerId` dipakai untuk lookup upstream.
- Saat provider disconnect: hapus playlist impor, pertahankan track jika masih
  difavoritkan/di history; tandai `providerType` tetap. Sediakan pembersihan
  eksplisit "Hapus metadata yang tidak dipakai" (opsional, dengan konfirmasi).

---

## 5. Rencana fitur per area

### 5.1 Provider abstraction (P1)

File baru:
- `domain/provider/ProviderType.kt`
- `domain/provider/MusicProvider.kt`
- `domain/provider/ProviderRegistry.kt`
- `domain/provider/LocalMusicProvider.kt`
- `domain/provider/SpotifyProvider.kt`
- `domain/provider/YouTubeMusicProvider.kt`

File diubah:
- `domain/model/Models.kt` — `Track.providerId`, `Track.providerType`.
- `data/local/entity/Entities.kt` — kolom provider.
- `data/local/Mappers.kt` — mapping baru + fallback prefiks lama.
- `di/AppModule.kt` — binding registry/provider + migrasi 2→3.
- `data/repository/*` — implementasi kontrak, tanpa menghapus method lama.

Kontrak minimal:

```kotlin
enum class ProviderType { LOCAL, SPOTIFY, YOUTUBE }

interface MusicProvider {
    val type: ProviderType
    val label: String
    val capabilities: Set<ProviderCapability>

    suspend fun search(query: String): Result<List<Track>>
    suspend fun browse(id: String): Result<ProviderPage>
    suspend fun importPlaylist(id: String): Result<Long>
    fun toTrack(entity: ProviderEntity): Track?
}
```

`ProviderPage` dan `ProviderEntity` adalah model netral provider. Implementasi
lokal/Spotify/YouTube menjadi adapter tipis; logika yang sudah ada tidak
diduplikasi.

### 5.2 Lyrics v2 (P1)

Model:
- `LyricWord(startMs, endMs, text)`.
- `LyricLine(text, startMs, endMs, words: List<LyricWord> = emptyList())`.
- `LyricsDocument` + `format`, `language`, `romanization`, `provider`.

Parser:
- `LrcParser` tetap untuk line-level.
- `EnhancedLrcParser` baru: format `[mm:ss.xx]<mm:ss.xx>word ...`.
- `TtmlParser` baru: `<p begin end>` + `<span begin end>`, whitespace sebagai
  pemisah kata, entity decode.
- `KaraokeLrcParser` opsional untuk QRC/YRC.

Provider:
- `SimpMusicLyricsProvider` — key `videoId`, rich sync word-level.
- `BetterLyricsProvider` — key title/artist/duration/album, TTML word-level.
- `KuGouLyricsProvider` — line-level, berguna untuk katalog non-Inggris
  (opsional, karena decoding KRC lebih kompleks).
- Provider lama dipertahankan.

Registry:
- Semua provider aktif diminta **paralel** dengan prioritas.
- Hasil provider prioritas rendah tidak boleh mendahului provider prioritas
  tinggi yang masih berjalan.
- Prefer word-synced jika tersedia; fallback line-synced; fallback plain.
- Timeout per provider 12 detik; provider yang dimatikan user tidak dihubungi.
- Deduplikasi request in-flight dipertahankan.
- Diagnostik per attempt dipertahankan.

Cache:
- Simpan `wordsJson`, `translationJson`, `romanizationJson`, `language`,
  `expiresAt`.
- Terjemahan/romanization tidak dihitung ulang setiap membuka lyrics.
- Pemangkasan cache otomatis (mis. `fetchedAt` > 90 hari) saat app start.

Romanization:
- Prioritaskan romanization yang dikirim provider (mis. field romanization
  LyricsPlus/BetterLyrics).
- Fallback `android.icu.text.Transliterator` untuk API 29+ (Latin-ASCII,
  Hiragana-Latin, Katakana-Latin, Cyrillic-Latin, Han-Latin jika tersedia).
- Untuk API 26–28 tanpa ICU transliterator lengkap: tampilkan romanization
  hanya jika provider menyediakannya; jangan mengarang.
- Opsional: AI romanization melalui endpoint OpenAI-compatible yang sudah ada,
  meminta `romanizedLines`/`romanizedWordsPerLine` sekaligus terjemahan.
- Tidak menambah dependency ICU4J demi ukuran APK; keputusan dapat ditinjau
  jika owner menginginkan romanization penuh di API 26–28.

UI:
- Highlight kata berjalan pada baris aktif (sweep/weight), hanya untuk baris
  aktif agar tidak lag.
- Toggle `Original / Translation / Romanization`.
- Baris terjemahan/romanization ditumpuk di bawah baris asli.
- Tidak mengubah layout Apple Music-inspired.

### 5.3 Spotify (P1/P2)

- Pertahankan OAuth PKCE resmi; jangan adaptasi cookie/partner GraphQL.
- Tambah pagination `next`/`offset` untuk playlist, track playlist, liked songs
  sampai habis atau batas aman (mis. 2.000 track) dengan rate-limit.
- Import playlist idempoten: update by `providerType + providerId`.
- Batch `upsertAll` untuk semua track, bukan satu per satu.
- `disconnect()`: hapus playlist impor; track/favorit dipertahankan; sediakan
  opsi pembersihan.
- Public embed tetap 50 track; tampilkan batas dengan jelas.
- Tidak ada playback audio Spotify; UI tetap "buka di Spotify".

### 5.4 YouTube Music (P1/P2)

- Pertahankan client publik `youtubei/v1`; jangan tambah innertubex/NewPipe.
- Perbaiki `clientVersion`: konstanta yang dapat dikonfigurasi, bukan tanggal
  berjalan; fallback aman.
- Tambah pagination continuation untuk browse playlist/album.
- Import playlist idempoten (update by `providerId`, diff track).
- Tambah dukungan browse artist/album ke detail screen (metadata).
- Playback tetap eksternal secara default.
- **Decision gate**: playback internal YouTube hanya jika owner menyetujui
  opsi GPL/ToS di bagian 7.

### 5.5 Playback (P1/P2)

- Tetap satu ExoPlayer/MediaSessionService.
- Tambah `PlaybackStateStore` (Room `playback_state`) yang menyimpan queue,
  index, posisi, shuffle, repeat.
- Restore saat service dibuat, hanya jika belum ada playback aktif.
- Tambah `PlaybackSourceResolver`:
  - `LocalPlaybackSourceResolver` → URI lokal.
  - `ExternalPlaybackSourceResolver` → `null` + intent aplikasi resmi.
  - (Opsional) `YouTubePlaybackSourceResolver` di masa depan.
- `MediaItem` menyimpan `providerType`/`providerId` di extras agar
  `toTrack()` tidak lagi memaksa `LOCAL`.
- Retry/skip otomatis untuk error playback per item (maksimal 1 retry).

### 5.6 UI / Liquid Glass (P2)

- Tambah `androidx.palette:palette-ktx:1.0.0`.
- Ekstrak warna dominan dari artwork track aktif (Coil bitmap → Palette).
- Turunkan `primary`, `ambient`, dan `glass tint` secara halus; animasi
  `animateColorAsState`.
- Jangan mengubah struktur layar; hanya warna/glass.
- Dock navigasi: buat container translusen + blur tipis di belakangnya
  (RenderEffect/Compose blur), tetap aman untuk API 26.
- Mini player dan island memakai tint artwork.
- Fallback ke aksen manual jika artwork tidak tersedia/gagal.
- Hormati preferensi OLED/pure black dan aksesibilitas kontras.

### 5.7 Settings

- Bagian Lyrics: urutan provider, enable/disable, word-level preference,
  romanization toggle, cache clear.
- Bagian Appearance: dynamic artwork color on/off.
- Bagian Connections: Spotify/YouTube/Last.fm status yang sudah ada.
- Tidak menghapus setting lama; semua key baru punya default aman.

---

## 6. File ZENORA yang akan diubah / ditambah

### 6.1 Baru

```
domain/provider/ProviderType.kt
domain/provider/ProviderCapability.kt
domain/provider/MusicProvider.kt
domain/provider/ProviderRegistry.kt
domain/provider/LocalMusicProvider.kt
domain/provider/SpotifyProvider.kt
domain/provider/YouTubeMusicProvider.kt
data/lyrics/format/EnhancedLrcParser.kt
data/lyrics/format/TtmlParser.kt
data/lyrics/format/KaraokeLrcParser.kt            (opsional)
data/lyrics/romanize/LyricsRomanizer.kt
data/provider/SimpMusicLyricsProvider.kt
data/provider/BetterLyricsProvider.kt
data/provider/KuGouLyricsProvider.kt              (opsional)
data/provider/LyricsProviderOrderStore.kt
data/local/entity/PlaybackStateEntity.kt
data/playback/PlaybackStateStore.kt
ui/theme/ArtworkPalette.kt
```

### 6.2 Diubah

```
app/build.gradle.kts                         versi 1.3.0, Palette
data/local/ZenoraDatabase.kt                 v3 + MIGRATION_2_3
data/local/entity/Entities.kt                kolom provider
data/local/entity/ProviderEntities.kt        kolom lyrics cache
data/local/dao/Daos.kt                       query provider/upsert
data/local/dao/ProviderDaos.kt               playback state + cache
data/local/Mappers.kt                        mapping provider + fallback
domain/model/Models.kt                       providerId/providerType
di/AppModule.kt                              migrasi + binding provider
data/provider/LyricsProvider.kt              kontrak word-level/format
data/provider/LyricsProviderRegistry.kt      paralel + prioritas
data/lyrics/LyricsModels.kt                  LyricWord + format
data/lyrics/LrcParser.kt                     word tag + format
data/lyrics/LyricsRepository.kt              cache v2 + TTL
data/lyrics/translation/*                    cache + romanization opsional
data/repository/SpotifyRepository.kt         pagination + upsert
data/repository/SpotifyPublicRepository.kt   batch + provider ID
data/repository/YtMusicRepository.kt         pagination + upsert
data/remote/ytmusic/YtMusicClient.kt         clientVersion aman
data/prefs/SettingsRepository.kt             setting baru
playback/PlaybackConnection.kt               provider metadata + persistence
playback/PlaybackService.kt                  restore state
ui/screens/player/PlayerViewModel.kt         romanization + word state
ui/screens/player/PlayerScreen.kt            toggle/parameter
ui/screens/player/LyricsSheet.kt             word highlight
ui/screens/settings/SettingsScreen.kt        section baru
ui/screens/settings/SettingsViewModel.kt     aksi baru
ui/theme/Theme.kt                            artwork accent
ui/components/AmbientBackground.kt           warna artwork
ui/components/MiniPlayer.kt                  tint artwork
ui/components/NowPlayingIsland.kt            tint artwork
ui/ZenoraRoot.kt                             dock translusen
README.md / SESSION_STATE.md                 dokumentasi
```

### 6.3 Test baru

```
test/.../lyrics/EnhancedLrcParserTest.kt
test/.../lyrics/TtmlParserTest.kt
test/.../lyrics/LyricsRomanizerTest.kt
test/.../provider/LyricsProviderRegistryTest.kt
test/.../provider/ProviderIdBackfillTest.kt
test/.../data/local/Migration2To3Test.kt         (bila memungkinkan tanpa device)
test/.../repository/PlaylistSyncTest.kt
test/.../repository/SpotifyPaginationTest.kt
```

Test migrasi Room memerlukan instrumentation/Room testing; jika tidak ada
device/emulator, validasi dilakukan dengan review schema JSON + unit test
backfill murni, dan dicatat sebagai belum diuji runtime.

---

## 7. Dependency baru

| Dependency | Versi | Alasan | Risiko |
| --- | --- | --- | --- |
| `androidx.palette:palette-ktx` | 1.0.0 | Warna dominan artwork | Rendah; stabil, minSdk 14, tanpa KSP |
| `androidx.room:room-testing` | 2.6.1 | Test migrasi (opsional) | Hanya test; butuh device |
| `com.ibm.icu:icu4j` | — | **Tidak dipakai** | APK +14 MB; dihindari |
| Ktor / kotlinx.serialization | — | **Tidak dipakai** | Tidak cocok dengan stack |
| innertubex / NewPipe | — | **Tidak dipakai** (kecuali opsi playback) | GPL, ToS, native/JS |
| Haze | — | **Tidak dipakai** | Compose versi baru; UI tidak boleh diganti |

Tidak ada dependency yang memerlukan upgrade AGP/Kotlin/compileSdk.

---

## 8. Kewajiban lisensi

### 8.1 Jika kode GPL diadaptasi (rencana default)

BitChord dan Metrolist adalah GPL-3.0. Jika file/parser/provider diadaptasi
(bukan sekadar ide), distribusi ZENORA wajib:

1. Menyertakan `LICENSE` GPL-3.0 di root dan di dalam APK/about screen.
2. Menyimpan copyright notice dan header lisensi pada file yang diadaptasi.
3. Menyediakan `NOTICE.md` berisi:
   - Nama project, URL, commit hash, tahun.
   - Daftar file yang diadaptasi dan perubahan yang dilakukan.
   - Pernyataan bahwa ZENORA adalah karya turunan untuk bagian tersebut.
4. Menyediakan source code lengkap dari versi yang didistribusikan (GPL-3.0
   §6). Karena source sudah disertakan di folder project, ini terpenuhi selama
   source dan APK didistribusikan bersama.
5. Tidak menambahkan pembatasan lisensi tambahan pada bagian GPL.

Konsekuensi: seluruh ZENORA menjadi GPL-3.0 dan tidak bisa didistribusikan
secara proprietary tanpa izin pemegang hak masing-masing. Ini keputusan owner.

### 8.2 Jika memilih clean-room

Alternatif: implementasi ulang hanya berdasarkan perilaku/endpoint publik,
tanpa menyalin struktur/kode/komentar. Ini menghindari kewajiban GPL, tetapi
lebih mahal dan tetap perlu atribusi ide. Untuk target waktu dan kualitas,
rencana default memakai adaptasi GPL dengan kepatuhan penuh.

### 8.3 Larangan eksplisit

- Jangan salin Google API key `AIza…` yang ditemukan di
  `BitChord/.../PoTokenWebView.kt` dan `Metrolist/.../BotGuardPoTokenMinter.kt`.
- Jangan salin cookie `sp_dc`, partner GraphQL hash, client token Spotify.
- Jangan salin signing key/keystore/secret dari repo mana pun.
- Jangan klaim integrasi resmi Spotify/YouTube.

---

## 9. Risiko dan mitigasi

| Risiko | Dampak | Mitigasi |
| --- | --- | --- |
| GPL viral | Seluruh app harus GPL-3.0 | Keputusan owner; LICENSE + NOTICE; alternatif clean-room |
| Toolchain upstream tidak cocok | Build gagal | Rewrite ke OkHttp/Gson, jangan port modul |
| Migrasi Room merusak data | Kehilangan favorit/playlist | Additive migration, backfill, schema JSON, review; tanpa destructive |
| Endpoint lyrics berubah/diblokir | Fitur lyrics gagal | Provider chain + timeout + error state; tidak ada data palsu |
| Rate limit Spotify/YouTube | Import gagal | Pagination dengan jeda, backoff, cache, pesan error jelas |
| Word-level UI lag | Player tersendat | Hanya baris aktif dianimasikan; `derivedStateOf`; test performa |
| Romanization tidak lengkap di API 26–28 | Fitur parsial | Provider-supplied + ICU 29+; tampilkan status, jangan mengarang |
| Playback YouTube internal | ToS/GPL/po_token | Default eksternal; decision gate |
| Dynamic color kontras rendah | Aksesibilitas | Clamp luminance, fallback aksen, hormati pure black |
| Tidak ada device/emulator | Runtime tidak terverifikasi | Catat jelas; unit test + build; minta device untuk Phase 5 |
| APK bertambah besar | Storage | Hanya Palette; tanpa ICU/Ktor/native |

---

## 10. Urutan implementasi Phase 4 (incremental)

Setiap langkah harus berakhir dengan `testDebugUnitTest` hijau dan
`assembleDebug` bila memungkinkan.

**Langkah 0 — Backup & baseline**
- Buat arsip source 1.2.0 (mis. `ZENORA-source-1.2.0-backup.tar.gz`) di luar
  source aktif.
- Catat hash APK baseline.
- Jangan mengubah file sebelum backup selesai.

**Langkah 1 — Fondasi provider + DB v3**
- Tambah `MusicProvider` + registry + adapter.
- Tambah kolom provider dan migrasi 2→3.
- Backfill provider ID dari prefiks.
- Update mapper, model, DI, semua konstruktor `Track`/`TrackEntity`.
- Test: backfill, mapper, compile, unit test lama tetap hijau.

**Langkah 2 — Lyrics model + parser**
- Tambah `LyricWord`, `EnhancedLrcParser`, `TtmlParser`.
- Update `LrcParser` agar menghasilkan words bila ada tag.
- Test parser dengan fixture baru (termasuk entity HTML, offset, multi-timestamp).

**Langkah 3 — Provider lyrics baru**
- `SimpMusicLyricsProvider` (videoId).
- `BetterLyricsProvider` (TTML).
- Opsional `KuGouLyricsProvider`.
- Update registry menjadi paralel + prioritas + prefer word-synced.
- Test registry dengan fake provider (timeout, prioritas, provider off).

**Langkah 4 — Cache + romanization + UI lyrics**
- Migrasi kolom cache.
- Cache terjemahan/romanization.
- `LyricsRomanizer` (provider + ICU 29+).
- Word highlight di `LyricsSheet`; toggle Original/Translation/Romanization.
- Test romanizer + cache serialization.

**Langkah 5 — Sinkronisasi provider**
- Spotify pagination + batch upsert + idempotent playlist.
- YouTube continuation + idempotent import + clientVersion.
- Test parsing pagination dan diff playlist.

**Langkah 6 — Playback persistence + provider-aware MediaItem**
- Tabel `playback_state`, restore queue/posisi.
- `MediaItem` extras provider.
- Test serialization queue.

**Langkah 7 — UI polish**
- Palette artwork → theme/ambient/mini player/island.
- Dock translusen/blur.
- Test kontras manual + screenshot review.

**Langkah 8 — Verifikasi**
- `testDebugUnitTest`.
- `assembleDebug`.
- Cek migrasi dengan schema JSON.
- Cek navigation, lyrics sync, playback, provider error handling.
- Build APK 1.3.0, hash, badging.
- Update README/SESSION_STATE/PROGRESS/FINAL_REPORT.

---

## 11. Acceptance criteria

### Fungsional
- Library lokal, favorit, history, playlist lokal tetap utuh setelah upgrade.
- Track Spotify/YouTube memiliki `providerId` dan tidak terduplikasi saat
  impor ulang.
- Queue/posisi/shuffle/repeat pulih setelah proses mati (dalam batas yang
  diuji).
- Lyrics line-level tetap berfungsi; word-level tampil dan sinkron pada track
  yang menyediakannya.
- Terjemahan/romanization dapat di-toggle dan tidak menyebabkan lag.
- Provider yang gagal menampilkan error yang jelas; tidak ada data karangan.
- Satu engine playback tetap aktif.

### Teknis
- `:app:testDebugUnitTest` hijau, minimal 41 test lama + test baru.
- `:app:assembleDebug` sukses.
- Tidak ada destructive migration.
- Tidak ada package/name change.
- Tidak ada dependency yang menaikkan minSdk/compileSdk secara paksa.
- Source GPL memiliki header + NOTICE bila diadaptasi.

### Non-fungsional
- UI tetap Apple Music-inspired; tidak ada layout BitChord/Metrolist.
- APK tidak membengkak berlebihan (target < +3 MB).
- Tidak ada kredensial/secret baru di source.
- Tidak ada klaim integrasi resmi.

---

## 12. Keputusan yang dibutuhkan sebelum Phase 4

### D1 — Lisensi

Pilih salah satu:

- **A. Adaptasi GPL-3.0 (direkomendasikan untuk kecepatan/kualitas).**
  ZENORA menjadi GPL-3.0; tambah LICENSE, NOTICE, header; source tersedia.
- **B. Clean-room.** Tidak menyalin kode GPL; implementasi ulang; lebih lama,
  tetapi lisensi ZENORA tetap bebas ditentukan.

### D2 — Playback YouTube Music

Pilih salah satu:

- **A. Eksternal (default, aman).** Metadata/lyrics/import di ZENORA; play
  membuka aplikasi YouTube Music. Tidak ada stream extraction.
- **B. Internal (GPL/ToS risk).** Tambah stream resolver (innertubex/NewPipe
  atau implementasi sendiri) + po_token; playback di ExoPlayer. Perlu
  dependency/native payload, uji perangkat, dan kepatuhan GPL/ToS.

### D3 — Spotify playback

Tidak ada opsi streaming resmi dari Web API. Rekomendasi: tetap metadata +
buka aplikasi Spotify. Jangan implementasikan Spotify stream extraction.

---

## 13. Status Phase 2/3

- Phase 2 source audit: **selesai** (clone di
  `/data/data/com.termux/files/usr/tmp/opencode/zenora-refs`, commit tercatat).
- Phase 3 integration plan: **selesai** (dokumen ini).
- Source ZENORA: **tidak diubah**.
- Langkah berikutnya: menunggu keputusan D1/D2, lalu mulai Phase 4 Langkah 0–1.
