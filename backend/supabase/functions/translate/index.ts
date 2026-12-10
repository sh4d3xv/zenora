// Lyrics translation proxy.
//
// Keeps the AI/DeepL credentials on the server so an APK never carries a
// billable key. The client sends only the lyric lines it already has; nothing
// about the listener is stored, and cache keys are a hash of the content.
//
// Secrets (either one is enough):
//   OPENAI_API_KEY   – https://platform.openai.com/api-keys        (paid)
//   DEEPL_API_KEY    – https://www.deepl.com/pro-api               (free tier,
//                      keys ending in ":fx" use the free endpoint)
// Optional:
//   OPENAI_BASE_URL  – defaults to https://api.openai.com/v1
//   DEEPL_ENDPOINT   – overrides the DeepL host entirely
//   TRANSLATE_GLOBAL_PER_MINUTE – server-wide cap, default 240

import {
  allowRequest,
  cleanText,
  clientIp,
  cacheGet,
  cachePut,
  fail,
  json,
  preflight,
  serviceClient,
} from "../_shared/http.ts";

const MAX_LINES = 250;
const MAX_LINE_CHARS = 800;
const MAX_TOTAL_CHARS = 24000;
const CACHE_TTL_SECONDS = 60 * 60 * 24 * 30;

type Json = Record<string, unknown>;

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest))
    .map((byte) => byte.toString(16).padStart(2, "0"))
    .join("");
}

function openAiKey(): string {
  return (Deno.env.get("OPENAI_API_KEY") ?? "").trim();
}

function deepLKey(): string {
  return (Deno.env.get("DEEPL_API_KEY") ?? "").trim();
}

async function translateWithOpenAi(
  lines: string[],
  target: string,
  model: string,
): Promise<string[]> {
  const key = openAiKey();
  if (!key) throw new Error("openai_not_configured");
  const base = (Deno.env.get("OPENAI_BASE_URL") ?? "https://api.openai.com/v1").replace(/\/+$/, "");

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 30000);
  try {
    const response = await fetch(`${base}/chat/completions`, {
      method: "POST",
      signal: controller.signal,
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${key}`,
      },
      body: JSON.stringify({
        model,
        temperature: 0,
        response_format: { type: "json_object" },
        messages: [
          {
            role: "system",
            content:
              "You translate song lyrics. Keep line breaks, slang and imagery. " +
              "Never merge or drop lines. Always answer with JSON: " +
              '{"lines":["..."]} containing exactly as many strings as the input, in order.',
          },
          {
            role: "user",
            content: JSON.stringify({ target, lines }),
          },
        ],
      }),
    });
    if (!response.ok) {
      throw new Error(`OpenAI responded ${response.status}`);
    }
    const payload = (await response.json()) as Json;
    const choices = payload.choices as Array<Json> | undefined;
    const content = (choices?.[0]?.message as Json | undefined)?.content;
    if (typeof content !== "string") throw new Error("OpenAI returned no content");
    const parsed = JSON.parse(content) as Json;
    const translated = parsed.lines;
    if (!Array.isArray(translated) || translated.length !== lines.length) {
      throw new Error("OpenAI returned a different number of lines");
    }
    return translated.map((line) => String(line ?? ""));
  } finally {
    clearTimeout(timer);
  }
}

async function translateWithDeepL(lines: string[], target: string): Promise<string[]> {
  const key = deepLKey();
  if (!key) throw new Error("deepl_not_configured");
  const endpoint = (Deno.env.get("DEEPL_ENDPOINT") ??
    (key.endsWith(":fx") ? "https://api-free.deepl.com" : "https://api.deepl.com"))
    .replace(/\/+$/, "");

  const body = new URLSearchParams();
  body.set("target_lang", target.toUpperCase());
  // Preserve the one-line-to-one-line contract; DeepL keeps the input order.
  for (const line of lines) body.append("text", line);

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 25000);
  try {
    const response = await fetch(`${endpoint}/v2/translate`, {
      method: "POST",
      signal: controller.signal,
      headers: {
        Authorization: `DeepL-Auth-Key ${key}`,
        "Content-Type": "application/x-www-form-urlencoded",
      },
      body,
    });
    if (!response.ok) {
      throw new Error(`DeepL responded ${response.status}`);
    }
    const payload = (await response.json()) as Json;
    const translations = payload.translations as Array<Json> | undefined;
    if (!Array.isArray(translations) || translations.length !== lines.length) {
      throw new Error("DeepL returned a different number of lines");
    }
    return translations.map((entry) => String(entry.text ?? ""));
  } finally {
    clearTimeout(timer);
  }
}

export default async function handler(req: Request): Promise<Response> {
  if (req.method === "OPTIONS") return preflight();
  if (req.method !== "POST") return fail("method_not_allowed", "Use POST.", 405);

  const openAiReady = Boolean(openAiKey());
  const deepLReady = Boolean(deepLKey());
  if (!openAiReady && !deepLReady) {
    return fail(
      "not_configured",
      "No translation provider is configured on this server (OPENAI_API_KEY or DEEPL_API_KEY).",
      503,
    );
  }

  let body: Json;
  try {
    body = (await req.json()) as Json;
  } catch {
    return fail("bad_json", "Request body must be JSON.");
  }

  const rawLines = Array.isArray(body.lines) ? body.lines : [];
  if (rawLines.length === 0) return fail("bad_request", "lines must be a non-empty array.");
  if (rawLines.length > MAX_LINES) {
    return fail("too_many_lines", `At most ${MAX_LINES} lines per request.`, 413);
  }

  const lines: string[] = [];
  let totalChars = 0;
  for (const raw of rawLines) {
    const line = cleanText(String(raw ?? ""), MAX_LINE_CHARS);
    totalChars += line.length;
    lines.push(line);
  }
  if (totalChars > MAX_TOTAL_CHARS) {
    return fail("payload_too_large", "Lyrics exceed the per-request size limit.", 413);
  }

  const target = cleanText(body.target as string | null, 24).toLowerCase();
  if (!/^[a-z]{2}(-[a-z]{2})?$/.test(target)) {
    return fail("bad_target", "target must be a language code such as id, en, ja.");
  }

  const requestedEngine = cleanText(body.engine as string | null, 12).toLowerCase();
  const engine = requestedEngine === "deepl" && deepLReady
    ? "deepl"
    : requestedEngine === "openai" && openAiReady
    ? "openai"
    : deepLReady
    ? "deepl"
    : "openai";

  const model = cleanText(body.model as string | null, 64) || "gpt-4o-mini";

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
  const globalCap = Number(Deno.env.get("TRANSLATE_GLOBAL_PER_MINUTE") ?? 240);
  if (!(await allowRequest(supabase, "translate:global", 60, globalCap))) {
    return fail("busy", "The translation service is at capacity. Try again shortly.", 429);
  }
  if (!(await allowRequest(supabase, `translate:${ip}`, 60, 20))) {
    return fail("rate_limited", "Too many translation requests. Try again in a minute.", 429);
  }

  const digest = await sha256(`${engine}\u0000${target}\u0000${model}\u0000${lines.join("\u0000")}`);
  const cacheKey = `translate:${digest}`;
  const cached = await cacheGet<{ lines: string[]; engine: string }>(supabase, cacheKey);
  if (cached && Array.isArray(cached.lines) && cached.lines.length === lines.length) {
    return json({ ok: true, lines: cached.lines, engine: cached.engine, cached: true });
  }

  try {
    const translated = engine === "deepl"
      ? await translateWithDeepL(lines, target)
      : await translateWithOpenAi(lines, target, model);
    await cachePut(supabase, cacheKey, { lines: translated, engine }, CACHE_TTL_SECONDS);
    return json({ ok: true, lines: translated, engine, cached: false });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Translation failed.";
    if (message.endsWith("_not_configured")) {
      return fail("not_configured", "That engine is not configured on this server.", 503);
    }
    console.error("translate failed", message);
    return fail("upstream", message, 502);
  }
}

Deno.serve(handler);
