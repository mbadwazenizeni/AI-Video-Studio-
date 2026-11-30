package com.aivideostudio.app

import com.aivideostudio.app.core.engine.RenderPlan
import com.aivideostudio.app.core.engine.RenderPlanInputs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P3.1 render-pass model and encode-reduction strategy. */
class RenderPlanTest {

    private fun inputs(
        clips: Int = 3,
        transitions: Boolean = false,
        static: Int = 0,
        animated: Int = 0,
        overlays: Int = 0,
    ) = RenderPlanInputs(clips, transitions, static, animated, overlays)

    @Test fun foldOnlyWhenBothStaticTextAndOverlays() {
        assertTrue(RenderPlan.foldStaticTextIntoOverlays(inputs(static = 1, overlays = 1)))
        assertFalse(RenderPlan.foldStaticTextIntoOverlays(inputs(static = 1, overlays = 0)))
        assertFalse(RenderPlan.foldStaticTextIntoOverlays(inputs(static = 0, overlays = 1)))
        assertFalse(RenderPlan.foldStaticTextIntoOverlays(inputs(static = 0, overlays = 0)))
    }

    @Test fun baselineIsOneEncodePerClip() {
        assertEquals(3, RenderPlan.videoEncodes(inputs(clips = 3)))
    }

    @Test fun staticTextAloneAddsAnEncode() {
        assertEquals(4, RenderPlan.videoEncodes(inputs(clips = 3, static = 1)))
    }

    @Test fun foldingStaticTextIntoOverlaysSavesAnEncode() {
        // Adding static titles to an overlay project costs zero extra encodes.
        assertEquals(
            RenderPlan.videoEncodes(inputs(clips = 3, static = 0, overlays = 1)),
            RenderPlan.videoEncodes(inputs(clips = 3, static = 1, overlays = 1)),
        )
        assertEquals(4, RenderPlan.videoEncodes(inputs(clips = 3, static = 1, overlays = 1)))
    }

    @Test fun transitionsAddAnEncode() {
        assertEquals(4, RenderPlan.videoEncodes(inputs(clips = 3, transitions = true)))
        // A single clip never joins, so transitions add nothing.
        assertEquals(1, RenderPlan.videoEncodes(inputs(clips = 1, transitions = true)))
    }

    @Test fun animatedTitlesEachAddAnEncode() {
        assertEquals(3, RenderPlan.videoEncodes(inputs(clips = 1, animated = 2)))
    }
}
