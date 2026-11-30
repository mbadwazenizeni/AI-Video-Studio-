package com.aivideostudio.app

import com.aivideostudio.app.core.engine.CommandPlan
import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineOverlay
import com.aivideostudio.app.core.model.TimelineText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P3.1 single-pass render graph: static titles (drawtext), animated titles (ASS) and
 * picture overlays must composite inside ONE re-encode instead of one pass each.
 */
class SinglePassTest {

    private fun plan(
        texts: List<TimelineText> = emptyList(),
        overlays: List<TimelineOverlay> = emptyList(),
    ): CommandPlan = EditorRenderer.build(
        Project(
            id = "sp", name = "sp",
            clips = listOf(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 10.0)),
            texts = texts,
            overlays = overlays,
            platformId = "tiktok",
        ),
        mapOf("/in.mp4" to MediaInfo("/in.mp4", MediaKind.VIDEO, durationSec = 10.0, width = 1080, height = 1920)),
        "/tmp/work", "/out.mp4", "/fonts", { null }, true,
    )

    private fun filterOf(step: com.aivideostudio.app.core.engine.CommandStep) =
        step.args[step.args.indexOf("-filter_complex") + 1]

    @Test fun textsAndOverlaysRenderInOneReencode() {
        val plan = plan(
            texts = listOf(
                TimelineText("s", "Static", "minimal"),
                TimelineText("a", "Animated", "viral_bold"),
            ),
            overlays = listOf(TimelineOverlay("o", "/sticker.png", MediaKind.IMAGE, startSec = 0.0, endSec = 5.0, scale = 0.3f)),
        )
        val passes = plan.steps.filter { it.label == "Rendering texts & overlays" }
        assertEquals(1, passes.size)
        val f = filterOf(passes.single())
        assertTrue("drawtext missing", f.contains("drawtext="))
        assertTrue("ass missing", f.contains("ass="))
        assertTrue("overlay missing", f.contains("overlay="))
        // the old per-concern passes must not exist anymore
        assertFalse(plan.steps.any { it.label == "Burning text overlays" })
        assertFalse(plan.steps.any { it.label == "Compositing overlays" })
        assertFalse(plan.steps.any { it.label.startsWith("Burning animated text") })
        // the fused pass writes the final artifact directly; no extra copy pass
        assertEquals(listOf("Rendering texts & overlays"), plan.steps.map { it.label }.filter { it == "Rendering texts & overlays" })
        assertFalse(plan.steps.any { it.label == "Finalizing" })
        assertEquals("/out.mp4", plan.outputPath)
    }

    @Test fun twoAnimatedTitlesShareOnePass() {
        val plan = plan(texts = listOf(
            TimelineText("a", "Alpha", "viral_bold"),
            TimelineText("b", "Beta", "beast_pop"),
        ))
        val passes = plan.steps.filter { it.label == "Rendering texts & overlays" }
        assertEquals(1, passes.size)
        val f = filterOf(passes.single())
        assertEquals(2, Regex("ass=").findAll(f).count())
    }

    @Test fun overlaysOnlyPassAddsShortest() {
        val plan = plan(overlays = listOf(TimelineOverlay("o", "/sticker.png", MediaKind.IMAGE, startSec = 0.0, endSec = 5.0, scale = 0.3f)))
        val pass = plan.steps.single { it.label == "Rendering texts & overlays" }
        assertTrue(pass.args.contains("-shortest"))
    }

    @Test fun textsOnlyPassDoesNotAddShortest() {
        val plan = plan(texts = listOf(TimelineText("s", "Static", "minimal")))
        val pass = plan.steps.single { it.label == "Rendering texts & overlays" }
        assertFalse(pass.args.contains("-shortest"))
    }

    @Test fun noTextsAndNoOverlaysSkipThePassEntirely() {
        val plan = plan()
        assertFalse(plan.steps.any { it.label == "Rendering texts & overlays" })
        assertEquals("/out.mp4", plan.outputPath)
    }

    @Test fun writesHappenBeforeTheSingleReencode() {
        val plan = plan(
            texts = listOf(TimelineText("s", "Static", "minimal"), TimelineText("a", "Animated", "viral_bold")),
            overlays = listOf(TimelineOverlay("o", "/sticker.png", MediaKind.IMAGE, startSec = 0.0, endSec = 5.0, scale = 0.3f)),
        )
        val writes = plan.steps.indexOfFirst { it.label == "Preparing animated text 1" }
        val pass = plan.steps.indexOfFirst { it.label == "Rendering texts & overlays" }
        assertTrue(writes in 0 until pass)
    }
}
