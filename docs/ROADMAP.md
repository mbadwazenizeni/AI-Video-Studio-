# Roadmap — toward CapCut-class editing & creation

**Status refresh:** `main @ ad03e8c` (PRs #1–#58 merged; this merge adds #61). The earlier audit (which cited `main @ 2f98c5b` / PRs #1–#26) has been fully executed or superseded; this file now tracks what is actually left. Items marked **verify on device** still need a physical phone before they can be called done — CI proves compilation, unit tests, lint (advisory) and an R8 release build, not runtime behavior.

> **If we do only three things next:** (1) a device-verification pass on the current build, (2) P1.2 Stage B real-time compositor, (3) P3.1 remainder — normalize + join fusion. Everything else is ordered to support them. **All remaining feature work is device-gated or XL; the safely-shippable JVM/CI items are done.**

---

## 1. Done (audit → PRs #27–#61)

| Item | PR |
|---|---|
| P0.1–P0.5 data safety: export snapshots, autosave flush + `onCleared` flush, corrupt-store recovery w/ backup, cancel-only-target, `schemaVersion` + migration hook | #28 |
| P1.1 split at playhead + duplicate | #29 · **ripple delete** (downstream audio/text/overlay re-alignment) | #52 |
| P1.8 AI → timeline handoff | #30 |
| P1.7 export controls (codec/quality/resolution) + transition-quality + FIT_PAD blur-bars fix | #31 |
| P1.3 keyframe model + interpolator (foundation) | #32 |
| P1.5 + P1.6 reverse, freeze frame, audio ducking / denoise / loudnorm | #33 |
| P1.4 free transform (normalized x/y + rotation, on-canvas drag) | #34 |
| P1.3 keyframe authoring UI (add/remove, easing cycle) | #35 |
| P3.5 performance hot spots (O(n) starts, persist throttle, single collector, precomputed starts) | #36 |
| P1.9 magnetic snapping + haptics | #37 |
| P3.4 CI hardening (lint report + R8 release check) | #38 |
| P2.1 manual color grade + `.cube` LUT import | #39 |
| P2.2 animated editor titles via the ASS engine | #40 |
| P3.6 + P3.2 foundation: portable `.aivs` project bundles + media-reference foundation | #41 |
| P2.5 disk-cached video thumbnails (timeline + project list) | #42 |
| P1.2 real-time composite preview, **Stage A** (synced ExoPlayer playlist + audio) | #43 |
| P2.4 timeline templates + bundled sticker library | #44 |
| P2.7 TalkBack semantics for timeline + preview | #45 |
| P2.6 adaptive landscape / tablet layout for the editor | #46 |
| P2.3 voiceover recording at the playhead | #47 |
| P1.6 volume automation keyframes for audio tracks | #48 |
| Interactive web design-preview mirroring the app | #49 |
| P1.1 remainder — ripple delete (downstream audio/text/overlay re-alignment) | #52 |
| P1.5 remainder — variable-speed curves (`SpeedCurve` sampling/segmentation + concat render plan + curves UI) | #50 |
| P3.1 (partial) — fold static titles into the overlay pass (one fewer encode) + `RenderPlan` model | #51 (superseded by #54) |
| P3.3 (expanded) — `UndoStack` extraction + golden render-plan determinism test | #53 |
| P2.5 — 540p editing proxies for tall video sources (edit against proxies, export against originals) | #55 |
| P3.1-companion (ETA) — render-time estimate heuristic (`RenderPlan.videoEncodes` × `estimateRenderSeconds`) surfaced in the export sheet | #56 |
| P3.1 unified single-pass render graph — static drawtext + animated ASS + picture overlays chained in ONE filter_complex/encode writing the final artifact directly | #54 |
| P3.6 remainder — opt-in cloud backup of timeline specs (metadata only; reuses the RLS-protected `projects` table; media stays on device) | #57 |
| P3.2 remainder — user-confirmed cleanup of unused workspace media (`MediaGc`; referenced media never a candidate; never automatic) | #58 |
| P3.2 hardening — filesystem-aware scan folded into `MediaGc`: canonical-path comparison, recursive walk, 10-minute age gate, proxy-safe keep-set, references re-evaluated at confirm time; JVM workspace suite added | #61 |
| 30 JVM test classes / ~289 JVM tests (split/timing, migrations, bundles, keyframes, templates, speed curves, single-pass, golden render-plan, proxies, ETA, cloud-sync policy, media GC, …) | #28–#61 |

## 2. Left — in priority order

### P3.x / verification — do first
1. **Device-verification pass** (arm64, Android 8/12/15; a 4K source; a 10-clip timeline with music + titles + overlays; low-storage export; background/kill during export). **Nothing runtime has been executed on a phone yet.** File issues as PRs.
2. **P3.1 remainder — normalize + join fusion** — the texts/overlays single pass shipped in #54 (on top of the #51 fold; `RenderPlan` models the pass graph). Still left: compile normalize + join into one `filter_complex` for the no-transition case (the N per-clip encodes → 1). Keep multi-pass only where required (xfade chains, reverse, speed curves). **Effort: L. Needs device verification before/after.**
3. **P1.2 Stage B** — replace the Stage A playlist preview with a true GL/GPU compositor (or Media3 `Effect` chain) rendering the timeline graph live while scrubbing, sharing `TimelineTiming` with the export path. Enforce preview↔export parity with a golden-project render test (frame-hash/SSIM). **Effort: XL.**

### Features
4. **P2.5 remainder — proxies: device verification** — 540p editing proxies shipped in #55 (tall sources, edit against proxies, export against originals). Left: verify on a 4K phone; extend coverage if other aspect buckets lag. **Effort: S–M.**
5. ~~**P1.5 remainder — speed ramps / curves**~~ **Shipped in #50** (`SpeedCurve` + segmented concat render + curves UI). Left: device verification of the exported ramp / audio pitch.
6. **P3.2 remainder — per-project storage** (splitting the single `projects.json` rewrite) — a perf optimization, **Effort: M**; device verification of the user-confirmed cleanup from #58. Hardened in #61 (canonical/recursive/age-gated scan; proxies kept).
7. ~~**P3.6 remainder — optional cloud sync**~~ **Shipped in #57** (opt-in, metadata-only backup to the RLS-protected `projects` table). Left: device verification of a signed-in backup/restore round-trip; media sync stays out of scope (`.aivs` bundle is the media path).

### Trust & quality
8. **P3.3 Test pyramid, continued** — `UndoStack` + a golden render-plan determinism test landed in #53; queue cancel/isolation, store round-trip/migration/corruption, snapshot isolation and autosave are covered; #54 added the unified-pass JVM suite. Still left: `androidTest`/instrumented sources and **frame-hash/SSIM** render-parity tests (need a device/emulator). **Effort: M (ongoing).**
9. **P3.1-companion: export ETA accuracy** — a render-time heuristic shipped in #56 (pass count × resolution/fps/codec/quality model). Left: calibrate the heuristic against real encoder wall-clock on a phone; the file-size estimate still uses bitrate math against CRF.

### Docs & release hygiene
10. **Keep this file and the README current** — every merged feature PR should move its line from §2 to §1.
11. **Tagged snapshot releases** for testers (the `latest-debug` rolling release is overwritten by any `main`/`arena/**` push — fine for CI, bad for pinned test builds).
12. **Distribution** — a release-readiness guide now exists in **`docs/DISTRIBUTION.md`** (signing checklist, store-listing draft, privacy-policy template, data-safety table, content rating, account-deletion requirement). Left (needs accounts/keystore/device): generate the upload keystore + Play App Signing, host the privacy policy, capture store graphics on a phone, and implement the account-deletion flow.
13. **Online AI end-to-end pass** — Edge Functions are deployed; the providers need keys (`SUNO_API_KEY`, `LUMA_API_KEY` or `REPLICATE_API_TOKEN`, `GROQ_API_KEY`, …) as Edge Function secrets plus a real on-device generation to be considered working. Not yet exercised end-to-end.

## 3. Suggested PR sequence (next up)

1. Device-verification fixes (whatever the phone reveals)
2. P3.1 remainder — normalize + join fusion (device-verified before/after)
3. P3.6 sync (as capacity allows)
4. P3.3 golden-frame parity tests gating P1.2 Stage B

## 4. Explicit non-goals (unchanged)

- Multi-user collaboration, desktop/iOS clients, cloud render farm, paid template marketplace.
- Do **not** bump pinned versions: supabase-kt 3.2.2, Ktor 3.2.3, Compose BOM 2025.10.01, ffmpeg-kit 8.1.9, SDK 36 / min 26 / Java 17.
- No speculative refactor of the command engine; extend it.

## 5. Verification plan

- **JVM:** `./gradlew test` — every P-PR adds unit tests for its change (keep the ratio above ~0.3 tests per edited file).
- **CI:** `./gradlew test` + `lintDebug` + `assembleRelease` on every push to `main`/`arena/**`; failures auto-report to commit comments.
- **Local gate (no SDK):** `tools/validate_syntax.py` (tree-sitter) — run before every push; CI is the backstop.
- **Device matrix:** arm64 Android 8 / 12 / 15; a 4K source; a 10-clip timeline with music + titles + overlays; low-storage export; background/kill during export; voiceover with mic permission; landscape on a tablet.
- **Golden frames:** render a fixed reference project; compare frame hashes / SSIM across preview and export to enforce parity.

## 6. Honest limitations

- Everything here is **not device-verified** — including items merged under PRs #27–#49. Treat "merged" as "code-reviewed by CI", not "tested on a phone".
- The web preview (`preview/index.html`) simulates rendering; it validates design and interaction only.
