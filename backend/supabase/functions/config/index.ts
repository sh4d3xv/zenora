// GET /functions/v1/config
// Public bootstrap document. Only non-secret values are ever returned:
// the Spotify client id is a public OAuth identifier, never a secret.

import {
  APP_VERSION,
  fail,
  json,
  preflight,
  serviceClient,
  allowRequest,
  clientIp,
} from "../_shared/http.ts";

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return preflight();
  if (req.method !== "GET") return fail("method_not_allowed", "Use GET", 405);

  try {
    const supabase = serviceClient();
    const allowed = await allowRequest(supabase, `config:${clientIp(req)}`, 60, 60);
    if (!allowed) return fail("rate_limited", "Too many requests", 429);
  } catch (error) {
    console.error("config rate limit unavailable", error);
  }

  const spotifyClientId = Deno.env.get("SPOTIFY_CLIENT_ID")?.trim() ?? "";
  const youtubeKey = Deno.env.get("YOUTUBE_API_KEY")?.trim() ?? "";

  return json({
    ok: true,
    app: "zenora",
    version: APP_VERSION,
    spotify: {
      clientId: spotifyClientId || null,
      redirectUri: "zenora://spotify-callback",
      configured: spotifyClientId.length > 0,
    },
    features: {
      youtube: youtubeKey.length > 0,
      lyrics: true,
      radio: true,
    },
  });
});
