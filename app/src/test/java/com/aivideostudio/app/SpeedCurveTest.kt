package com.aivideostudio.app

import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.SpeedCurve
import com.aivideostudio.app.core.model.SpeedPoint
import com.aivideostudio.app.core.model.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P1.5 speed-curve sampling, segmentation, duration, and filter plan. */
class SpeedCurveTest {

    private val ramp = listOf(SpeedPoint(1.0, 1f), SpeedPoint(3.0, 3f))

    @Test fun speedAtEmptyIsUnity() {
        assertEquals(1.0, SpeedCurve.speedAt(emptyList(), 2.0), 1e-9)
    }

    @Test fun speedAtHoldsEndpointsAndInterpolates() {
        assertEquals(1.0, SpeedCurve.speedAt(ramp, -1.0), 1e-9)
        assertEquals(3.0, SpeedCurve.speedAt(ramp, 9.0), 1e-9)
        assertEquals(2.0, SpeedCurve.speedAt(ramp, 2.0), 1e-9)
    }

    @Test fun speedAtClampsMinimum() {
        assertEquals(0.05, SpeedCurve.speedAt(listOf(SpeedPoint(0.0, 0f)), 1.0), 1e-9)
    }

    @Test fun segmentsEmptyPointsIsOnePiece() {
        val segs = SpeedCurve.segments(emptyList(), 4.0)
        assertEquals(1, segs.size)
        assertEquals(0.0, segs[0].startSec, 1e-9)
        assertEquals(4.0, segs[0].endSec, 1e-9)
        assertEquals(1.0, segs[0].speed, 1e-9)
    }

    @Test fun segmentsSplitAtPointTimes() {
        val segs = SpeedCurve.segments(ramp, 4.0)
        assertEquals(3, segs.size)
        assertEquals(1.0, segs[0].speed, 1e-9)
        assertEquals(2.0, segs[1].speed, 1e-9)
        assertEquals(3.0, segs[2].speed, 1e-9)
    }

    @Test fun effectiveDurationEmptyUsesFallback() {
        assertEquals(4.0, SpeedCurve.effectiveDuration(emptyList(), 4.0, 1f), 1e-9)
        assertEquals(2.0, SpeedCurve.effectiveDuration(emptyList(), 4.0, 2f), 1e-9)
    }

    @Test fun effectiveDurationIntegratesSegments() {
        // 1/1 + 2/2 + 1/3 = 2.3333…
        assertEquals(2.333333, SpeedCurve.effectiveDuration(ramp, 4.0, 1f), 1e-4)
    }

    @Test fun clipDurationUsesCurve() {
        val clip = TimelineClip("c", "/v.mp4", MediaKind.VIDEO, durationSec = 4.0, speedCurve = listOf(SpeedPoint(0.0, 2f), SpeedPoint(4.0, 2f)))
        assertEquals(2.0, clip.effectiveDuration, 1e-9)
    }

    @Test fun clipDurationWithoutCurveUnchanged() {
        val clip = TimelineClip("c", "/v.mp4", MediaKind.VIDEO, durationSec = 4.0, speed = 2f)
        assertEquals(2.0, clip.effectiveDuration, 1e-9)
    }

    @Test fun videoFilterBuildsConcatPlan() {
        val filter = SpeedCurve.videoFilter(SpeedCurve.segments(ramp, 4.0))
        assertTrue(filter.contains("trim=start="))
        assertTrue(filter.contains("setpts=(PTS-STARTPTS)/"))
        assertTrue(filter.contains("concat=n=3:v=1:a=0[vcurve]"))
    }

    @Test fun videoFilterEmptyIsNullPass() {
        assertEquals("[0:v]null[vcurve]", SpeedCurve.videoFilter(emptyList()))
    }
}
