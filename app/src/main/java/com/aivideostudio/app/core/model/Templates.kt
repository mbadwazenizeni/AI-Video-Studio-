package com.aivideostudio.app.core.model

import java.util.UUID

/** A media file offered to fill a template slot. */
data class TemplateMedia(val path: String, val kind: MediaKind, val durationSec: Double)

/** One clip slot in a template: how long a photo holds and how it transitions in. */
data class TemplateSlot(
    val imageDurationSec: Double = 4.0,
    val transitionIn: String = "none",
    val transitionDurationSec: Double = 0.5,
)

/** A title placed relative to the finished timeline duration (fractions 0..1). */
data class TemplateText(
    val text: String,
    val styleId: String = "viral_bold",
    val position: String = "bottom",
    val startFraction: Double = 0.0,
    val endFraction: Double = 1.0,
    val sizeFactor: Float = 1f,
    val animationId: String = "",
)

/**
 * A reusable timeline blueprint (P2.4). [apply] fills the ordered [slots] with the
 * user's media and lays out the template's titles across the resulting duration.
 * Pure and JVM-testable: no Android or IO dependencies.
 */
data class ProjectTemplate(
    val id: String,
    val label: String,
    val description: String,
    val platformId: String,
    val slots: List<TemplateSlot>,
    val texts: List<TemplateText> = emptyList(),
) {
    val slotCount: Int get() = slots.size

    fun apply(
        media: List<TemplateMedia>,
        name: String,
        id: String = UUID.randomUUID().toString(),
        now: Long = System.currentTimeMillis(),
    ): Project {
        val clips = slots.mapIndexedNotNull { index, slot ->
            val m = media.getOrNull(index) ?: return@mapIndexedNotNull null
            val duration = if (m.kind == MediaKind.IMAGE) slot.imageDurationSec else m.durationSec.coerceAtLeast(0.1)
            TimelineClip(
                id = UUID.randomUUID().toString(),
                path = m.path,
                kind = m.kind,
                durationSec = duration,
                transitionIn = if (index == 0) "none" else slot.transitionIn,
                transitionDurationSec = slot.transitionDurationSec,
            )
        }
        val total = TimelineTiming.duration(clips)
        val titles = texts.map { t ->
            TimelineText(
                id = UUID.randomUUID().toString(),
                text = t.text,
                styleId = t.styleId,
                startSec = t.startFraction * total,
                endSec = if (t.endFraction >= 1.0) 0.0 else t.endFraction * total,
                position = t.position,
                sizeFactor = t.sizeFactor,
                animationId = t.animationId,
            )
        }
        return Project(
            id = id, name = name, platformId = platformId,
            clips = clips, texts = titles, createdAt = now, updatedAt = now,
        )
    }
}

object TemplateCatalog {
    val ALL: List<ProjectTemplate> = listOf(
        ProjectTemplate(
            "viral_reel", "Viral Reel", "Three fast clips with a hook title and a call-to-action.", "instagram_reels",
            listOf(TemplateSlot(transitionIn = "fade"), TemplateSlot(transitionIn = "fade"), TemplateSlot(transitionIn = "fade")),
            listOf(
                TemplateText("WAIT FOR IT…", "viral_bold", "top", 0.0, 0.35, 1.2f, "POP"),
                TemplateText("FOLLOW FOR MORE", "viral_bold", "bottom", 0.7, 1.0, 1.0f, "SLIDE_UP"),
            ),
        ),
        ProjectTemplate(
            "photo_slideshow", "Photo Slideshow", "Four photos with smooth fades and a centered title.", "instagram_feed",
            listOf(TemplateSlot(3.0, "fade"), TemplateSlot(3.0, "fade"), TemplateSlot(3.0, "fade"), TemplateSlot(3.0, "fade")),
            listOf(TemplateText("MY STORY", "minimal", "center", 0.0, 1.0, 1.3f, "FADE")),
        ),
        ProjectTemplate(
            "quote_card", "Quote Card", "A single backdrop with an animated quote.", "instagram_portrait",
            listOf(TemplateSlot(6.0)),
            listOf(TemplateText("\"Make it happen.\"", "minimal", "center", 0.0, 1.0, 1.4f, "FADE")),
        ),
        ProjectTemplate(
            "before_after", "Before / After", "Two clips labeled BEFORE and AFTER.", "youtube_shorts",
            listOf(TemplateSlot(), TemplateSlot(transitionIn = "fade")),
            listOf(
                TemplateText("BEFORE", "viral_bold", "top", 0.0, 0.5, 1.1f),
                TemplateText("AFTER", "viral_bold", "top", 0.5, 1.0, 1.1f),
            ),
        ),
    )

    fun byId(id: String): ProjectTemplate? = ALL.firstOrNull { it.id == id }
}
