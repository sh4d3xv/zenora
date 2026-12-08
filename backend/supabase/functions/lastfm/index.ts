// Last.fm proxy.
//
// The Android client never receives the Last.fm shared secret. Every signed
// call (auth, now-playing, scrobble, love) is built here and the client only
// forwards the human-level fields plus the session key it already owns.
//
// Required secrets: LASTFM_API_KEY, LASTFM_API_SECRET.
// Without them the function answers 503 { error: { code: "not_configured" } }
// and the app falls back to its "not configured" state instead of failing in a
// confusing way.

import {
  allowRequest,
  cleanText,
  clientIp,
  CORS_HEADERS,
  fail,
  json,
  preflight,
  serviceClient,
} from "../_shared/http.ts";
import { md5 } from "../_shared/md5.ts";

const API_URL = "https://ws.audioscrobbler.com/2.0/";
const USER_AGENT = "ZENORA/2.4 (Android)";
const CALLBACK_ALLOWED = ["zenora://lastfm"];

/** Only these methods can ever be proxied; anything else is refused. */
const ALLOWED_METHODS = new Set([
  "auth.getToken",
  "auth.getSession",
  "track.updateNowPlaying",
  "track.scrobble",
  "track.love",
  "track.unlove",
]);

type Json = Record<string, unknown>;

function apiKey(): string {
  return (Deno.env.get("LASTFM_API_KEY") ?? "").trim();
}

function apiSecret(): string {
  return (Deno.env.get("LASTFM_API_SECRET") ?? "").trim();
}

export function signature(params: Record<string, string>, secret: string): string {
  const joined = Object.keys(params)
    .sort()
    .map((key) => key + params[key])
    .join("");
  return md5(joined + secret);
}

async function callLastFm(method: string, params: Record<string, string>): Promise<Json> {
  if (!ALLOWED_METHODS.has(method)) {
    throw new Error(`Method ${method} is not allowed through the proxy`);
  }
  const key = apiKey();
  const secret = apiSecret();
  if (!key || !secret) {
    throw new Error("not_configured");
  }

  const signed: Record<string, string> = { ...params, method, api_key: key };
  const body = new URLSearchParams(signed);
  body.set("api_sig", signature(signed, secret));
  body.set("format", "json");

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 9000);
  try {
    const response = await fetch(API_URL, {
      method: "POST",
      body,
      signal: controller.signal,
      headers: {
        "Content-Type": "application/x-www-form-urlencoded",
        "User-Agent": USER_AGENT,
        Accept: "application/json",
      },
    });
    const text = await response.text();
    let payload: Json;
    try {
      payload = JSON.parse(text) as Json;
    } catch {
      throw new Error(`Last.fm returned a non-JSON body (${response.status})`);
    }
    if (typeof payload.error === "number") {
      throw new Error(`Last.fm error ${payload.error}: ${String(payload.message ?? "")}`);
    }
    if (!response.ok) {
      throw new Error(`Last.fm rejected the request (${response.status})`);
    }
    return payload;
  } finally {
    clearTimeout(timer);
  }
}

function scrobbleParams(body: Json): Record<string, string> {
  const artist = cleanText(body.artist as string | null, 200);
  const track = cleanText(body.track as string | null, 300);
  if (!artist || !track) {
    throw new Error("artist and track are required");
  }
  const params: Record<string, string> = { artist, track };
  const album = cleanText(body.album as string | null, 300);
  if (album) params.album = album;
  const duration = Number(body.durationSeconds ?? 0);
  if (Number.isFinite(duration) && duration > 0) {
    params.duration = String(Math.min(7200, Math.round(duration)));
  }
  const sessionKey = cleanText(body.sessionKey as string | null, 64);
  if (sessionKey) params.sk = sessionKey;
  return params;
}

export default async function handler(req: Request): Promise<Response> {
  if (req.method === "OPTIONS") return preflight();
  if (req.method !== "POST") return fail("method_not_allowed", "Use POST.", 405);

  if (!apiKey() || !apiSecret()) {
    return fail(
      "not_configured",
      "Last.fm is not configured on this server (LASTFM_API_KEY / LASTFM_API_SECRET).",
      503,
    );
  }

  let body: Json;
  try {
    body = (await req.json()) as Json;
  } catch {
    return fail("bad_json", "Request body must be JSON.");
  }

  const action = cleanText(body.action as string | null, 32);
  const supabase = (() => {
    try {
      return serviceClient();
    } catch {
      return null;
    }
  })();
  if (!supabase) {
    return fail("server_misconfigured", "The backend cannot reach its database.", 500);
  }
  const ip = clientIp(req);

  try {
    switch (action) {
      case "authUrl": {
        if (!(await allowRequest(supabase, `lastfm:auth:${ip}`, 60, 10))) {
          return fail("rate_limited", "Too many attempts. Try again in a minute.", 429);
        }
        const callback = cleanText(body.callback as string | null, 200);
        if (!CALLBACK_ALLOWED.includes(callback)) {
          return fail("bad_callback", "Unsupported callback scheme.");
        }
        const tokenPayload = await callLastFm("auth.getToken", {});
        const token = String(tokenPayload.token ?? "");
        if (!token) return fail("upstream", "Last.fm did not return a token.", 502);
        const url = "https://www.last.fm/api/auth/?" +
          new URLSearchParams({
            api_key: apiKey(),
            cb: callback,
            token,
          }).toString();
        return json({ ok: true, token, url });
      }

      case "session": {
        if (!(await allowRequest(supabase, `lastfm:session:${ip}`, 60, 10))) {
          return fail("rate_limited", "Too many attempts. Try again in a minute.", 429);
        }
        const token = cleanText(body.token as string | null, 128);
        if (!token) return fail("bad_request", "token is required.");
        const payload = await callLastFm("auth.getSession", { token });
        const session = payload.session as Json | undefined;
        const sessionKey = String(session?.key ?? "");
        if (!sessionKey) return fail("upstream", "Last.fm did not return a session.", 502);
        return json({
          ok: true,
          sessionKey,
          username: String(session?.name ?? ""),
        });
      }

      case "nowplaying": {
        if (!(await allowRequest(supabase, `lastfm:np:${ip}`, 60, 120))) {
          return fail("rate_limited", "Too many updates.", 429);
        }
        const params = scrobbleParams(body);
        if (!params.sk) return fail("bad_request", "sessionKey is required.");
        await callLastFm("track.updateNowPlaying", params);
        return json({ ok: true });
      }

      case "scrobble": {
        if (!(await allowRequest(supabase, `lastfm:scrobble:${ip}`, 60, 120))) {
          return fail("rate_limited", "Too many scrobbles.", 429);
        }
        const params = scrobbleParams(body);
        if (!params.sk) return fail("bad_request", "sessionKey is required.");
        const timestamp = Number(body.playedAtSeconds ?? 0);
        if (!Number.isFinite(timestamp) || timestamp <= 0) {
          return fail("bad_request", "playedAtSeconds is required.");
        }
        params.timestamp = String(Math.round(timestamp));
        await callLastFm("track.scrobble", params);
        return json({ ok: true });
      }

      case "love":
      case "unlove": {
        if (!(await allowRequest(supabase, `lastfm:love:${ip}`, 60, 60))) {
          return fail("rate_limited", "Too many updates.", 429);
        }
        const params = scrobbleParams(body);
        if (!params.sk) return fail("bad_request", "sessionKey is required.");
        delete params.duration;
        await callLastFm(action === "love" ? "track.love" : "track.unlove", params);
        return json({ ok: true });
      }

      default:
        return fail("bad_action", "Unknown action.");
    }
  } catch (error) {
    const message = error instanceof Error ? error.message : "Last.fm request failed.";
    if (message === "not_configured") {
      return fail("not_configured", "Last.fm is not configured on this server.", 503);
    }
    console.error("lastfm proxy failed", message);
    return fail("upstream", message, 502);
  }
}

Deno.serve(handler);

export { CORS_HEADERS };
