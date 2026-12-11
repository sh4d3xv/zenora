# ZENORA INTEGRATION — PROGRESS

File ini adalah titik lanjut sesi. Jika sesi terputus, baca file ini dan
lanjutkan dari **LANGKAH BERIKUTNYA**. Jangan ulangi pekerjaan yang sudah
selesai.

| Field | Nilai |
| --- | --- |
| Update terakhir | 2026-12-11 (2.7.0) |
| Fase terakhir selesai | PHASE 4 — Langkah 1–26 + build 2.7.0 |
| Fase aktif | PHASE 5 — verifikasi runtime di device |
| Source ZENORA diubah | Ya (additive, lihat §5) |
| Build status terakhir | Lokal **SUCCESS** (2.7.0) + GitHub Actions (repo publik) |
| Dashboard | https://sh4d3xv.github.io/zenora/ |
| Unit test | **203 test, 0 failure** (197 lokal + 6 Room DAO di CI) |
| APK terakhir | 29.669.091 byte, SHA-256 `9ec34325…800c`, versionCode 22 |
| Backup 1.2.0 | `ZENORA-source-1.2.0-backup-20261202.tar.gz` (14 MB) |

---

## 0. 2.5.0 — akun YouTube Music satu-tap, repo publik (ADR-002)

**Akun YouTube Music (tanpa key)**

- Settings → Connections → YouTube Music → **Sign in** membuka halaman Google
  di WebView dalam app. Setelah login, cookie jar divalidasi lewat
  `account/account_menu`; hanya profil yang benar-benar menjawab yang disimpan.
- Sesi disimpan di `EncryptedSharedPreferences`; tiap request InnerTube diberi
  `Cookie`, `Authorization: SAPISIDHASH <ts>_<sha1>` (SHA-1 dari
  `ts SAPISID origin`), `X-Goog-AuthUser`, dan `X-Goog-Visitor-Id`.
- Cache katalog dipisah per akun (`youtubeAccountTag`) supaya shelf satu profil
  tidak muncul di profil lain.
- Sign out menghapus sesi terenkripsi **dan** cookie WebView.
- Tes: vektor SHA-1 tetap, format `SAPISIDHASH`, parsing cookie, dan parser
  account menu (termasuk kasus tamu / JSON rusak).

**Spotify**

- Tidak ada perubahan alur; Client ID publik tetap diambil dari `/config`,
  sehingga pengguna hanya menekan Connect.

**Lisensi / distribusi**

- Repo sempat dijadikan privat (ADR-001), lalu dikembalikan **publik**
  (ADR-002). Lisensi tetap GPL-3.0; NewPipeExtractor dan kode adaptasi
  Metrolist/BitChord memang GPL, jadi build tidak bisa direlisensikan
  proprietary selama dependensi itu ada.
- GitHub Pages diaktifkan ulang setelah repo kembali publik, sehingga
  dashboard di `docs/` terbit lagi di URL lama.

Verifikasi: **171 test / 0 failure**, `assembleDebug` sukses, APK 29.473.669
byte, SHA-256 `b798853861c3057e16b63999496234f987f4f07035d47fa5909790ce79875e99`,
versionCode 20. Sign-in Google belum diuji di perangkat.

---

## 0. 2.7.0 — unduhan satu track (B2)

- `DownloadManager`: antrean satu track pada scope aplikasi, state Room,
  enqueue ganda diabaikan, DONE+file ada tidak diunduh ulang, RUNNING sisa
  proses mati dikembalikan ke QUEUED dan `.part` dibersihkan saat start.
- `TrackDownloader`: `<base>.<ext>.part` → cek panjang vs Content-Length →
  rename atomik. Gagal/truncated/cancel menghapus part; DONE hanya setelah file
  final ada.
- `DownloadService` foreground `dataSync` dengan notifikasi progres; start dari
  background yang ditolak Android 12+ tidak menggagalkan unduhan.
- Track action sheet: baris Download menampilkan persen live, tap untuk cancel,
  Remove download saat DONE. Hanya track YouTube yang menampilkan baris ini.
- 21 test JVM baru (naming, atomic store, downloader, queue) + test DAO
  `resetRunning`; total 197 lokal / 203 di CI.

Verifikasi: 197 test lokal / 0 failure, `assembleDebug` sukses, APK
29.669.091 byte, SHA-256
`9ec34325e0fa721d2c949589e9a59259865ec3f93790916acdb9b7f995cb800c`,
versionCode 22. Notifikasi progres dan cancel belum diuji di perangkat.

---

## 0. 2.6.0 — fondasi offline: tabel `downloads` + Room 3→4

Slice **B1** dari rencana parity Auralys (`ZENORA-source/tasks/plan.md`).

- Tabel `downloads` menyimpan status unduhan per track/provider dengan state
  machine bertipe (queued/running/failed/complete) di atas Room **v4**.
- Migrasi `MIGRATION_3_4` aditif: tabel baru, baris lama tidak disentuh.
- `tools/validate_room_migrations.py` diperluas ke 3→4; DAO test dijalankan di
  CI x86_64 karena Robolectric 4.14 belum punya native runtime aarch64.
- Slice berikutnya **B2**: service unduhan satu track (file atomik, progres UI).

Verifikasi: 176 test lokal + 5 DAO di CI = **181 test / 0 failure**,
`assembleDebug` sukses, APK 29.490.053 byte, SHA-256
`8f1c27e20b4ce44ddfcfbe301a4206e51a72a82399143672673098412b9b01ef`,
versionCode 21.

**Repo kembali publik (ADR-002)** — sempat privat (ADR-001), lalu dibuka lagi;
lisensi tetap GPL-3.0 dan GitHub Pages dibuat ulang (`build_type=workflow`).

---

## 0. 2.4.0 — auth & API di backend, gapless, auto-skip terbatas

Alasan: 2.3.0 sudah mengganti tampilan, tetapi jalur integrasi masih
menyimpan shared secret Last.fm dan membebankan key AI ke pengguna. Rilis ini
memindahkan yang sensitif ke server opsional dan merapikan perilaku transisi
lagu.

**Backend (Supabase Edge Functions)**

- `POST /lastfm` — proxy bertanda tangan: `authUrl`, `session`, `nowplaying`,
  `scrobble`, `love`/`unlove`. Hanya method itu yang diizinkan; shared secret
  tidak pernah dikirim ke APK.
- `_shared/md5.ts` — MD5 untuk `api_sig`, diuji dengan vektor RFC 1321.
- `POST /translate` — DeepL (termasuk key gratis `:fx`) atau endpoint
  OpenAI-compatible; cache 30 hari berdasarkan hash isi, batas 250 baris /
  24.000 karakter per permintaan.
- `GET /config` — menambahkan flag `features.scrobble`, `features.translation`,
  `features.recognition` dan blok `lastfm`.
- `backend/API-KEYS.md` — daftar kunci, cara mengambil, mana yang gratis, dan
  perilaku app saat kunci kosong.

**Klien**

- `ZenoraBackendClient`: panggilan JSON ke backend dengan pesan error yang
  bisa ditampilkan.
- `IntegrationConfig`: cache `BackendCapabilities` dari `/config`.
- Last.fm dua jalur: key build langsung, atau proxy server. `LastFmRepository`
  memakai `beginAuth` sehingga URL otorisasi bisa dibuat server.
- Terjemahan lirik: `BackendTranslationService` + `ServerLyricsTranslator`;
  repository memilih key pengguna lebih dulu, lalu server.
- Settings menampilkan layanan server yang benar-benar aktif.

**Playback**

- `crossfadeGapless` (default aktif): gabungan lagu bernomor urut dalam album
  yang sama dilewati tanpa fade, memakai `FadeAudio.continuesAlbum`.
- `FailureSkipPolicy`: maksimal 3 kegagalan beruntun; lagu yang sempat main
  ≥30 detik mengulang anggaran. Pemilihan lagu manual mereset.

Verifikasi: `sh gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL,
**163 test / 0 failure**, APK 29.440.901 byte, SHA-256
`e9f1bcf77da02d048405857df9515e0db2cece9e44a07304ae2dc50b5ad6563d`,
versionCode 19. Backend hanya diperiksa transpile (bun) + vektor MD5; belum
di-deploy dan belum diuji dengan kunci hidup.

---

## 0. 2.3.0 — redesain UI (editorial, tanpa identitas AI)

Alasan: versi 2.2.x memakai kit "Liquid Glass" generik (aurora cyan→violet,
pill mengambang, kartu radius 22–34 dp, eyebrow kapital bertracking, tombol
gradien, kredit footer). Itu terbaca sebagai template AI, bukan aplikasi musik.

Yang diganti, seluruhnya lewat token tema sehingga semua layar ikut:

- **Palet**: grafit `#0A0B0D` (gelap) dan kertas `#F4F2EC` (terang); aksen
  sinyal tunggal **brass** `#C89A5C`, enam alternatif tetap ada di Settings.
  `AccentChoice` mendapat nilai `BRASS` dan menjadi default.
- **Permukaan**: panel matte (fill + satu hairline), radius 4–22 dp, tanpa
  shadow bertumpuk. Track list kembali menjadi baris, bukan kartu per baris
  (Library, Search, detail Album/Artist/Genre/Playlist).
- **Tipografi**: skala 5 ukuran kerja (26/18/15.5/13/10.5), tracking mengecil
  saat ukuran naik, eyebrow kapital dihapus, metadata memakai koma/kalimat
  bukan `·`.
- **Chrome**: dock bawah menjadi rail penuh dengan tick brass; mini player
  menempel di rail dengan garis progres 2 dp. Island now-playing kini opt-in
  (default nonaktif) dan menggantikan shelf, bukan menumpuk di atasnya.
- **Player**: judul rata kiri seperti kredit sleeve, cover adaptif
  (`coverSize` dari tinggi/lebar layar) supaya kontrol tidak terpotong di layar
  pendek, kontrol utama tanpa pill kaca.
- **Home**: kartu "Continue listening" full-bleed sebagai elemen pertama,
  footer kredit dihapus.
- **Identitas peluncuran**: `windowBackground` terang/gelap sesuai tema, ikon
  adaptif baru (Z bone dengan bar penutup brass) + monokrom, widget memakai
  ground grafit.
- **Kode mati**: `AmbientBackground.kt` (aurora cyan/violet tak terpakai)
  dihapus; `AudioWaveform` menjadi meter aksen tunggal dan berhenti beranimasi
  saat pause.

Verifikasi: `sh gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL,
153 test / 0 failure, APK 29.424.517 byte, SHA-256
`c7827922682368d86aa9a2b819d05ac67c70aec3085d5c6c52a964d7cfd90484`.
Tampilan belum diverifikasi lewat tangkapan layar perangkat (kontrol device
dibatasi owner).

---

## 1. Ringkasan fase

| Fase | Status | Dokumen |
| --- | --- | --- |
| PHASE 1 — Project Audit | SELESAI | `ZENORA_PHASE1_AUDIT.md` |
| PHASE 2 — Source Audit | SELESAI | `ZENORA_INTEGRATION_PLAN.md` §2 |
| PHASE 3 — Integration Plan | SELESAI | `ZENORA_INTEGRATION_PLAN.md` |
| PHASE 4 — Implementation | SELESAI (1–26) | dokumen ini §5 |
| PHASE 5 — Testing | SEBAGIAN | unit + build + migrasi hijau; playback 1.5.1 lolos device, fix 1.5.2 lolos MediaSession; 2.0.0–2.2.2 lolos kompilasi/153 test, tangkapan layar belum |
| PHASE 6 — Final Report | BERJALAN | README + dashboard |

---

## 2. PHASE 1 — Project Audit

- 82 file `.kt` main (11.919 baris), 10 file test (539 baris), 41 test hijau.
- Room v2, Media3/ExoPlayer tunggal, remote track `playable = false`.
- Temuan F1–F15 di `ZENORA_PHASE1_AUDIT.md` §10.
- Baseline: `sh gradlew :app:testDebugUnitTest` → BUILD SUCCESSFUL 5m51s.

---

## 3. PHASE 2 — Source Audit

| Repo | Commit | Lisensi |
| --- | --- | --- |
| BitChord | `a085ac6fa7690f017f10ad49a22992c68061cd5f` (2026-11-29) | GPL-3.0 |
| Metrolist | `c7924a6ee3036f4a17797e0b64d665aa09c41691` (2026-12-01) | GPL-3.0 |

Diadaptasi: parser Enhanced LRC/TTML, model word-level, provider SimpMusic +
BetterLyrics, pola registry. Ditolak: Spotify cookie/GraphQL partner, UI
BitChord/Metrolist, Ktor/Room 3/Haze/glyphmind, Google API key hardcoded.

---

## 4. PHASE 3 — Integration Plan

Keputusan owner: **D1** adaptasi GPL-3.0, **D2** playback YouTube internal via
stream resolver, **D3** Spotify tetap metadata + buka aplikasi.

---

## 5. PHASE 4 — Implementation

### Langkah 0 — Backup & baseline (SELESAI)

`ZENORA-source-1.2.0-backup-20261202.tar.gz`, SHA-256
`23e51c27ee331bc0a8a82b3a2cb1490f430ac5d50260dfed51ef507a369068fa`.

### Langkah 1 — Fondasi provider + Room v3 (SELESAI)

- `domain/provider/`: `ProviderType`, `MusicProvider`, `ProviderRegistry`,
  `LocalMusicProvider`, `SpotifyProvider`, `YouTubeMusicProvider`.
- `Track`/`Playlist` + `providerId`/`providerType` dengan fallback prefiks.
- Room **v3** aditif: kolom provider + index, 9 kolom cache lyrics,
  tabel `playback_state`; `MIGRATION_2_3` tanpa drop/rename.
- Binding Hilt `ProviderModule` + DAO baru.
- Schema `app/schemas/.../3.json` dihasilkan dan diperiksa (8 tabel).

### Langkah 2 — Lyrics word-level (SELESAI)

- `data/lyrics/LyricsModels.kt`: `LyricWord`, `LyricLine.words`,
  `LyricsDocument.format/hasWordTiming/activeWordIndex`.
- `format/EnhancedLrcParser.kt`: tag `<mm:ss.xx>`, multi-timestamp, entity
  decoding, end-time dari kata/baris berikutnya.
- `format/TtmlParser.kt`: TTML Apple Music (`<p>`/`<span>`), role
  `x-translation`/`x-roman` dilewati, parser di-hardening dari XXE.
- `LrcParser` otomatis memakai enhanced parser bila ada tag kata.
- 9 test parser baru + 4 test model (`LyricsModelsTest`) hijau.

### Langkah 3 — Provider lyrics (SELESAI)

- `SimpMusicLyricsProvider`: `api-lyrics.simpmusic.org/v1/{videoId}`, toleransi
  durasi 10 dtk, rich sync → LRC → plain, 403 region dianggap miss.
- `BetterLyricsProvider`: `lyrics-api.boidu.dev/getLyrics`, respons TTML,
  retry tanpa album.
- `LyricsProviderRegistry`: urutan SimpMusic → BetterLyrics → YouTube Music →
  LRCLIB → lyrics.ovh, timeout 12 dtk per provider, dedup in-flight.

### Langkah 4 — UI lyrics (SELESAI)

- `LyricsSheet` menyorot kata aktif di dalam baris aktif (AnnotatedString).
- Cache lyrics menyimpan `wordsJson`, format, bahasa; offset pengguna
  dipertahankan saat refresh.
- Terjemahan line-level tetap; romanisasi **belum** (lihat §7).

### Langkah 5 — Sinkronisasi playlist idempotent (SELESAI)

- Spotify: playlist tidak lagi dihapus lalu dibuat ulang; `remoteId` dipakai
  sebagai kunci, `updatePlaylist` + `clearTracks` menjaga id lokal.
- Pagination Spotify: playlist 50/halaman, track 100/halaman, liked 50/halaman
  dengan batas aman.
- YouTube Music: import memakai baris yang sudah ada, tidak mengganti id.
- `TrackEntity`/`PlaylistEntity` kini menulis provider eksplisit.

### Langkah 6 — Playback persistence + provider-aware queue (SELESAI)

- `playback_state` menyimpan queue JSON, index, posisi, shuffle, repeat;
  disimpan tiap 5 detik saat posisi berubah dan saat pause/transisi.
- Restore saat controller terhubung: prepare tanpa auto-play.
- `MediaItem` membawa extras provider + `zenora-yt://videoId` untuk YouTube;
  `toTrack()` memulihkan provider, bukan lagi selalu `LOCAL`.
- `playQueue` menerima track YouTube walau `uri` null.

### Langkah 7 — Stream resolver + UI (SELESAI)

- `YouTubeStreamResolver` (NewPipeExtractor v0.25.2): init lazy, pilih audio
  ~128 kbps, cache URL 30 menit, negative cache 60 detik.
- `YouTubeDataSourceFactory` (Media3 `ResolvingDataSource`): URL sementara
  di-resolve saat play; tidak pernah disimpan ke DB.
- `PlaybackService` memakai `DefaultMediaSourceFactory` dengan resolver ini.
- Dock bawah menjadi panel glass translusen; background player tetap
  memakai artwork blur (dynamic color dari artwork).
- Dependency baru: `NewPipeExtractor v0.25.2` (JitPack),
  `androidx.palette:palette-ktx:1.0.0`. Repo JitPack ditambahkan di
  `settings.gradle.kts`.

### Langkah 8 — Build & test (SELESAI untuk host)

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **59 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL in 7m 40s** |
| APK | 28.988.117 byte |
| SHA-256 | `85ad85ff2f5018ad5b4d2a2a8620fb16d526c2b52dd7e3f28a1cdaf039acd8fc` |
| Badging | `com.zenora.music`, versionCode 4, versionName 1.3.0, minSdk 26, targetSdk 35 |
| Room schema | v3, 8 tabel, migrasi aditif |

Versi dinaikkan ke **1.3.0 (versionCode 4)**. `NOTICE.md` mencatat adaptasi
BitChord/Metrolist dan pemakaian NewPipeExtractor (GPL-3.0).

### Langkah 9 — Sumber lirik tambahan + romanization (SELESAI)

Sumber lirik baru, semuanya diadaptasi ke OkHttp/Gson dan kontrak
`LyricsProvider` ZENORA:

- `BiniLyricsProvider` — TTML Apple Music dari `lyrics-api.binimum.org`,
  pencocokan judul/artis/durasi dan ISRC.
- `LrcRedLyricsProvider` — TTML `lrc.red/s/{ISRC}.ttml`, pencarian
  `search.json` dengan filter versi (live/remix/acoustic) dan durasi.
- `LyricsPlusProvider` — mirror volunteer `lyricsplus.*`, balapan paralel,
  merge syllable menjadi kata, host terakhir diingat.
- `UnisonLyricsProvider` — TTML/LRC/plain dari database komunitas.
- `KuGouLyricsProvider` — hash → kandidat → download Base64, pembersihan
  baris kredit dan deteksi "pure music".
- `MegalobizLyricsProvider` — LRC komunitas, scrape satu bentuk HTML.

Registry kini berurutan SimpMusic → BetterLyrics → Bini → lrc.red →
LyricsPlus → Unison → KuGou → Megalobiz → YouTube Music → LRCLIB →
lyrics.ovh, dengan timeout per-provider 9 dtk dan total budget 40 dtk.

Romanization:

- `data/lyrics/romanization/Romanizer.kt` — ICU `Transliterator` on-device
  (Han→pinyin, kana→romaji, Hangul/Cyrillic/Arabic/Greek/Thai→Latin).
  Baris Latin tidak diubah.
- `RomanizationRepository` — cache per baris di `lyrics_cache.romanizationJson`.
- `PlayerViewModel` + `LyricsSheet` — tombol Romanize/Original script dan
  tampilan romanization di bawah baris asli.

### Langkah 10 — Backup & restore JSON (SELESAI)

- `data/backup/BackupModels.kt` — format `zenora-backup` v1: tracks,
  favorites, history, playlists, playlist_tracks, settings.
- `data/backup/BackupRepository.kt` — export JSON dan restore **merge**
  (upsert track, append history, playlist dicocokkan berdasarkan
  nama/source/providerId agar tidak duplikat). Format/versi divalidasi
  sebelum menulis.
- Token, API key, lyrics cache, dan playback state tidak pernah diekspor.
- Settings: tombol Export/Restore memakai Storage Access Framework.

### Langkah 11 — Build & test 1.4.0 (SELESAI untuk host)

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **69 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK | 29.070.037 byte |
| SHA-256 | `9434b1a67fe199ec1362cec7c2cc9877b6db71b0b2ddac955243f60b45ee17c1` |
| Versi | 1.4.0, versionCode 5 |

Test baru: KuGou credit/instrumental, lrc.red matching, LyricsPlus syllable
merge, backup round-trip. Versi dinaikkan ke **1.4.0 (versionCode 5)**.

### Langkah 12 — Playlist import + equalizer presets (SELESAI)

- `data/playlistimport/PlaylistFileParser.kt` — parser murni tanpa tipe
  Android/DB untuk M3U/M3U8 (`#EXTINF` durasi + artist) dan CSV
  (`title`, `artist`, `album`, `duration_ms`/`duration`, `url`).
- `data/playlistimport/PlaylistImportRepository.kt` — membuat playlist baru,
  mencocokkan tiap baris berdasarkan `location` lalu `title`+`artist`,
  melaporkan jumlah cocok/tidak, dan menghapus playlist kosong bila tidak ada
  satu pun track ditemukan. Tidak membuat track palsu.
- Settings: tombol **Import playlist (M3U/CSV)** memakai SAF `OpenDocument`;
  status hasil ditampilkan di layar.
- `data/audio/EqualizerPresets.kt` — 10 profil (Flat, Bass boost, Vocal, Rock,
  Pop, Jazz, Classical, Electronic, Acoustic, Podcast) sebagai anchor
  frekuensi, diinterpolasi ke jumlah band perangkat dan dijepit ke rentang
  `Equalizer`; tidak mengasumsikan 5/10 band.
- `PlaybackBridge.applyPreset()` menerapkan preset ke sesi audio aktif dan
  menyalakan efek; perubahan slider manual menghapus label preset.
- Player: baris chip preset di sheet Equalizer, subtitle menampilkan preset
  aktif.

### Langkah 13 — Build & test 1.4.1 (SELESAI untuk host)

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **80 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK | 29.086.421 byte |
| SHA-256 | `c811d44493c2c95a3236fa7478acb13805dc6405e3de807d4707e9992c8b33ea` |
| Versi | 1.4.1, versionCode 6 |

Test baru: 5 test `PlaylistFileParser` (EXTINF, fallback nama file, CSV
berkutip, durasi ms, baris tanpa judul) + 6 test `EqualizerPresets`
(interpolasi, endpoint, clamp, lookup case-insensitive).

### Langkah 14 — AutoEQ profile import (SELESAI)

- `data/audio/AutoEqProfile.kt` — parser `ParametricEQ.txt` AutoEQ:
  `Preamp:`, filter `PK`/`LS`/`LSC`/`HS`/`HSC` dengan `Fc`, `Gain`, `Q`.
  Filter tipe lain ditandai `UNSUPPORTED` dan tidak diberi gain.
- Respons gabungan dihitung dengan biquad RBJ (peaking + low/high shelf)
  pada sample rate 48 kHz, lalu dievaluasi di pusat band perangkat. Preamp
  ikut ditambahkan ke tiap band karena `Equalizer` Android tidak punya
  kontrol preamp global.
- `PlaybackBridge.setAutoEqProfile()` menyimpan profil dan menerapkannya ke
  sesi audio baru; `PlaybackService` membaca profil dari DataStore dan hanya
  menerapkan ulang saat teks profil berubah.
- Settings: **Import AutoEQ profile (.txt)** + **Remove AutoEQ**; profil
  divalidasi (minimal satu filter didukung) sebelum disimpan.

### Langkah 15 — Build & test 1.4.2 (SELESAI untuk host)

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **86 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK | 29.102.805 byte |
| SHA-256 | `277462d228dc1826702d790d2a4d0263e1035806e14004463e2d3c0ddc3c6663` |
| Versi | 1.4.2, versionCode 7 |

Test baru: 6 test `AutoEqProfile` (parsing preamp/filter, boost di tengah
peaking, preamp di semua band, low shelf, validasi file sampah, angka rusak).

### Langkah 16 — Android Auto / Assistant media library (SELESAI)

- `PlaybackService` sekarang turun dari `MediaLibraryService` dan memakai
  `MediaLibrarySession`; UI ponsel tetap memakai `MediaController` yang sama.
- Pohon browse: **Songs**, **Favorites**, **Playlists**, **Artists**,
  **Albums**, **Recently played**. Playlist/artist/album membuka daftar track.
- `onAddMediaItems` memperluas folder/playlist menjadi track, sehingga
  memilih playlist dari mobil memutar antrean penuh.
- `PlaybackMediaItems.kt` menjadi mapper `Track → MediaItem` bersama untuk
  ponsel dan mobil; extras provider dan URI `zenora-yt://` tetap konsisten.
- `AndroidManifest.xml`: aksi `androidx.media3.session.MediaLibraryService`
  + metadata `com.google.android.gms.car.application`; resource
  `res/xml/automotive_app_desc.xml` mendeklarasikan `media`.
- Track non-playable (metadata Spotify tanpa stream) difilter dari pohon.

### Langkah 17 — Build & test 1.4.3 (SELESAI untuk host)

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **86 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK | 29.103.254 byte |
| SHA-256 | `2f90d744ea680fb2c82e4e74ec14b32f9b282000ee007f52beccd0c8bb8ab0ce` |
| Versi | 1.4.3, versionCode 8 |

### Langkah 18 — Playback online langsung 1.5.0 (SELESAI untuk host)

Akar masalah yang tercatat di 1.4.3 sampai sesi ini:

1. `NewPipeExtractor v0.25.2` mengembalikan **0 audio stream** untuk semua video
   yang diuji (`kJQP7kiw5Fk`, `dQw4w9WgXcQ`, `0UYNFJr9xgo`). Fungsinya hanya
   sebagai fallback, jadi tidak pernah terlihat di UI.
2. URL dari InnerTube mentah (`player` + klien IOS/ANDROID) **hanya melayani
   ~1,1 MB pertama**: `Range: bytes=0-1048575` → 206, semua range setelahnya →
   403. Itulah sebabnya playback berhenti sekitar satu menit.
3. URL tanpa `n` yang valid memang dibatasi googlevideo. Berbagai trik
   (append `range`/`rn`/`rbum`, IPv4 vs IPv6, HTTP/1.1 vs HTTP/2,
   `HttpURLConnection` vs `HttpClient`) diuji dan **tidak** memperbaiki batas
   itu. Jadi masalahnya bukan header atau stack HTTP.
4. Kelas `ChunkedDataSource` BitChord menjelaskan sisa gejalanya: request
   terbuka dilayani ~36 kB/s, sedangkan range 1 MB dilayani ~1,8 MB/s.

Perbaikan yang dipakai:

| Perubahan | Alasan |
| --- | --- |
| `NewPipeExtractor` `v0.25.2` → `v0.27.1` | Versi ini mengerjakan cipher/throttling YouTube dan mengembalikan URL yang melayani **seluruh track** (4,6 MB tanpa putus). Diverifikasi di host. |
| Resolver: NewPipe **utama**, InnerTube **fallback** | NewPipe lambat (1–2,5 s hangat) tetapi benar; InnerTube ~300 ms tetapi hanya 1 MB pertama. Kecepatan tidak boleh mengorbankan lagu yang bisa diputar penuh. |
| `playback/ChunkedDataSource.kt` (adaptasi BitChord) | Media3 membuka sumber progresif secara terbuka; tanpa range terbatas kecepatannya jatuh ke ~36 kB/s dan stall. Dengan range 1 MB: 3,3 MB dalam 1,8 s. |
| `YouTubeDataSourceFactory` membungkus `ChunkedDataSource` | Resolve placeholder `zenora-yt://` lalu fetch per range dengan header klien yang mencetak URL. |
| `YouTubeStreamResolver.prefetch()` + panggilan dari `PlayerViewModel` | Resolve track berikutnya saat lagu berjalan, supaya tombol next tidak menunggu 1–2 s. |
| Klien `VISIONOS` ditambahkan | URL NewPipe dicetak sebagai visionOS; UA diambil langsung dari `YoutubeParsingHelper` agar tidak melenceng. |
| Redirect eksternal dihapus dari Home/Discover/Search/Player | Katalog memutar di dalam ZENORA; item tanpa stream menampilkan status "unavailable". |

Bukti pengukuran di host (JVM, `NewPipeExtractor v0.27.1`):

```
kJQP7kiw5Fk  audioStreams=5  itag=251 160kbps  c=VISIONOS
  range 0-1048575      206  (1 MB)
  range 1048576-...    206  (1 MB)     -> seluruh 4,6 MB selesai
0UYNFJr9xgo  open-ended 3.310.889 byte dalam 90,9 s  (~36 kB/s)
             8 x range 1 MB 3.310.889 byte dalam 1,8 s  (~1,8 MB/s)
```

Status: kode terkompilasi dan lolos unit test. Validasi audio nyata di device
belum dijalankan pada sesi ini karena instruksi owner: jangan membuka aplikasi
otomatis di ponsel. APK 1.5.0 dipasang tanpa diluncurkan.

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:compileDebugKotlin` | **BUILD SUCCESSFUL** |
| `sh gradlew :app:testDebugUnitTest` | **86 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** (7m53s) |
| APK | 29.136.457 byte |
| SHA-256 | `181a3f9c5ca562c7d395d95cde5ec1cbeeef2b6b8cd2f289e25619051df1cb78` |
| Versi | 1.5.0, versionCode 9 |
| Pemasangan | `pm install -r` → `Success` (tidak diluncurkan) |
| Salinan | `/storage/emulated/0/Download/ZENORA-1.5.0-debug.apk` |



```
domain/provider/*                      8 file (baru)
data/lyrics/LyricsModels.kt            model kata + dokumen
data/lyrics/LyricsRepository.kt        cache + registry
data/lyrics/format/EnhancedLrcParser.kt
data/lyrics/format/TtmlParser.kt
data/provider/SimpMusicLyricsProvider.kt
data/provider/BetterLyricsProvider.kt
data/provider/BiniLyricsProvider.kt
data/provider/LrcRedLyricsProvider.kt
data/provider/LyricsPlusProvider.kt
data/provider/UnisonLyricsProvider.kt
data/provider/KuGouLyricsProvider.kt
data/provider/MegalobizLyricsProvider.kt
data/provider/LyricsProviderRegistry.kt
data/lyrics/romanization/Romanizer.kt
data/lyrics/romanization/RomanizationRepository.kt
data/backup/BackupModels.kt
data/backup/BackupRepository.kt
data/playlistimport/PlaylistFileParser.kt
data/playlistimport/PlaylistImportRepository.kt
data/audio/EqualizerPresets.kt
data/audio/AutoEqProfile.kt
playback/PlaybackMediaItems.kt          mapper MediaItem bersama
playback/PlaybackService.kt            MediaLibraryService + Android Auto tree
app/src/main/res/xml/automotive_app_desc.xml
data/local/dao/ProviderDaos.kt            updateRomanization
data/local/dao/Daos.kt                    query/insert untuk backup + lookup playlist
ui/screens/settings/SettingsScreen.kt    Export/Restore backup + Import playlist
ui/screens/settings/SettingsViewModel.kt export/restore/import + status
data/remote/ytmusic/YouTubeStreamResolver.kt
playback/YouTubeDataSourceFactory.kt
playback/PlaybackConnection.kt         provider MediaItem + persistence
playback/PlaybackService.kt            media source factory
data/local/entity/*                    kolom provider + cache v2 + playback
data/local/dao/*                       PlaybackStateDao + clearTracks
data/local/ZenoraDatabase.kt           v3 + MIGRATION_2_3
data/repository/SpotifyRepository.kt   sync idempotent + pagination
data/repository/YtMusicRepository.kt   sync idempotent + provider
ui/screens/player/LyricsSheet.kt       word highlight
ui/ZenoraRoot.kt                       dock glass translusen
```

### Langkah 19 — Umpan balik buffering & error 1.5.1 (SELESAI untuk host)

Sebelum 1.5.1 resolve stream pertama butuh 1–2,5 detik tanpa indikator apa pun,
dan kegagalan hanya terlihat sebagai teks di layar Player (tidak di mini player).

| Perubahan | Alasan |
| --- | --- |
| `PlayerUiState.buffering` + `onPlaybackStateChanged` | Mini player dan tombol play besar menampilkan spinner selama `STATE_BUFFERING`, jadi jeda resolve tidak terlihat seperti aplikasi hang. |
| `onPlayerError` menulis pesan singkat + log `ZenoraPlayback` | Kegagalan 403/decode tampil sebagai pesan, bukan diam. Pesan dibatasi 120 karakter. |
| `postMessage()` di `PlaybackConnection` | Pesan berbatas waktu (4 dtk; error 8 dtk) dan dibersihkan otomatis, tidak tertinggal di UI. |
| Subjudul `MiniPlayer` | Menampilkan "Loading stream…" saat buffering dan pesan error (warna error) tanpa membuka layar Player. |
| Tombol play `PlayerScreen` | Menjadi `CircularProgressIndicator` saat buffering dan belum playing. |

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **86 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** (8m32s) |
| APK | 29.152.841 byte |
| SHA-256 | `e276dda68e7e14e70c50099f844941386abb63ba7ad917aec1cc0b3bad2b6afb` |
| Versi | 1.5.1, versionCode 10 |
| Pemasangan | `pm install -r` → `Success` (tidak diluncurkan) |
| Salinan | `/storage/emulated/0/Download/ZENORA-1.5.1-debug.apk` |

### Langkah 20 — Audit P1–P4 + perbaikan bug 1.5.2 (SELESAI untuk host)

Audit menyeluruh terhadap checklist P1–P4 menemukan bug nyata (bukan hanya
catatan), lalu diperbaiki:

| Bug | Akar masalah | Perbaikan |
| --- | --- | --- |
| Favorit/history lagu YouTube tidak muncul | `favorites`/`history` join ke `tracks`, tetapi track hasil katalog/stream tidak pernah punya baris `tracks` | `MusicRepository.ensureTrackRow()` menulis baris ringkas sebelum `toggleFavorite`; `recordPlay(Track)` meng-upsert track yang diputar |
| Posisi queue salah setelah restart | `queueIndex` disimpan untuk queue lama, lalu dipakai apa adanya setelah baris tak-playable difilter | `playback/PlaybackQueue.remapRestoredIndex()` memetakan index ke baris yang tersisa |
| Tap track yang tidak tersedia diam-diam memutar lagu lain | `startIndex` di-coerce ke item playable berikutnya | Track terpilih yang tidak playable ditolak dengan pesan, bukan lompat lagu |
| Shuffle/repeat hilang saat restart | Persist hanya jalan bila posisi berubah | `persistThrottled(force = true)` pada perubahan shuffle/repeat |
| Urutan search history acak | Disimpan sebagai `Set` | `data/prefs/SearchHistory` (string berurutan) + migrasi dari key set lama |
| Restore backup bisa setengah jalan | Penulisan lintas DAO tanpa transaksi; baris yatim memicu FK error | `BackupRepository` memakai `database.withTransaction`, menyaring favorit/history/membership tanpa track, dedupe history, dedupe kunci playlist |
| AutoEQ hilang setelah restore | Profil tidak masuk `SettingsBackup` | Nama + teks profil AutoEQ diekspor/diimpor (bukan token) |
| Status terjemahan tidak mengikuti setting tersimpan | State awal di UI menebak | `SettingsViewModel` membaca setting persisten |
| Guard trending bisa dobel | Flag in-flight tidak atomik | `HomeViewModel.trendingInFlight` |

Perbaikan kecil lain: tab **Imported** di Library memutar track terpilih
(bukan hanya membuka player), teks empty-state diperjelas, pesan error mini
player dibatasi dua baris.

Validasi migrasi Room (tanpa device):

- `tools/validate_room_migrations.py` membangun schema v1 dari JSON ekspor,
  menyisipkan baris contoh, menjalankan SQL `MIGRATION_1_2` dan `MIGRATION_2_3`
  persis seperti di `ZenoraDatabase.kt`, lalu membandingkan tabel/kolom/index/FK
  dengan schema v3 dan memeriksa data tetap utuh.
- Hasil: **PASS** — v1→v2→v3 sama dengan schema v3, track/favorit/history/
  membership/offset lirik terjaga, kolom baru berdefault aman.
- Langkah ini ditambahkan ke `.github/workflows/deploy.yml` sehingga entity
  tanpa migrasi menggagalkan CI.

Pemeriksaan database nyata di perangkat setelah pasang 1.5.2: `tracks=86`,
`history=50`, `lyrics_cache=20`, `playback_state=1`, `user_version=3` — data
1.5.1 tidak hilang.

Validasi device lewat MediaSession (perangkat terkunci, jadi tanpa UI penuh):

- MediaSession `com.zenora.music` aktif dengan metadata dan actions lengkap
  (play/pause/next/prev/seek) — kontrol notifikasi/lock-screen terdaftar.
- `KEYCODE_MEDIA_PLAY` → PLAYING; `KEYCODE_MEDIA_PAUSE` → PAUSED; posisi maju.
- `KEYCODE_MEDIA_NEXT` → item 5→6, metadata "Starboy — The Weeknd".
- Setelah pemutaran: `history` 50→53, `tracks` 86→87; "Starboy" tersimpan
  sebagai `youtube:3_g2un5M350` (YOUTUBE) dan join history menampilkan
  judul/artis — bukti `ensureTrackRow`/`recordPlay(Track)` bekerja.

Belum diuji: tekan tombol favorit langsung, lirik, equalizer, sleep timer,
headset/Bluetooth.

| Perintah | Hasil |
| --- | --- |
| `python3 tools/validate_room_migrations.py` | **PASS** |
| `sh gradlew :app:testDebugUnitTest` | **99 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK | 29.152.841 byte |
| SHA-256 | `0438fbef37cb9990bcc009b6b8136026032992bff52ba9ce4fe01183f24a794a` |
| Versi | 1.5.2, versionCode 11 |
| Pemasangan | `pm install -r` → `Success` |

Test baru: `PlaybackQueueTest` (remap index, fallback ke item sebelumnya,
queue kosong), `SearchHistoryTest` (dedupe, urutan terbaru dulu, batas 8,
decode legacy), dan round-trip backup yang menyertakan profil AutoEQ.

### Langkah 21 — Polish UI 1.5.3 (SELESAI untuk host)

Perbaikan visual dan aksesibilitas tanpa mengubah arsitektur:

| Area | Perbaikan |
| --- | --- |
| Token teks | `TextTertiary` tidak lagi memakai `outline` (warna garis rambut) melainkan `onSurfaceVariant` 95%, sehingga caption/durasi lolos kontras ±4.5:1 di dua tema |
| System bars | Ikon status bar & navigation bar mengikuti tema terang/gelap (`WindowCompat`) |
| Liquid Glass | Panel kaca memakai highlight tepi atas + shadow lembut, bukan hanya isi transparan datar; elevasi diturunkan agar tidak terlihat seperti kartu melayang |
| Now Playing island | Lebar pill 316→356 dp (expanded), tombol island 48 dp, konten tab diberi jarak 76 dp agar tidak tertutup pill |
| Touch target | Aksi cepat player 56 dp, ikon favorit/menu 48 dp, filter/preset 48 dp, tombol utama 48 dp |
| Light theme | Rail slider, chip preset, dan badge sumber memakai warna scheme; badge Spotify/YouTube memakai varian lebih gelap di tema terang |
| Ikon | Ikon "buka eksternal" di Home/track diganti play/info agar sesuai perilaku playback internal |
| Spacing | Padding bawah berlebih (130–140 dp) pada Home/Discover/Library/Search/Profile dikurangi ke 28 dp karena bottom bar sudah dihitung Scaffold |

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:compileDebugKotlin` | **BUILD SUCCESSFUL** |
| `sh gradlew :app:testDebugUnitTest` | **99 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK | 29.236.567 byte |
| SHA-256 | `8b1f75d705c3aaea1ca40640af473809e48aaf93bdd421a79ee59b405f4ae9b0` |
| Versi | 1.5.3, versionCode 12 |

Catatan: verifikasi visual di perangkat **tidak** dijalankan karena pemilik
membatasi kontrol perangkat. Perubahan UI diverifikasi lewat kompilasi,
unit test, dan pembacaan layout; pemeriksaan tangkapan layar light/dark harus
dilakukan manual.

---

### Langkah 22 — Rilis 2.0.0: Liquid Glass premium + fitur Metrolist/BitChord (SELESAI untuk host)

Fitur yang diambil dari Metrolist/BitChord, diseleksi agar tidak bergantung
pada kredensial owner atau perangkat fisik:

| Fitur | Implementasi |
| --- | --- |
| Liquid Glass premium | `LiquidBackdrop`: aurora 3 radial yang bergerak (22 dtk), tint artwork + Ken Burns, scrim berlapis, hairline tepi atas; dock mengapung dengan skala ikon terpilih; `GlassIconButton` dengan tekan scale 0.90; `glassSurface` 3-stop + shadow |
| Aksen | Dua pilihan baru: Rose (`0xFFD9507E`) dan Emerald (`0xFF2FA37C`) |
| Canvas/artwork animasi | Ken Burns pada artwork backdrop (zoom 1.06–1.13, drift 26/18 px) tanpa blur pass |
| Library sort/filter | Pencarian judul/artis/album + urut Title/Artist/Album/Recent pada tab Songs |
| Crossfade | 0–12 dtk (Off/3/6/9/12); fade-out sisa waktu + fade-in posisi awal, satu ExoPlayer; `SmoothFadeController` + `FadeAudio` (murni, diuji); sleep-timer memegang prioritas volume |
| Kualitas per jaringan | `StreamQualityPolicy` membaca `ConnectivityManager`; Wi-Fi & seluler terpisah; `AudioQualityCeiling.select` memilih rendition ≤ ceiling |
| Content filter | `YtContentFilter` untuk explicit/AI/family; hanya katalog publik |
| ListenBrainz | `ListenBrainzClient` + `ListenBrainzPayload`; token tervalidasi disimpan di EncryptedSharedPreferences; now playing + scrobble 50%/4 mnt |
| Stats for nerds | `PlaybackTechStats` dari `currentTracks`; dialog player: format, codec, bitrate, sample rate, kanal, buffered |
| Queue & sleep 2.0.0 WIP | play/remove/move/clear queue; fade 8 dtk + end-of-track; Home/Moods YT Music; favorit di Home; recently played |

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:compileDebugKotlin` | **BUILD SUCCESSFUL** |
| `sh gradlew :app:testDebugUnitTest` | **118 test, 0 failure, 0 error** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK | 29.372.073 byte |
| SHA-256 | `f59cd15a13e97aadddc97110a78ee959aea159aac5177eb917610112a6489997` |
| Versi | 2.0.0, versionCode 13 |

Catatan: crossfade 2.0.0 adalah fade pada satu engine Media3, bukan overlap dua
decoder seperti BitChord. Keputusan ini menjaga queue, notifikasi, audio focus,
dan Android Auto tetap satu sumber kebenaran; overlap sesungguhnya butuh
refactor dua ExoPlayer dan belum bisa diverifikasi tanpa perangkat.

### Langkah 23 — Rilis 2.1.0: impor universal + personalisasi visual (SELESAI untuk host)

- `PlaylistFileParser`: JSON (Metrolist/RiMusic/InnerTune/Spotify), M3U/M3U8,
  CSV/TSV, teks biasa, URL YouTube; pencocokan providerId → externalUrl → lokasi
  → judul/artis.
- Warna backdrop dari artwork (`rememberArtworkAccent`) dan `LiquidBackdrop`
  tiga warna.
- Pilihan font antarmuka (Modern/Serif/Mono/Expressive) dan gaya cover player
  Glass/Vinyl/Minimal.
- Preset sleep timer 5–90 menit; shelf Moods & genres YouTube Music.
- 124 test hijau, APK 29.356.225 byte, SHA-256 `8a728fdb…88b5`.

### Langkah 24 — Rilis 2.2.1: widget, aksi track, Replay (SELESAI untuk host)

| Fitur | Implementasi |
| --- | --- |
| Widget layar utama | `MusicWidgetProvider` + `widget_music.xml`; snapshot dari `PlaybackService`, artwork via Coil, tombol memakai `ACTION_MEDIA_BUTTON` ke service yang sama |
| Pause saat mute | `PauseOnMuteGate` (policy murni) + `ContentObserver` pada `Settings.System.CONTENT_URI`; sakelar Settings |
| Skip saat error | `PlaybackService.onPlayerError` maju otomatis bila diaktifkan |
| Aksi track bersama | `TrackActions.kt` + `LocalTrackActions`: play next, antrean, radio, favorit, playlist, album/artis, bagikan |
| Playlist | Urut ulang track (`moveTrack`), simpan antrean sebagai playlist |
| Shelf Home | Quick picks + forgotten favourites |
| Import URL | `YouTubePlaylistLinks` untuk playlist YouTube/YouTube Music |
| Preferensi | reduce motion/transparency, crop artwork, keep screen on |
| Replay | `ReplayPeriods` + `ReplayAggregator` (murni, diuji): bulan/tahun/all-time, menit, plays, top artist/track/album/genre, share teks; layar dari Profile |

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **148 test, 0 failure** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK 2.2.1 | 29.390.888 byte |
| SHA-256 2.2.1 | `283ca43337b754f178b5675d5b95beb2438813c835bd1b5b6de037c2f35d64d4` |
| Versi | 2.2.1, versionCode 16 |

Replay menambah test murni untuk batas bulan/tahun per zona waktu, agregasi
top chart, tie-break alfabetis, limit, nilai kosong, dan teks share. Verifikasi
visual/perangkat tetap belum dilakukan.

### Langkah 25 — Rilis 2.2.2: Play history (SELESAI untuk host)

| Fitur | Implementasi |
| --- | --- |
| Riwayat lengkap | `HistoryDao.observeHistory(500)` join `history` + `tracks`; `HistoryTrackRow` (`@Embedded`) → `HistoryEntry` |
| Waktu | `HistoryTime` murni: Today/Yesterday per zona waktu, tanggal tanpa tahun untuk tahun berjalan, dengan tahun untuk tahun lain |
| Layar | `HistoryViewModel` + `HistoryScreen`: tap memutar dengan sisa riwayat sebagai antrean, aksi track, hapus riwayat |
| Navigasi | Kartu "Play history" di Profile; route `history` di tab nav |

| Perintah | Hasil |
| --- | --- |
| `sh gradlew :app:testDebugUnitTest` | **153 test, 0 failure** |
| `sh gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** |
| APK 2.2.2 | 29.407.268 byte |
| SHA-256 2.2.2 | `0718bd663b5f426f6b18a109f317169b398506cac974240e0a167cd5c7e37170` |
| Versi | 2.2.2, versionCode 17 |

Lima test baru untuk `HistoryTime` (hari ini, kemarin, tahun berjalan, tahun
lalu, batas zona waktu). Verifikasi visual/perangkat belum dilakukan.

---

## 6. Repository, lisensi, dan dashboard

- Repo Git kanonik: `~/zenora-repo` (internal storage), karena Git tidak bisa
  membuka `/storage/emulated/0` di Termux. Sinkronisasi via `sync-repo.sh`.
- Remote: `https://github.com/sh4d3xv/zenora`.
- Lisensi: `LICENSE` GPL-3.0 + `NOTICE.md`.
- Dashboard: `docs/index.html`, `styles.css`, `app.js`, `data/status.json`.
- CI/CD: `.github/workflows/deploy.yml` — unit test, assembleDebug, update
  `status.json`, upload APK, deploy GitHub Pages.
- Workflow run pertama gagal karena `android-actions/setup-android@v3` memanggil
  paket `tools` yang sudah tidak ada; diganti dengan `sdkmanager` bawaan runner.
- Run terakhir hijau: test, assembleDebug, upload artefak APK, dan deploy Pages.

---

## 7. Sisa pekerjaan / belum teruji

1. **Runtime playback YouTube di device** sudah lolos untuk 1.5.1: audio
   online >1 menit, seek, pause/resume, next, queue, error mode pesawat dan
   pemulihan, serta playback lokal (lihat `ZENORA_LAPORAN_UJI_1.5.1.txt`).
   Untuk 1.5.2, MediaSession device memvalidasi play/pause/next dan pencatatan
   history lagu YouTube; pengujian UI penuh belum dijalankan karena kunci layar.
   Polish UI 1.5.3 belum diverifikasi lewat tangkapan layar di perangkat.
2. **Migrasi Room 2→3** kini divalidasi oleh `tools/validate_room_migrations.py`
   (v1→v2→v3 cocok dengan schema v3, data terjaga) dan database nyata di
   perangkat tetap `user_version=3` dengan 86 track setelah pasang 1.5.2.
3. **Notifikasi/lock-screen** tervalidasi lewat MediaSession (actions lengkap,
   play/pause/next bekerja). **Bluetooth/headset** belum diuji; restore queue
   diuji unit (`PlaybackQueueTest`).
4. **Spotify OAuth/import** butuh Client ID owner dan akun; tidak tersedia.
5. **Provider lyrics jaringan** belum diuji live; parser dan matching sudah
   diuji unit. Beberapa host (LyricsPlus, KuGou, Megalobiz) bisa berubah
   sewaktu-waktu.
6. **Backup/restore** belum diuji pada file SAF nyata di device; round-trip
   model dan summary sudah diuji unit.
7. **Romanization** memakai ICU; kualitas pinyin/romaji bergantung pada data
   ICU perangkat. Belum diuji pada teks CJK nyata di device.
8. **Import playlist M3U/CSV** sudah diuji parser-nya; dialog SAF dan
   pencocokan ke library nyata belum dijalankan di device.
9. **Preset equalizer** sudah diuji interpolasi/clamp; penerapan ke
   `android.media.audiofx.Equalizer` nyata belum diuji di device.
10. **AutoEQ import** sudah diuji parser dan respons biquad; dialog SAF dan
    penerapan profil pada sesi audio nyata belum diuji di device. Profil
    dengan filter di luar PK/LS/HS diabaikan.
11. **Android Auto / Assistant** tree sudah dikompilasi dan memakai
    `MediaLibraryService`, tetapi belum diuji dengan head unit, emulator
    Automotive, atau Google Assistant. Koneksi ponsel tetap belum diuji
    runtime.
12. `gradle.properties` tidak lagi berisi path aapt2 Termux; path itu ada di
    `~/.gradle/gradle.properties` untuk host ini.

### Kandidat lanjutan (belum dikerjakan / ditunda)

- Crossfade overlap dua decoder (BitChord `CrossfadeController`) — ditunda:
  butuh refactor dua ExoPlayer + handoff MediaSession; belum bisa diverifikasi
  tanpa perangkat. 2.0.0 memakai fade satu player yang aman.
- Download/offline cache (BitChord `download`, Metrolist `storage`) — ditunda:
  memerlukan keputusan produk/legal untuk menyimpan stream pihak ketiga dan
  belum bisa diuji tanpa device.
- Shazam-style recognition (Metrolist `recognition`) — ditunda: butuh layanan
  fingerprint/AcoustID dan API key yang tidak tersedia.
- Listen together / device connect / cast (Metrolist `listentogether`,
  `deviceconnect`, `cast`) — ditunda: butuh backend sinkronisasi atau Cast SDK
  + receiver app id; tidak ada kredensial/device untuk verifikasi.
- Discord RPC (Metrolist) — ditunda: butuh aplikasi Discord terpasang dan app id.
- Video playback & podcast (Metrolist) — ditunda: di luar fokus audio ZENORA.
- Alarm — di luar lingkup batch ini.

---

## 8. Aturan yang dijaga

- Package `com.zenora.music`, nama ZENORA, UI Liquid Glass.
- Tanpa destructive migration; data lokal/favorit/history/playlist aman.
- Satu playback engine (Media3).
- Tidak menyalin secret/API key/signing key; tidak menghapus backup.
- Tidak mengklaim sukses runtime yang belum diuji.
