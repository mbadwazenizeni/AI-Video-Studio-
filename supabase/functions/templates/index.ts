// AI Video Studio — templates Edge Function
// GET-style listing is handled by PostgREST directly from the app; this
// function refreshes the catalog with AI-researched trending templates.

import { createClient } from "npm:@supabase/supabase-js@2";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { ...CORS, "Content-Type": "application/json" } });
}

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
    if (!user) return json({ error: "Unauthorized" }, 401);

    const body = await req.json().catch(() => ({}));
    const platform = body.platform ?? "tiktok";
    const niche = body.niche ?? "general";

    const token = Deno.env.get("REPLICATE_API_TOKEN");
    if (!token) {
      // No provider configured: return the seeded catalog.
      const { data } = await admin.from("templates").select("*").eq("platform", platform).order("trending_score", { ascending: false }).limit(20);
      return json(data ?? []);
    }

    const res = await fetch(`https://api.replicate.com/v1/models/${Deno.env.get("TEXT_MODEL") ?? "openai/gpt-4.1-mini"}/predictions`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json", Prefer: "wait=55" },
      body: JSON.stringify({
        input: {
          system_prompt: `You are a short-form video strategist. Create 3 currently-trending template concepts for ${platform} in the niche: ${niche}. Output STRICT JSON: an array of objects with keys slug (kebab-case), title, category, trending_score (0-100), spec (object with duration_sec, aspect, hook, beats array, text_style, transition, audio, hashtags array). No markdown fences.`,
          prompt: niche,
          max_tokens: 2500,
        },
      }),
    });
    const pred = await res.json();
    let output: string[] = [];
    if (pred.status === "succeeded") {
      output = Array.isArray(pred.output) ? pred.output : [String(pred.output ?? "")];
    } else if (pred.id) {
      for (let i = 0; i < 12; i++) {
        await new Promise((r) => setTimeout(r, 4000));
        const p = await (await fetch(`https://api.replicate.com/v1/predictions/${pred.id}`, { headers: { Authorization: `Bearer ${token}` } })).json();
        if (p.status === "succeeded") { output = Array.isArray(p.output) ? p.output : [String(p.output ?? "")]; break; }
        if (p.status === "failed") break;
      }
    }

    const raw = output.join("").replace(/```json|```/g, "").trim();
    if (raw) {
      try {
        const templates = JSON.parse(raw);
        const rows = templates.map((t: Record<string, unknown>) => ({
          slug: `${t.slug}-${Date.now().toString(36)}`,
          title: t.title, platform, category: t.category ?? "ai",
          spec: t.spec ?? {}, trending_score: t.trending_score ?? 75,
        }));
        await admin.from("templates").insert(rows);
      } catch { /* fall through to catalog */ }
    }
    const { data } = await admin.from("templates").select("*").eq("platform", platform).order("trending_score", { ascending: false }).limit(20);
    return json(data ?? []);
  } catch (e) {
    return json({ error: String((e as Error).message ?? e) }, 500);
  }
});
