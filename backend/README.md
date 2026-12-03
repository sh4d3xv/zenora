# ZENORA backend (Supabase Edge Functions)

Optional server component for ZENORA 1.1.0. The Android app works without it:
local playback, YouTube Music catalogue search and lyrics use public,
key-less endpoints directly. Deploy this backend when you want:

- a central place to publish the Spotify **Client ID** to the app (`/config`),
- a server-side proxy for the **official YouTube Data API** so the owner's API
  key never ships inside the APK (`/youtube`),
- per-IP rate limiting and response caching in front of those calls.

Nothing here is required for the app to start, and the app never claims a
connection that has not been configured.

## Layout

```
backend/supabase/
├── functions/
│   ├── _shared/http.ts      CORS, JSON responses, rate limiting, cache helpers
│   ├── config/index.ts      GET /config → public integration identifiers
│   └── youtube/index.ts     GET /youtube?mode=trending|search|artist
└── migrations/
    └── 0001_zenora_backend.sql   rate-limit + cache tables, RLS
```

## Secrets (owner only — never in the APK)

| Name | Used by | Notes |
| --- | --- | --- |
| `SPOTIFY_CLIENT_ID` | `config` | Public OAuth client id (PKCE, no secret needed) |
| `YOUTUBE_API_KEY` | `youtube` | YouTube Data API v3 key |
| `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY` | `_shared` | Provided by the Supabase runtime |

Service-role keys stay inside Supabase and are never returned by any function.
`/config` returns only the Spotify client id, which is public by design.

## Deploy

```bash
supabase link --project-ref <your-project-ref>
supabase db push                                  # applies migrations/0001
supabase secrets set SPOTIFY_CLIENT_ID=... YOUTUBE_API_KEY=...
supabase functions deploy config --no-verify-jwt
supabase functions deploy youtube --no-verify-jwt
```

Then point the app at the project:

```properties
# local.properties (or -P on the command line)
zenora.backendUrl=https://<project-ref>.supabase.co/functions/v1
zenora.spotifyClientId=<same client id>   # optional if /config is used
```

`BuildConfig.ZENORA_BACKEND_URL` and `ZENORA_SPOTIFY_CLIENT_ID` are generated
from those properties. If neither is present the app shows an explicit
"not configured" state instead of failing silently.

## Endpoints

### `GET /config`

```json
{
  "ok": true,
  "app": "zenora",
  "version": "1.1.0",
  "spotify": {
    "clientId": "…",
    "redirectUri": "zenora://spotify-callback",
    "configured": true
  },
  "features": { "youtube": true, "lyrics": true, "radio": true }
}
```

The Android client reads `spotify.clientId` from this document when no
`zenora.spotifyClientId` was compiled in.

### `GET /youtube`

| Query | Result |
| --- | --- |
| `?mode=trending&region=ID&limit=25` | most-popular videos for a region |
| `?mode=search&q=daft+punk&limit=25` | video search results |
| `?mode=artist&q=daft+punk&limit=25` | channel results |

Every item is normalised to:

```json
{ "id": "…", "title": "…", "channel": "…", "thumbnail": "…", "durationMs": 0, "url": "…" }
```

Responses are cached for 15 minutes (trending) or 5 minutes (search/artist)
and rate limited per IP (40 requests per minute). Errors return
`{ "ok": false, "error": "…", "message": "…" }` with an HTTP status code; the
function never invents data when the upstream call fails.

## Notes

- These functions are Deno/TypeScript and need no build step.
- The Android client currently uses the public YouTube Music catalogue for
  search/charts and reads `/config` only for the Spotify client id. The
  `/youtube` proxy is available for builds that must use the official Data API
  and is documented here so the switch is a configuration change, not a
  rewrite.
- `features.radio` reflects that the backend contract reserves a radio field;
  the 1.1.0 app does not ship a radio screen.
