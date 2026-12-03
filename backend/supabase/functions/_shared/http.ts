// Shared helpers for the ZENORA edge functions.
// Nothing in this file is shipped to the Android client.

import { createClient, SupabaseClient } from "jsr:@supabase/supabase-js@2";

export const APP_VERSION = "1.1.0";
export const USER_AGENT = "ZENORA/1.1 (Android; +https://github.com/ak0ng/zenora)";

const ALLOWED_ORIGIN = Deno.env.get("ALLOWED_ORIGIN") ?? "*";

export const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": ALLOWED_ORIGIN,
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Max-Age": "86400",
  Vary: "Origin",
};

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

export function fail(
  code: string,
  message: string,
  status = 400,
  extra: Record<string, unknown> = {},
): Response {
  return json({ ok: false, error: { code, message, ...extra } }, status);
}

export function preflight(): Response {
  return new Response(null, { status: 204, headers: CORS_HEADERS });
}

export function clientIp(req: Request): string {
  const forwarded = req.headers.get("x-forwarded-for");
  if (forwarded) return forwarded.split(",")[0].trim();
  return req.headers.get("cf-connecting-ip") ?? "unknown";
}

export function serviceClient(): SupabaseClient {
  const url = Deno.env.get("SUPABASE_URL");
  const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !key) {
    throw new Error("Backend is missing SUPABASE_URL / SUPABASE_SERVICE_ROLE_KEY");
  }
  return createClient(url, key, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

/**
 * Fixed-window rate limit. Returns false when the caller exceeded the quota.
 * Falls back to "allow" only when the database itself is unreachable, so a
 * transient outage does not take the whole integration down.
 */
export async function allowRequest(
  supabase: SupabaseClient,
  bucket: string,
  windowSeconds: number,
  max: number,
): Promise<boolean> {
  const { data, error } = await supabase.rpc("zenora_rate_hit", {
    p_bucket: bucket,
    p_window_seconds: windowSeconds,
    p_max: max,
  });
  if (error) {
    console.error("rate limit rpc failed", error.message);
    return true;
  }
  return data === true;
}

export async function cacheGet<T>(supabase: SupabaseClient, key: string): Promise<T | null> {
  const { data, error } = await supabase
    .from("zenora_cache")
    .select("payload")
    .eq("key", key)
    .gt("expires_at", new Date().toISOString())
    .maybeSingle();
  if (error || !data) return null;
  return data.payload as T;
}

export async function cachePut(
  supabase: SupabaseClient,
  key: string,
  payload: unknown,
  ttlSeconds: number,
): Promise<void> {
  const expires = new Date(Date.now() + ttlSeconds * 1000).toISOString();
  const { error } = await supabase.from("zenora_cache").upsert({
    key,
    payload,
    created_at: new Date().toISOString(),
    expires_at: expires,
  });
  if (error) console.error("cache write failed", error.message);
}

export function clampInt(value: string | null, fallback: number, min: number, max: number): number {
  const parsed = Number.parseInt(value ?? "", 10);
  if (Number.isNaN(parsed)) return fallback;
  return Math.min(max, Math.max(min, parsed));
}

export function cleanText(value: string | null, maxLength: number): string {
  return (value ?? "").replace(/\s+/g, " ").trim().slice(0, maxLength);
}

export async function fetchJson<T>(url: string, init: RequestInit = {}, timeoutMs = 8000): Promise<T> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetch(url, {
      ...init,
      signal: controller.signal,
      headers: {
        "User-Agent": USER_AGENT,
        Accept: "application/json",
        ...(init.headers ?? {}),
      },
    });
    if (!response.ok) {
      throw new Error(`Upstream responded ${response.status}`);
    }
    return (await response.json()) as T;
  } finally {
    clearTimeout(timer);
  }
}
