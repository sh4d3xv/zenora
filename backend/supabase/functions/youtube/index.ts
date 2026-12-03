// GET /functions/v1/youtube?mode=trending|search|artist&region=ID&q=...&limit=25
//
// Proxies the YouTube Data API v3 so the privileged API key never reaches the
// APK. Adds a shared cache and per-IP rate limiting. Returns a stable contract
// that the Android client parses directly.

import {
  allowRequest,
  cacheGet,
  cachePut,
  clampInt,
  cleanText,
  clientIp,
  fail,
  fetchJson,
  json,
  preflight,
  serviceClient,
} from "../_shared/http.ts";

const API = "https://www.googleapis.com/youtube/v3";

interface YtItem {
  id?: string | { videoId?: string };
  snippet?: {
    title?: string;
    channelTitle?: string;
    description?: string;
    thumbnails?: Record<string, { url?: string }>;
  };
  contentDetails?: { duration?: string };
}

interface YtResponse {
  items?: YtItem[];
}

interface NormalizedTrack {
  id: string;
  title: string;
  channel: string;
  thumbnail: string | null;
  durationMs: number;
  url: string;
}

function isoDurationToMs(iso: string | undefined): number {
  if (!iso) return 0;
  const match = iso.match(/^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/);
  if (!match) return 0;
  const hours = Number(match[1] ?? 0);
  const minutes = Number(match[2] ?? 0);
  const seconds = Number(match[3] ?? 0);
  return ((hours * 60 + minutes) * 60 + seconds) * 1000;
}

function thumbnail(item: YtItem): string | null {
  const thumbs = item.snippet?.thumbnails ?? {};
  return thumbs["high"]?.url ?? thumbs["medium"]?.url ?? thumbs["default"]?.url ?? null;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return preflight();
  if (req.method !== "GET") return fail("method_not_allowed", "Use GET", 405);

  const key = Deno.env.get("YOUTUBE_API_KEY")?.trim();
  if (!key) {
    return fail(
      "not_configured",
      "YouTube is not configured on this backend. The owner must set YOUTUBE_API_KEY.",
      503,
    );
  }

  const url = new URL(req.url);
  const mode = url.searchParams.get("mode") ?? "trending";
  const limit = clampInt(url.searchParams.get("limit"), 25, 1, 25);
  const region = (url.searchParams.get("region") ?? "ID").toUpperCase();
  const query = cleanText(url.searchParams.get("q"), 80);

  if (!["trending", "search", "artist"].includes(mode)) {
    return fail("invalid_mode", "mode must be trending, search or artist");
  }
  if (!/^[A-Z]{2}$/.test(region)) {
    return fail("invalid_region", "region must be a two letter country code");
  }
  if (mode !== "trending" && query.length < 1) {
    return fail("invalid_query", "q is required for search and artist modes");
  }

  let supabase;
  try {
    supabase = serviceClient();
  } catch (error) {
    console.error(error);
    return fail("backend_misconfigured", "Cache backend unavailable", 500);
  }

  if (!(await allowRequest(supabase, `yt:${clientIp(req)}`, 60, 40))) {
    return fail("rate_limited", "Too many requests, slow down", 429);
  }

  const cacheKey = mode === "trending"
    ? `yt:trending:${region}:${limit}`
    : `yt:${mode}:${region}:${limit}:${query.toLowerCase()}`;

  const cached = await cacheGet<{ items: NormalizedTrack[] }>(supabase, cacheKey);
  if (cached) {
    return json({ ok: true, cached: true, mode, items: cached.items });
  }

  let endpoint: string;
  if (mode === "trending") {
    endpoint = `${API}/videos?part=snippet,contentDetails&chart=mostPopular` +
      `&regionCode=${region}&maxResults=${limit}&key=${key}`;
  } else {
    const type = mode === "artist" ? "channel" : "video";
    endpoint = `${API}/search?part=snippet&type=${type}&maxResults=${limit}` +
      `&q=${encodeURIComponent(query)}&key=${key}`;
  }

  let payload: YtResponse;
  try {
    payload = await fetchJson<YtResponse>(endpoint);
  } catch (error) {
    console.error("youtube upstream failure", error);
    return fail("upstream_error", "YouTube did not answer, try again", 502);
  }

  const items: NormalizedTrack[] = (payload.items ?? [])
    .map((item) => {
      const id = typeof item.id === "string" ? item.id : item.id?.videoId;
      const title = item.snippet?.title;
      if (!id || !title) return null;
      return {
        id,
        title,
        channel: item.snippet?.channelTitle ?? "",
        thumbnail: thumbnail(item),
        durationMs: isoDurationToMs(item.contentDetails?.duration),
        url: mode === "artist"
          ? `https://music.youtube.com/channel/${id}`
          : `https://music.youtube.com/watch?v=${id}`,
      };
    })
    .filter((item): item is NormalizedTrack => item !== null);

  await cachePut(supabase, cacheKey, { items }, mode === "trending" ? 900 : 300);

  return json({ ok: true, cached: false, mode, items });
});
