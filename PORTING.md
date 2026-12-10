# ZENORA ↔ Metrolist / BitChord / Auralys — status porting

Sumber acuan:

| Acuan | Lokasi | Versi |
| --- | --- | --- |
| Metrolist (KMP) | `~/refs/metrolist` | 14.1.0 |
| BitChord | `~/refs/BitChord` | repo |
| Auralys (Metrolist fork) | `~/RUANG KERJA/auralys.4.1.0.final.apk` | 4.1.0 (versionCode 410) |

Catatan penting: Auralys adalah **Metrolist versi Korea** (package
`com.auralyst.app`, seluruh class `com.metrolist.music.*`). Jadi fiturnya
merupakan superset Metrolist: recognition, Discord RPC, download manager,
alarm, Listen Together, Cast, podcast/video, widget turntable.

Dokumen ini jujur soal status. "Selesai" berarti kode ada di source dan lulus
kompilasi/test; bukan berarti sudah dilihat di perangkat.

## 1. Sudah setara

| Fitur | ZENORA | Catatan |
| --- | --- | --- |
| Mesin playback Media3 | `PlaybackService` | satu `MediaLibraryService`, dipakai UI + Android Auto |
| Antrean + play next + simpan antrean | `PlaybackConnection` | |
| Crossfade | `SmoothFadeController` | fade-out/fade-in satu engine, 0–12 dtk |
| Skip crossfade pada album gapless | 2.4.0 | `FadeAudio.continuesAlbum`, setting `crossfadeGapless` |
| Auto-skip saat track rusak | 2.4.0 | `FailureSkipPolicy`: maks 3 beruntun, rearm setelah 30 dtk |
| Sleep timer + fade-out | `PlaybackConnection` | |
| Speed & pitch | `PlaybackParameters` | benar-benar diterapkan di service |
| Skip silence | `skipSilenceEnabled` | |
| Equalizer + AutoEQ | `data/audio` | |
| Lirik multi-provider | 8 provider | YouTube Music, LRCLIB, SimpMusic, BetterLyrics, KuGou, LrcRed, LyricsPlus, ovh |
| Lirik word-sync + romanisasi | `format/` + `romanization/` | |
| Terjemahan lirik | 2.4.0 | key user **atau** server (secret tidak masuk APK) |
| Scrobble Last.fm | 2.4.0 | OAuth aman lewat backend atau key build |
| ListenBrainz | `ListenBrainzClient` | token user |
| Sign in YouTube Music (akun) | 2.5.0 | halaman Google di WebView, cookie terenkripsi, `SAPISIDHASH`; tanpa key |
| Spotify Connect | `SpotifyAuthManager` | PKCE; Client ID publik dari `/config` |
| Riwayat + Replay | `HistoryScreen`, `Replay` | bulan/tahun/all-time |
| Radio | `autoRadio` | |
| Backup/restore + import/export | `BackupRepository`, `PlaylistFileParser` | JSON, M3U, CSV, TSV |
| Widget layar utama | `MusicWidgetProvider` | RemoteViews |
| Android Auto / Assistant | `MediaLibraryService` browse tree | |
| Dynamic color dari artwork | `dynamicArtworkColor` | |
| Gaya cover Glass/Vinyl/Minimal | `PlayerArtworkStyle` | |
| Font antarmuka | `InterfaceFont` | |
| Reduce motion / transparency | settings | |
| Content filter (explicit, AI-generated) | `blockExplicit`, `hideAiGenerated` | |

## 2. Ditambahkan di 2.5.0

| Perubahan | File |
| --- | --- |
| Sign in YouTube Music di dalam app (tanpa API key) | `data/auth/YouTubeAuth.kt`, `YouTubeAccountParser.kt`, `YouTubeAccountManager.kt` |
| Layar login WebView + validasi akun | `ui/screens/auth/YouTubeLoginScreen.kt`, `YouTubeLoginViewModel.kt` |
| Request InnerTube bertanda tangan (`Cookie` + `Authorization: SAPISIDHASH`) | `data/remote/ytmusic/YtMusicClient.kt` |
| Cache katalog dipisah per akun | `data/auth/TokenStore.kt` (`youtubeAccountTag`) |
| Tombol Connect/Sign in menggantikan instruksi "paste key" | `SettingsScreen`, `SettingsViewModel` |
| Tes format `SAPISIDHASH` + parser account menu | `YouTubeAuthTest` |

## 2a. Ditambahkan di 2.4.0

| Perubahan | File |
| --- | --- |
| Proxy Last.fm (auth, session, now-playing, scrobble, love) | `backend/supabase/functions/lastfm/index.ts` |
| MD5 untuk `api_sig` | `backend/supabase/functions/_shared/md5.ts` |
| Proxy terjemahan lirik + cache 30 hari | `backend/supabase/functions/translate/index.ts` |
| `/config` melaporkan kapabilitas server | `backend/supabase/functions/config/index.ts` |
| Client backend + fallback | `data/remote/zenora/ZenoraBackendClient.kt` |
| Last.fm dua jalur (build key / server) | `data/scrobble/LastFmClient.kt` |
| Terjemahan server | `data/lyrics/translation/BackendTranslation.kt` |
| Settings menampilkan layanan server yang aktif | `SettingsScreen`, `SettingsViewModel` |
| Checklist kunci API | `backend/API-KEYS.md` |

## 3. Belum di-porting

Semua di bawah ini belum ada di ZENORA. Alasan dicantumkan agar tidak
menimbulkan harapan palsu.

| Fitur | Status | Kenapa belum |
| --- | --- | --- |
| Download/offline manager | sebagian (B1) | tabel `downloads` + migrasi 3→4 selesai; service, penulisan file, dan UI belum |
| Cast (Google Cast, DLNA, F-Cast) | belum | butuh dependency Cast + perangkat untuk uji |
| Listen Together (P2P) | belum | butuh server WSS + protobuf; tidak bisa diverifikasi tanpa dua perangkat |
| Device Connect | belum | idem |
| Discord Rich Presence | belum | butuh application id + OAuth; belum dipakai di rilis ini |
| Shazam recognition | belum | generator signature portabel sudah terpetakan, capture audio belum |
| Podcast & video | belum | model data + layar baru; di luar scope rilis ini |
| Alarm musik | belum | butuh layar + AlarmManager + receiver |
| Widget turntable / playlist | belum | RemoteViews kedua dan ketiga |
| Statistik + Wrapped | belum | Replay sudah menutup sebagian kebutuhan |
| SponsorBlock | belum | endpoint publik, kandidat berikutnya |
| Tag editor, SMB/WebDAV | belum | butuh library tambahan |
| Loudness normalization | belum | `LoudnessEnforcer` tidak ada di Media3 1.5.0 |
| Crossfade overlap dua decoder | belum | sengaja: satu engine menjaga antrean/notifikasi/Auto tetap sinkron |
| Bit-perfect USB DAC | belum | butuh perangkat keras |

## 4. Angka verifikasi

Lihat `README.md` §7 untuk APK, hash, dan badging rilis terakhir, serta
`ZENORA_INTEGRATION_PROGRESS.md` untuk riwayat per versi.
