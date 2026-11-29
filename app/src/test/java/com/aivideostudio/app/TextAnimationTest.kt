package com.aivideostudio.app

import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.engine.TextCommands
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TextAnimation
import com.aivideostudio.app.core.model.TextStyles
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P2.2 editor text animation (ASS routing for animated titles). */
class TextAnimationTest {

    @Test fun effectiveAnimationUsesStyleDefault() {
        val text = TimelineText("t", "Hi", "viral_bold") // POP by default
        assertEquals(TextAnimation.POP, TextCommands.effectiveAnimation(text, TextStyles.byId("viral_bold")))
    }

    @Test fun effectiveAnimationOverrideWins() {
        val text = TimelineText("t", "Hi", "minimal", animationId = "FADE")
        assertEquals(TextAnimation.FADE, TextCommands.effectiveAnimation(text, TextStyles.byId("minimal")))
    }

    @Test fun effectiveAnimationNoneOverrideDisables() {
        val text = TimelineText("t", "Hi", "viral_bold", animationId = "NONE")
        assertEquals(TextAnimation.NONE, TextCommands.effectiveAnimation(text, TextStyles.byId("viral_bold")))
    }

    @Test fun unknownOverrideFallsBackToStyle() {
        val text = TimelineText("t", "Hi", "viral_bold", animationId = "BOGUS")
        assertEquals(TextAnimation.POP, TextCommands.effectiveAnimation(text, TextStyles.byId("viral_bold")))
    }

    private fun renderTexts(texts: List<TimelineText>, codec: String = "h264") = EditorRenderer.build(
        Project(
            id = "ta", name = "Text anim",
            clips = listOf(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 10.0)),
            texts = texts, platformId = "tiktok", exportCodec = codec,
        ),
        mapOf("/in.mp4" to MediaInfo("/in.mp4", MediaKind.VIDEO, durationSec = 10.0, width = 1080, height = 1920)),
        "/tmp/work", "/out.mp4", "/fonts", { null }, true,
    )

    @Test fun staticTextUsesDrawtext() {
        val plan = renderTexts(listOf(TimelineText("t", "Hi", "minimal")))
        assertTrue(plan.steps.any { it.label == "Burning text overlays" })
        assertFalse(plan.steps.any { it.label.startsWith("Burning animated text") })
    }

    @Test fun animatedTextUsesAssEngine() {
        val plan = renderTexts(listOf(TimelineText("t", "Hi", "viral_bold"))) // POP
        assertTrue(plan.steps.any { it.label.startsWith("Burning animated text") })
        assertFalse(plan.steps.any { it.label == "Burning text overlays" })
        val step = plan.steps.first { it.label.startsWith("Burning animated text") }
        assertTrue(step.args.any { it.startsWith("ass=") && it.contains("fontsdir=") })
        assertTrue(plan.steps.any { it.args.firstOrNull() == "__WRITE_FILE__" && it.args[1].endsWith(".ass") })
    }

    @Test fun animatedTextRespectsExportCodec() {
        val plan = renderTexts(listOf(TimelineText("t", "Hi", "viral_bold")), codec = "hevc")
        val step = plan.steps.first { it.label.startsWith("Burning animated text") }
        assertTrue(step.args.contains("libx265"))
    }

    @Test fun mixedStaticAndAnimatedUseBothPaths() {
        val plan = renderTexts(listOf(TimelineText("s", "Static", "minimal"), TimelineText("a", "Animated", "viral_bold")))
        assertTrue(plan.steps.any { it.label == "Burning text overlays" })
        assertTrue(plan.steps.any { it.label.startsWith("Burning animated text") })
    }

    @Test fun animationOverrideRoutesStaticStyleToAss() {
        val plan = renderTexts(listOf(TimelineText("t", "Hi", "minimal", animationId = "SLIDE_UP")))
        assertTrue(plan.steps.any { it.label.startsWith("Burning animated text") })
    }
}
