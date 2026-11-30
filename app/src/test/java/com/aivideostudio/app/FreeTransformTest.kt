package com.aivideostudio.app

import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.model.Keyframe
import com.aivideostudio.app.core.model.KeyframeProperty
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineOverlay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P1.4 overlay free transform (position + rotation). */
class FreeTransformTest {

    private fun renderOverlay(overlay: TimelineOverlay): String {
        val project = Project(
            id = "ft", name = "Free transform",
            clips = listOf(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 10.0)),
            overlays = listOf(overlay),
            platformId = "tiktok",
        )
        val plan = EditorRenderer.build(
            project, mapOf("/in.mp4" to MediaInfo("/in.mp4", MediaKind.VIDEO, durationSec = 10.0, width = 1080, height = 1920)),
            "/tmp/work", "/out.mp4", "/fonts", { null }, true,
        )
        val step = plan.steps.first { it.label == "Rendering texts & overlays" }
        return step.args[step.args.indexOf("-filter_complex") + 1]
    }

    @Test fun hasFreePositionFlag() {
        assertTrue(TimelineOverlay("o", "/l.png", x = 0.5f, y = 0.5f).hasFreePosition)
        assertFalse(TimelineOverlay("o", "/l.png").hasFreePosition)
        assertFalse(TimelineOverlay("o", "/l.png", x = 0.5f, y = -1f).hasFreePosition)
    }

    @Test fun freePositionEmitsNormalizedCenterExpression() {
        val fc = renderOverlay(TimelineOverlay("o", "/l.png", x = 0.25f, y = 0.75f, startSec = 0.0, endSec = 5.0))
        assertTrue(fc.contains("0.25*W-w/2"))
        assertTrue(fc.contains("0.75*H-h/2"))
    }

    @Test fun anchorFallbackWhenNoFreePosition() {
        val fc = renderOverlay(TimelineOverlay("o", "/l.png", position = "center", startSec = 0.0, endSec = 5.0))
        assertTrue(fc.contains("(W-w)/2"))
        assertFalse(fc.contains("*W-w/2"))
    }

    @Test fun rotationEmitsRotateFilter() {
        val fc = renderOverlay(TimelineOverlay("o", "/l.png", rotation = 45f, startSec = 0.0, endSec = 5.0))
        assertTrue(fc.contains("rotate="))
        assertTrue(fc.contains("rotw(iw)"))
        assertTrue(fc.contains("fillcolor=black@0"))
    }

    @Test fun noRotationOmitsRotateFilter() {
        val fc = renderOverlay(TimelineOverlay("o", "/l.png", startSec = 0.0, endSec = 5.0))
        assertFalse(fc.contains("rotate="))
    }

    @Test fun keyframePositionOverridesFreePosition() {
        val overlay = TimelineOverlay(
            "o", "/l.png", x = 0.5f, y = 0.5f, startSec = 0.0, endSec = 5.0,
            keyframes = listOf(Keyframe(0.0, KeyframeProperty.X, 0.0), Keyframe(2.0, KeyframeProperty.X, 1.0)),
        )
        val fc = renderOverlay(overlay)
        // Animated X uses the keyframe expression (normalized center), not the static free position.
        assertTrue(fc.contains("if(lt(t,"))
        assertTrue(fc.contains("*W-w/2"))
    }
}
