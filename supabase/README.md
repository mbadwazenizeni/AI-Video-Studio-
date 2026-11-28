# Supabase backend

> **⚠️ Deploy to a dedicated, empty Supabase project.** The project currently wired
> into the app (`lxhkkseiqfajcildpgmu`) is a shared production database for another
> application. The schema here no longer touches `profiles` or auth triggers, so it
> is safe on shared projects, but a clean deployment deserves its own project.

Deployed to project `lxhkkseiqfajcildpgmu` (eu-west-1):

- **Migration** `ai_video_studio_init` — `projects`, `ai_jobs`, `templates`, `usage_events`; RLS on every table; `media-uploads` + `ai-outputs` private buckets with per-user folder policies; 10 seeded viral templates; `updated_at` triggers. (No `profiles` table or auth trigger — the app uses `auth.users` directly.)
- **Corrective migration** `restore_shared_auth_trigger` — restored the shared project's original `handle_new_user` provisioning trigger after an early migration replaced it.
- **Edge Function `ai-jobs`** (verify_jwt) — create / poll / cancel for all 14 AI services; Luma Agents API (video + image) preferred when configured, Replicate fallback + optional OpenAI/Groq/Gemini text; two-stage lip-sync and voiceover pipelines; outputs persisted to `ai-outputs` with 7-day signed URLs.
- **Edge Function `templates`** (verify_jwt) — AI trend refresh into the templates catalog.

## Required secret

```bash
supabase secrets set LUMA_API_KEY=luma-api-xxx  # video + image generation (preferred)
supabase secrets set REPLICATE_API_TOKEN=r8_xxx # media fallback; lipsync/TTS/music
# optional:
supabase secrets set GROQ_API_KEY=gsk_xxx      # free-tier text tasks (tried first)
supabase secrets set GEMINI_API_KEY=xxx        # free-tier text fallback
supabase secrets set OPENAI_API_KEY=sk-xxx     # text fallback
```

Or: Supabase Dashboard → Edge Functions → Secrets.

**Text tasks** (lyrics, captions, prompt enhancement, templates) fall back across
**Groq → Gemini → OpenAI → Replicate**, so they work on Groq's free tier with no paid
credit. Gemini's free tier covers text only; its image/music/voice models need billing.

**Video + image generation** routes to the **Luma Agents API**
(`https://agents.lumalabs.ai/v1`, `ray-3.2` video / `uni-1` images) when `LUMA_API_KEY`
is set, ahead of Replicate. `luma-api-` keys belong to this Agents API, not the older
Dream Machine host. Luma is pay-as-you-go — a live test verified the key authenticates
but the balance was 0 credits, so generation is rejected with a clear "add funds at
platform.lumalabs.ai" message (nothing charged on a rejected submit). Without Luma,
media falls back to Replicate, which also needs credit (live test: 402 "Insufficient
credit"). Lip-sync, TTS and music always use Replicate.

## Redeploy from source

```bash
supabase link --project-ref <your-ref>
supabase db push
supabase functions deploy ai-jobs
supabase functions deploy templates
```

Model ids are overridable via `*_MODEL` secrets — see `docs/SETUP.md`.
