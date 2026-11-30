package com.aivideostudio.app

import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.model.Easing
import com.aivideostudio.app.core.model.Keyframe
import com.aivideostudio.app.core.model.KeyframeInterpolator
import com.aivideostudio.app.core.model.KeyframeProperty
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P1.3 keyframe model, interpolator, and renderer expressions. */
class KeyframeTest {

    private fun kf(t: Double, p: KeyframeProperty, v: Double, e: Easing = Easing.LINEAR) = Keyframe(t, p, v, e)

    // ── Easing curves ──

    @Test fun easingEndpointsAreFixed() {
        for (e in Easing.entries) {
            assertEquals(0.0, e.apply(0.0), 1e-9)
            assertEquals(1.0, e.apply(1.0), 1e-9)
        }
    }

    @Test fun easingIsMonotonicAndClamped() {
        for (e in Easing.entries) {
            var prev = -1.0
            for (i in 0..10) {
                val v = e.apply(i / 10.0)
                assertTrue("$e not monotonic at $i", v >= prev - 1e-9)
                prev = v
            }
            assertEquals(0.0, e.apply(-0.5), 1e-9)
            assertEquals(1.0, e.apply(1.5), 1e-9)
        }
    }

    @Test fun easeInStartsSlowEaseOutEndsSlow() {
        assertTrue(Easing.EASE_IN.apply(0.25) < 0.25)
        assertTrue(Easing.EASE_OUT.apply(0.75) > 0.75)
        assertEquals(0.5, Easing.EASE_IN_OUT.apply(0.5), 1e-9)
    }

    // ── Interpolator ──

    @Test fun noKeyframesReturnsBase() {
        assertEquals(0.3, KeyframeInterpolator.valueAt(emptyList(), KeyframeProperty.SCALE, 1.0, baseScale = 0.3), 1e-9)
        assertEquals(0.8, KeyframeInterpolator.valueAt(emptyList(), KeyframeProperty.OPACITY, 1.0, baseOpacity = 0.8), 1e-9)
    }

    @Test fun linearInterpolationMidpoint() {
        val track = listOf(kf(0.0, KeyframeProperty.X, 0.0), kf(2.0, KeyframeProperty.X, 100.0))
        assertEquals(50.0, KeyframeInterpolator.valueAt(track, KeyframeProperty.X, 1.0), 1e-9)
        assertEquals(25.0, KeyframeInterpolator.valueAt(track, KeyframeProperty.X, 0.5), 1e-9)
    }

    @Test fun clampsBeforeFirstAndAfterLast() {
        val track = listOf(kf(1.0, KeyframeProperty.OPACITY, 0.2), kf(3.0, KeyframeProperty.OPACITY, 0.9))
        assertEquals(0.2, KeyframeInterpolator.valueAt(track, KeyframeProperty.OPACITY, 0.0), 1e-9)
        assertEquals(0.9, KeyframeInterpolator.valueAt(track, KeyframeProperty.OPACITY, 5.0), 1e-9)
    }

    @Test fun unsortedKeyframesAreSorted() {
        val track = listOf(kf(2.0, KeyframeProperty.X, 100.0), kf(0.0, KeyframeProperty.X, 0.0))
        assertEquals(50.0, KeyframeInterpolator.valueAt(track, KeyframeProperty.X, 1.0), 1e-9)
    }

    @Test fun propertiesAreIndependent() {
        val track = listOf(kf(0.0, KeyframeProperty.X, 0.0), kf(2.0, KeyframeProperty.X, 100.0))
        // Y has no keyframes → base value, unaffected by X track.
        assertEquals(42.0, KeyframeInterpolator.valueAt(track, KeyframeProperty.Y, 1.0, baseY = 42.0), 1e-9)
    }

    @Test fun easedInterpolationUsesLeftKeyframeEasing() {
        val track = listOf(kf(0.0, KeyframeProperty.X, 0.0, Easing.EASE_IN), kf(2.0, KeyframeProperty.X, 100.0))
        // At t=1 (progress 0.5), ease-in gives 0.125 → 12.5, not 50.
        assertEquals(12.5, KeyframeInterpolator.valueAt(track, KeyframeProperty.X, 1.0), 1e-9)
    }

    @Test fun isAnimatedAndRange() {
        val track = listOf(kf(1.0, KeyframeProperty.X, 0.0), kf(3.0, KeyframeProperty.X, 1.0))
        assertTrue(KeyframeInterpolator.isAnimated(track, KeyframeProperty.X))
        assertFalse(KeyframeInterpolator.isAnimated(track, KeyframeProperty.Y))
        assertEquals(1.0..3.0, KeyframeInterpolator.range(track, KeyframeProperty.X))
        assertNull(KeyframeInterpolator.range(track, KeyframeProperty.Y))
    }

    // ── Renderer expression emission ──

    private fun renderOverlay(overlay: TimelineOverlay): String {
        val project = Project(
            id = "kf", name = "Keyframe",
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

    @Test fun staticOverlayHasNoPerTimeExpression() {
        val fc = renderOverlay(TimelineOverlay("o", "/logo.png", startSec = 0.0, endSec = 5.0, position = "br"))
        assertTrue(fc.contains("colorchannelmixer=aa=1.00"))
        assertFalse(fc.contains("geq"))
        assertFalse(fc.contains("if(lt(t,"))
    }

    @Test fun animatedPositionEmitsTimeExpression() {
        val overlay = TimelineOverlay(
            "o", "/logo.png", startSec = 1.0, endSec = 6.0, position = "center",
            keyframes = listOf(kf(0.0, KeyframeProperty.X, 0.0), kf(2.0, KeyframeProperty.X, 1.0)),
        )
        val fc = renderOverlay(overlay)
        assertTrue(fc.contains("if(lt(t,"))
        // Keyframe times are offset by the overlay start (1.0): first at 1.0, second at 3.0.
        assertTrue(fc.contains("1.0000"))
        assertTrue(fc.contains("3.0000"))
        // X keyframe values are normalized centers, wrapped to pixel space.
        assertTrue(fc.contains("*W-w/2"))
    }

    @Test fun animatedOpacityUsesGeqAlpha() {
        val overlay = TimelineOverlay(
            "o", "/logo.png", startSec = 0.0, endSec = 5.0,
            keyframes = listOf(kf(0.0, KeyframeProperty.OPACITY, 0.0), kf(2.0, KeyframeProperty.OPACITY, 1.0)),
        )
        val fc = renderOverlay(overlay)
        assertTrue(fc.contains("geq"))
        assertTrue(fc.contains("alpha(X,Y)"))
        assertFalse(fc.contains("colorchannelmixer"))
    }

    @Test fun easedKeyframeEmitsPowExpression() {
        val overlay = TimelineOverlay(
            "o", "/logo.png", startSec = 0.0, endSec = 5.0,
            keyframes = listOf(kf(0.0, KeyframeProperty.X, 0.0, Easing.EASE_IN_OUT), kf(2.0, KeyframeProperty.X, 500.0)),
        )
        val fc = renderOverlay(overlay)
        assertTrue(fc.contains("pow("))
        assertTrue(fc.contains("0.5"))
    }
}
