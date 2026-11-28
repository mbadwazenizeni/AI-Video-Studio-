// AI Video Studio — ai-jobs Edge Function
// Dispatches the 14 online AI services to providers (Replicate by default,
// optional direct OpenAI), tracks jobs in public.ai_jobs, and persists outputs
// into the private ai-outputs bucket.
//
// Secrets (Supabase Dashboard → Edge Functions → Secrets):
//   GROQ_API_KEY          (optional — free-tier text tasks; tried first)
//   GEMINI_API_KEY        (optional — free-tier text fallback)
//   LUMA_API_KEY          (optional — Luma Agents API: video + image generation;
//                          preferred over Replicate for video/image when present)
//   SUNO_API_KEY          (optional — Suno music generation; preferred for songs)
//   REPLICATE_API_TOKEN   (image/video/audio generation fallback; audio/lipsync/TTS)
//   OPENAI_API_KEY        (optional — text fallback)
//   *_MODEL               (optional overrides, see MODELS below)
// SUPABASE_URL / SUPABASE_ANON_KEY / SUPABASE_SERVICE_ROLE_KEY are injected automatically.

import { createClient } from "npm:@supabase/supabase-js@2";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const MODELS = {
  textVideo: Deno.env.get("TEXT_VIDEO_MODEL") ?? "minimax/video-01",
  imageVideo: Deno.env.get("IMAGE_VIDEO_MODEL") ?? "wan-video/wan-2.2-i2v-fast",
  lipSync: Deno.env.get("LIPSYNC_MODEL") ?? "sync/lipsync-2",
  videoEdit: Deno.env.get("VIDEO_EDIT_MODEL") ?? "runwayml/gen4-aleph",
  imageEdit: Deno.env.get("IMAGE_EDIT_MODEL") ?? "black-forest-labs/flux-kontext-pro",
  image: Deno.env.get("IMAGE_MODEL") ?? "black-forest-labs/flux-schnell",
  music: Deno.env.get("MUSIC_MODEL") ?? "ace-step/ace-step",
  instrumental: Deno.env.get("INSTRUMENTAL_MODEL") ?? "meta/musicgen",
  audioEnhance: Deno.env.get("AUDIO_ENHANCE_MODEL") ?? "lucataco/resemble-enhance",
  tts: Deno.env.get("TTS_MODEL") ?? "minimax/speech-02-hd",
  text: Deno.env.get("TEXT_MODEL") ?? "openai/gpt-4.1-mini",
};

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...CORS, "Content-Type": "application/json" },
  });
}

// ── Provider helpers ─────────────────────────────────────────────────────────

function replicateToken(): string {
  const token = Deno.env.get("REPLICATE_API_TOKEN");
  if (!token) throw new Error("Backend not configured: add REPLICATE_API_TOKEN in Supabase Edge Function secrets.");
  return token;
}

async function createPrediction(model: string, input: Record<string, unknown>): Promise<{ id: string; status: string }> {
  const res = await fetch(`https://api.replicate.com/v1/models/${model}/predictions`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${replicateToken()}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ input }),
  });
  const data = await res.json();
  if (!res.ok) throw new Error(`Replicate (${model}): ${data.detail ?? data.title ?? res.statusText}`);
  return { id: data.id, status: data.status };
}

async function getPrediction(id: string): Promise<Record<string, unknown>> {
  const res = await fetch(`https://api.replicate.com/v1/predictions/${id}`, {
    headers: { Authorization: `Bearer ${replicateToken()}` },
  });
  if (!res.ok) throw new Error(`Replicate poll failed: ${res.statusText}`);
  return await res.json();
}

async function cancelPrediction(id: string): Promise<void> {
  await fetch(`https://api.replicate.com/v1/predictions/${id}/cancel`, {
    method: "POST",
    headers: { Authorization: `Bearer ${replicateToken()}` },
  });
}

// ── Luma Agents API (video + image) ──────────────────────────────────────────
// Keys with the `luma-api-` prefix belong to the Agents API (ray-3.2 video,
// uni-1 / uni-1-max images) at https://agents.lumalabs.ai/v1 — NOT the older
// Dream Machine host. Pay-as-you-go: a submit with no balance is rejected (402)
// and nothing is charged. Async submit → poll → presigned output URL.

const LUMA_BASE = "https://agents.lumalabs.ai/v1";

function lumaKey(): string | undefined {
  return Deno.env.get("LUMA_API_KEY") || undefined;
}

/** Map the app's platform preset to a Luma-safe aspect ratio. */
function platformAspect(platform: string | undefined): string {
  switch (platform) {
    case "tiktok": case "youtube_shorts": case "instagram_reels": case "instagram_stories":
    case "facebook_reels": case "snapchat": case "whatsapp_status":
    case "instagram_portrait": case "pinterest":
      return "9:16";
    case "instagram_feed": case "x_square":
      return "1:1";
    default:
      return "16:9";
  }
}

/** Submit a Luma generation; returns the generation id. */
async function lumaCreate(body: Record<string, unknown>): Promise<string> {
  const res = await fetch(`${LUMA_BASE}/generations`, {
    method: "POST",
    headers: { Authorization: `Bearer ${lumaKey()}`, "Content-Type": "application/json" },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(30000),
  });
  const data = await res.json();
  if (!res.ok) {
    const detail = typeof data.detail === "string" ? data.detail : JSON.stringify(data.detail ?? data);
    if (res.status === 402 || /insufficient balance/i.test(detail)) {
      throw new Error("Luma account has no credits. Add funds at platform.lumalabs.ai to enable video/image generation.");
    }
    throw new Error(`Luma: ${detail}`);
  }
  return data.id;
}

/** Poll a Luma generation until completed/failed. */
async function lumaGet(id: string): Promise<{ state: string; url?: string; error?: string }> {
  const res = await fetch(`${LUMA_BASE}/generations/${id}`, {
    headers: { Authorization: `Bearer ${lumaKey()}` },
    signal: AbortSignal.timeout(30000),
  });
  const data = await res.json();
  if (!res.ok) {
    const detail = typeof data.detail === "string" ? data.detail : res.statusText;
    throw new Error(`Luma poll: ${detail}`);
  }
  const state = String(data.state ?? "");
  if (state === "completed") return { state, url: data.output?.[0]?.url };
  if (state === "failed") return { state, error: data.failure_reason ?? data.failure_code ?? "generation failed" };
  return { state };
}

// ── Suno (music generation) ──────────────────────────────────────────────────
// Third-party Suno wrapper at https://api.sunoapi.org (Bearer auth). Async:
// POST /api/v1/generate -> taskId; poll GET /api/v1/generate/record-info.
// callBackUrl is required, so we point it at the suno-callback no-op sink and
// poll for results. Pay-as-you-go credits; insufficient balance -> code 429.

const SUNO_BASE = "https://api.sunoapi.org/api/v1";

function sunoKey(): string | undefined {
  return Deno.env.get("SUNO_API_KEY") || undefined;
}

async function sunoCreate(body: Record<string, unknown>): Promise<string> {
  const callBackUrl = `${Deno.env.get("SUPABASE_URL")}/functions/v1/suno-callback`;
  const res = await fetch(`${SUNO_BASE}/generate`, {
    method: "POST",
    headers: { Authorization: `Bearer ${sunoKey()}`, "Content-Type": "application/json" },
    body: JSON.stringify({ ...body, callBackUrl }),
    signal: AbortSignal.timeout(30000),
  });
  const data = await res.json();
  if (!res.ok || data.code !== 200) {
    const msg = String(data.msg ?? res.statusText);
    if (res.status === 429 || data.code === 429 || /insufficient|credit/i.test(msg)) {
      throw new Error("Suno has insufficient credits. Add credits at sunoapi.org to enable music generation.");
    }
    throw new Error(`Suno: ${msg}`);
  }
  return data.data.taskId;
}

async function sunoGet(taskId: string): Promise<{ state: string; url?: string; error?: string }> {
  const res = await fetch(`${SUNO_BASE}/generate/record-info?taskId=${taskId}`, {
    headers: { Authorization: `Bearer ${sunoKey()}` },
    signal: AbortSignal.timeout(30000),
  });
  const data = await res.json();
  if (!res.ok || data.code !== 200) throw new Error(`Suno poll: ${data.msg ?? res.statusText}`);
  const d = data.data ?? {};
  const status = String(d.status ?? "");
  if (status === "SUCCESS" || status === "FIRST_SUCCESS") {
    const track = d.response?.sunoData?.[0];
    const url = track?.audio_url || track?.source_audio_url || track?.stream_audio_url;
    return url ? { state: "completed", url } : { state: "processing" };
  }
  if (["CREATE_TASK_FAILED", "GENERATE_AUDIO_FAILED", "CALLBACK_EXCEPTION", "SENSITIVE_WORD_ERROR"].includes(status)) {
    return { state: "failed", error: d.errorMessage ?? `Suno ${status}` };
  }
  return { state: "processing" };
}

/** OpenAI-compatible chat completion — used for both Groq and OpenAI. */
async function chatCompletion(url: string, key: string, model: string, system: string, user: string): Promise<string> {
  const res = await fetch(url, {
    method: "POST",
    headers: { Authorization: `Bearer ${key}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      model,
      messages: [{ role: "system", content: system }, { role: "user", content: user }],
      temperature: 0.8,
      max_tokens: 4096,
    }),
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error?.message ?? res.statusText);
  return data.choices?.[0]?.message?.content ?? "";
}

/** Google Gemini generateContent — free-tier text fallback. */
async function geminiText(system: string, user: string): Promise<string> {
  const key = Deno.env.get("GEMINI_API_KEY")!;
  const model = Deno.env.get("GEMINI_MODEL") ?? "gemini-flash-latest";
  const res = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "x-goog-api-key": key },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: system }] },
      contents: [{ parts: [{ text: user }] }],
      generationConfig: { temperature: 0.8, maxOutputTokens: 8192, thinkingConfig: { thinkingBudget: 0 } },
    }),
    signal: AbortSignal.timeout(30000),
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error?.message ?? res.statusText);
  const parts = data.candidates?.[0]?.content?.parts ?? [];
  // deno-lint-ignore no-explicit-any
  return parts.filter((p: any) => !p.thought).map((p: any) => p.text ?? "").join("");
}

async function replicateText(system: string, user: string): Promise<string> {
  const res = await fetch(`https://api.replicate.com/v1/models/${MODELS.text}/predictions`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${replicateToken()}`,
      "Content-Type": "application/json",
      Prefer: "wait=55",
    },
    body: JSON.stringify({ input: { prompt: user, system_prompt: system, max_tokens: 2500 } }),
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.detail ?? res.statusText);
  if (data.status === "succeeded") return flattenOutput(data.output).join("");
  // Still running: poll briefly.
  for (let i = 0; i < 12; i++) {
    await new Promise((r) => setTimeout(r, 4000));
    const p = await getPrediction(data.id);
    if (p.status === "succeeded") return flattenOutput(p.output).join("");
    if (p.status === "failed" || p.status === "canceled") throw new Error(`${p.status}: ${p.error ?? ""}`);
  }
  throw new Error("timed out");
}

/**
 * Text generation with automatic provider fallback.
 * Priority: Groq (free tier) → Gemini (free tier) → OpenAI → Replicate. The first
 * configured provider that succeeds wins; model overrides via GROQ_MODEL /
 * GEMINI_MODEL / OPENAI_MODEL.
 */
async function generateText(system: string, user: string): Promise<string> {
  const errors: string[] = [];
  const groqKey = Deno.env.get("GROQ_API_KEY");
  if (groqKey) {
    try {
      return await chatCompletion(
        "https://api.groq.com/openai/v1/chat/completions",
        groqKey,
        Deno.env.get("GROQ_MODEL") ?? "openai/gpt-oss-120b",
        system,
        user,
      );
    } catch (e) { errors.push(`Groq: ${(e as Error).message}`); }
  }
  const geminiKey = Deno.env.get("GEMINI_API_KEY");
  if (geminiKey) {
    try { return await geminiText(system, user); }
    catch (e) { errors.push(`Gemini: ${(e as Error).message}`); }
  }
  const openaiKey = Deno.env.get("OPENAI_API_KEY");
  if (openaiKey) {
    try {
      return await chatCompletion(
        "https://api.openai.com/v1/chat/completions",
        openaiKey,
        Deno.env.get("OPENAI_MODEL") ?? "gpt-4o-mini",
        system,
        user,
      );
    } catch (e) { errors.push(`OpenAI: ${(e as Error).message}`); }
  }
  if (Deno.env.get("REPLICATE_API_TOKEN")) {
    try { return await replicateText(system, user); }
    catch (e) { errors.push(`Text model: ${(e as Error).message}`); }
  }
  throw new Error(errors.length ? errors.join(" | ") : "No text provider configured (add GROQ_API_KEY, OPENAI_API_KEY or REPLICATE_API_TOKEN).");
}

function flattenOutput(output: unknown): string[] {
  if (output == null) return [];
  if (typeof output === "string") return [output];
  if (Array.isArray(output)) return output.flatMap(flattenOutput);
  if (typeof output === "object") {
    const o = output as Record<string, unknown>;
    for (const key of ["url", "video", "audio", "image", "output"]) {
      if (o[key]) return flattenOutput(o[key]);
    }
  }
  return [];
}

// ── Caption utilities ────────────────────────────────────────────────────────

interface Cue { start: number; end: number; text: string }

function parseSrt(content: string): Cue[] {
  const cues: Cue[] = [];
  const blocks = content.replace(/\r\n/g, "\n").split(/\n\s*\n/);
  const ts = (raw: string): number => {
    const parts = raw.trim().replace(",", ".").split(":");
    if (parts.length === 3) return +parts[0] * 3600 + +parts[1] * 60 + parseFloat(parts[2]);
    if (parts.length === 2) return +parts[0] * 60 + parseFloat(parts[1]);
    return parseFloat(parts[0]) || 0;
  };
  for (const block of blocks) {
    const lines = block.trim().split("\n").filter((l) => l.trim());
    const ti = lines.findIndex((l) => l.includes("-->"));
    if (ti < 0 || ti + 1 >= lines.length + 1) continue;
    const times = lines[ti].split("-->");
    if (times.length !== 2) continue;
    cues.push({ start: ts(times[0]), end: ts(times[1].trim().split(" ")[0]), text: lines.slice(ti + 1).join("\n") });
  }
  return cues;
}

function srtTime(t: number): string {
  const ms = Math.max(0, Math.round(t * 1000));
  const h = Math.floor(ms / 3600000), m = Math.floor((ms % 3600000) / 60000);
  const s = Math.floor((ms % 60000) / 1000), r = ms % 1000;
  const p = (n: number, w = 2) => String(n).padStart(w, "0");
  return `${p(h)}:${p(m)}:${p(s)},${p(r, 3)}`;
}

function toSrt(cues: Cue[]): string {
  return cues.map((c, i) => `${i + 1}\n${srtTime(c.start)} --> ${srtTime(c.end)}\n${c.text}\n`).join("\n");
}

function toVtt(cues: Cue[]): string {
  return "WEBVTT\n\n" + cues.map((c) => `${srtTime(c.start).replace(",", ".")} --> ${srtTime(c.end).replace(",", ".")}\n${c.text}\n`).join("\n");
}

const ASS_STYLES: Record<string, { font: string; primary: string; outline: string; size: number; bold: number; border: number; box: number }> = {
  viral_bold: { font: "Arial Black", primary: "&H0000E8FF", outline: "&H00000000", size: 64, bold: 1, border: 4, box: 1 },
  beast_pop: { font: "Impact", primary: "&H00FFFFFF", outline: "&H00000000", size: 72, bold: 1, border: 6, box: 1 },
  neon_glow: { font: "Arial Black", primary: "&H00FFE922", outline: "&H00FFB000", size: 58, bold: 1, border: 2, box: 1 },
  tiktok_box: { font: "Arial", primary: "&H00FFFFFF", outline: "&H00000000", size: 52, bold: 1, border: 0, box: 3 },
  quote_serif: { font: "Georgia", primary: "&H00F0F0F0", outline: "&H00000000", size: 54, bold: 0, border: 2, box: 1 },
  minimal: { font: "Arial", primary: "&H00FFFFFF", outline: "&H64000000", size: 48, bold: 0, border: 1, box: 1 },
};

function toAss(cues: Cue[], styleId: string): string {
  const s = ASS_STYLES[styleId] ?? ASS_STYLES.viral_bold;
  const header = `[Script Info]
Title: AI Video Studio
ScriptType: v4.00+
PlayResX: 1080
PlayResY: 1920
WrapStyle: 0
ScaledBorderAndShadow: yes

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,${s.font},${s.size},${s.primary},${s.primary},${s.outline},&H80000000,${s.bold ? -1 : 0},0,0,0,100,100,0,0,${s.box},${s.border},1,2,60,60,140,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
`;
  const at = (t: number): string => {
    const cs = Math.max(0, Math.round(t * 100));
    const h = Math.floor(cs / 360000), m = Math.floor((cs % 360000) / 6000), sec = Math.floor((cs % 6000) / 100), c = cs % 100;
    const p = (n: number) => String(n).padStart(2, "0");
    return `${h}:${p(m)}:${p(sec)}.${p(c)}`;
  };
  return header + cues.map((c) => `Dialogue: 0,${at(c.start)},${at(c.end)},Default,,0,0,0,,{\\fad(150,150)}${c.text.replace(/\n/g, "\\N")}`).join("\n");
}

// ── Main handler ─────────────────────────────────────────────────────────────

Deno.serve(async (req: Request): Promise<Response> => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS });
  try {
    const url = Deno.env.get("SUPABASE_URL")!;
    const anon = Deno.env.get("SUPABASE_ANON_KEY")!;
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
    const authHeader = req.headers.get("Authorization") ?? "";
    const userClient = createClient(url, anon, { global: { headers: { Authorization: authHeader } } });
    const admin = createClient(url, serviceKey);

    const { data: { user } } = await userClient.auth.getUser();
    if (!user) return json({ error: "Unauthorized — sign in in the app first." }, 401);

    const body = await req.json();
    // Older app builds omit `action` (kotlinx.serialization drops default values),
    // so infer it: a job_id means poll, otherwise create. New builds send it explicitly.
    const action = body.action ?? (body.job_id ? "poll" : "create");

    if (action === "create") {
      if (typeof body.service !== "string" || !body.service.trim()) {
        return json({ error: "Missing 'service' in request" }, 400);
      }
      const { data: job, error } = await userClient.from("ai_jobs").insert({
        user_id: user.id,
        service: body.service,
        title: body.title ?? "",
        prompt: body.prompt ?? "",
        params: body.params ?? {},
        input_paths: body.input_paths ?? [],
        status: "queued",
      }).select().single();
      if (error) throw new Error(error.message);

      try {
        await dispatch(admin, job, user.id);
      } catch (e) {
        await admin.from("ai_jobs").update({ status: "failed", error: String((e as Error).message ?? e) }).eq("id", job.id);
      }
      const { data: fresh } = await admin.from("ai_jobs").select("*").eq("id", job.id).single();
      await admin.from("usage_events").insert({ user_id: user.id, service: body.service, detail: { job_id: job.id } });
      return json(fresh);
    }

    if (action === "poll" || action === "cancel") {
      const { data: job, error } = await userClient.from("ai_jobs").select("*").eq("id", body.job_id).single();
      if (error || !job) return json({ error: "Job not found" }, 404);
      if (action === "cancel") {
        const prov = String(job.provider ?? "");
        if (job.provider_job_id && !prov.startsWith("luma:") && !prov.startsWith("suno:")) await cancelPrediction(job.provider_job_id).catch(() => {});
        await admin.from("ai_jobs").update({ status: "cancelled" }).eq("id", job.id);
        const { data: fresh } = await admin.from("ai_jobs").select("*").eq("id", job.id).single();
        return json(fresh);
      }
      if (!["succeeded", "failed", "cancelled"].includes(job.status) && job.provider_job_id) {
        await advance(admin, job, user.id);
      }
      const { data: fresh } = await admin.from("ai_jobs").select("*").eq("id", job.id).single();
      return json(fresh);
    }

    return json({ error: `Unknown action: ${action}` }, 400);
  } catch (e) {
    return json({ error: String((e as Error).message ?? e) }, 500);
  }
});

// ── Dispatch: route a new job to its provider ───────────────────────────────

// deno-lint-ignore no-explicit-any
async function signedInput(admin: any, path: string): Promise<string> {
  const { data, error } = await admin.storage.from("media-uploads").createSignedUrl(path, 3600);
  if (error) throw new Error(`Input not accessible: ${path}`);
  return data.signedUrl;
}

// deno-lint-ignore no-explicit-any
async function inputText(admin: any, path: string): Promise<string> {
  const { data, error } = await admin.storage.from("media-uploads").download(path);
  if (error) throw new Error(`Cannot read input: ${path}`);
  return await data.text();
}

// deno-lint-ignore no-explicit-any
async function dispatch(admin: any, job: any, uid: string): Promise<void> {
  const params: Record<string, string> = job.params ?? {};
  const inputs: string[] = job.input_paths ?? [];
  const prompt: string = job.prompt ?? "";
  const set = async (patch: Record<string, unknown>) => { await admin.from("ai_jobs").update(patch).eq("id", job.id); };
  const start = async (model: string, input: Record<string, unknown>, extra: Record<string, unknown> = {}) => {
    const pred = await createPrediction(model, input);
    await set({ status: "processing", provider: model, provider_job_id: pred.id, ...extra });
  };
  const luma = lumaKey();
  const startLumaVideo = async (promptText: string, extra: Record<string, unknown> = {}, startFrame?: string) => {
    const video: Record<string, unknown> = { resolution: "720p", duration: "5s" };
    if (startFrame) video.start_frame = { url: startFrame };
    const id = await lumaCreate({ model: "ray-3.2", type: "video", prompt: promptText, aspect_ratio: platformAspect(params.platform), video });
    await set({ status: "processing", provider: "luma:ray-3.2", provider_job_id: id, ...extra });
  };
  const startLumaImage = async (promptText: string, extra: Record<string, unknown> = {}, sourceUrl?: string) => {
    const body: Record<string, unknown> = sourceUrl
      ? { model: "uni-1", type: "image_edit", prompt: promptText, source: { url: sourceUrl } }
      : { model: "uni-1", type: "image", prompt: promptText, aspect_ratio: params.ratio && params.ratio !== "match_input_image" ? params.ratio : "1:1" };
    const id = await lumaCreate(body);
    await set({ status: "processing", provider: "luma:uni-1", provider_job_id: id, ...extra });
  };
  const startLumaVideoEdit = async (promptText: string, sourceUrl: string, extra: Record<string, unknown> = {}) => {
    const id = await lumaCreate({ model: "ray-3.2", type: "video_edit", prompt: promptText, source: { url: sourceUrl }, video: { resolution: "720p", edit: { auto_controls: true } } });
    await set({ status: "processing", provider: "luma:ray-3.2", provider_job_id: id, ...extra });
  };

  switch (job.service) {
    case "prompt_to_video": {
      let finalPrompt = prompt;
      if (params.enhance === "true") {
        finalPrompt = await generateText(
          "You are a cinematic video prompt engineer. Rewrite the user's idea as one vivid, concrete video-generation prompt (max 120 words): subject, action, camera, lighting, mood, style. Output only the prompt.",
          prompt,
        );
      }
      if (luma) {
        await startLumaVideo(finalPrompt, { params: { ...params, enhanced_prompt: finalPrompt } });
      } else {
        await start(MODELS.textVideo, { prompt: finalPrompt, prompt_optimizer: true }, { params: { ...params, enhanced_prompt: finalPrompt } });
      }
      return;
    }
    case "image_audio_to_video": {
      if (!inputs[0]) throw new Error("Upload a picture first");
      const image = await signedInput(admin, inputs[0]);
      const motion = prompt || "cinematic motion, natural camera movement, high quality";
      if (luma) {
        await startLumaVideo(motion, {}, image);
      } else {
        await start(MODELS.imageVideo, { image, prompt: motion });
      }
      return;
    }
    case "text_to_video": {
      const cinematic = await generateText(
        "Convert this script into ONE continuous cinematic video-generation prompt (max 120 words) that captures the whole story visually. Output only the prompt.",
        prompt,
      );
      const extra = { params: { ...params, _stage: "video", _script: prompt, enhanced_prompt: cinematic } };
      if (luma) {
        await startLumaVideo(cinematic, extra);
      } else {
        await start(MODELS.textVideo, { prompt: cinematic, prompt_optimizer: true }, extra);
      }
      return;
    }
    case "audio_to_video": {
      const visual = await generateText(
        "You design music videos. From the user's description, write ONE vivid video-generation prompt (max 110 words) for visuals that match the track's energy. Output only the prompt.",
        prompt || "abstract, rhythmic visuals synced to music",
      );
      if (luma) {
        await startLumaVideo(visual, { params: { ...params, enhanced_prompt: visual } });
      } else {
        await start(MODELS.textVideo, { prompt: visual, prompt_optimizer: true }, { params: { ...params, enhanced_prompt: visual } });
      }
      return;
    }
    case "lip_sync": {
      if (!inputs[0] || !inputs[1]) throw new Error("Upload a face video (or photo) and an audio track");
      const audio = await signedInput(admin, inputs[1]);
      const isImage = /\.(jpg|jpeg|png|webp|heic)$/i.test(inputs[0]);
      if (isImage) {
        const image = await signedInput(admin, inputs[0]);
        await start(MODELS.imageVideo, { image, prompt: prompt || "person talking naturally to camera, subtle head movement, realistic" },
          { params: { ...params, _stage: "animate", _audio_path: inputs[1] } });
      } else {
        const video = await signedInput(admin, inputs[0]);
        await start(MODELS.lipSync, { video, audio, sync_mode: "loop" });
      }
      return;
    }
    case "video_effects": {
      if (!inputs[0]) throw new Error("Upload a video first");
      const video = await signedInput(admin, inputs[0]);
      if (luma) {
        await startLumaVideoEdit(prompt, video);
      } else {
        await start(MODELS.videoEdit, { prompt, video });
      }
      return;
    }
    case "outfit_change": {
      if (!inputs[0]) throw new Error("Upload a video or photo first");
      if (params.target === "photo" || /\.(jpg|jpeg|png|webp|heic)$/i.test(inputs[0])) {
        const image = await signedInput(admin, inputs[0]);
        const editPrompt = `${prompt}. Keep the face, pose and background identical.`;
        if (luma) {
          await startLumaImage(editPrompt, {}, image);
        } else {
          await start(MODELS.imageEdit, { prompt: editPrompt, input_image: image, aspect_ratio: "match_input_image" });
        }
      } else {
        const video = await signedInput(admin, inputs[0]);
        const editPrompt = `Change the person's outfit: ${prompt}. Keep face, body and scene unchanged.`;
        if (luma) {
          await startLumaVideoEdit(editPrompt, video);
        } else {
          await start(MODELS.videoEdit, { prompt: editPrompt, video });
        }
      }
      return;
    }
    case "screenshot_studio": {
      if (!inputs[0]) throw new Error("Upload a screenshot first");
      const image = await signedInput(admin, inputs[0]);
      if (luma) {
        await startLumaImage(prompt, {}, image);
      } else {
        await start(MODELS.imageEdit, { prompt, input_image: image, aspect_ratio: params.ratio ?? "match_input_image" });
      }
      return;
    }
    case "audio_master": {
      if (!inputs[0]) throw new Error("Upload an audio file first");
      const audio = await signedInput(admin, inputs[0]);
      await start(MODELS.audioEnhance, { audio });
      return;
    }
    case "music_from_lyrics": {
      const duration = Math.min(240, Math.max(5, parseInt(params.duration ?? "60", 10) || 60));
      const tags = params.genre ?? "pop, upbeat";
      if (sunoKey()) {
        const model = Deno.env.get("SUNO_MODEL") ?? "V6";
        const hasLyrics = !!prompt.trim();
        const body: Record<string, unknown> = {
          customMode: true,
          instrumental: !hasLyrics,
          model,
          style: tags.slice(0, 1000),
          title: (job.title || "AI Video Studio Track").slice(0, 80),
        };
        // duration is only valid on V5_5 / V6-series models.
        if (["V5_5", "V6", "V6_WILD", "V6_MINI"].includes(model)) body.duration = Math.max(10, duration);
        if (hasLyrics) body.lyrics = prompt.slice(0, 5000);
        const id = await sunoCreate(body);
        await set({ status: "processing", provider: `suno:${model}`, provider_job_id: id });
      } else if (prompt.trim()) {
        await start(MODELS.music, { tags, lyrics: prompt, duration });
      } else {
        await start(MODELS.instrumental, { prompt: tags, duration, model_version: "stereo-large", output_format: "wav" });
      }
      return;
    }
    case "lyrics_studio": {
      const genre = params.genre ?? "Afrobeat";
      const lyrics = await generateText(
        `You are a hit songwriter. Write complete, original ${genre} lyrics with [verse], [pre-chorus], [chorus], [bridge] markers. Strong hook, vivid imagery, singable rhythm. Output only the lyrics with a title on the first line.`,
        prompt,
      );
      if (params.cover === "true") {
        const coverPrompt = await generateText(
          "Write a short album-cover image prompt (max 40 words) for this song: mood, palette, composition, no text. Output only the prompt.",
          lyrics.slice(0, 800),
        );
        if (luma) {
          await startLumaImage(coverPrompt, { text_output: lyrics });
        } else {
          await start(MODELS.image, { prompt: coverPrompt, aspect_ratio: "1:1", output_format: "webp", num_outputs: 1 },
            { text_output: lyrics });
        }
      } else {
        await set({ status: "succeeded", provider: "text", text_output: lyrics });
      }
      return;
    }
    case "translate_captions": {
      if (!inputs[0]) throw new Error("Upload an .srt caption file");
      const raw = await inputText(admin, inputs[0]);
      const target = params.target ?? "Spanish";
      const translated = await generateText(
        `Translate subtitle text into ${target}. STRICT RULES: keep every index number and every timestamp line EXACTLY unchanged; translate only the spoken text lines; keep the same number of blocks and line breaks. Output only the full SRT file.`,
        raw,
      );
      await set({ status: "succeeded", provider: "text", text_output: translated });
      return;
    }
    case "restyle_captions": {
      if (!inputs[0]) throw new Error("Upload an .srt caption file");
      const raw = await inputText(admin, inputs[0]);
      let cues = parseSrt(raw);
      if (cues.length === 0) throw new Error("Could not parse the caption file");
      if (params.punch_up === "true") {
        const joined = cues.map((c) => c.text.replace(/\n/g, " ")).join("\n");
        const punched = await generateText(
          "Punch up these captions for short-form video: tighter hooks, natural emphasis, occasional emoji. Return EXACTLY the same number of lines, one per caption, in order. No numbering.",
          joined,
        );
        const lines = punched.split("\n").filter((l) => l.trim());
        cues = cues.map((c, i) => ({ ...c, text: lines[i] ?? c.text }));
      }
      const format = params.format ?? "ass";
      const out = format === "srt" ? toSrt(cues) : format === "vtt" ? toVtt(cues) : format === "txt" ? cues.map((c) => c.text).join("\n") : toAss(cues, params.style ?? "viral_bold");
      await set({ status: "succeeded", provider: "text", text_output: out });
      return;
    }
    case "viral_templates": {
      const platform = params.platform ?? "tiktok";
      const raw = await generateText(
        `You are a short-form video strategist. Create 3 currently-trending template concepts for ${platform} in the niche: ${prompt || "general"}. Output STRICT JSON: an array of objects with keys slug (kebab-case), title, category, trending_score (0-100), spec (object with duration_sec, aspect, hook, beats array, text_style, transition, audio, hashtags array). No markdown fences.`,
        prompt || "general growth content",
      );
      const cleaned = raw.replace(/```json|```/g, "").trim();
      const templates = JSON.parse(cleaned);
      const rows = templates.map((t: Record<string, unknown>) => ({
        slug: `${t.slug}-${Date.now().toString(36)}`,
        title: t.title, platform, category: t.category ?? "ai",
        spec: t.spec ?? {}, trending_score: t.trending_score ?? 75,
      }));
      await admin.from("templates").insert(rows);
      const summary = rows.map((r: Record<string, unknown>, i: number) => `${i + 1}. ${r.title} (score ${r.trending_score})\n${JSON.stringify(r.spec, null, 2)}`).join("\n\n");
      await set({ status: "succeeded", provider: "text", text_output: summary });
      return;
    }
    default:
      throw new Error(`Unknown service: ${job.service}`);
  }
}

// ── Advance: poll a provider prediction and progress pipelines ──────────────

// deno-lint-ignore no-explicit-any
async function advance(admin: any, job: any, uid: string): Promise<void> {
  const params: Record<string, string> = job.params ?? {};
  const set = async (patch: Record<string, unknown>) => { await admin.from("ai_jobs").update(patch).eq("id", job.id); };

  // Resolve the provider output URL, branching on the provider prefix.
  let first: string | undefined;
  let outputs: string[];
  if (String(job.provider ?? "").startsWith("luma:")) {
    const g = await lumaGet(job.provider_job_id);
    if (g.state === "failed") {
      await set({ status: "failed", error: `Luma: ${g.error ?? "generation failed"}` });
      return;
    }
    if (g.state !== "completed") {
      await set({ status: "processing" });
      return;
    }
    first = g.url;
    outputs = first ? [first] : [];
  } else if (String(job.provider ?? "").startsWith("suno:")) {
    const g = await sunoGet(job.provider_job_id);
    if (g.state === "failed") {
      await set({ status: "failed", error: `Suno: ${g.error ?? "generation failed"}` });
      return;
    }
    if (g.state !== "completed") {
      await set({ status: "processing" });
      return;
    }
    first = g.url;
    outputs = first ? [first] : [];
  } else {
    const pred = await getPrediction(job.provider_job_id);
    const status = String(pred.status);
    if (status === "failed" || status === "canceled") {
      await set({ status: "failed", error: String(pred.error ?? `Provider ${status}`) });
      return;
    }
    if (status !== "succeeded") {
      await set({ status: "processing" });
      return;
    }
    outputs = flattenOutput(pred.output);
    first = outputs[0];
  }
  if (!first) {
    await set({ status: "failed", error: "Provider returned no output" });
    return;
  }

  // Two-stage pipelines.
  if (job.service === "lip_sync" && params._stage === "animate") {
    const audio = await signedInput(admin, params._audio_path);
    const next = await createPrediction(MODELS.lipSync, { video: first, audio, sync_mode: "loop" });
    await set({ provider: MODELS.lipSync, provider_job_id: next.id, params: { ...params, _stage: "lipsync" } });
    return;
  }
  if (job.service === "text_to_video" && params._stage === "video" && params.voiceover === "true") {
    const script = (params._script ?? job.prompt ?? "").slice(0, 4500);
    try {
      const next = await createPrediction(MODELS.tts, { text: script, voice_id: "Friendly_Person" });
      await set({ provider: MODELS.tts, provider_job_id: next.id, params: { ...params, _stage: "voiceover", _video_url: first } });
    } catch {
      // Voiceover provider unavailable — deliver the finished video without narration.
      const videoUrl = await persist(admin, uid, job.id, first, "mp4");
      await set({ status: "succeeded", output_url: videoUrl, output_urls: [videoUrl] });
    }
    return;
  }
  if (job.service === "text_to_video" && params._stage === "voiceover") {
    const videoUrl = await persist(admin, uid, job.id, params._video_url, "mp4");
    const audioUrl = await persist(admin, uid, job.id, first, "mp3");
    await set({ status: "succeeded", output_url: videoUrl, output_urls: [videoUrl, audioUrl] });
    return;
  }

  const ext = guessExt(job.service, first);
  const persisted = await persist(admin, uid, job.id, first, ext);
  const patch: Record<string, unknown> = { status: "succeeded", output_url: persisted, output_urls: outputs };
  if (job.service === "lyrics_studio" && job.text_output) patch.text_output = job.text_output;
  await set(patch);
}

function guessExt(service: string, url: string): string {
  const clean = url.split("?")[0];
  const m = clean.match(/\.([a-z0-9]{2,5})$/i);
  if (m) return m[1].toLowerCase();
  if (["music_from_lyrics", "audio_master"].includes(service)) return "mp3";
  if (["lyrics_studio", "screenshot_studio"].includes(service)) return "webp";
  return "mp4";
}

/** Copy a provider output into ai-outputs so it survives URL expiry. */
// deno-lint-ignore no-explicit-any
async function persist(admin: any, uid: string, jobId: string, url: string, ext: string): Promise<string> {
  try {
    const res = await fetch(url);
    if (!res.ok) return url;
    const bytes = new Uint8Array(await res.arrayBuffer());
    if (bytes.byteLength > 90 * 1024 * 1024) return url; // too big for edge memory: keep provider URL
    const path = `${uid}/${jobId}/output_${Date.now()}.${ext}`;
    const { error } = await admin.storage.from("ai-outputs").upload(path, bytes, { contentType: guessMime(ext), upsert: true });
    if (error) return url;
    const { data } = await admin.storage.from("ai-outputs").createSignedUrl(path, 7 * 24 * 3600);
    return data?.signedUrl ?? url;
  } catch {
    return url;
  }
}

function guessMime(ext: string): string {
  switch (ext) {
    case "mp4": return "video/mp4";
    case "webm": return "video/webm";
    case "mp3": return "audio/mpeg";
    case "wav": return "audio/wav";
    case "webp": return "image/webp";
    case "png": return "image/png";
    case "jpg": case "jpeg": return "image/jpeg";
    default: return "application/octet-stream";
  }
}
