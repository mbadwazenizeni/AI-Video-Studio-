package com.aivideostudio.app

import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.StickerCatalog
import com.aivideostudio.app.core.model.TemplateCatalog
import com.aivideostudio.app.core.model.TemplateMedia
import com.aivideostudio.app.core.model.TimelineTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P2.4 templates and the sticker catalog. */
class TemplatesTest {

    private fun video(path: String, duration: Double) = TemplateMedia(path, MediaKind.VIDEO, duration)
    private fun image(path: String) = TemplateMedia(path, MediaKind.IMAGE, 0.0)

    @Test fun catalogIdsAreUniqueAndLookupWorks() {
        val ids = TemplateCatalog.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertNotNull(TemplateCatalog.byId("viral_reel"))
        assertNull(TemplateCatalog.byId("does_not_exist"))
    }

    @Test fun applyFillsSlotsWithCorrectKindsAndDurations() {
        val template = TemplateCatalog.byId("before_after")!!
        val project = template.apply(listOf(video("/a.mp4", 4.0), video("/b.mp4", 6.0)), "BA", id = "p", now = 0L)
        assertEquals(2, project.clips.size)
        assertEquals(4.0, project.clips[0].durationSec, 1e-9)
        assertEquals(6.0, project.clips[1].durationSec, 1e-9)
        assertEquals("youtube_shorts", project.platformId)
        assertEquals("p", project.id)
    }

    @Test fun applyUsesImageSlotDuration() {
        val template = TemplateCatalog.byId("photo_slideshow")!!
        val project = template.apply(List(4) { image("/p$it.jpg") }, "Slideshow", id = "p", now = 0L)
        assertEquals(4, project.clips.size)
        assertTrue(project.clips.all { it.kind == MediaKind.IMAGE && it.durationSec == 3.0 })
    }

    @Test fun applyWithFewerMediaFillsOnlyAvailableSlots() {
        val template = TemplateCatalog.byId("viral_reel")!!
        val project = template.apply(listOf(video("/a.mp4", 2.0)), "Partial", id = "p", now = 0L)
        assertEquals(1, project.clips.size)
    }

    @Test fun firstClipHasNoTransitionOthersInheritSlot() {
        val template = TemplateCatalog.byId("photo_slideshow")!!
        val project = template.apply(List(4) { image("/p$it.jpg") }, "S", id = "p", now = 0L)
        assertEquals("none", project.clips[0].transitionIn)
        assertEquals("fade", project.clips[1].transitionIn)
    }

    @Test fun titlesAreLaidOutAcrossTotalDuration() {
        val template = TemplateCatalog.byId("before_after")!!
        val project = template.apply(listOf(video("/a.mp4", 4.0), video("/b.mp4", 6.0)), "BA", id = "p", now = 0L)
        val total = TimelineTiming.duration(project.clips)
        assertEquals(9.5, total, 1e-9) // 4 + 6 - 0.5 fade overlap
        assertEquals(2, project.texts.size)
        assertEquals(0.0, project.texts[0].startSec, 1e-9)
        assertEquals(4.75, project.texts[0].endSec, 1e-9)
        assertEquals(4.75, project.texts[1].startSec, 1e-9)
        assertEquals(0.0, project.texts[1].endSec, 1e-9) // endFraction >= 1 → whole timeline
    }

    @Test fun wholeTimelineTitleHasZeroEnd() {
        val template = TemplateCatalog.byId("quote_card")!!
        val project = template.apply(listOf(image("/bg.jpg")), "Quote", id = "p", now = 0L)
        assertEquals(1, project.texts.size)
        assertEquals(0.0, project.texts[0].endSec, 1e-9)
        assertEquals("center", project.texts[0].position)
    }

    @Test fun stickerCatalogIsWellFormed() {
        val ids = StickerCatalog.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(StickerCatalog.ALL.isNotEmpty())
        assertTrue(StickerCatalog.ALL.all { it.assetPath.endsWith(".png") && it.assetPath.startsWith("stickers/") })
        assertNotNull(StickerCatalog.byId("heart"))
        assertNull(StickerCatalog.byId("nope"))
    }
}
