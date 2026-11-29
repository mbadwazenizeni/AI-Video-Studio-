package com.aivideostudio.app

import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineSnapping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P1.9 magnetic snapping math. */
class TimelineSnappingTest {

    @Test fun snapsToNearestTargetWithinThreshold() {
        assertEquals(5.0, TimelineSnapping.snap(5.1, listOf(0.0, 5.0, 10.0), 0.25), 1e-9)
        assertEquals(10.0, TimelineSnapping.snap(9.9, listOf(0.0, 5.0, 10.0), 0.25), 1e-9)
    }

    @Test fun keepsOriginalWhenNoTargetClose() {
        assertEquals(5.5, TimelineSnapping.snap(5.5, listOf(0.0, 5.0, 10.0), 0.25), 1e-9)
    }

    @Test fun picksClosestOfSeveralTargets() {
        // 5.2 is 0.1 from 5.3 and 0.2 from 5.0 → snaps to 5.3.
        assertEquals(5.3, TimelineSnapping.snap(5.2, listOf(5.0, 5.3), 0.5), 1e-9)
    }

    @Test fun emptyTargetsReturnsOriginal() {
        assertEquals(3.0, TimelineSnapping.snap(3.0, emptyList(), 0.5), 1e-9)
    }

    @Test fun zeroThresholdDisablesSnapping() {
        assertEquals(5.1, TimelineSnapping.snap(5.1, listOf(5.0), 0.0), 1e-9)
    }

    @Test fun exactBoundaryIsSnapped() {
        assertEquals(5.0, TimelineSnapping.snap(5.0, listOf(5.0), 0.25), 1e-9)
    }

    @Test fun targetsIncludeOriginPlayheadBoundariesAndTicks() {
        val clips = listOf(
            TimelineClip("a", "/a.mp4", MediaKind.VIDEO, durationSec = 5.0),
            TimelineClip("b", "/b.mp4", MediaKind.VIDEO, durationSec = 4.0),
        )
        val targets = TimelineSnapping.targets(clips, playheadSec = 2.5, rulerStepSec = 5, durationSec = 10.0)
        assertTrue(targets.contains(0.0))
        assertTrue(targets.contains(2.5))   // playhead
        assertTrue(targets.contains(5.0))   // clip boundary
        assertTrue(targets.contains(9.0))   // clip end
        assertTrue(targets.contains(10.0))  // ruler tick
        assertEquals(targets.distinct().size, targets.size)
    }

    @Test fun targetsEmptyClipsStillHasOriginAndPlayhead() {
        val targets = TimelineSnapping.targets(emptyList(), playheadSec = 1.0, rulerStepSec = 5, durationSec = 0.0)
        assertTrue(targets.contains(0.0))
        assertTrue(targets.contains(1.0))
    }
}
