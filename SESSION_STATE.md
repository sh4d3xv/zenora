# ZENORA — SESSION STATE

Updated: 2026-12-11
Current version: **2.7.0** (versionCode 22).

> Dokumen ini adalah ringkasan sesi. Sumber kebenaran rinci ada di
> `ZENORA_INTEGRATION_PROGRESS.md`. Bagian di bawah yang menyebut 1.2.0 adalah
> riwayat dan tidak lagi menggambarkan kondisi source.

## 2.7.0 — unduhan satu track (B2)

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 197 tests host, 0 failures; 203 expected in CI (197 + 6 DAO) |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| Room migrations | `tools/validate_room_migrations.py` v1→v4 → PASS (schema tidak berubah dari 2.6.0) |
| APK | 29,669,091 bytes |
| SHA-256 | `9ec34325e0fa721d2c949589e9a59259865ec3f93790916acdb9b7f995cb800c` |
| Badging | versionCode 22, versionName 2.7.0, minSdk 26, targetSdk 35 |

- **Queue**: `DownloadManager` menjalankan satu unduhan sekaligus di
  `@ApplicationScope`, state di Room (`QUEUED → RUNNING → DONE|FAILED`, plus
  `CANCELLED`). Enqueue ganda diabaikan; track yang sudah DONE dan filenya ada
  tidak diunduh lagi. Saat start, baris RUNNING milik proses mati dikembalikan
  ke QUEUED dan semua `.part` dihapus.
- **File**: `TrackDownloader` menulis `<base>.<ext>.part`, memeriksa panjang
  transfer terhadap Content-Length, lalu rename atomik ke nama final. Gagal,
  truncated, atau cancel menghapus part; DONE hanya ditulis setelah rename.
- **Foreground**: `DownloadService` (`dataSync`) menampilkan progres di
  notifikasi; manajer tetap pemilik pekerjaan. Start dari background bisa
  ditolak Android 12+, unduhan tetap jalan in-process.
- **UI**: baris Download di track action sheet menampilkan persen live,
  tap untuk cancel saat berjalan, dan Remove download saat DONE.
- **Belum**: layar Downloads, batch album/playlist, auto-download, dan playback
  offline (B3). Tidak ada verifikasi notifikasi/cancel di perangkat.

## 2.6.0 — fondasi offline B1: tabel `downloads` + Room 3→4

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 176 tests host, 0 failures; **CI: 181 tests, 0 failures** including 5 DAO |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| Room migrations | `tools/validate_room_migrations.py` v1→v2→v3→v4 → PASS |
| CI run | `48590947096` — success (migrations, 181 tests, APK, dashboard); Pages deploy re-enabled after the repo returned to public (ADR-002) |
| CI run (public repo) | `48716425001` — success; both jobs green, **Deploy dashboard** published `docs/` at https://sh4d3xv.github.io/zenora/ |
| APK | 29,490,053 bytes |
| SHA-256 | `8f1c27e20b4ce44ddfcfbe301a4206e51a72a82399143672673098412b9b01ef` |
| Badging | versionCode 21, versionName 2.6.0, minSdk 26, targetSdk 35 |

- **Skema**: tabel `downloads` (`trackId` PK, `state`, `path`, `bytes`,
  `totalBytes`, `quality`, `error`, `updatedAt`), FK ke `tracks` dengan
  `ON DELETE CASCADE`, indeks `state` dan `updatedAt`. Track tetap satu baris;
  file offline hanya atribut tambahan.
- **Status**: `DownloadState` (QUEUED/RUNNING/DONE/FAILED/CANCELLED) dan
  `DownloadTransitions` murni, diuji tanpa Android.
- **DAO**: `DownloadDao` menyediakan observasi semua/aktif, progress, selesai,
  gagal, requeue, hapus, daftar track selesai, total byte, dan count.
- **Migrasi aditif 3→4**: tidak ada tabel lain yang diubah; schema `4.json`
  diekspor dan divalidasi. Data lokal, favorit, history, playlist, lirik, dan
  playback state tidak tersentuh.
- **Verifier Room di Termux**: `tools/termux-sqlitejdbc/build.sh` membangun
  JNI sqlite-jdbc bionic; `~/.gradle/init.d/termux-sqlite-jdbc.gradle`
  memakainya sehingga verifier query Room kembali aktif saat compile.
- **Batas host**: Robolectric 4.14 tidak punya native runtime Linux/aarch64,
  jadi `DownloadDaoTest` dieksklusi lokal dan dijalankan di CI ubuntu x86_64.
  CI run `48590947096`: 181 tes, 0 gagal (termasuk 5 DAO).
- Repo dikembalikan publik dan GitHub Pages dibuat ulang
  (`build_type=workflow`), jadi job deploy kembali menerbitkan `docs/`
  (ADR-002).
- Slice berikutnya **B2**: service unduhan satu track (state machine, file
  atomik, progress di UI).

## 2.5.0 — akun YouTube Music satu-tap

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 171 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| APK | 29,473,669 bytes |
| SHA-256 | `b798853861c3057e16b63999496234f987f4f07035d47fa5909790ce79875e99` |
| Badging | versionCode 20, versionName 2.5.0, minSdk 26, targetSdk 35 |

- **YouTube Music sign-in**: WebView Google login → cookie divalidasi ke
  `account/account_menu` → disimpan terenkripsi → request InnerTube memakai
  `SAPISIDHASH`. Tanpa API key. Cache per akun. Sign out menghapus cookie.
- **Spotify**: tetap PKCE dengan Client ID publik dari `/config`.
- **Repo**: sempat privat (ADR-001), dikembalikan publik pada 2026-12-11
  (ADR-002). Lisensi tetap GPL-3.0; GitHub Pages aktif lagi.
- Rencana parity Auralys ada di `ZENORA-source/tasks/plan.md`; slice berikutnya
  B1: tabel `downloads` + migrasi Room 3→4.

Belum teruji: login Google di perangkat, playback dengan sesi akun.

## 2.4.0 — auth/API di backend, gapless, auto-skip terbatas

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 163 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| APK | 29,440,901 bytes |
| SHA-256 | `e9f1bcf77da02d048405857df9515e0db2cece9e44a07304ae2dc50b5ad6563d` |
| Badging | versionCode 19, versionName 2.4.0, minSdk 26, targetSdk 35 |

Perubahan utama:

- **Backend baru**: `POST /lastfm` (auth, session, now-playing, scrobble,
  love/unlove; shared secret tetap di server), `POST /translate` (DeepL atau
  endpoint OpenAI-compatible, cache 30 hari), dan `/config` yang melaporkan
  kapabilitas server.
- **MD5** untuk `api_sig` ditulis sendiri (`_shared/md5.ts`) dan diuji dengan
  vektor RFC 1321; tidak menambah dependency npm.
- **Klien**: `ZenoraBackendClient`, `BackendCapabilities` di
  `IntegrationConfig`, Last.fm dua jalur (key build atau proxy), terjemahan
  lirik lewat server bila tidak ada key pengguna, Settings menampilkan layanan
  server yang aktif.
- **Playback**: `crossfadeGapless` melewati fade pada sambungan album bernomor
  urut; `FailureSkipPolicy` membatasi auto-skip 3 kegagalan beruntun dan
  mengulang anggaran setelah 30 detik pemutaran sehat.
- **Dokumentasi**: `backend/API-KEYS.md` (kunci mana, gratis atau bayar, cara
  ambil) dan `PORTING.md` (matriks parity Metrolist/BitChord/Auralys).

Catatan: backend belum di-deploy dan belum diuji dengan kunci hidup; MD5 dan
aturan gapless sudah diuji unit. Tampilan dan playback tetap belum diverifikasi
di perangkat.

## 2.3.0 — redesain UI editorial (tanpa identitas AI)

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 153 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| APK | 29,424,517 bytes |
| SHA-256 | `c7827922682368d86aa9a2b819d05ac67c70aec3085d5c6c52a964d7cfd90484` |
| Badging | versionCode 18, versionName 2.3.0, minSdk 26, targetSdk 35 |

Perubahan utama:

- **Token tema baru** (`ui/theme/Color.kt`, `Theme.kt`, `Type.kt`): grafit
  `#0A0B0D` / kertas `#F4F2EC`, aksen sinyal brass `#C89A5C` sebagai default
  (`AccentChoice.BRASS`), shape 4–22 dp, skala tipografi 26/18/15.5/13/10.5.
- **Komponen bersama** (`Common.kt`, `LiquidGlass.kt`, `TrackComponents.kt`):
  panel matte + hairline, tanpa shadow/gradien, artwork netral dengan border
  tipis, tombol solid.
- **Dock & mini player**: rail bawah penuh dengan tick brass; shelf now
  playing menempel di rail dengan garis progres 2 dp. Island now-playing
  menjadi opt-in (`dynamicIslandEnabled` default `false`) dan menggantikan
  shelf, bukan menumpuk.
- **Player**: judul rata kiri, cover adaptif terhadap tinggi layar, kontrol
  tanpa pill kaca, waveform menjadi meter aksen tunggal yang berhenti saat
  pause.
- **Home**: kartu "Continue listening" full-bleed, footer kredit dihapus,
  eyebrow kapital dihapus dari Home/Discover/Search/Library.
- **Layar lain**: track list di Library/Search/detail menjadi baris (bukan
  kartu per baris), Profile menampilkan baris recently played yang bisa
  diketuk untuk memutar, label statistik tidak lagi kapital.
- **Aset peluncuran**: `values`/`values-night` themes, warna XML grafit/kertas,
  ikon adaptif baru (Z bone + bar brass) dan monokrom, widget ground grafit.
- `AmbientBackground.kt` (aurora cyan/violet tak terpakai) dihapus.

Catatan: tampilan belum diverifikasi lewat tangkapan layar perangkat; kontrol
device dibatasi owner. Crossfade tetap fade-out/fade-in satu engine.

## 2.2.2 — widget, aksi track, Replay, riwayat

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 153 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| APK | 29,407,268 bytes |
| SHA-256 | `0718bd663b5f426f6b18a109f317169b398506cac974240e0a167cd5c7e37170` |
| Badging | versionCode 17, versionName 2.2.2, minSdk 26, targetSdk 35 |

Perubahan utama:

- **Widget layar utama** (`MusicWidgetProvider`): snapshot lagu aktif
  (judul, artis, artwork) disimpan `PlaybackService`, dimuat Coil, tombol
  play/pause/prev/next mengirim `ACTION_MEDIA_BUTTON` ke `PlaybackService`
  yang sama (tidak ada engine kedua).
- **Pause saat mikrofon dibisukan**: `PauseOnMuteGate` (policy murni) +
  `ContentObserver` pada `Settings.System.CONTENT_URI`; ada sakelar di
  Settings.
- **Lewati ke lagu berikut saat error**: `PlaybackService.onPlayerError`
  otomatis maju bila diaktifkan.
- **Shelf Home baru**: Quick picks dan Forgotten favorites (DAO + repository +
  UI).
- **Aksi track bersama** (`TrackActions.kt`): play next, tambah ke antrean,
  mulai radio, favorit, tambah ke playlist, buka album/artis, bagikan; dipakai
  Home, Library, Search, dan detail Album/Artist/Genre.
- **Simpan antrean sebagai playlist** dari sheet antrean player.
- **Urut ulang track playlist** (naik/turun) via DAO `trackIds` +
  `updatePosition`, `PlaylistRepository.moveTrack`.
- **Impor playlist YouTube/YouTube Music** dari URL di Search lewat
  `YouTubePlaylistLinks`.
- **Preferensi aksesibilitas/perilaku**: reduce motion, reduce transparency,
  crop artwork, keep screen on.
- **Listening Replay**: layar rekap dari riwayat lokal untuk bulan ini, tahun
  ini, atau sepanjang waktu — menit, plays, artis/track/album/genre teratas,
  dan bagikan sebagai teks.
- **Riwayat lengkap** (`HistoryScreen`): 500 play terakhir, label Today/
  Yesterday per zona waktu, tap untuk memutar dengan sisa riwayat sebagai
  antrean, aksi track, dan hapus riwayat.
- **Verifikasi**: 153 test hijau, `assembleDebug` sukses, APK debug 2.2.2.

## 2.1.0 — paritas impor + personalisasi visual

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 124 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| APK | 29,356,225 bytes |
| SHA-256 | `8a728fdbb27c3d9a6ecc2a09ef26f081452eb6da1be2aa216daaadb59f6188b5` |
| Badging | versionCode 14, versionName 2.1.0, minSdk 26, targetSdk 35 |

Perubahan utama:

- **Import playlist universal** (`PlaylistFileParser`): JSON (array polos atau
  objek `tracks`/`songs`/`items`/`data`, termasuk ekspor Metrolist, RiMusic,
  InnerTune/OuterTune, Spotify), M3U/M3U8, CSV/semicolon/TSV dengan atau tanpa
  header, dan teks biasa (`Artist - Title`, `Title by Artist`, URL YouTube,
  video id 11 karakter). Baris YouTube dicocokkan ke library lewat `providerId`
  atau `externalUrl`/`uri`, lalu lokasi, lalu judul/artis. Nomor daftar
  (`1.`, `2)`) dibersihkan tanpa merusak judul seperti `4:44`.
- **Warna dinamis dari artwork** (`rememberArtworkAccent`): palet 64 px
  diekstrak di background, dicampur aksen tema, dipakai `LiquidBackdrop` untuk
  aurora tiga warna di Home dan Player. Bisa dimatikan di Settings.
- **Pilihan font antarmuka**: Modern / Serif / Mono / Expressive, diterapkan ke
  seluruh skala tipografi Material 3 tanpa mengubah call site.
- **Gaya cover player**: Glass (default), Vinyl (piringan berputar saat playing,
  berhenti saat pause), Minimal. Dipilih di Settings → Appearance.
- **Sleep timer**: preset 5/10/15/30/45/60/90 menit + indikator sisa waktu di
  dialog, tetap memakai fade-out 8 detik dan opsi end-of-track.
- **Discover**: shelf Moods & genres dari YouTube Music, dimuat bersama charts
  dan home; kartu playlist/mix dibrowse ke antrean internal ZENORA.
- **Verifikasi**: 124 test hijau, `assembleDebug` sukses, APK debug 2.1.0.

## 2.0.0 — Liquid Glass premium + fitur Metrolist/BitChord

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 118 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| APK | 29,372,073 bytes |
| SHA-256 | `f59cd15a13e97aadddc97110a78ee959aea159aac5177eb917610112a6489997` |
| Badging | versionCode 13, versionName 2.0.0, minSdk 26, targetSdk 35 |

Perubahan utama:

- **Liquid Glass premium**: `LiquidBackdrop` dengan aurora tiga warna yang
  bergerak, tint artwork + Ken Burns (zoom/geser halus), hairline cahaya di tepi
  atas, dock kaca mengapung dengan skala ikon saat dipilih, tombol kaca dengan
  umpan-balik tekan (scale 0.90), `glassSurface` tiga-stop translusen + shadow.
- **Dua aksen baru**: Rose dan Emerald (enam aksen total).
- **Library**: pencarian langsung + urut Title/Artist/Album/Recent untuk tab
  Songs, dengan empty-state "No matches".
- **Crossfade 0–12 detik** (Off/3/6/9/12): fade-out di akhir track dan fade-in
  di awal track berikutnya pada satu engine Media3 (bukan overlap dua decoder),
  berhenti otomatis saat sleep-timer sedang memudarkan volume.
- **Batas kualitas per jaringan** (Saver/Balanced/High): Wi-Fi dan data seluler
  terpisah; resolver memilih rendition ≤ ceiling, fallback ke yang terkecil.
- **Content filter** katalog YouTube Music: sembunyikan explicit, sembunyikan
  AI-generated, mode family-friendly. Hanya menyaring katalog publik; library
  lokal dan playlist impor tidak pernah difilter.
- **ListenBrainz**: token pengguna divalidasi dan disimpan terenkripsi; now
  playing + scrobble mengikuti aturan 50%/4 menit yang sama dengan Last.fm.
- **Stats for nerds**: dialog di player menampilkan sumber/provider, format,
  codec, bitrate, sample rate, kanal, dan buffered dari `currentTracks`.
- **UI 2.0.0 WIP yang sudah ada**: queue editing (play/remove/move/clear),
  sleep timer fade 8 detik + end-of-track, endpoint Home/Moods YT Music,
  favorit di Home, recently played + clear history.

Verifikasi visual di perangkat belum dilakukan karena pemilik membatasi kontrol
perangkat; tangkapan layar light/dark perlu dicek manual.

## 1.5.3 — polish UI Liquid Glass

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 99 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| APK | 29,236,567 bytes |
| SHA-256 | `8b1f75d705c3aaea1ca40640af473809e48aaf93bdd421a79ee59b405f4ae9b0` |
| Badging | versionCode 12, versionName 1.5.3, minSdk 26, targetSdk 35 |

Perubahan utama:

- `TextTertiary` memakai `onSurfaceVariant` 95%, bukan `outline`; kontras
  caption/durasi membaik di dua tema.
- Ikon status/navigation bar mengikuti tema terang/gelap.
- `glassSurface` memakai shadow + highlight tepi atas; elevasi lebih tenang.
- Now Playing island lebih lebar (316/356 dp), tombol 48 dp, konten tab diberi
  jarak 76 dp agar tidak tertutup.
- Target sentuh: aksi player 56 dp, favorit/menu 48 dp, filter/preset 48 dp,
  tombol utama 48 dp.
- Light theme: rail slider, chip preset, dan badge sumber memakai warna scheme
  (badge memakai varian lebih gelap).
- Ikon "buka eksternal" diganti play/info; padding bawah tab 130–140→28 dp.
- Tidak ada perubahan Room, dependensi, izin, atau data pengguna.

Verifikasi visual di perangkat belum dilakukan karena pemilik membatasi kontrol
perangkat; tangkapan layar light/dark perlu dicek manual.

## 1.5.2 — audit P1–P4 dan perbaikan bug

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 99 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| Room migrations | `tools/validate_room_migrations.py` → PASS |
| APK | 29,152,841 bytes |
| SHA-256 | `0438fbef37cb9990bcc009b6b8136026032992bff52ba9ce4fe01183f24a794a` |
| Installed | `pm install -r` → Success |
| CI | run 47395157224 → success (migration + test + build + Pages) |

Perbaikan utama 1.5.2:

- Favorit/history lagu YouTube kini menulis baris `tracks` lebih dulu
  (`MusicRepository.ensureTrackRow`), jadi join tidak kosong.
- Restore queue memetakan ulang index setelah baris tak-playable difilter
  (`PlaybackQueue.remapRestoredIndex`); tap track metadata-only ditolak dengan
  pesan, bukan lompat lagu.
- Shuffle/repeat langsung dipersist.
- Search history berurutan (`SearchHistory`) dengan migrasi dari key set lama.
- Restore backup atomik (`withTransaction`), menyaring baris yatim, dedupe
  history/playlist, dan menyertakan profil AutoEQ.
- Validasi migrasi Room masuk CI.

Database perangkat setelah pasang 1.5.2 tetap utuh: 86 track, 50 history,
20 lyrics cache, playback_state ada, `user_version=3`.

Validasi device 1.5.2 via MediaSession (perangkat terkunci, tanpa UI penuh):
MediaSession aktif dengan metadata + actions, play/pause/next bekerja, history
lagu YouTube tercatat dan baris tracks dibuat (history 50→53, tracks 86→87,
"Starboy" = `youtube:3_g2un5M350`). Belum diuji: tekan tombol favorit langsung,
lirik, equalizer, sleep timer, playlist import, appearance, headset/Bluetooth.

## 1.5.1 — playback online langsung

| Check | Result |
| --- | --- |
| `:app:testDebugUnitTest` | 86 tests, 0 failures |
| `:app:assembleDebug` | BUILD SUCCESSFUL (8m32s) |
| APK | 29,152,841 bytes |
| SHA-256 | `e276dda68e7e14e70c50099f844941386abb63ba7ad917aec1cc0b3bad2b6afb` |
| Installed | `pm install -r` → Success (app not launched) |

Akar masalah playback: `NewPipeExtractor v0.25.2` mengembalikan 0 audio stream,
dan URL InnerTube mentah hanya melayani ~1,1 MB pertama (sisanya 403).
Perbaikan: NewPipeExtractor v0.27.1 sebagai resolver utama, InnerTube sebagai
fallback, dan `playback/ChunkedDataSource.kt` untuk fetch per 1 MB
(36 kB/s → ~1,8 MB/s). Redirect eksternal dihapus dari Home/Discover/Search/
Player; track tanpa stream menampilkan status unavailable. 1.5.1 menambah
indikator buffering (mini player + tombol play) dan pesan error playback
berbatas waktu, sehingga resolve 1–2,5 detik atau kegagalan 403 terlihat jelas.

Belum diverifikasi di device: decode audio, mini/full player, next/seek,
lock-screen, Bluetooth, Android Auto head unit.

## Verified build (2026-11-30)

| Check | Result |
| --- | --- |
| `:app:assembleDebug` | BUILD SUCCESSFUL (7m 58s, incremental) |
| `:app:testDebugUnitTest` | 41 tests, 0 failures |
| APK | `app/build/outputs/apk/debug/app-debug.apk`, 27,332,406 bytes |
| SHA-256 | `8b1d9a7292377184c21b9ad8137bdace2692f8b49628e5051809948805889b70` |
| aapt2 badging | `com.zenora.music`, versionCode 3, versionName 1.2.0, minSdk 26, targetSdk 35, label ZENORA |
| Signature | V2, Android Debug cert, SHA-256 `538af607…a176d` |

Source size: 82 `.kt` files in `app/src/main`, 10 in `app/src/test`.

## Baseline (1.1.0) — previously verified

- APK 27,211,210 B, SHA-256 `83cef492…fd683`, 17 tests.
- Room v2, Media3 1.5.0, Hilt 2.52, AGP 8.7.3, Kotlin 2.0.21.

## What changed in 1.2.0

### New provider layer

- `data/provider/LyricsProvider.kt` — common interface + query/attempt models.
- `data/provider/LyricsMatcher.kt` — pure metadata scoring for YouTube and
  LRCLIB candidates.
- `data/provider/YtMusicLyricsProvider.kt`, `LrclibLyricsProvider.kt`,
  `LyricsOvhProvider.kt` — isolated adapters.
- `data/provider/LyricsProviderRegistry.kt` — ordered chain, 12 s per-provider
  timeout, in-flight deduplication, per-attempt diagnostics.
- `data/lyrics/LyricsOvhClient.kt` — key-less plain-text last resort.
- `data/lyrics/LyricsRepository.kt` — cache-first resolution through the chain.

### Lyrics translation

- `data/lyrics/translation/LyricsTranslator.kt` — provider contract,
  `TranslatedLyrics`, `LanguageCodes`.
- `DeepLTranslator.kt` — official DeepL API, free/paid endpoint detection.
- `OpenAiTranslator.kt` — any OpenAI-compatible chat endpoint; JSON-array
  response validation.
- `TranslationJson.kt` — tolerant array parser (prose / code fences).
- `LyricsTranslationRepository.kt` — per-line alignment for timed lyrics,
  block translation for plain lyrics.
- Keys and base URL stored in `EncryptedSharedPreferences` via `TokenStore`.
- UI: translate/original toggle in the lyrics sheet, translated line rendered
  under the original.

### Last.fm

- `data/scrobble/LastFmClient.kt` — official API 2.0, MD5 request signing
  (excluding `api_sig`, `format`, `callback`).
- `LastFmRepository.kt` — token → session flow, `zenora://lastfm` callback.
- `ScrobbleRules.kt` — 30 s minimum, half-track/4-minute threshold.
- `ScrobbleManager.kt` — observes playback, one now-playing and one scrobble
  per play, silent failures.
- `ZenoraApp` starts the observer; `MainActivity` completes the callback.

### Playback and library

- `PlaybackService` applies playback speed, pitch and skip-silence from
  DataStore reactively.
- `PlaybackConnection` auto-radio: on queue end, appends local tracks by the
  same artist/genre (`TrackDao.radioCandidates`).
- `data/export/PlaylistExport.kt` — M3U/CSV output, CSV parser.
- Playlist detail screen shares an M3U through `ACTION_SEND`.

### Settings

- Playback section: speed, pitch, skip silence, auto radio.
- Connections: Last.fm connect/disconnect with live status.
- Lyrics translation: provider, target language, model, base URL, key.

### Tests added

- `LyricsMatcherTest`, `ScrobbleRulesTest`, `LastFmSignatureTest`,
  `TranslationJsonTest`, `LanguageCodesTest`, `PlaylistExportTest`.

## Reference analysis (Auralis 4.1.0)

Static analysis only (APKTool + aapt2 + dex strings). Package
`com.auralyst.app`, versionCode 410, minSdk 26, targetSdk 36. The APK is a
Metrolist-derived YouTube Music client with an embedded QuickJS solver
(`assets/solver/yt.solver.core.js`) and `libquickjs.so`. Notable components:
`MusicService`, `ExoDownloadService`, recognition service, widgets, alarm
receivers, Discord OAuth activity, listen-together receiver. Observed endpoints
include YouTube Music, LRCLIB, Kugou lyrics, Apple Music catalogue, Last.fm,
OpenRouter/OpenAI-compatible translation and several community lyrics mirrors.

ZENORA implements the useful, independently reproducible parts: lyrics
provider chain, translation, Last.fm, playback tuning, auto radio, playlist
export. It does not copy Auralis layouts, icons, artwork, code, credentials or
DRM/stream-extraction logic. Features that require an audio stream, a
third-party account, or a proprietary solver are deliberately out of scope.

## Not verified

- Live Spotify account OAuth/import: no Client ID.
- Live Last.fm scrobbling: no API key/secret and no authorised session.
- Live DeepL/OpenAI translation: no user keys.
- Supabase backend: no project.
- Runtime UI, background playback and notification behaviour: physical device
  access is restricted by the owner; 1.5.1 playback and 1.5.2 MediaSession were
  verified earlier, but 1.5.3 UI screenshots were not taken.

## Next steps

1. Supply owner credentials (`zenora.spotifyClientId`, `zenora.lastfmApiKey`,
   `zenora.lastfmSecret`) and verify live flows.
2. Attach a device/emulator and run the app for playback, notification,
   scrobbling and translation smoke tests.
3. Consider podcast/download support only if a legitimate, licensed source is
   available.
