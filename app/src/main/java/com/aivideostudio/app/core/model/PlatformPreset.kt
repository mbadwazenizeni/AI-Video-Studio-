package com.aivideostudio.app.core.model

/**
 * Export presets for every major social platform, up to Ultra HD 4K.
 * Bitrates follow each platform's published upload guidance (approximate).
 */
data class PlatformPreset(
    val id: String,
    val label: String,
    val platform: String,
    val aspectW: Int,
    val aspectH: Int,
    val maxW: Int,
    val maxH: Int,
    val defaultW: Int,
    val defaultH: Int,
    val fps: Int = 30,
    val maxDurationSec: Int? = null,
    val videoBitrateKbps: Int = 8000,
    val audioBitrateKbps: Int = 192,
) {
    val aspectLabel: String get() = "$aspectW:$aspectH"
    val isUhd: Boolean get() = maxW >= 3840 || maxH >= 3840

    companion object {
        val ALL = listOf(
            PlatformPreset("youtube_4k", "YouTube 4K", "YouTube", 16, 9, 3840, 2160, 3840, 2160, 30, null, 35000, 192),
            PlatformPreset("youtube_1080", "YouTube HD", "YouTube", 16, 9, 1920, 1080, 1920, 1080, 30, null, 8000, 192),
            PlatformPreset("youtube_shorts", "YouTube Shorts", "YouTube", 9, 16, 1080, 1920, 1080, 1920, 30, 180, 10000, 192),
            PlatformPreset("facebook_feed", "Facebook Feed", "Facebook", 16, 9, 1920, 1080, 1920, 1080, 30, null, 8000, 128),
            PlatformPreset("facebook_reels", "Facebook Reels", "Facebook", 9, 16, 1080, 1920, 1080, 1920, 30, 90, 10000, 192),
            PlatformPreset("instagram_feed", "Instagram Feed", "Instagram", 1, 1, 1080, 1080, 1080, 1080, 30, 60, 8000, 192),
            PlatformPreset("instagram_portrait", "Instagram Portrait", "Instagram", 4, 5, 1080, 1350, 1080, 1350, 30, 60, 8000, 192),
            PlatformPreset("instagram_reels", "Instagram Reels", "Instagram", 9, 16, 1080, 1920, 1080, 1920, 30, 90, 10000, 192),
            PlatformPreset("instagram_stories", "Instagram Stories", "Instagram", 9, 16, 1080, 1920, 1080, 1920, 30, 60, 10000, 192),
            PlatformPreset("tiktok", "TikTok", "TikTok", 9, 16, 1080, 1920, 1080, 1920, 30, 600, 10000, 192),
            PlatformPreset("x_landscape", "X / Twitter", "X (Twitter)", 16, 9, 1920, 1080, 1920, 1080, 30, 140, 8000, 192),
            PlatformPreset("x_square", "X / Twitter Square", "X (Twitter)", 1, 1, 1080, 1080, 1080, 1080, 30, 140, 8000, 192),
            PlatformPreset("snapchat", "Snapchat Spotlight", "Snapchat", 9, 16, 1080, 1920, 1080, 1920, 30, 60, 10000, 192),
            PlatformPreset("linkedin", "LinkedIn", "LinkedIn", 16, 9, 1920, 1080, 1920, 1080, 30, 600, 8000, 192),
            PlatformPreset("pinterest", "Pinterest", "Pinterest", 2, 3, 1000, 1500, 1000, 1500, 30, 90, 8000, 192),
            PlatformPreset("whatsapp_status", "WhatsApp Status", "WhatsApp", 9, 16, 1080, 1920, 720, 1280, 30, 60, 4000, 128),
            PlatformPreset("custom_uhd", "Custom 4K UHD", "Custom", 16, 9, 3840, 2160, 3840, 2160, 60, null, 45000, 256),
        )

        fun byId(id: String): PlatformPreset = ALL.firstOrNull { it.id == id } ?: ALL[1]
    }
}

/** How the source frame is adapted to the target aspect ratio. */
enum class FitMode(val label: String) {
    FIT_PAD("Fit (blur bars)"),
    FIT_BLACK("Fit (black bars)"),
    FILL_CROP("Fill (crop)"),
    STRETCH("Stretch"),
}
