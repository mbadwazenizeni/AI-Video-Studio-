# AI Video Studio 🎬✨

A complete **Android video & audio studio** — 45+ offline editing tools powered by FFmpeg and on-device AI, plus 14 online generative-AI services backed by Supabase. Export up to **4K Ultra HD** for YouTube, Facebook, Instagram, X/Twitter, TikTok, Snapchat, LinkedIn, Pinterest, WhatsApp and CapCut-style workflows.

> **Status:** full source, ready to build. Open in Android Studio → Run. The Supabase backend (database, storage, Edge Functions) is already deployed to the connected project.

---

## What's inside

| Layer | Tech |
|---|---|
| App | Kotlin 2.4 · Jetpack Compose (Material 3) · MVVM · minSdk 26 / targetSdk 36 |
| Offline engine | FFmpeg via maintained **FFmpegKit 8.1.9** (`dev.ffmpegkit-maintained`) |
| On-device AI | **Vosk** speech recognition (captions) · **ML Kit** selfie segmentation (backgrounds) |
| Playback | AndroidX Media3 (ExoPlayer) |
| Online AI | **Supabase** — Auth, Postgres + RLS, Storage, Edge Functions → Groq / Luma / Suno / Replicate |
| Fonts | Anton, Bebas Neue, Archivo Black, Montserrat (SIL OFL, bundled) |

## Offline services (no internet needed)

Every item from the spec, plus the ones that were missing:

- **A** Convert video/audio formats — MP4, MKV, WebM, MOV, AVI, HEVC, GIF · MP3, M4A, WAV, OGG, Opus, FLAC, AIFF
- **B** Aspect-ratio & **4K UHD** reframing for every platform (fit/blur-bars, crop, stretch)
- **C** Add / replace / mix / remove audio in videos
- **D** Video & audio volume (0–4×)
- **E** **AI auto-captions** (offline speech recognition) + SRT/ASS burn-in with 12 viral styles
- **F** On-device AI editing: captions, background studio, stabilization, denoise
- **G** Background **remove / blur / replace** (ML Kit segmentation) + green-screen key
- **H** Trim · join (with transitions) · split · extend/loop — video **and** audio
- **I** Extract audio from video
- **J** Text & quotes with trending fonts (MrBeast-pop, neon, karaoke, typewriter…)
- **K** Compress video (CRF or target MB) & audio (bitrate)
- **L** File manager with **cut / copy / paste** / rename / delete / share
- **M** Photos → video (Ken Burns, transitions, music)
- **N** Picture-in-picture overlays (video/image/audio)
- **O** Photo effects — cinematic, VHS, noir, cyberpunk, sketch, golden hour…
- **P** Voice changer — deep, chipmunk, robot, alien, telephone, nightcore, slowed+reverb…
- **Q** Bass · treble · echo for audio and video
- **R** Fade in/out for audio and video

**Extras included:** speed ramp (0.25–4×), reverse, rotate/flip, crop, stabilize, denoise, color grading, watermark/logo, video→GIF, frame extraction, thumbnail grabber, EBU R128 loudness normalize, silence removal, audio mixing, waveform music videos, quote-card videos, multi-clip **timeline editor** with audio tracks, text & overlays.

## Online AI services (Supabase)

- **A** Photos + audio → video (up to 4K via on-device upscale)
- **B** Prompt → video (with AI prompt enhancement)
- **C** Lip-sync animation (video or photo + audio, two-stage pipeline)
- **D** Caption translation (50+ languages, timing preserved)
- **E** Script → video (+ optional AI voiceover, auto-muxed)
- **F** AI screenshot studio (restyle/mockup)
- **G** Audio → music video (auto-muxed with your track)
- **H** AI audio mastering (enhance + broadcast loudness)
- **I** Generative video effects (Runway Gen-4 Aleph)
- **J** Lyrics writing + album cover generation
- **K** Lyrics → full song with vocals **or** instrumental (**Suno**; ACE-Step / MusicGen fallback)
- **L** Caption restyling → SRT / VTT / styled ASS / text
- **M** Viral template studio (seeded catalog + AI-refreshed trends)
- **N** AI wardrobe change for videos & photos

## Quick start

```bash
# 1. Open the project in Android Studio (Ladybug+) and let Gradle sync, or:
./gradlew assembleDebug          # APK → app/build/outputs/apk/debug/
./gradlew test                   # JVM unit tests for the command engine

# 2. Run on an arm64 device/emulator (Android 8.0+).

# 3. In the app: Settings → Create account (Supabase Auth) → use AI Studio.
```

**Prebuilt APKs (no Android Studio needed):** every push to `main`/`arena/**` publishes a rolling
[`latest-debug`](../../releases/tag/latest-debug) release — download `AI-Video-Studio.apk` on an
Android 8.0+ (arm64) phone and allow installs from your browser. For a **pinned** tester build that
later pushes won't overwrite, push a version tag (`git tag v1.0.0 && git push origin v1.0.0`); CI
publishes a release named after the tag. Both are debug-signed; see [docs/ROADMAP.md](docs/ROADMAP.md)
for what is and isn't device-verified.

**Backend already deployed** to Supabase project `lxhkkseiqfajcildpgmu`:
- Migration `ai_video_studio_init` (tables, RLS, buckets, 10 seeded viral templates)
- Edge Functions `ai-jobs` and `templates` (ACTIVE, JWT-verified) + `suno-callback` (public no-op sink for Suno)

**Secrets to add:** Supabase Dashboard → Edge Functions → Secrets → `SUNO_API_KEY` (from sunoapi.org, pay-as-you-go credits) for **music generation** — songs with vocals or instrumentals, preferred when present. `LUMA_API_KEY` (from platform.lumalabs.ai, pay-as-you-go) for video + image generation — preferred when present; or `REPLICATE_API_TOKEN` (from replicate.com/account/api-tokens) as the media fallback and for lip-sync/TTS. Optional: `GROQ_API_KEY` (free tier from console.groq.com/keys) powers text tasks — lyrics, captions, prompt enhancement, templates — with no paid credit; `GEMINI_API_KEY` (aistudio.google.com/apikey) and `OPENAI_API_KEY` are text fallbacks. See [docs/SETUP.md](docs/SETUP.md).

## Repo layout

```
├── app/                          # Android app (Compose UI + engines + data)
│   └── src/main/java/com/aivideostudio/app/
│       ├── core/model/           # Tool & AI catalogs, presets, projects (pure Kotlin)
│       ├── core/engine/          # FFmpeg command builders, ASS/SRT, editor renderer (pure Kotlin)
│       ├── engine/               # FFmpegKit runner, FFprobe, Vosk, ML Kit, fonts
│       ├── data/                 # Job queue, settings, projects, media I/O, Supabase repos
│       ├── service/              # Foreground processing service
│       └── ui/                   # Theme, navigation, 12 screens
├── supabase/
│   ├── migrations/0001_init.sql  # Schema + RLS + storage + seed (deployed)
│   ├── functions/ai-jobs/        # 14-service AI dispatcher (deployed)
│   ├── functions/templates/      # Trending template refresh (deployed)
│   └── functions/suno-callback/  # Public no-op sink for Suno callbacks (deployed)
├── preview/                      # Interactive web design-preview of the app
├── docs/                         # FEATURES · ARCHITECTURE · SETUP
└── tools/validate_syntax.py      # tree-sitter syntax gate (no SDK needed)
```

## Docs

- [docs/FEATURES.md](docs/FEATURES.md) — every feature → exact engine command / AI provider
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — how the pieces fit together
- [docs/ROADMAP.md](docs/ROADMAP.md) — audited gap analysis + prioritized plan toward CapCut-class editing
- [docs/SETUP.md](docs/SETUP.md) — build, backend, provider keys, Play Store notes

## License

GPL-3.0 (default FFmpeg GPL build with x264/x265/vidstab). A LGPL flavor is one property away: set `ffmpegFlavor=lgpl` in `gradle.properties` — the engine automatically switches to MediaCodec encoders. Bundled fonts are SIL OFL (licenses in `app/src/main/assets/licenses/`).
