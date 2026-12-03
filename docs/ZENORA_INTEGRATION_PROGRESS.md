# ZENORA INTEGRATION — PROGRESS

File ini adalah titik lanjut sesi. Jika sesi terputus, baca file ini dan
lanjutkan dari **LANGKAH BERIKUTNYA**. Jangan ulangi pekerjaan yang sudah
selesai.

| Field | Nilai |
| --- | --- |
| Update terakhir | 2026-12-03 |
| Fase terakhir selesai | PHASE 4 — Langkah 1–7 + build |
| Fase aktif | PHASE 5 — verifikasi runtime (butuh device) |
| Source ZENORA diubah | Ya (additive, lihat §5) |
| Build status terakhir | Lokal + GitHub Actions **SUCCESS** (run 47125232655) |
| Dashboard | https://sh4d3xv.github.io/zenora/ |
| Unit test | **59 test, 0 failure** |
| APK terakhir | `app-debug.apk` 28.988.117 byte, SHA-256 `85ad85ff…acd8fc` |
| Backup 1.2.0 | `ZENORA-source-1.2.0-backup-20261202.tar.gz` (14 MB) |

---

## 1. Ringkasan fase

| Fase | Status | Dokumen |
| --- | --- | --- |
| PHASE 1 — Project Audit | SELESAI | `ZENORA_PHASE1_AUDIT.md` |
| PHASE 2 — Source Audit | SELESAI | `ZENORA_INTEGRATION_PLAN.md` §2 |
| PHASE 3 — Integration Plan | SELESAI | `ZENORA_INTEGRATION_PLAN.md` |
| PHASE 4 — Implementation | SELESAI (1–7) | dokumen ini §5 |
| PHASE 5 — Testing | SEBAGIAN | unit + build hijau; runtime belum |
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

### File baru/berubah (ringkas)

```
domain/provider/*                      8 file (baru)
data/lyrics/LyricsModels.kt            model kata + dokumen
data/lyrics/LyricsRepository.kt        cache + registry
data/lyrics/format/EnhancedLrcParser.kt
data/lyrics/format/TtmlParser.kt
data/provider/SimpMusicLyricsProvider.kt
data/provider/BetterLyricsProvider.kt
data/provider/LyricsProviderRegistry.kt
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

1. **Runtime playback YouTube** belum diuji di device: resolver NewPipe bisa
   gagal jika video butuh `po_token` atau host memblokir. Kegagalan akan
   tampil sebagai pesan playback, bukan crash.
2. **Migrasi Room 2→3** baru diuji secara kompilasi/schema; belum dijalankan
   pada database nyata di device.
3. **Lock-screen/Bluetooth, notifikasi, restore queue** belum diuji runtime.
4. **Spotify OAuth/import** butuh Client ID owner dan akun; tidak tersedia.
5. **Provider lyrics jaringan** belum diuji live (SimpMusic/BetterLyrics);
   parser sudah diuji unit.
6. **Romanisasi** belum diimplementasi (fitur opsional; terjemahan sudah ada).
7. `gradle.properties` tidak lagi berisi path aapt2 Termux; path itu ada di
   `~/.gradle/gradle.properties` untuk host ini.

---

## 8. Aturan yang dijaga

- Package `com.zenora.music`, nama ZENORA, UI Liquid Glass.
- Tanpa destructive migration; data lokal/favorit/history/playlist aman.
- Satu playback engine (Media3).
- Tidak menyalin secret/API key/signing key; tidak menghapus backup.
- Tidak mengklaim sukses runtime yang belum diuji.
