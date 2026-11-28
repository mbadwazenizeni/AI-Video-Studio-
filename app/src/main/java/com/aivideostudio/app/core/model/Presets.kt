package com.aivideostudio.app.core.model

/** Viral / trending caption & text styles. Colors are ASS (&HAABBGGRR). */
data class TextStylePreset(
    val id: String,
    val label: String,
    val fontAsset: String?,          // null = system default (Roboto / sans)
    val fontName: String,            // name libass resolves (font file name without ext works via fontsdir)
    val sizeFactor: Float = 1.0f,    // relative to base size
    val primaryColor: String = "&H00FFFFFF",
    val outlineColor: String = "&H00000000",
    val backColor: String = "&H80000000",
    val bold: Boolean = true,
    val italic: Boolean = false,
    val borderStyle: Int = 1,        // 1 = outline + shadow, 3 = opaque box
    val outline: Float = 2.5f,
    val shadow: Float = 1.0f,
    val spacing: Float = 0f,
    val uppercase: Boolean = false,
    val animation: TextAnimation = TextAnimation.NONE,
)

enum class TextAnimation { NONE, POP, FADE, TYPEWRITER, KARAOKE, SLIDE_UP }

object TextStyles {
    val ALL = listOf(
        TextStylePreset("viral_bold", "Viral Bold (Yellow)", "Montserrat-Black.ttf", "Montserrat-Black", 1.15f, "&H0000E8FF", "&H00000000", bold = true, outline = 3.5f, shadow = 0f, uppercase = true, animation = TextAnimation.POP),
        TextStylePreset("beast_pop", "Beast Pop", "Anton-Regular.ttf", "Anton-Regular", 1.3f, "&H00FFFFFF", "&H00000000", outline = 5f, shadow = 2f, uppercase = true, animation = TextAnimation.POP),
        TextStylePreset("neon_glow", "Neon Glow", "ArchivoBlack-Regular.ttf", "ArchivoBlack-Regular", 1.05f, "&H00FFE922", "&H00FFB000", outline = 1.5f, shadow = 4f, animation = TextAnimation.FADE),
        TextStylePreset("tiktok_box", "TikTok Classic Box", null, "Roboto", 0.95f, "&H00FFFFFF", "&H00000000", "&HE6000000", borderStyle = 3, outline = 0f, shadow = 0f, animation = TextAnimation.NONE),
        TextStylePreset("bebas_clean", "Bebas Clean", "BebasNeue-Regular.ttf", "BebasNeue-Regular", 1.1f, "&H00FFFFFF", "&H00101010", outline = 2f, shadow = 1f, spacing = 1.5f, uppercase = true),
        TextStylePreset("archivo_headline", "Archivo Headline", "ArchivoBlack-Regular.ttf", "ArchivoBlack-Regular", 1.0f, "&H00FFFFFF", "&H00201A8B", outline = 3f, shadow = 0f, uppercase = true, animation = TextAnimation.SLIDE_UP),
        TextStylePreset("terminal", "Terminal Typewriter", null, "monospace", 0.85f, "&H004AFF4A", "&H00000000", "&HC8000000", borderStyle = 3, bold = false, animation = TextAnimation.TYPEWRITER),
        TextStylePreset("karaoke", "Karaoke Highlight", "Montserrat-ExtraBold.ttf", "Montserrat-ExtraBold", 1.1f, "&H0000D7FF", "&H00000000", outline = 3f, animation = TextAnimation.KARAOKE),
        TextStylePreset("sunset", "Sunset Gradient", "Montserrat-Black.ttf", "Montserrat-Black", 1.1f, "&H003C6CFF", "&H00201040", outline = 3f, shadow = 2f, animation = TextAnimation.FADE),
        TextStylePreset("minimal", "Minimal Clean", null, "Roboto", 0.85f, "&H00FFFFFF", "&H64000000", bold = false, outline = 1f, shadow = 0f),
        TextStylePreset("quote_serif", "Quote Serif", null, "serif", 0.95f, "&H00F0F0F0", "&H00000000", bold = false, italic = true, outline = 1.5f, shadow = 1f, animation = TextAnimation.FADE),
        TextStylePreset("meme_impact", "Meme Impact", "Anton-Regular.ttf", "Anton-Regular", 1.25f, "&H00FFFFFF", "&H00000000", outline = 4.5f, shadow = 0f, uppercase = true),
    )

    fun byId(id: String): TextStylePreset = ALL.firstOrNull { it.id == id } ?: ALL[0]
}

/** Trending photo / video looks, expressed as FFmpeg filter chains. */
data class LookPreset(val id: String, val label: String, val videoFilters: String)

object LookPresets {
    val ALL = listOf(
        LookPreset("none", "Original", ""),
        LookPreset("vivid", "Vivid Pop", "eq=saturation=1.45:contrast=1.12:brightness=0.02,unsharp=5:5:0.6"),
        LookPreset("cinematic", "Cinematic Teal & Orange", "colorbalance=rs=-0.12:gs=0.0:bs=0.15:rm=0.10:gm=0.02:bm=-0.08:rh=0.08:bh=-0.10,eq=contrast=1.10:saturation=1.08,curves=preset=increase_contrast"),
        LookPreset("golden_hour", "Golden Hour", "colorbalance=rs=0.18:gs=0.06:bs=-0.14:rm=0.12:bm=-0.10,eq=brightness=0.04:saturation=1.2"),
        LookPreset("noir", "Film Noir", "hue=s=0,eq=contrast=1.35:brightness=-0.03,vignette=PI/4"),
        LookPreset("vintage", "Vintage Film", "curves=preset=vintage,noise=alls=6:allf=t,vignette=PI/5,eq=saturation=0.85"),
        LookPreset("vhs", "Retro VHS", "curves=preset=vintage,noise=alls=10:allf=t+u,colorchannelmixer=rr=1.05:bb=0.95,eq=saturation=1.15"),
        LookPreset("dreamy", "Dreamy Soft Glow", "gblur=sigma=6[blur];[in][blur]blend=all_mode=screen:all_opacity=0.35,eq=brightness=0.03:saturation=1.1"),
        LookPreset("cool", "Cool Blue", "colorbalance=rs=-0.15:bs=0.18:bm=0.10,eq=saturation=1.05"),
        LookPreset("warm", "Warm Tone", "colorbalance=rs=0.15:bs=-0.15:rm=0.08,eq=brightness=0.02"),
        LookPreset("dramatic", "Dramatic HDR", "eq=contrast=1.30:saturation=1.25:brightness=-0.02,unsharp=7:7:1.0,vignette=PI/6"),
        LookPreset("cyberpunk", "Cyberpunk Neon", "colorbalance=rs=0.12:bs=0.20:gm=-0.05:rh=-0.08:bh=0.15,eq=contrast=1.2:saturation=1.5"),
        LookPreset("fade_film", "Faded Film", "curves=preset=lighter,eq=saturation=0.8:contrast=0.95"),
        LookPreset("sketch", "Pencil Sketch", "format=gray,edgedetect=low=0.1:high=0.35,negate"),
        LookPreset("pop_art", "Pop Art", "eq=saturation=2.2:contrast=1.35,hue=h=12"),
        LookPreset("infrared", "Infrared", "hue=h=180:s=1.6,eq=contrast=1.15"),
        LookPreset("sharpen", "Crystal Sharpen", "unsharp=7:7:1.2:7:7:0.4"),
        LookPreset("soft_blur", "Soft Focus", "gblur=sigma=1.6,eq=brightness=0.02"),
    )

    fun byId(id: String): LookPreset = ALL.firstOrNull { it.id == id } ?: ALL[0]

    /** Chains that need a labeled split input (handled specially by the builder). */
    fun needsSplit(id: String): Boolean = id == "dreamy"
}

/** Offline voice transformation presets. */
data class VoicePreset(val id: String, val label: String, val filters: String)

object VoicePresets {
    val ALL = listOf(
        VoicePreset("original", "Original", ""),
        VoicePreset("deep", "Deep Voice", "asetrate=44100*0.78,aresample=44100,atempo=1.28"),
        VoicePreset("chipmunk", "Chipmunk", "asetrate=44100*1.45,aresample=44100,atempo=0.69"),
        VoicePreset("robot", "Robot", "acrusher=bits=6:samples=8:mode=log,chorus=0.5:0.9:50:0.4:0.25:2:t"),
        VoicePreset("alien", "Alien", "asetrate=44100*1.22,aresample=44100,atempo=0.82,tremolo=f=7:d=0.6"),
        VoicePreset("telephone", "Telephone", "highpass=f=500,lowpass=f=2800,acrusher=bits=10:samples=4"),
        VoicePreset("megaphone", "Megaphone", "highpass=f=350,lowpass=f=3800,volume=2.2,acompressor=threshold=0.1:ratio=8"),
        VoicePreset("cathedral", "Cathedral", "aecho=0.8:0.9:120|240|360:0.4|0.25|0.15"),
        VoicePreset("stadium", "Stadium Announcer", "acompressor=threshold=0.08:ratio=6:attack=10:release=200,aecho=0.7:0.6:180:0.3,volume=1.5"),
        VoicePreset("nightcore", "Nightcore", "asetrate=44100*1.25,aresample=44100"),
        VoicePreset("slowed_reverb", "Slowed + Reverb", "asetrate=44100*0.85,aresample=44100,aecho=0.8:0.85:150|300:0.35|0.2"),
        VoicePreset("whisper", "Whisper", "highpass=f=250,volume=0.7,afftdn=nr=8"),
    )

    fun byId(id: String): VoicePreset = ALL.firstOrNull { it.id == id } ?: ALL[0]
}

/** xfade transition ids used when joining clips and in slideshows. */
object Transitions {
    val ALL = listOf(
        ParamOption("none", "Hard cut"),
        ParamOption("fade", "Fade"),
        ParamOption("dissolve", "Dissolve"),
        ParamOption("wipeleft", "Wipe left"),
        ParamOption("wiperight", "Wipe right"),
        ParamOption("slideup", "Slide up"),
        ParamOption("circleopen", "Circle open"),
        ParamOption("pixelize", "Pixelize"),
        ParamOption("radial", "Radial"),
        ParamOption("smoothleft", "Smooth left"),
    )
}
