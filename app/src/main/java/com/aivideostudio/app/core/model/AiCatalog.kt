package com.aivideostudio.app.core.model

/** Online AI services (Supabase Edge Functions → providers). */
data class AiServiceSpec(
    val id: String,
    val title: String,
    val tagline: String,
    val icon: String,
    val needsPrompt: Boolean = true,
    val promptHint: String = "",
    val inputKind: MediaKind? = null,
    val secondInput: MediaKind? = null,
    val params: List<ToolParam> = emptyList(),
    /** Result is text (lyrics, prompts, translations) rather than media. */
    val textResult: Boolean = false,
    /** Result can be upscaled to 4K on device after download. */
    val supports4k: Boolean = false,
)

object AiCatalog {

    private val platformOptions = PlatformPreset.ALL.map { ParamOption(it.id, it.label) }
    private val styleOptions = TextStyles.ALL.map { ParamOption(it.id, it.label) }

    val ALL: List<AiServiceSpec> = listOf(
        // A. Pictures + audio → video, up to 4K
        AiServiceSpec("image_audio_to_video", "Photos + Audio → Video", "Generate a video from your pictures and sound, export up to 4K", "magic_video",
            promptHint = "Describe the vibe: cinematic drone shots, neon city, slow motion…",
            inputKind = MediaKind.IMAGE, secondInput = MediaKind.AUDIO,
            params = listOf(
                ToolParam.Choice("platform", "Platform", platformOptions, "tiktok"),
                ToolParam.Toggle("upscale_4k", "Upscale to 4K on device after generation", true),
            ), supports4k = true),

        // B. Prompt → video
        AiServiceSpec("prompt_to_video", "Prompt → Video", "Describe it, and AI films it", "prompt",
            promptHint = "A golden retriever surfing a wave at sunset, cinematic, 4k…",
            params = listOf(
                ToolParam.Choice("platform", "Platform", platformOptions, "youtube_1080"),
                ToolParam.Toggle("enhance", "AI-enhance my prompt first", true),
                ToolParam.Toggle("upscale_4k", "Upscale to 4K on device", false),
            ), supports4k = true),

        // C. Lip-sync animations
        AiServiceSpec("lip_sync", "Lip-Sync Animation", "Make any face or avatar speak your audio", "lipsync",
            promptHint = "Optional direction: energetic presenter, calm narrator…",
            needsPrompt = false, inputKind = MediaKind.VIDEO, secondInput = MediaKind.AUDIO,
            params = listOf(ToolParam.Toggle("enhance_face", "Enhance face quality", true))),

        // D. Caption translation
        AiServiceSpec("translate_captions", "Translate Captions", "Translate SRT captions into 50+ languages", "translate",
            needsPrompt = false, inputKind = MediaKind.AUDIO,
            params = listOf(
                ToolParam.Choice("target", "Target language", listOf(
                    ParamOption("English", "English"), ParamOption("Spanish", "Spanish"), ParamOption("French", "French"),
                    ParamOption("German", "German"), ParamOption("Portuguese", "Portuguese"), ParamOption("Swahili", "Swahili"),
                    ParamOption("Arabic", "Arabic"), ParamOption("Hindi", "Hindi"), ParamOption("Chinese", "Chinese"),
                    ParamOption("Japanese", "Japanese"), ParamOption("Korean", "Korean"), ParamOption("Zulu", "Zulu"),
                    ParamOption("Chichewa", "Chichewa"), ParamOption("Russian", "Russian"), ParamOption("Turkish", "Turkish"),
                ), "Spanish"),
                ToolParam.Toggle("keep_timing", "Keep original timing", true),
            ), textResult = true),

        // E. Text → video
        AiServiceSpec("text_to_video", "Script → Video", "Turn a script or story into a full video", "script",
            promptHint = "Paste your script, story or idea. AI splits it into scenes…",
            params = listOf(
                ToolParam.Choice("platform", "Platform", platformOptions, "tiktok"),
                ToolParam.Slider("scenes", "Number of scenes", 1f, 6f, 3f, "", 5),
                ToolParam.Toggle("voiceover", "Generate AI voiceover", true),
            ), supports4k = true),

        // F. Screenshot studio
        AiServiceSpec("screenshot_studio", "AI Screenshot Studio", "Create & restyle screenshots and mockups", "screenshot",
            promptHint = "e.g. Put this screenshot inside an iPhone frame on a gradient background",
            inputKind = MediaKind.IMAGE,
            params = listOf(ToolParam.Choice("ratio", "Aspect", listOf(ParamOption("match_input_image", "Match input"), ParamOption("1:1", "Square"), ParamOption("9:16", "Story"), ParamOption("16:9", "Wide")), "match_input_image"))),

        // G. Audio → video
        AiServiceSpec("audio_to_video", "Audio → Music Video", "Generate visuals that match your track", "music_video",
            promptHint = "Describe the visuals: abstract waves, city at night, performance…",
            inputKind = MediaKind.AUDIO,
            params = listOf(
                ToolParam.Choice("platform", "Platform", platformOptions, "youtube_1080"),
                ToolParam.Toggle("analyze", "AI-analyze the audio first", true),
            ), supports4k = true),

        // H. Professional audio balancing
        AiServiceSpec("audio_master", "AI Audio Mastering", "Studio-level balance, denoise and loudness", "master",
            needsPrompt = false, inputKind = MediaKind.AUDIO,
            params = listOf(
                ToolParam.Choice("profile", "Profile", listOf(ParamOption("voice", "Voice / Podcast"), ParamOption("music", "Music"), ParamOption("broadcast", "Broadcast loudness")), "voice"),
                ToolParam.Toggle("loudnorm", "Loudness-normalize on device too (-14 LUFS)", true),
            )),

        // I. AI animation & video effects
        AiServiceSpec("video_effects", "AI Video Effects", "Restyle footage with generative effects", "effects",
            promptHint = "e.g. Turn this into a watercolor animation, anime style, claymation…",
            inputKind = MediaKind.VIDEO,
            params = listOf(ToolParam.Choice("strength", "Transformation", listOf(ParamOption("subtle", "Subtle"), ParamOption("balanced", "Balanced"), ParamOption("bold", "Bold")), "balanced"))),

        // J. Lyrics + album covers
        AiServiceSpec("lyrics_studio", "Lyrics & Album Covers", "Write songs and design cover art", "lyrics",
            promptHint = "Theme, mood, story of the song… e.g. hustling in Lilongwe, hope, afrobeat",
            params = listOf(
                ToolParam.Choice("genre", "Genre", listOf(ParamOption("Afrobeat", "Afrobeat"), ParamOption("Amapiano", "Amapiano"), ParamOption("Hip-Hop", "Hip-Hop"), ParamOption("R&B", "R&B"), ParamOption("Pop", "Pop"), ParamOption("Gospel", "Gospel"), ParamOption("Reggae", "Reggae"), ParamOption("Drill", "Drill"), ParamOption("EDM", "EDM"), ParamOption("Country", "Country")), "Afrobeat"),
                ToolParam.Toggle("cover", "Also generate album cover", true),
            ), textResult = true),

        // K. Lyrics → music
        AiServiceSpec("music_from_lyrics", "Lyrics → Song", "Sing your lyrics in any genre", "music",
            promptHint = "Paste lyrics (use [verse] / [chorus] markers). Empty = instrumental.",
            params = listOf(
                ToolParam.Choice("genre", "Genre / style tags", listOf(ParamOption("afrobeat, male vocals, upbeat", "Afrobeat"), ParamOption("amapiano, log drum, soulful vocals", "Amapiano"), ParamOption("hip hop, trap, rap vocals", "Hip-Hop / Trap"), ParamOption("pop, female vocals, catchy", "Pop"), ParamOption("r&b, smooth, soulful", "R&B"), ParamOption("gospel, choir, uplifting", "Gospel"), ParamOption("edm, dance, electronic", "EDM"), ParamOption("acoustic, guitar, intimate", "Acoustic"), ParamOption("instrumental, cinematic, orchestral", "Instrumental / Cinematic")), "afrobeat, male vocals, upbeat"),
                ToolParam.Slider("duration", "Duration", 15f, 180f, 60f, "s"),
            )),

        // L. Caption restyling
        AiServiceSpec("restyle_captions", "Restyle Captions", "Convert captions to SRT / VTT / ASS with viral styles", "restyle",
            needsPrompt = false, inputKind = MediaKind.AUDIO,
            params = listOf(
                ToolParam.Choice("format", "Output format", listOf(ParamOption("srt", "SRT"), ParamOption("vtt", "WebVTT"), ParamOption("ass", "ASS (styled)"), ParamOption("txt", "Plain text")), "ass"),
                ToolParam.Choice("style", "Style", styleOptions, "viral_bold"),
                ToolParam.Toggle("punch_up", "AI punch-up (hooks, emoji, emphasis)", false),
            ), textResult = true),

        // M. Viral templates
        AiServiceSpec("viral_templates", "Viral Template Studio", "Trending templates for TikTok, Reels, CapCut…", "trending",
            promptHint = "Niche: fitness, comedy, business, motivation, music…",
            params = listOf(
                ToolParam.Choice("platform", "Platform", listOf(ParamOption("tiktok", "TikTok"), ParamOption("instagram_reels", "Instagram Reels"), ParamOption("youtube_shorts", "YouTube Shorts"), ParamOption("facebook_reels", "Facebook Reels"), ParamOption("x_landscape", "X / Twitter"), ParamOption("capcut", "CapCut")), "tiktok"),
            ), textResult = true),

        // N. Outfit / wardrobe change
        AiServiceSpec("outfit_change", "AI Wardrobe Change", "Change the dressing of people in videos or photos", "wardrobe",
            promptHint = "e.g. Wear a tailored navy suit with a white shirt; keep the face identical",
            inputKind = MediaKind.VIDEO,
            params = listOf(
                ToolParam.Choice("target", "Apply to", listOf(ParamOption("video", "Whole video (AI video edit)"), ParamOption("photo", "Single photo / frame")), "video"),
            )),
    )

    fun byId(id: String): AiServiceSpec = ALL.first { it.id == id }
}
