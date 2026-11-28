# Feature Map — spec → implementation

## Offline services (on-device, FFmpeg + on-device AI)

| Spec | Tool id(s) | Engine |
|---|---|---|
| **A** Convert formats | `convert_video`, `convert_audio` | libx264/libx265/libvpx-vp9/mpeg4 (GPL) or h264/hevc_mediacodec (LGPL); libmp3lame/aac/vorbis/opus/flac/pcm |
| **B** Aspect ratio → UHD for platforms | `platform_resize`, `resize_image` | 17 presets (YouTube 4K/Shorts, FB Feed/Reels, IG Feed/Portrait/Reels/Stories, TikTok, X, Snapchat, LinkedIn, Pinterest, WhatsApp, custom 4K). Modes: blur-bars fit, black-bars fit, crop-fill, stretch. `scale`+`crop`/`pad`/`gblur` |
| **C** Add/remove audio | `add_audio` (replace/mix), `mute_video` | `-map` + `amix`, `-an -c:v copy` |
| **D** Volume | `video_volume`, `audio_volume` | `volume=0..4` |
| **E** Captions | `auto_captions`, `burn_captions`, `add_text` | Vosk small models (14 languages) → word-timed cues → styled ASS (libass) burn-in; SRT import/export |
| **F** AI editing (offline) | `auto_captions`, `background_ai`, `stabilize`, `denoise_video/audio` | Vosk ASR, ML Kit segmentation, vidstab 2-pass, hqdn3d/afftdn |
| **G** Background add/remove/replace | `background_ai` | ML Kit selfie masks @12fps → mask video → `maskedmerge` over blur/color/image/video; `chromakey` for green screens |
| **H** Trim/join/split/extend | `trim_video/audio`, `join_videos/audio`, `split_video`, `extend_video/audio` | precise re-encode or stream-copy trim; concat filter / xfade+acrossfade transitions; segment split; `-stream_loop -1 -t` |
| **I** Extract audio | `extract_audio` | `-vn` + codec of choice |
| **J** Text & quotes, viral fonts | `add_text`, `quote_video`, `image_text` | drawtext + ASS with bundled Anton/Bebas Neue/Archivo Black/Montserrat; 12 styles incl. pop, neon, karaoke, typewriter, slide-up |
| **K** Compress | `compress_video`, `compress_audio` | CRF levels or exact target-MB bitrate math; audio bitrate ladder |
| **L** Cut/copy/paste files | Files screen | workspace file manager: cut/copy/paste/rename/delete/share/import |
| **M** Pictures → video | `slideshow` | zoompan Ken Burns + xfade transitions + music mux with fades |
| **N** Overlay video/picture/audio | `overlay_media`, `add_audio` mix, editor overlays | scaled rgba overlay with opacity/position/time window; audio amix |
| **O** Photo effects | `photo_effects` | 17 looks: cinematic teal-orange, VHS, noir, cyberpunk, sketch, dreamy, golden hour… + brightness/contrast/saturation |
| **P** Vocal changes | `voice_changer`, `video_voice_changer` | 12 presets: deep, chipmunk, robot, alien, telephone, megaphone, cathedral, stadium, nightcore, slowed+reverb, whisper |
| **Q** Bass/treble/echo | `audio_eq`, `video_eq` | `bass`/`treble` shelving + `aecho` + limiter |
| **R** Fades | `video_fade`, `audio_fade` | `fade`/`afade` in+out, audio optional |

### Extras (the "forgotten" ones)
`speed_video` (0.25–4×, pitch-kept atempo), `reverse_video`, `rotate_flip`, `crop_video`, `stabilize` (vidstab), `denoise_video`, `color_grade` (video looks), `watermark`, `video_to_gif` (palettegen/use), `extract_frames` (ZIP), `thumbnail`, `normalize_audio` (EBU R128 loudnorm), `denoise_audio` (afftdn), `remove_silence`, `mix_audio`, `audio_visualizer` (showwaves/showspectrum), plus the multi-clip **Timeline Editor** (per-clip trim/speed/volume/fades/looks/transitions, audio tracks with delay+crossfades, text overlays, PiP overlays, platform export).

## Online AI services (Supabase Edge Function `ai-jobs`)

| Spec | Service id | Provider pipeline |
|---|---|---|
| **A** Photos+audio → video ≤4K | `image_audio_to_video` | wan-2.2-i2v-fast → device mux of your audio → optional device 4K upscale |
| **B** Prompt → video | `prompt_to_video` | GPT prompt enhancement → minimax/video-01 → optional 4K upscale |
| **C** Lip-sync animations | `lip_sync` | photo? wan-i2v animate → sync/lipsync-2; video → lipsync-2 direct |
| **D** Caption translation | `translate_captions` | GPT with strict timestamp preservation → SRT out |
| **E** Text → video | `text_to_video` | GPT script→cinematic prompt → minimax/video-01 → MiniMax TTS voiceover → device mux |
| **F** Screenshots | `screenshot_studio` | flux-kontext-pro instruction editing |
| **G** Audio → video | `audio_to_video` | GPT visual design → minimax/video-01 → device mux of your track |
| **H** Audio balancing | `audio_master` | resemble-enhance → device loudnorm (-14 LUFS) |
| **I** Animation/video effects | `video_effects` | runwayml/gen4-aleph video-to-video |
| **J** Lyrics + covers | `lyrics_studio` | GPT songwriting → flux-schnell cover |
| **K** Lyrics → music | `music_from_lyrics` | ace-step (vocals, genre tags) / musicgen (instrumental) |
| **L** Caption restyling | `restyle_captions` | parse → optional GPT punch-up → SRT/VTT/ASS/txt |
| **M** Viral templates | `viral_templates` | seeded catalog + GPT trend research → templates table |
| **N** Wardrobe change | `outfit_change` | video: gen4-aleph · photo: flux-kontext-pro (identity preserved) |

Job lifecycle: `queued → processing → succeeded/failed/cancelled`, polled by the app every 5 s; outputs copied into `ai-outputs` (7-day signed URLs) so provider URL expiry never loses a result.
