# Architecture

```
┌──────────────────────────── Android app ────────────────────────────┐
│  Compose UI (12 screens, Material 3 dark)                            │
│   Home · Tools · ToolDetail · Editor · AI Studio · AiService         │
│   Projects · Files · Jobs · Player · Settings                        │
│        │ ViewModels (StateFlow)                                      │
│  ┌─────┴───────────────┐   ┌──────────────────────────────────────┐  │
│  │ JobManager (queue)  │   │ Supabase repos (Auth/Postgrest/      │  │
│  │  sequential worker  │   │ Storage/Functions via supabase-kt)   │  │
│  │  progress + history │   └──────────────┬───────────────────────┘  │
│  └────────────────────┘                  │                          │
│  ┌─────┴───────────────────────────┐      │                          │
│  │ Pure-Kotlin command engine      │      │                          │
│  │  CommandBuilder · VideoCommands │      │                          │
│  │  AudioCommands · TextCommands   │      │                          │
│  │  ImageCommands · EditorRenderer │      │                          │
│  └─────┬───────────────────────────┘      │                          │
│  ┌──────────────────────────────────┐    │                          │
│  │ FFmpegRunner (FFmpegKit 8.1.9)   │    │                          │
│  │ MediaProbe · Vosk · ML Kit       │    │                          │
│  └──────────────────────────────────┘    │                          │
│  ProcessingService (foreground, dataSync)│                          │
└──────────────────────────────────────────┼──────────────────────────┘
                                           │ HTTPS (user JWT)
┌──────────────────────── Supabase ────────┼──────────────────────────┐
│  Auth (email) · Postgres + RLS           │                          │
│  Storage: media-uploads / ai-outputs (private, per-uid folders)     │
│  Edge Function ai-jobs ── create/poll/cancel                        │
│     ├─ text tasks → OpenAI direct or Replicate-hosted GPT           │
│     ├─ video → minimax / wan / gen4-aleph                           │
│     ├─ lip-sync → sync/lipsync-2 (2-stage for photos)               │
│     ├─ music → ace-step / musicgen · TTS → minimax/speech-02-hd     │
│     └─ images → flux-kontext-pro / flux-schnell                     │
│  Edge Function templates ── trend refresh                           │
│  tables: profiles · projects · ai_jobs · templates · usage_events   │
└─────────────────────────────────────────────────────────────────────┘
```

## Key decisions

1. **Pure-Kotlin command engine.** Every FFmpeg invocation is built by deterministic, side-effect-free functions (`core/engine`). The Android layer only executes plans. This makes the whole media pipeline unit-testable on the JVM (`app/src/test`) without an emulator.

2. **Data-driven tool catalog.** `ToolCatalog` (45 tools) and `AiCatalog` (14 services) declare inputs, parameters, defaults and output types. One generic `ToolDetailScreen`/`AiServiceScreen` renders any tool — adding a feature is a catalog entry + a builder function, not a new screen.

3. **Sequential job queue + foreground service.** Renders run one at a time (FFmpeg is CPU/RAM heavy), with weighted multi-step progress, cancellation, persistent history, and a `dataSync` foreground notification so long 4K exports survive backgrounding.

4. **On-device AI where it matters.** Captions (Vosk) and person segmentation (ML Kit) run fully offline — privacy-friendly and free. Models download once (~40 MB per language).

5. **Client-side finishing for AI results.** Generated clips arrive at 720p/1080p; the app muxes your audio/voiceover and upscales to true 4K with lanczos — "highest resolution" without paying for 4K generation.

6. **Server-side provider abstraction.** One Edge Function routes all 14 services; every model id is a secret override. Outputs are persisted to Storage so expiring provider URLs never lose results. RLS + per-user storage folders isolate accounts; the service-role key never leaves Supabase.

7. **License switch.** `ffmpegFlavor=gpl|lgpl` in gradle.properties selects the AAR and flips `BuildConfig.FFMPEG_GPL`; builders automatically choose x264/x265 vs MediaCodec encoders and vidstab vs deshake.

## Data flow: offline render
pick (SAF) → import to workspace → probe (FFprobe) → params UI → `JobManager.enqueue` → plan (CommandBuilder / AI pipeline) → FFmpegKit sessions with statistics-driven progress → export file → MediaStore gallery copy → share via FileProvider.

## Data flow: AI generation
sign-in (Supabase Auth) → upload inputs to `media-uploads/<uid>/…` → `ai-jobs.create` (RLS insert + provider dispatch) → app polls `ai-jobs.poll` every 5 s (advances provider prediction & 2-stage pipelines) → output persisted to `ai-outputs` → download → device finishing (mux / loudnorm / 4K) → gallery + share.

## Security
- anon key in-app is public by design; **all** tables have RLS, storage policies scope to `auth.uid()` folder.
- Edge Functions verify JWT (`verify_jwt=true`) and re-check `auth.getUser()`.
- service-role key only exists inside Supabase's injected env; never in the repo or app.
- Provider keys live in Edge Function secrets, never on the device.
