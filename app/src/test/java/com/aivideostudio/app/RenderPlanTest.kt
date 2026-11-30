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

    @Test fun unifiedPassRunsWheneverTextsOrOverlaysExist() {
        assertTrue(RenderPlan.needsUnifiedTextOverlayPass(inputs(static = 1)))
        assertTrue(RenderPlan.needsUnifiedTextOverlayPass(inputs(animated = 1)))
        assertTrue(RenderPlan.needsUnifiedTextOverlayPass(inputs(overlays = 1)))
        assertFalse(RenderPlan.needsUnifiedTextOverlayPass(inputs()))
    }

    @Test fun baselineIsOneEncodePerClip() {
        assertEquals(3, RenderPlan.videoEncodes(inputs(clips = 3)))
    }

    @Test fun staticTextAloneAddsOneEncode() {
        assertEquals(4, RenderPlan.videoEncodes(inputs(clips = 3, static = 1)))
    }

    @Test fun anyTextsOrOverlayComboCostsZeroExtraBeyondTheFusedPass() {
        // Every combination of titles and overlays shares the same single extra encode.
        val overlaysPlusStatic = RenderPlan.videoEncodes(inputs(clips = 3, static = 1, overlays = 1))
        val overlaysOnly = RenderPlan.videoEncodes(inputs(clips = 3, overlays = 1))
        assertEquals(overlaysOnly, overlaysPlusStatic)
        assertEquals(4, overlaysPlusStatic)
        assertEquals(4, RenderPlan.videoEncodes(inputs(clips = 3, animated = 2, overlays = 1, static = 1)))
    }

    @Test fun transitionsAddAnEncode() {
        assertEquals(4, RenderPlan.videoEncodes(inputs(clips = 3, transitions = true)))
        // A single clip never joins, so transitions add nothing.
        assertEquals(1, RenderPlan.videoEncodes(inputs(clips = 1, transitions = true)))
    }

    @Test fun animatedTitlesShareTheFusedPass() {
        assertEquals(2, RenderPlan.videoEncodes(inputs(clips = 1, animated = 2)))
        assertEquals(2, RenderPlan.videoEncodes(inputs(clips = 1, animated = 3, static = 1)))
    }
}
