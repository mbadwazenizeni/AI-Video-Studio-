# Roadmap — toward CapCut-class editing & creation

**Audit basis:** `main` @ `2f98c5b` (PRs #1–#26 merged), branch `arena/d0d7fc2f-ai-video-studio`.
**Method:** read-only code audit of the editor UI, timeline model, render engine, persistence, job queue, tests and CI. Every gap cites `file:line`. No Android SDK/emulator exists in this environment, so nothing here is device-verified; items marked **verify on device** need a phone before they can be called done.

> **If we do only three things:** (1) real-time composite preview, (2) the split + keyframe edit loop, (3) export-snapshot and autosave data-safety fixes. Those three close most of the felt gap with CapCut. Everything else below is ordered to support them.

---

## 1. What is already solid

Credit where due — the merged work is a real foundation, not a toy:

| Capability | Evidence |
|---|---|
| Pure-Kotlin, side-effect-free FFmpeg command engine; 33 JVM tests | `core/engine/*`, `CommandBuilderTest.kt` |
| Multi-track timeline (video / audio / text / overlay) with drag, zoom, waveforms, playhead | `ui/components/TimelineTracks.kt`, `engine/WaveformRepository.kt` |
| Trim handles, per-clip speed / volume / fade / look; per-boundary transitions with overlap-aware timing | `EditorScreen.kt:617–660`, `core/model/TimelineTiming.kt`, `VideoCommands.joinWithTransitions` |
| Undo / redo (40 snapshots, gesture-grouped sliders) | `EditorScreen.kt:139–187` |
| SRT / VTT import + export with cue validation | `TextCommands.parseSubtitles/toSrt/toVtt`, `EditorScreen.kt:273–329` |
| Draft preview render + final export; platform presets up to 4K; GPL/LGPL encoder switch | `EditorRenderer.kt`, `PlatformPreset.kt`, `FfmpegUtils.videoEncoder` |
| Atomic project persistence (tmp + `ATOMIC_MOVE`) | `ProjectStore.kt:73–92` |
| Sequential job queue, foreground service, cancellation, persistent history | `JobManager.kt`, `ProcessingService.kt` |
| On-device AI: Vosk captions, ML Kit person segmentation | `engine/CaptionEngine.kt`, `engine/SegmentationEngine.kt` |
| Server-side AI providers (Groq / Gemini / Suno / Luma), keys never in APK | `supabase/functions/ai-jobs`, PRs #4–#5 |

The architecture choices (pure command engine, data-driven catalogs, sequential queue) are the right ones. The gaps below are about **depth and correctness**, not about tearing this down.

---

## 2. The honest gap vs CapCut

CapCut's moat is not feature count — it is a **frictionless, real-time edit loop**: you see the composite as you scrub, split with one tap, animate anything with keyframes, and export exactly what you saw. Today our editor is a **form-driven offline renderer**: you adjust sliders, then press "Render full-edit preview" and wait for an FFmpeg job to see the result. That single architectural difference is the biggest felt gap. The second is the absence of the two most-used edit operations (split-at-playhead, keyframes). The third is a set of small correctness bugs that can silently lose work or produce output that differs from what the user clicked.

---

## 3. P0 — Correctness & data safety (small PRs, do first)

These are bugs, not features. Each is independently shippable with a JVM test.

### P0.1 Export / preview must render a snapshot, not the live project
- **Problem:** `enqueueProjectExport(project)` / `enqueueProjectPreview(project)` store only `projectId` (`JobManager.kt:107,124`). At execution time `processJob` re-reads the live project (`JobManager.kt:173`). The editor stays fully editable during a queued/running export (only the export button is hidden, `EditorScreen.kt:886–892`; all sliders remain live). Any edit between enqueue and execution changes the rendered output, and progress duration is computed from the mutated project.
- **Fix:** serialize the `Project` into the job at enqueue time (e.g. `params["projectSnapshot"]` or a dedicated field on `MediaJob`); `processJob` deserializes that snapshot instead of `byId`. Keep `projectId` only for history labeling.
- **Acceptance:** enqueue export → edit a clip → output matches the enqueue-time state; JVM test asserts snapshot isolation.
- **Effort:** S.

### P0.2 Flush the debounced autosave on exit
- **Problem:** `persist()` cancels the pending save and delays 350 ms (`EditorScreen.kt:189–196`). Navigating back within 350 ms of the last edit cancels `viewModelScope` and loses that edit. There is no flush on back navigation or `ON_STOP`.
- **Fix:** expose `flushSave()` on the ViewModel; call it from the back-button handler and a `Lifecycle.Event.ON_STOP` observer; make `ProjectStore.save` idempotent under the existing mutex.
- **Acceptance:** edit → immediately press back → reopen project → edit is present. JVM test for the flush path; **verify on device** for lifecycle.
- **Effort:** S.

### P0.3 Survive a corrupt `projects.json`
- **Problem:** `ProjectStore.init` wraps decode in `runCatching` (`ProjectStore.kt:27–33`). Corrupt JSON silently yields an empty list; the next save overwrites the file → total project loss with no warning.
- **Fix:** on decode failure, rename the bad file to `projects.json.corrupt-<ts>`, keep an empty in-memory list, and surface a recoverable error to the UI. Never overwrite the corrupt backup.
- **Acceptance:** inject malformed JSON → app starts, backup file exists, user sees a notice; JVM test.
- **Effort:** S.

### P0.4 Cancel only the target job's FFmpeg session
- **Problem:** `JobManager.cancel(jobId)` calls `FFmpegRunner.cancelCurrent()` unconditionally (`JobManager.kt:134–140`). `cancelCurrent` kills whatever session is active (`FFmpegRunner.kt:27–30`). Cancelling a **queued** job therefore kills the **running** job's render.
- **Fix:** only call `cancelCurrent()` when `jobId` is the currently running job; for queued jobs, mark cancelled and let the queue skip them (`processJob` already checks status at `JobManager.kt:160`).
- **Acceptance:** with job A running and job B queued, cancel B → A completes; JVM test with a fake runner.
- **Effort:** S.

### P0.5 Add `Project.schemaVersion` + a migration hook now
- **Problem:** `Project` has no version field (`Project.kt:7–18`) and the store uses `ignoreUnknownKeys = true` (`ProjectStore.kt:22`). Future model changes will silently drop fields or fail decode with no migration path.
- **Fix:** add `schemaVersion: Int = 1`; on load, run an explicit `migrate(from, to)` chain; reject forward-incompatible versions with a clear message instead of silent data loss. Do this while the model is still small.
- **Acceptance:** v1 fixture loads; unknown future version surfaces an error; JVM round-trip test.
- **Effort:** S.

---

## 4. P1 — Core editing parity (the CapCut loop)

### P1.1 Split at playhead, duplicate, ripple delete
- **Problem:** the most-used edit action is missing. `EditorViewModel` has `updateClip`, `removeClip`, `moveClip` (`EditorScreen.kt:227–246`) but no `splitClip`. `VideoCommands.split` (`VideoCommands.kt:153`) is parts-based for the standalone tool, not playhead-based.
- **Fix:** `splitClip(id, atTimelineSec)` → two `TimelineClip`s with adjusted `trimStart/trimEnd`, preserving speed/look/transition; `duplicateClip(id)`; ripple-delete option that closes the gap and shifts downstream timing via `TimelineTiming`.
- **Acceptance:** split a 10 s clip at 4 s → 4 s + 6 s clips, total duration unchanged, undo restores; JVM tests for the timing math.
- **Effort:** M.

### P1.2 Real-time composite preview (the architectural centerpiece)
- **Problem:** `EditorClipPreview` plays only the selected clip via ExoPlayer (`EditorScreen.kt:993–1065`) — no audio tracks, text, overlays or transitions. Seeing the full edit requires a render job (`JobManager.enqueueProjectPreview`). This is the single biggest UX gap vs CapCut.
- **Fix (phased):**
  1. **Short term:** composite preview with Media3 `Transformer`/`Composition` for the common case (cuts + trims + speed + audio mix + static overlays), falling back to the FFmpeg draft render for unsupported effects. Keep the existing draft button as "high-fidelity preview".
  2. **Medium term:** a GL surface compositor (or Media3 `Effect` chain) that renders the timeline graph in real time while scrubbing, sharing the same timing model (`TimelineTiming`) so preview and export agree.
- **Acceptance:** scrub a 3-clip + music + title timeline and see the composite without a render job; preview/export parity test on a golden project; **verify on device** for frame rate.
- **Effort:** XL. This is the headline investment.

### P1.3 Keyframe animation
- **Problem:** overlay/text position, scale and opacity are static (`Project.kt:58–78`); there is no keyframe model and no per-time expressions in the renderer. CapCut's signature feature is absent.
- **Fix:** add `keyframes: List<Keyframe>` (time, property, value, easing) to `TimelineOverlay`/`TimelineText`/`TimelineClip`; a pure-Kotlin interpolator; renderer emits per-time FFmpeg expressions (`overlay=x='...':y='...'`, `drawtext` alpha, `scale` via `zoompan`/`scale` eval). Preview interpolator shares the same code.
- **Acceptance:** animate an overlay from left to right over 2 s; export matches preview at sampled timestamps; JVM interpolator tests.
- **Effort:** L.

### P1.4 Free transform for overlays & text
- **Problem:** overlays support only 5 anchor positions + scale + opacity (`Project.kt:69–78`, `FfmpegUtils.overlayXY`); text only top/center/bottom. No x/y/rotation, no on-canvas drag.
- **Fix:** normalized `x, y, rotation` fields; on-canvas drag/pinch/rotate handles in the preview; renderer maps to `overlay`/`rotate`/`drawtext` x/y. Keep anchors as presets that set x/y.
- **Acceptance:** drag an overlay anywhere; rotation renders correctly; **verify on device** for gesture feel.
- **Effort:** L.

### P1.5 Speed curves, reverse, freeze frame in the editor
- **Problem:** `clip.speed` is constant (0.25–4×). `VideoCommands.reverse` (`VideoCommands.kt:191`) exists as a standalone tool but is not wired into the timeline; no freeze frame, no speed ramp.
- **Fix:** per-clip `reverse: Boolean`, `freezeAtSec: Double?`, and a `speedCurve: List<SpeedPoint>`; renderer builds `setpts`/`atempo` chains (reverse needs a pre-pass or `reverse` filter with bounded memory). Start with reverse + freeze; curves after keyframes land.
- **Acceptance:** reverse a clip, freeze 1 s, export duration correct; JVM command tests; **verify on device** for memory on 4K reverse.
- **Effort:** M (reverse/freeze), L (curves).

### P1.6 Audio: ducking, per-track cleanup, volume automation
- **Problem:** audio tracks have volume/fade/trim but no ducking under voice, no per-track noise reduction, no volume keyframes. `AudioCommands` has `loudnorm`/`denoise`/`voiceChange` as standalone tools only.
- **Fix:** `ducking: Boolean` on music tracks (sidechaincompress against voice), per-track `denoise`/`loudnorm` toggles, volume keyframes reusing P1.3.
- **Acceptance:** music ducks under a voice track; exported loudness within target; JVM filter-graph tests.
- **Effort:** M.

### P1.7 Export controls + two quality bugs
- **Problem A:** editor export is always MP4/H.264 "high" with fixed CRF (`EditorRenderer.kt:35–36`, `FfmpegUtils.videoEncoder`); no codec/quality/resolution override. The size estimate uses `PlatformPreset.videoBitrateKbps` (`EditorScreen.kt:437`) but the encoder uses CRF, so the estimate can be far off.
- **Problem B:** `joinWithTransitions` hardcodes `"balanced"` quality even for final export (`VideoCommands.kt:147`) — a project with transitions exports at lower quality than one without.
- **Problem C:** `FIT_PAD` is labeled "Fit (blur bars)" (`PlatformPreset.kt:52`) and `VideoCommands.resize` uses `blurPadComplex`, but `EditorRenderer` maps `FIT_PAD → FIT_BLACK` (`EditorRenderer.kt:65`) — the editor silently renders black bars instead of blur bars.
- **Fix:** add export settings (codec H.264/HEVC, quality slider, resolution override) to the project; thread quality through `joinWithTransitions`; make `FIT_PAD` use `blurPadComplex` in the editor (or rename the label to match reality — pick one and be consistent). Base the size estimate on the actual encoder settings.
- **Acceptance:** HEVC export plays; transition project exports at chosen quality; blur-bar mode shows blur bars; JVM tests for each.
- **Effort:** M.

### P1.8 AI → timeline handoff
- **Problem:** `AiServiceScreen` results offer only Open/Share (`AiServiceScreen.kt:386–397`); there is no "Add to timeline" button. For an app named *AI Video Studio*, generated media should flow straight into the editor.
- **Fix:** "Add to editor" action on AI results and tool outputs → creates/appends to a project via `ProjectStore` + `EditorViewModel.addClips/addAudio/addOverlay`; navigate to the editor with the new clip selected.
- **Acceptance:** generate a clip → one tap → it appears on the timeline; **verify on device**.
- **Effort:** S.

### P1.9 Snapping, magnetic timeline, haptics
- **Problem:** drag is free-form with no snapping to playhead/clip edges (`TimelineTracks.kt`), no ripple/magnetic mode, no haptic feedback.
- **Fix:** snap targets (playhead, clip boundaries, ruler ticks) within a px threshold; optional magnetic mode; `HapticFeedback` on snap/drop.
- **Acceptance:** dragging a block near a clip edge snaps; toggle magnetic mode; **verify on device**.
- **Effort:** M.

---

## 5. P2 — Pro creation & polish

| Item | Gap & evidence | Approach | Effort |
|---|---|---|---|
| **P2.1 Manual color + LUT** | Only preset looks (`LookPresets`, `EditorScreen.kt:657–660`); no brightness/contrast/saturation/temperature sliders, no `.cube` LUT import | Per-clip adjustment fields → `eq`/`colorbalance`/`curves`; LUT via `lut3d` | M |
| **P2.2 Text animation in editor** | `TextAnimation` (POP/FADE/TYPEWRITER/KARAOKE/SLIDE_UP) exists for ASS captions (`Presets.kt:23`, `TextCommands.burnAss`) but editor `drawtext` is static (`EditorRenderer.kt:184`) | Route editor titles through the ASS engine when animation ≠ NONE; custom font/color pickers; per-word karaoke from Vosk timestamps | M |
| **P2.3 Voiceover recording** | No mic capture track; TTS exists only via AI | `AudioRecord`/`MediaRecorder` → import as `TimelineAudio` at playhead; monitor while recording | M |
| **P2.4 Templates & stickers** | Server `templates` table exists but editor has no template/sticker system | Template = serialized `Project` with placeholder slots; sticker/GIF overlay library bundled or fetched | L |
| **P2.5 Proxies + thumbnail cache** | 4K sources decoded at full res; `MediaThumbnail` decodes per composition with no disk cache (`MediaThumbnail.kt:36`); only waveforms are cached | Transcode 540p proxy on import; disk-cache thumbnails keyed by path+mtime; edit against proxies, export against originals | L |
| **P2.6 Landscape / tablet layout** | Editor is portrait-only `verticalScroll` (`EditorScreen.kt:476`) | Adaptive layout: preview + timeline side-by-side in landscape; inspector panel | M |
| **P2.7 Accessibility** | Timeline drag has no TalkBack semantics; sliders labeled but no haptics/contrast audit | `semantics {}` on tracks, content descriptions, focus order, min touch targets, contrast pass | M |

---

## 6. P3 — Architecture, performance & trust

### P3.1 Single-pass render graph
`EditorRenderer.build` re-encodes up to 4× (normalize each clip → join → burn text → composite overlays, `EditorRenderer.kt:43–221`). A 3-clip project with text + overlays is ~6 encodes. Compile the timeline into one `filter_complex` graph where possible (normalize + join + text + overlay in a single pass), keeping multi-pass only where FFmpeg requires it (e.g. `xfade` chains, reverse). Target: 2–3× faster exports. **Effort:** L.

### P3.2 Per-project storage + media GC
Single `projects.json` rewritten in full on every save (`ProjectStore.kt:73`); deleted projects leave imported media in the workspace forever (`ProjectsScreen.kt:115` says so explicitly). Move to per-project files (or Room), reference-count media, and GC unreferenced imports on delete. **Effort:** M.

### P3.3 Test pyramid
Only `CommandBuilderTest.kt` (33 JVM tests) exists; no `ProjectStore`/`EditorViewModel`/`JobManager` tests, no `androidTest` sources, no golden-frame render tests. Add: store round-trip/migration/corruption tests, ViewModel undo/split/snapshot tests, queue cancel/isolation tests, and a golden-project render test that hashes output frames. **Effort:** M (ongoing).

### P3.4 CI hardening
CI runs `./gradlew test` + `assembleDebug` only (`.github/workflows/android-build.yml`); no `lint`, no release-build check, no instrumentation. Add `lintDebug`, a release `assembleRelease` compile check, and an optional emulator smoke job. **Effort:** S.

### P3.5 Performance hot spots
- `TimelineTiming.clipStart` is O(n) per call, invoked per clip per frame → O(n²) on the timeline (`TimelineTiming.kt:15`, `TimelineTracks.kt`). Precompute starts once per project change.
- `JobManager.update` persists the full history JSON on every progress tick (`JobManager.kt:152,257`) → heavy IO during renders. Throttle persistence (e.g. every 2 s or on stage change).
- `ProcessingService.onStartCommand` launches a new `jobs.collect` each call without cancelling the previous (`ProcessingService.kt:44–45`) → duplicate collectors. Keep one collector for the service lifetime.
- `WaveformRepository` runs a blocking `FFmpegKit.execute` under a global mutex off the render queue (`WaveformRepository.kt:32,42`) → competes with renders for CPU. Route through the job queue or a dedicated low-priority executor.
**Effort:** M.

### P3.6 Project backup / export + optional cloud sync
No shareable project bundle; the Supabase `projects` table exists but the editor is local-only. Add `.aivs` export/import (zip of project JSON + referenced media) and, later, opt-in cloud sync of timeline projects. **Effort:** M (bundle), L (sync).

---

## 7. Suggested PR sequence

Each is independently shippable, tested, and reviewable:

1. **P0.1** export/preview snapshot isolation (+ test)
2. **P0.2** autosave flush on exit (+ test)
3. **P0.3** corrupt-store recovery (+ test)
4. **P0.4** cancel-target fix (+ test)
5. **P0.5** `schemaVersion` + migration hook (+ test)
6. **P1.1** split / duplicate / ripple delete (+ timing tests)
7. **P1.8** AI → editor handoff
8. **P1.7** export controls + transition-quality + FIT_PAD fixes (+ tests)
9. **P1.3** keyframe model + interpolator (+ tests)
10. **P1.4** free transform + on-canvas gestures
11. **P1.2** real-time composite preview (phased; the big one)
12. **P1.5 / P1.6 / P1.9** speed/reverse/freeze, audio ducking, snapping
13. **P2.x** polish, **P3.x** architecture/perf/trust as capacity allows

---

## 8. Explicit non-goals (for now)

- Multi-user collaboration, desktop/iOS clients, cloud render farm, paid template marketplace.
- Do **not** bump pinned versions: supabase-kt 3.2.2, Ktor 3.2.3, Compose BOM 2025.10.01, ffmpeg-kit 8.1.9, SDK 36 / min 26 / Java 17.
- No speculative refactor of the command engine; extend it.

## 9. Verification plan

- **JVM:** `./gradlew test` — 33 tests today; every P0/P1 PR adds tests for its change.
- **Device matrix:** arm64 Android 8 / 12 / 15; a 4K source; a 10-clip timeline with music + titles + overlays; low-storage export; background/kill during export.
- **Golden frames:** render a fixed reference project; compare frame hashes / SSIM across preview and export to enforce parity.
- **Backend:** existing pg_net smoke path for AI jobs (already established in PRs #4–#6).
