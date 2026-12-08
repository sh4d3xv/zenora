# Kunci API yang dibutuhkan ZENORA

Dokumen ini adalah daftar lengkap kunci/secret, cara mengambilnya, apakah ada
jalur gratis, dan apa yang terjadi kalau kunci tidak diisi. Aplikasi tetap
jalan tanpa semua kunci di bawah: fitur yang bergantung padanya hanya
menampilkan status "belum dikonfigurasi" dan tidak pernah mengarang data.

Aturan singkatnya:

- **Secret** (Last.fm shared secret, key AI) **hanya** disimpan di server
  Supabase. Jangan pernah menaruhnya di `local.properties` untuk build yang
  dibagikan; APK bisa dibongkar.
- **Client ID publik** (Spotify) boleh ada di APK.
- Tidak ada bypass DRM, tidak ada kunci milik orang lain yang dipakai ulang.

---

## 1. Ringkasan

| Kunci | Dipakai untuk | Wajib? | Gratis? | Kalau kosong |
| --- | --- | --- | --- | --- |
| `SUPABASE_URL` | semua edge function | ya, kalau pakai backend | ya (free tier) | backend tidak bisa deploy |
| `SUPABASE_SERVICE_ROLE_KEY` | semua edge function | ya, kalau pakai backend | ya | backend tidak bisa jalan |
| `LASTFM_API_KEY` | sign-in & scrobble Last.fm | tidak | ya | tombol Last.fm menampilkan "not configured" |
| `LASTFM_API_SECRET` | tanda tangan `api_sig` | tidak | ya | idem |
| `DEEPL_API_KEY` | terjemahan lirik | tidak | ya (500k karakter/bulan) | terjemahan pakai key user / nonaktif |
| `OPENAI_API_KEY` | terjemahan lirik AI | tidak | tidak (bayar) | idem; bisa diganti endpoint gratis |
| `OPENAI_BASE_URL` | arahkan ke provider OpenAI-compatible | tidak | tergantung provider | default `api.openai.com` |
| `SPOTIFY_CLIENT_ID` | login Spotify (PKCE) | tidak | ya | kartu Spotify menampilkan "not configured" |
| `YOUTUBE_API_KEY` | proxy YouTube Data API resmi | tidak | ya (kuota harian) | app tetap pakai katalog YouTube Music publik |
| `ENABLE_RECOGNITION` | endpoint `/recognize` | tidak | ya | default aktif |

Semua yang bertanda "tidak" bersifat opsional: build tanpa kunci tetap
lulus, tetap bisa memutar musik, lirik, radio, dan library lokal.

---

## 2. Last.fm (gratis)

1. Masuk ke <https://www.last.fm/api/account/create>.
2. Isi nama aplikasi `ZENORA`, deskripsi bebas, callback URL
   `zenora://lastfm`.
3. Setelah dibuat, salin **API key** dan **Shared secret**.

```bash
supabase secrets set \
  LASTFM_API_KEY=xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx \
  LASTFM_API_SECRET=xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
```

Alur di app: Settings → Integrations → Last.fm → Connect. App membuka halaman
Last.fm, user menyetujui, Last.fm mengembalikan token, lalu **server** menukar
token itu menjadi session key. Session key disimpan terenkripsi di perangkat;
shared secret tidak pernah dikirim ke APK.

Kalau kamu lebih suka build mandiri tanpa backend, isi `local.properties`:

```properties
zenora.lastFmApiKey=...
zenora.lastFmSecret=...
```

Build itu akan menyimpan secret di APK — hanya untuk pemakaian pribadi.

---

## 3. Terjemahan lirik

### Opsi gratis: DeepL Free

1. Daftar di <https://www.deepl.com/pro-api> (paket **API Free**).
2. Ambil Authentication Key. Key gratis selalu berakhiran `:fx`.
3. Kuota gratis: 500.000 karakter/bulan, cukup untuk ribuan lagu.

```bash
supabase secrets set DEEPL_API_KEY=xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx:fx
```

Server otomatis memakai `api-free.deepl.com` untuk key `:fx`.

### Opsi gratis lain: endpoint OpenAI-compatible

Banyak provider menyediakan endpoint kompatibel OpenAI dengan kuota gratis
(Groq, Together, OpenRouter model gratis, Ollama lokal yang di-expose).
Cukup isi dua variabel:

```bash
supabase secrets set \
  OPENAI_API_KEY=gsk_xxx \
  OPENAI_BASE_URL=https://api.groq.com/openai/v1
```

Lalu pilih model yang tersedia di provider itu lewat Settings → Lyrics
translation → model (default `gpt-4o-mini`; ganti mis. `llama-3.3-70b-versatile`).

### Opsi berbayar: OpenAI resmi

```bash
supabase secrets set OPENAI_API_KEY=sk-...
```

Biaya mengikuti harga OpenAI; tidak ada markup dari ZENORA.

---

## 4. Spotify (gratis, client id publik)

1. <https://developer.spotify.com/dashboard> → **Create app**.
2. Tambahkan Redirect URI: `zenora://spotify-callback`.
3. Salin **Client ID** (bukan Client Secret — ZENORA tidak memakainya).

```bash
supabase secrets set SPOTIFY_CLIENT_ID=xxxxxxxxxxxxxxxxxxxxxxxx
```

Atau isi `zenora.spotifyClientId` di `local.properties` untuk build tanpa
backend.

---

## 5. YouTube Data API (gratis dengan kuota)

Hanya diperlukan kalau kamu ingin proxy resmi `/youtube` (trending, search,
artist) dan tidak mau memakai katalog YouTube Music publik.

1. <https://console.cloud.google.com/> → buat project.
2. Enable **YouTube Data API v3**.
3. Credentials → API key → batasi ke YouTube Data API v3.

```bash
supabase secrets set YOUTUBE_API_KEY=AIza...
```

Kuota gratis 10.000 unit/hari. Pencarian memakai 100 unit, jadi sekitar 100
pencarian/hari. Respons di-cache 5–15 menit oleh backend.

---

## 6. Supabase (gratis)

1. <https://supabase.com/dashboard> → New project (free tier).
2. `supabase link --project-ref <ref>` lalu `supabase db push`.
3. Ambil URL fungsi: `https://<ref>.supabase.co/functions/v1`.
4. Isi di `local.properties`:

```properties
zenora.backendUrl=https://<ref>.supabase.co/functions/v1
```

Free tier: 500 MB database, 2 juta invokasi edge function/bulan. Cache lirik
dan rate-limit memakai tabel kecil, jadi pemakaian normal jauh di bawah batas.

---

## 7. Yang sengaja TIDAK diminta

- **Password Last.fm/Spotify** — tidak pernah. Hanya OAuth/web authorize.
- **Kunci milik aplikasi lain** (Metrolist/BitChord/Auralys) — tidak dipakai.
- **DRM / Widevine** — tidak ada dan tidak akan ada.
- **Token YouTube premium** — tidak diperlukan; pemutaran memakai resolver
  publik yang sudah ada.
- **Discord application id** — belum dipakai di rilis ini. Kalau Rich Presence
  diaktifkan nanti, kamu tinggal membuat app gratis di
  <https://discord.com/developers/applications> dan mengisi
  `DISCORD_APP_ID` sebagai build property.
- **Key Shazam** — endpoint `amp.shazam.com` tidak memerlukan key; itu API
  tidak resmi, jadi `/recognize` dimatikan dengan `ENABLE_RECOGNITION=false`
  kalau kamu tidak ingin memakainya.

---

## 8. Perintah deploy lengkap

```bash
supabase link --project-ref <ref>
supabase db push

supabase secrets set \
  SPOTIFY_CLIENT_ID=... \
  LASTFM_API_KEY=... \
  LASTFM_API_SECRET=... \
  DEEPL_API_KEY=...:fx \
  YOUTUBE_API_KEY=...

supabase functions deploy config --no-verify-jwt
supabase functions deploy youtube --no-verify-jwt
supabase functions deploy lastfm --no-verify-jwt
supabase functions deploy translate --no-verify-jwt
```

Cek hasilnya:

```bash
curl -s https://<ref>.supabase.co/functions/v1/config | jq
```

`features.scrobble`, `features.translation`, dan `features.recognition` akan
bernilai `true` hanya untuk layanan yang kuncinya benar-benar terpasang.
