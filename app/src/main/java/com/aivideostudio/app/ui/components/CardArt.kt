package com.aivideostudio.app.ui.components

import com.aivideostudio.app.R
import com.aivideostudio.app.core.model.ToolCategory

/**
 * Card artwork (res/drawable-nodpi, WebP). Kept in the UI layer so the pure-Kotlin
 * catalogs stay JVM-testable without Android resource references.
 */

/** One image per offline-tool category — covers all 45+ tools. */
fun toolArt(category: ToolCategory): Int = when (category) {
    ToolCategory.VIDEO -> R.drawable.art_cat_video
    ToolCategory.AUDIO -> R.drawable.art_cat_audio
    ToolCategory.IMAGE -> R.drawable.art_cat_image
    ToolCategory.TEXT -> R.drawable.art_cat_text
    ToolCategory.AI_ON_DEVICE -> R.drawable.art_cat_ai
}

/** Artwork for the 14 online AI services (unique art where generated). */
fun aiArt(serviceId: String): Int = when (serviceId) {
    "image_audio_to_video" -> R.drawable.art_ai_image_audio_to_video
    "prompt_to_video" -> R.drawable.art_ai_prompt_to_video
    "lip_sync" -> R.drawable.art_ai_lip_sync
    "translate_captions" -> R.drawable.art_cat_text
    "text_to_video" -> R.drawable.art_cat_video
    "screenshot_studio" -> R.drawable.art_cat_image
    "audio_to_video" -> R.drawable.art_cat_audio
    "audio_master" -> R.drawable.art_cat_audio
    "video_effects" -> R.drawable.art_cat_video
    "lyrics_studio" -> R.drawable.art_cat_text
    "music_from_lyrics" -> R.drawable.art_cat_audio
    "restyle_captions" -> R.drawable.art_cat_text
    "viral_templates" -> R.drawable.art_cat_ai
    "outfit_change" -> R.drawable.art_cat_image
    else -> R.drawable.art_cat_ai
}
