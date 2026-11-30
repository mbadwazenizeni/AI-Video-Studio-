# Setup Guide

## 1. Build the Android app

Requirements: **Android Studio** (Ladybug or newer), JDK 17 (bundled with Studio), an **arm64** device or emulator running Android 8.0+ (API 26+).

```bash
git clone <this repo> && cd AI-Video-Studio-
./gradlew assembleDebug     # or open the folder in Android Studio and press Run
./gradlew test              # 24 JVM unit tests for the FFmpeg command engine
```

Notes:
- First sync downloads Gradle 8.14.3, AGP 8.13.2, Kotlin 2.4.21 and the FFmpegKit AAR (~90 MB).
- The maintained FFmpegKit free builds ship **arm64-v8a** native libs; the app filters ABIs accordingly (16 KB page-size ready for Google Play).
- `ffmpegFlavor=gpl` (default) → x264/x265 + vidstab stabilization, app is GPL-3.0.
  `ffmpegFlavor=lgpl` → MediaCodec hardware encoders, no GPL components.
- Release builds: configure your own signing config; ProGuard rules are included.

## 2. Supabase backend (already deployed)

> **⚠️ Use a dedicated Supabase project.** The project currently connected
> (`lxhkkseiqfajcildpgmu`) turned out to be a **shared production database** for an
> unrelated business application. An early migration briefly replaced that app's
> shared `on_auth_user_created` trigger; it has since been **fully restored** and the
> stray policies removed. The migration no longer creates a `profiles` table or auth
> trigger, so it is safe on shared projects — but for a clean deployment, create a
> **new, empty Supabase project** and point the app at it (Settings → Advanced backend
> settings). Do not run this backend against another app's production database.

The connected project `lxhkkseiqfajcildpgmu` (eu-west-1) already has:

| Resource | State |
|---|---|
| Migration `ai_video_studio_init` | Applied — projects, ai_jobs, templates, usage_events, RLS |
| Corrective migration `restore_shared_auth_trigger` | Applied — restored the shared project's original auth trigger |
| Storage buckets `media-uploads`, `ai-outputs` | Created, private, per-user folder policies |
| Edge Function `ai-jobs` | ACTIVE, verify_jwt=true |
| Edge Function `templates` | ACTIVE, verify_jwt=true |
| Seed data | 10 viral templates across TikTok / Reels / Shorts / X / CapCut |

The app ships with the project URL + **anon** key as defaults (public client credentials, protected by RLS). To point at a different project: app → Settings → Advanced backend settings, or edit `AppSettings.DEFAULT_SUPABASE_*`.

To redeploy from source elsewhere:

```bash
supabase link --project-ref <ref>
supabase db push                       # applies supabase/migrations/
supabase functions deploy ai-jobs
supabase functions deploy templates
supabase functions deploy suno-callback --no-verify-jwt
```

## 3. Provider secrets (required for AI generation)

Supabase Dashboard → **Edge Functions → Secrets** (or CLI):

```bash
supabase secrets set GROQ_API_KEY=gsk_xxx              # optional — free-tier text tasks (tried first)
supabase secrets set GEMINI_API_KEY=xxx                # optional — free-tier text fallback
supabase secrets set SUNO_API_KEY=xxx                  # optional — music generation: songs + instrumentals (preferred)
supabase secrets set LUMA_API_KEY=luma-api-xxx         # optional — video + image generation (preferred)
supabase secrets set REPLICATE_API_TOKEN=r8_xxx        # image/video/audio fallback; lipsync/TTS; music fallback
supabase secrets set OPENAI_API_KEY=sk-xxx             # optional — text fallback
```

Get a Replicate token at https://replicate.com/account/api-tokens, a free Groq
key at https://console.groq.com/keys, a Gemini key at https://aistudio.google.com/apikey,
a Luma key at https://platform.lumalabs.ai (API Keys), and a Suno key at
https://sunoapi.org/api-key. Without a media provider (Luma or Replicate), media jobs
fail fast with a clear message; offline tools are unaffected.

> **Text tasks** (lyrics, caption translation/restyling, prompt enhancement, viral
> templates) use the first configured provider that succeeds: **Groq → Gemini →
> OpenAI → Replicate**. Groq's free tier means these work even with no
> OpenAI/Replicate credit. A live smoke test generated full lyrics through Groq
> end-to-end. Gemini is a secondary fallback; note its free tier covers text only
> (image/music/voice generation on Gemini requires billing).
>
> **Video + image generation (Luma):** when `LUMA_API_KEY` is set, video
> (prompt/script/audio/photo → video) and image (album covers, screenshot
> restyling, photo edits) jobs route to the **Luma Agents API**
> (`https://agents.lumalabs.ai/v1`, models `ray-3.2` for video and `uni-1` for
> images) ahead of Replicate. Keys with the `luma-api-` prefix belong to this
> Agents API — not the older Dream Machine host. Luma is **pay-as-you-go**: a live
> test confirmed the key authenticates, but the account balance was **0 credits**,
> so generation is rejected with a clear "add funds" message (nothing is charged
> on a rejected submit). Add credits at
> [platform.lumalabs.ai](https://platform.lumalabs.ai) to enable generation.
>
> **Music generation (Suno):** when `SUNO_API_KEY` is set, lyrics → song routes to
> **Suno** (third-party wrapper at `https://api.sunoapi.org`, Bearer auth) ahead of
> the Replicate ACE-Step / MusicGen fallback. With lyrics it sings them (`customMode`,
> genre → `style`); with an empty prompt it produces an instrumental. Default model
> `V6` (override via `SUNO_MODEL`). Suno requires a `callBackUrl`, so `ai-jobs` points
> it at the public `suno-callback` sink and **polls** `record-info` for the finished
> MP3, then persists it to `ai-outputs`. **Pay-as-you-go credits**: a live end-to-end
> test generated a 30-second vocal track (status `SUCCESS`, ~750 KB MP3 persisted to
> storage) at **12 credits per song**. Add credits at
> [sunoapi.org](https://sunoapi.org); insufficient balance surfaces a clear message.
>
> **Billing for media fallback:** without Luma, image/video/audio generation needs
> Replicate credit. A live smoke test confirmed the Replicate key authenticates but
> returned **402 "Insufficient credit"**. Add credit at
> [replicate.com/account/billing](https://replicate.com/account/billing).
> Lip-sync and voiceover (TTS) always use Replicate (Luma/Suno have no equivalent);
> music falls back to Replicate only when Suno is not configured. If the voiceover
> provider is unavailable, script→video still delivers the video without narration.
> The edge function surfaces provider errors verbatim on the job, so the app shows a
> clear message rather than failing silently.

### Model overrides (optional)

Every model is swappable via secrets — no code changes:

| Secret | Default | Used for |
|---|---|---|
| `TEXT_VIDEO_MODEL` | `minimax/video-01` | Prompt/script/audio → video |
| `IMAGE_VIDEO_MODEL` | `wan-video/wan-2.2-i2v-fast` | Photo → video, avatar animation |
| `LIPSYNC_MODEL` | `sync/lipsync-2` | Lip-sync |
| `VIDEO_EDIT_MODEL` | `runwayml/gen4-aleph` | AI effects, video wardrobe change |
| `IMAGE_EDIT_MODEL` | `black-forest-labs/flux-kontext-pro` | Screenshots, photo wardrobe |
| `IMAGE_MODEL` | `black-forest-labs/flux-schnell` | Album covers |
| `SUNO_MODEL` | `V6` | Suno music (songs + instrumentals) when `SUNO_API_KEY` set |
| `MUSIC_MODEL` | `ace-step/ace-step` | Lyrics → song with vocals (Replicate fallback, no Suno) |
| `INSTRUMENTAL_MODEL` | `meta/musicgen` | Instrumentals (Replicate fallback, no Suno) |
| `AUDIO_ENHANCE_MODEL` | `lucataco/resemble-enhance` | AI mastering |
| `TTS_MODEL` | `minimax/speech-02-hd` | Script voiceovers |
| `TEXT_MODEL` | `openai/gpt-4.1-mini` (Replicate-hosted) | Lyrics, translation, prompts, templates |
| `OPENAI_MODEL` | `gpt-4o-mini` | Direct OpenAI text tasks when key present |

## 4. Accounts & auth

- In-app: **Settings → Create account** (email + password, Supabase Auth).
- Email confirmation is ON by default in Supabase; users confirm via email then sign in. To auto-confirm during testing: Dashboard → Authentication → Providers → Email → disable "Confirm email" (or use the connector's `update_auth_config`).
- All user data is isolated by Row-Level Security; storage paths are `<user-id>/<job>/…`.

## 5. First-run checklist

1. Install APK on an arm64 phone.
2. Try an offline tool (e.g. Tools → Compress Video) — works with zero setup.
3. Auto Captions downloads a ~40 MB Vosk model on first use (one time, then fully offline).
4. Add `LUMA_API_KEY` (with credits) or `REPLICATE_API_TOKEN` secret → create an account in-app → AI Studio → Prompt → Video.

## 6. Google Play notes

- targetSdk 36, 16 KB-aligned native libs, adaptive icon, foreground-service type `dataSync` declared.
- GPL build: publish under GPL-3.0 and provide source (this repo). For a closed-source build use `ffmpegFlavor=lgpl` and review `docs/ARCHITECTURE.md` codec notes.
- Add your privacy policy (uploads go to your Supabase + Replicate/OpenAI), data-safety form, and account-deletion flow before production. See **[docs/DISTRIBUTION.md](DISTRIBUTION.md)** for a signing checklist, store-listing draft, privacy-policy template, data-safety table, and the account-deletion requirement.
