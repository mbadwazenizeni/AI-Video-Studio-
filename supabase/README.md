# Supabase backend

Deployed to project `lxhkkseiqfajcildpgmu` (eu-west-1):

- **Migration** `ai_video_studio_init` — `profiles`, `projects`, `ai_jobs`, `templates`, `usage_events`; RLS on every table; `media-uploads` + `ai-outputs` private buckets with per-user folder policies; 10 seeded viral templates; auto profile + updated_at triggers.
- **Edge Function `ai-jobs`** (verify_jwt) — create / poll / cancel for all 14 AI services; Replicate + optional OpenAI; two-stage lip-sync and voiceover pipelines; outputs persisted to `ai-outputs` with 7-day signed URLs.
- **Edge Function `templates`** (verify_jwt) — AI trend refresh into the templates catalog.

## Required secret

```bash
supabase secrets set REPLICATE_API_TOKEN=r8_xxx
# optional:
supabase secrets set OPENAI_API_KEY=sk-xxx
```

Or: Supabase Dashboard → Edge Functions → Secrets.

## Redeploy from source

```bash
supabase link --project-ref <your-ref>
supabase db push
supabase functions deploy ai-jobs
supabase functions deploy templates
```

Model ids are overridable via `*_MODEL` secrets — see `docs/SETUP.md`.
