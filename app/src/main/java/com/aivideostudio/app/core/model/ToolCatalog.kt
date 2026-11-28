package com.aivideostudio.app.core.model

/** Parameter definitions that drive the generic tool UI. */
sealed interface ToolParam {
    val id: String
    val label: String

    data class Choice(override val id: String, override val label: String, val options: List<ParamOption>, val default: String) : ToolParam
    data class Slider(override val id: String, override val label: String, val min: Float, val max: Float, val default: Float, val unit: String = "", val steps: Int = 0) : ToolParam
    data class Toggle(override val id: String, override val label: String, val default: Boolean) : ToolParam
    data class Text(override val id: String, override val label: String, val default: String = "", val multiline: Boolean = false) : ToolParam
    data class MediaRef(override val id: String, override val label: String, val kind: MediaKind, val optional: Boolean = false) : ToolParam
}

enum class ToolCategory(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    IMAGE("Photos"),
    TEXT("Text & Captions"),
    AI_ON_DEVICE("On-device AI"),
}

data class ToolSpec(
    val id: String,
    val title: String,
    val tagline: String,
    val category: ToolCategory,
    val icon: String,
    val inputKind: MediaKind,
    val multipleInputs: Boolean = false,
    val params: List<ToolParam> = emptyList(),
    val outputExt: String = "mp4",
    /** True when the tool runs a multi-step pipeline (captions, segmentation…). */
    val pipeline: Boolean = false,
)

private fun opt(value: String, label: String = value.replaceFirstChar { it.uppercase() }) = ParamOption(value, label)

object ToolCatalog {

    private val formatOptions = listOf(
        opt("mp4", "MP4 (H.264)"), opt("mkv", "MKV"), opt("webm", "WebM (VP9)"),
        opt("mov", "MOV"), opt("avi", "AVI"), opt("hevc", "MP4 (H.265/HEVC)"), opt("gif", "GIF"),
    )
    private val audioFormatOptions = listOf(
        opt("mp3", "MP3"), opt("m4a", "M4A (AAC)"), opt("wav", "WAV"), opt("ogg", "OGG Vorbis"),
        opt("opus", "Opus"), opt("flac", "FLAC"), opt("aac", "AAC"), opt("aiff", "AIFF"),
    )
    private val imageFormatOptions = listOf(opt("jpg", "JPG"), opt("png", "PNG"), opt("webp", "WebP"))
    private val lookOptions = LookPresets.ALL.map { opt(it.id, it.label) }
    private val styleOptions = TextStyles.ALL.map { opt(it.id, it.label) }
    private val voiceOptions = VoicePresets.ALL.map { opt(it.id, it.label) }
    private val platformOptions = PlatformPreset.ALL.map { opt(it.id, it.label) }
    private val fitOptions = FitMode.entries.map { opt(it.name, it.label) }
    private val transitionOptions = Transitions.ALL

    val ALL: List<ToolSpec> = listOf(
        // ── A. Convert formats ─────────────────────────────────────────────
        ToolSpec("convert_video", "Convert Video", "MP4 · MKV · WebM · MOV · AVI · HEVC", ToolCategory.VIDEO, "convert", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Choice("format", "Output format", formatOptions.filterNot { it.value == "gif" }, "mp4"),
                ToolParam.Choice("quality", "Quality", listOf(opt("high"), opt("balanced"), opt("small")), "balanced"),
                ToolParam.Toggle("keep_audio", "Keep audio", true),
            )),
        ToolSpec("convert_audio", "Convert Audio", "MP3 · M4A · WAV · OGG · Opus · FLAC", ToolCategory.AUDIO, "audio_convert", MediaKind.AUDIO,
            params = listOf(ToolParam.Choice("format", "Output format", audioFormatOptions, "mp3")), outputExt = "mp3"),

        // ── B. Aspect ratio / Ultra HD for social platforms ────────────────
        ToolSpec("platform_resize", "Social Platform Resize", "Reframe any video up to 4K UHD for every platform", ToolCategory.VIDEO, "aspect", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Choice("platform", "Target platform", platformOptions, "tiktok"),
                ToolParam.Choice("fit", "Reframe mode", fitOptions, "FIT_PAD"),
                ToolParam.Choice("resolution", "Resolution", listOf(opt("max", "Maximum (up to 4K)"), opt("default", "Recommended"), opt("720", "720p class")), "default"),
                ToolParam.Slider("fps", "Frame rate", 24f, 60f, 30f, "fps", 3),
            )),

        // ── C. Add / remove audio ──────────────────────────────────────────
        ToolSpec("add_audio", "Add / Replace Audio", "Mux a music or voice track into any video", ToolCategory.VIDEO, "add_audio", MediaKind.VIDEO,
            params = listOf(
                ToolParam.MediaRef("audio", "Audio track", MediaKind.AUDIO),
                ToolParam.Choice("mode", "Mode", listOf(opt("replace", "Replace original audio"), opt("mix", "Mix with original")), "replace"),
                ToolParam.Slider("new_volume", "New track volume", 0f, 2f, 1f, "x"),
                ToolParam.Slider("orig_volume", "Original volume (mix)", 0f, 2f, 0.4f, "x"),
                ToolParam.Toggle("shortest", "End with shortest stream", true),
            )),
        ToolSpec("mute_video", "Remove Audio", "Strip the audio track completely", ToolCategory.VIDEO, "mute", MediaKind.VIDEO),

        // ── D. Volume ──────────────────────────────────────────────────────
        ToolSpec("video_volume", "Video Volume", "Boost or lower the sound of a video", ToolCategory.VIDEO, "volume", MediaKind.VIDEO,
            params = listOf(ToolParam.Slider("volume", "Volume", 0f, 4f, 1.5f, "x"))),
        ToolSpec("audio_volume", "Audio Volume", "Boost or lower an audio file", ToolCategory.AUDIO, "volume", MediaKind.AUDIO,
            params = listOf(ToolParam.Slider("volume", "Volume", 0f, 4f, 1.5f, "x")), outputExt = "mp3"),

        // ── E. Captions ────────────────────────────────────────────────────
        ToolSpec("auto_captions", "AI Auto Captions", "On-device speech recognition → styled captions", ToolCategory.AI_ON_DEVICE, "captions", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Choice("style", "Caption style", styleOptions, "viral_bold"),
                ToolParam.Choice("language", "Speech language", listOf(opt("en", "English"), opt("es", "Spanish"), opt("fr", "French"), opt("de", "German"), opt("pt", "Portuguese"), opt("ru", "Russian"), opt("zh", "Chinese"), opt("ar", "Arabic"), opt("hi", "Hindi"), opt("sw", "Swahili")), "en"),
                ToolParam.Slider("max_words", "Words per caption", 3f, 10f, 6f, "", 7),
                ToolParam.Choice("position", "Position", listOf(opt("bottom", "Bottom"), opt("center", "Center"), opt("top", "Top")), "bottom"),
            ), pipeline = true),
        ToolSpec("burn_captions", "Burn SRT / ASS Captions", "Hard-subtitle a video from a caption file", ToolCategory.TEXT, "subtitles", MediaKind.VIDEO,
            params = listOf(
                ToolParam.MediaRef("captions", "Captions file (.srt / .ass)", MediaKind.AUDIO),
                ToolParam.Choice("style", "Restyle with preset", listOf(opt("keep", "Keep file styling")) + styleOptions, "keep"),
            )),
        ToolSpec("add_text", "Add Text / Quotes", "Viral trending fonts, colors and animations", ToolCategory.TEXT, "text", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Text("text", "Your text or quote", "MAKE IT VIRAL", multiline = true),
                ToolParam.Choice("style", "Font style", styleOptions, "beast_pop"),
                ToolParam.Choice("position", "Position", listOf(opt("top", "Top"), opt("center", "Center"), opt("bottom", "Bottom")), "top"),
                ToolParam.Slider("start", "Show from (sec)", 0f, 600f, 0f, "s"),
                ToolParam.Slider("end", "Hide at (sec, 0 = whole video)", 0f, 600f, 0f, "s"),
                ToolParam.Slider("size", "Size", 0.5f, 2.5f, 1f, "x"),
            )),
        ToolSpec("quote_video", "Quote Video Maker", "Turn a quote into a shareable animated video", ToolCategory.TEXT, "quote", MediaKind.IMAGE,
            params = listOf(
                ToolParam.Text("text", "Quote", "Dream big. Start small. Act now.", multiline = true),
                ToolParam.Choice("style", "Style", styleOptions, "quote_serif"),
                ToolParam.Slider("duration", "Duration", 3f, 30f, 8f, "s"),
                ToolParam.Choice("platform", "Platform", platformOptions, "instagram_reels"),
                ToolParam.MediaRef("music", "Background music (optional)", MediaKind.AUDIO, optional = true),
            ), pipeline = true),

        // ── F/G. On-device AI: background remove / blur / replace ──────────
        ToolSpec("background_ai", "AI Background Studio", "Remove, blur or replace the background (on-device)", ToolCategory.AI_ON_DEVICE, "background", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Choice("mode", "Mode", listOf(opt("remove", "Remove (solid color)"), opt("blur", "Blur background"), opt("replace", "Replace with image/video"), opt("chroma", "Green-screen key")), "blur"),
                ToolParam.MediaRef("background", "Replacement background", MediaKind.IMAGE, optional = true),
                ToolParam.Text("color", "Removal color (hex)", "#00FF00"),
                ToolParam.Slider("similarity", "Green-screen similarity", 0.05f, 0.6f, 0.25f),
                ToolParam.Slider("blur", "Blur strength", 4f, 40f, 18f),
            ), pipeline = true),

        // ── H. Trim / join / split / extend ────────────────────────────────
        ToolSpec("trim_video", "Trim Video", "Cut out the exact section you need", ToolCategory.VIDEO, "trim", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Slider("start", "Start (sec)", 0f, 36000f, 0f, "s"),
                ToolParam.Slider("end", "End (sec, 0 = to end)", 0f, 36000f, 0f, "s"),
                ToolParam.Toggle("precise", "Frame-precise (re-encode)", true),
            )),
        ToolSpec("join_videos", "Join Videos", "Merge clips in order, with transitions", ToolCategory.VIDEO, "join", MediaKind.VIDEO, multipleInputs = true,
            params = listOf(
                ToolParam.Choice("transition", "Transition", transitionOptions, "fade"),
                ToolParam.Slider("transition_len", "Transition length", 0.2f, 2f, 0.6f, "s"),
                ToolParam.Toggle("normalize", "Match resolution & fps", true),
            )),
        ToolSpec("split_video", "Split Video", "Separate into equal parts", ToolCategory.VIDEO, "split", MediaKind.VIDEO,
            params = listOf(ToolParam.Slider("parts", "Number of parts", 2f, 12f, 2f, "", 10))),
        ToolSpec("extend_video", "Extend / Loop Video", "Repeat a clip to reach a target length", ToolCategory.VIDEO, "loop", MediaKind.VIDEO,
            params = listOf(ToolParam.Slider("duration", "Target duration", 5f, 600f, 60f, "s"))),
        ToolSpec("trim_audio", "Trim Audio", "Cut a section of a song or recording", ToolCategory.AUDIO, "trim", MediaKind.AUDIO,
            params = listOf(
                ToolParam.Slider("start", "Start (sec)", 0f, 36000f, 0f, "s"),
                ToolParam.Slider("end", "End (sec, 0 = to end)", 0f, 36000f, 0f, "s"),
            ), outputExt = "mp3"),
        ToolSpec("join_audio", "Join Audio", "Merge tracks back-to-back", ToolCategory.AUDIO, "join", MediaKind.AUDIO, multipleInputs = true,
            params = listOf(ToolParam.Slider("crossfade", "Crossfade", 0f, 8f, 0f, "s")), outputExt = "mp3"),
        ToolSpec("extend_audio", "Extend / Loop Audio", "Loop a track to a target length", ToolCategory.AUDIO, "loop", MediaKind.AUDIO,
            params = listOf(ToolParam.Slider("duration", "Target duration", 10f, 3600f, 300f, "s")), outputExt = "mp3"),

        // ── I. Extract audio ───────────────────────────────────────────────
        ToolSpec("extract_audio", "Extract Audio", "Pull the soundtrack out of any video", ToolCategory.VIDEO, "extract", MediaKind.VIDEO,
            params = listOf(ToolParam.Choice("format", "Format", audioFormatOptions, "mp3")), outputExt = "mp3"),

        // ── K. Compress ────────────────────────────────────────────────────
        ToolSpec("compress_video", "Compress Video", "Shrink file size with smart quality control", ToolCategory.VIDEO, "compress", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Slider("target_mb", "Target size (MB, 0 = auto)", 0f, 500f, 0f, "MB"),
                ToolParam.Choice("level", "Compression", listOf(opt("light", "Light (CRF 23)"), opt("medium", "Medium (CRF 28)"), opt("strong", "Strong (CRF 32)")), "medium"),
                ToolParam.Toggle("half_res", "Halve resolution", false),
            )),
        ToolSpec("compress_audio", "Compress Audio", "Lower bitrate, smaller files", ToolCategory.AUDIO, "compress", MediaKind.AUDIO,
            params = listOf(ToolParam.Choice("bitrate", "Bitrate", listOf(opt("64", "64 kbps"), opt("96", "96 kbps"), opt("128", "128 kbps"), opt("192", "192 kbps")), "128")), outputExt = "mp3"),

        // ── M. Pictures → video ────────────────────────────────────────────
        ToolSpec("slideshow", "Photos → Video", "Turn pictures into a video with transitions & music", ToolCategory.VIDEO, "slideshow", MediaKind.IMAGE, multipleInputs = true,
            params = listOf(
                ToolParam.Slider("per_image", "Seconds per photo", 1f, 10f, 3f, "s"),
                ToolParam.Choice("transition", "Transition", transitionOptions.filterNot { it.value == "none" }, "fade"),
                ToolParam.Slider("transition_len", "Transition length", 0.3f, 2f, 0.8f, "s"),
                ToolParam.Choice("platform", "Platform", platformOptions, "tiktok"),
                ToolParam.Toggle("kenburns", "Ken Burns zoom motion", true),
                ToolParam.MediaRef("music", "Music track (optional)", MediaKind.AUDIO, optional = true),
            ), pipeline = true),

        // ── N. Overlays (PiP) ──────────────────────────────────────────────
        ToolSpec("overlay_media", "Overlay / Picture-in-Picture", "Layer video or images on top of your video", ToolCategory.VIDEO, "pip", MediaKind.VIDEO,
            params = listOf(
                ToolParam.MediaRef("overlay", "Overlay (video or image)", MediaKind.VIDEO),
                ToolParam.Slider("scale", "Overlay size", 0.1f, 1f, 0.35f),
                ToolParam.Choice("position", "Position", listOf(opt("tl", "Top left"), opt("tr", "Top right"), opt("bl", "Bottom left"), opt("br", "Bottom right"), opt("center", "Center")), "br"),
                ToolParam.Slider("opacity", "Opacity", 0.1f, 1f, 1f),
                ToolParam.Slider("start", "Start (sec)", 0f, 3600f, 0f, "s"),
                ToolParam.Slider("end", "End (sec, 0 = whole video)", 0f, 3600f, 0f, "s"),
                ToolParam.Toggle("overlay_audio", "Include overlay audio", false),
            )),

        // ── O. Photo editing with trending effects ─────────────────────────
        ToolSpec("photo_effects", "Photo Effects", "Viral looks: cinematic, VHS, noir, cyberpunk…", ToolCategory.IMAGE, "photo", MediaKind.IMAGE,
            params = listOf(
                ToolParam.Choice("look", "Effect", lookOptions, "cinematic"),
                ToolParam.Slider("brightness", "Brightness", -0.5f, 0.5f, 0f),
                ToolParam.Slider("contrast", "Contrast", 0.5f, 2f, 1f),
                ToolParam.Slider("saturation", "Saturation", 0f, 3f, 1f),
                ToolParam.Choice("format", "Output format", imageFormatOptions, "jpg"),
            ), outputExt = "jpg"),
        ToolSpec("resize_image", "Resize Photo", "Scale to any platform size", ToolCategory.IMAGE, "resize", MediaKind.IMAGE,
            params = listOf(
                ToolParam.Choice("platform", "Platform", platformOptions, "instagram_feed"),
                ToolParam.Choice("fit", "Fit mode", fitOptions, "FILL_CROP"),
            ), outputExt = "jpg"),
        ToolSpec("convert_image", "Convert Photo", "JPG · PNG · WebP", ToolCategory.IMAGE, "convert", MediaKind.IMAGE,
            params = listOf(ToolParam.Choice("format", "Format", imageFormatOptions, "png")), outputExt = "png"),
        ToolSpec("image_text", "Text on Photo", "Quotes & headlines with trending fonts", ToolCategory.TEXT, "text", MediaKind.IMAGE,
            params = listOf(
                ToolParam.Text("text", "Text", "STAY CONSISTENT", multiline = true),
                ToolParam.Choice("style", "Style", styleOptions, "meme_impact"),
                ToolParam.Choice("position", "Position", listOf(opt("top", "Top"), opt("center", "Center"), opt("bottom", "Bottom")), "bottom"),
            ), outputExt = "jpg", pipeline = true),

        // ── P. Voice changer ───────────────────────────────────────────────
        ToolSpec("voice_changer", "Voice Changer", "Deep, chipmunk, robot, alien, nightcore…", ToolCategory.AUDIO, "voice", MediaKind.AUDIO,
            params = listOf(ToolParam.Choice("voice", "Voice", voiceOptions, "deep")), outputExt = "mp3"),
        ToolSpec("video_voice_changer", "Change Video Voices", "Transform the voices inside a video", ToolCategory.VIDEO, "voice", MediaKind.VIDEO,
            params = listOf(ToolParam.Choice("voice", "Voice", voiceOptions, "deep"))),

        // ── Q. Bass / treble / echo ────────────────────────────────────────
        ToolSpec("audio_eq", "Bass · Treble · Echo", "Shape the sound of audio files", ToolCategory.AUDIO, "eq", MediaKind.AUDIO,
            params = listOf(
                ToolParam.Slider("bass", "Bass", -12f, 12f, 4f, "dB"),
                ToolParam.Slider("treble", "Treble", -12f, 12f, 2f, "dB"),
                ToolParam.Slider("echo_delay", "Echo delay (0 = off)", 0f, 1000f, 0f, "ms"),
                ToolParam.Slider("echo_decay", "Echo decay", 0f, 0.9f, 0.35f),
            ), outputExt = "mp3"),
        ToolSpec("video_eq", "Video Bass · Treble · Echo", "Shape the sound inside a video", ToolCategory.VIDEO, "eq", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Slider("bass", "Bass", -12f, 12f, 4f, "dB"),
                ToolParam.Slider("treble", "Treble", -12f, 12f, 2f, "dB"),
                ToolParam.Slider("echo_delay", "Echo delay (0 = off)", 0f, 1000f, 0f, "ms"),
                ToolParam.Slider("echo_decay", "Echo decay", 0f, 0.9f, 0.35f),
            )),

        // ── R. Fades ───────────────────────────────────────────────────────
        ToolSpec("video_fade", "Video Fade In / Out", "Smooth picture + sound fades", ToolCategory.VIDEO, "fade", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Slider("fade_in", "Fade in", 0f, 10f, 1f, "s"),
                ToolParam.Slider("fade_out", "Fade out", 0f, 10f, 1.5f, "s"),
                ToolParam.Toggle("audio_too", "Fade audio too", true),
            )),
        ToolSpec("audio_fade", "Audio Fade In / Out", "Smooth sound fades", ToolCategory.AUDIO, "fade", MediaKind.AUDIO,
            params = listOf(
                ToolParam.Slider("fade_in", "Fade in", 0f, 15f, 2f, "s"),
                ToolParam.Slider("fade_out", "Fade out", 0f, 15f, 3f, "s"),
            ), outputExt = "mp3"),

        // ── Extras you didn't list but will want ───────────────────────────
        ToolSpec("speed_video", "Speed Ramp", "Slow motion or speed-up (0.25×–4×)", ToolCategory.VIDEO, "speed", MediaKind.VIDEO,
            params = listOf(ToolParam.Slider("speed", "Speed", 0.25f, 4f, 2f, "x"), ToolParam.Toggle("keep_pitch", "Keep audio pitch", true))),
        ToolSpec("reverse_video", "Reverse Video", "Play it backwards", ToolCategory.VIDEO, "reverse", MediaKind.VIDEO),
        ToolSpec("rotate_flip", "Rotate / Flip", "90° turns, mirror", ToolCategory.VIDEO, "rotate", MediaKind.VIDEO,
            params = listOf(ToolParam.Choice("mode", "Transform", listOf(opt("r90", "Rotate 90° right"), opt("r90ccw", "Rotate 90° left"), opt("r180", "Rotate 180°"), opt("hflip", "Mirror horizontal"), opt("vflip", "Flip vertical")), "r90"))),
        ToolSpec("crop_video", "Crop Video", "Cut the frame to a region", ToolCategory.VIDEO, "crop", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Slider("left", "Crop left", 0f, 0.45f, 0f),
                ToolParam.Slider("top", "Crop top", 0f, 0.45f, 0f),
                ToolParam.Slider("right", "Crop right", 0f, 0.45f, 0f),
                ToolParam.Slider("bottom", "Crop bottom", 0f, 0.45f, 0f),
            )),
        ToolSpec("stabilize", "Stabilize Shaky Video", "Two-pass deshake + stabilization", ToolCategory.VIDEO, "stabilize", MediaKind.VIDEO, pipeline = true),
        ToolSpec("denoise_video", "Clean Up Video", "Remove grain & noise", ToolCategory.VIDEO, "denoise", MediaKind.VIDEO,
            params = listOf(ToolParam.Choice("strength", "Strength", listOf(opt("light"), opt("medium"), opt("strong")), "medium"))),
        ToolSpec("color_grade", "Video Effects & Looks", "Trending color grades for video", ToolCategory.VIDEO, "looks", MediaKind.VIDEO,
            params = listOf(ToolParam.Choice("look", "Look", lookOptions, "cinematic"))),
        ToolSpec("watermark", "Add Watermark / Logo", "Brand your videos", ToolCategory.VIDEO, "watermark", MediaKind.VIDEO,
            params = listOf(
                ToolParam.MediaRef("logo", "Logo image (PNG)", MediaKind.IMAGE),
                ToolParam.Slider("scale", "Size", 0.05f, 0.5f, 0.15f),
                ToolParam.Choice("position", "Position", listOf(opt("tl", "Top left"), opt("tr", "Top right"), opt("bl", "Bottom left"), opt("br", "Bottom right")), "tr"),
                ToolParam.Slider("opacity", "Opacity", 0.1f, 1f, 0.8f),
            )),
        ToolSpec("video_to_gif", "Video → GIF", "Perfect for reactions & memes", ToolCategory.VIDEO, "gif", MediaKind.VIDEO,
            params = listOf(
                ToolParam.Slider("start", "Start (sec)", 0f, 3600f, 0f, "s"),
                ToolParam.Slider("duration", "Duration", 1f, 15f, 4f, "s"),
                ToolParam.Slider("width", "Width", 240f, 720f, 480f, "px", 6),
                ToolParam.Slider("fps", "FPS", 8f, 24f, 12f, "", 4),
            ), outputExt = "gif"),
        ToolSpec("extract_frames", "Extract Frames", "Save photos from a video", ToolCategory.VIDEO, "frames", MediaKind.VIDEO,
            params = listOf(ToolParam.Slider("every", "One frame every (sec)", 0.5f, 30f, 1f, "s")), outputExt = "zip", pipeline = true),
        ToolSpec("thumbnail", "Thumbnail Grabber", "Pick the perfect cover frame", ToolCategory.VIDEO, "thumbnail", MediaKind.VIDEO,
            params = listOf(ToolParam.Slider("at", "At (sec)", 0f, 36000f, 1f, "s")), outputExt = "jpg"),
        ToolSpec("normalize_audio", "Loudness Normalize", "Broadcast-level loudness (EBU R128)", ToolCategory.AUDIO, "normalize", MediaKind.AUDIO,
            params = listOf(ToolParam.Slider("lufs", "Target loudness", -24f, -9f, -14f, "LUFS")), outputExt = "mp3"),
        ToolSpec("denoise_audio", "Clean Up Audio", "AI noise reduction for voice & music", ToolCategory.AUDIO, "denoise", MediaKind.AUDIO,
            params = listOf(ToolParam.Slider("strength", "Reduction", 4f, 40f, 12f, "dB")), outputExt = "mp3"),
        ToolSpec("remove_silence", "Remove Silence", "Tighten podcasts & voiceovers", ToolCategory.AUDIO, "silence", MediaKind.AUDIO,
            params = listOf(ToolParam.Slider("threshold", "Silence threshold", -60f, -20f, -35f, "dB")), outputExt = "mp3"),
        ToolSpec("mix_audio", "Mix Audio Tracks", "Layer music + voice with balance", ToolCategory.AUDIO, "mix", MediaKind.AUDIO, multipleInputs = true,
            params = listOf(ToolParam.Toggle("normalize", "Prevent clipping", true)), outputExt = "mp3"),
        ToolSpec("audio_visualizer", "Audio → Waveform Video", "Turn a track into a shareable video", ToolCategory.AUDIO, "visualizer", MediaKind.AUDIO,
            params = listOf(
                ToolParam.Choice("mode", "Visualizer", listOf(opt("line", "Wave line"), opt("bars", "Spectrum bars"), opt("cline", "Centered wave")), "bars"),
                ToolParam.Choice("platform", "Platform", platformOptions, "youtube_1080"),
                ToolParam.MediaRef("cover", "Cover image (optional)", MediaKind.IMAGE, optional = true),
            ), outputExt = "mp4", pipeline = true),
    )

    fun byId(id: String): ToolSpec = ALL.first { it.id == id }
    fun byCategory(category: ToolCategory): List<ToolSpec> = ALL.filter { it.category == category }
}
