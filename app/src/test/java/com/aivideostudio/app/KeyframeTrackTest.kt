package com.aivideostudio.app

import com.aivideostudio.app.core.model.Easing
import com.aivideostudio.app.core.model.Keyframe
import com.aivideostudio.app.core.model.KeyframeProperty
import com.aivideostudio.app.core.model.KeyframeTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the pure keyframe authoring operations (P1.3 UI backend). */
class KeyframeTrackTest {

    @Test fun upsertInsertsSortedByTime() {
        val start = listOf(Keyframe(2.0, KeyframeProperty.OPACITY, 1.0))
        val result = KeyframeTrack.upsert(start, KeyframeProperty.OPACITY, 0.0, 0.0)
        assertEquals(2, result.size)
        assertEquals(0.0, result[0].timeSec, 1e-9)
        assertEquals(2.0, result[1].timeSec, 1e-9)
    }

    @Test fun upsertReplacesSameTimeAndProperty() {
        val start = listOf(Keyframe(1.0, KeyframeProperty.OPACITY, 0.5))
        val result = KeyframeTrack.upsert(start, KeyframeProperty.OPACITY, 1.0, 0.9)
        assertEquals(1, result.size)
        assertEquals(0.9, result[0].value, 1e-9)
    }

    @Test fun upsertKeepsOtherPropertiesAtSameTime() {
        val start = listOf(Keyframe(1.0, KeyframeProperty.X, 0.0))
        val result = KeyframeTrack.upsert(start, KeyframeProperty.OPACITY, 1.0, 0.5)
        assertEquals(2, result.size)
    }

    @Test fun removeAtDeletesByIndex() {
        val start = listOf(
            Keyframe(0.0, KeyframeProperty.OPACITY, 0.0),
            Keyframe(1.0, KeyframeProperty.OPACITY, 1.0),
        )
        val result = KeyframeTrack.removeAt(start, 0)
        assertEquals(1, result.size)
        assertEquals(1.0, result[0].timeSec, 1e-9)
    }

    @Test fun removeAtOutOfRangeIsNoOp() {
        val start = listOf(Keyframe(0.0, KeyframeProperty.OPACITY, 0.0))
        assertEquals(start, KeyframeTrack.removeAt(start, 5))
        assertEquals(start, KeyframeTrack.removeAt(start, -1))
    }

    @Test fun withEasingUpdatesCurve() {
        val start = listOf(Keyframe(0.0, KeyframeProperty.X, 0.0, Easing.LINEAR))
        val result = KeyframeTrack.withEasing(start, 0, Easing.EASE_IN_OUT)
        assertEquals(Easing.EASE_IN_OUT, result[0].easing)
    }

    @Test fun withEasingOutOfRangeIsNoOp() {
        val start = listOf(Keyframe(0.0, KeyframeProperty.X, 0.0))
        assertEquals(start, KeyframeTrack.withEasing(start, 3, Easing.EASE_IN))
    }

    @Test fun upsertDoesNotMutateInput() {
        val start = listOf(Keyframe(0.0, KeyframeProperty.OPACITY, 0.0))
        KeyframeTrack.upsert(start, KeyframeProperty.OPACITY, 1.0, 1.0)
        assertEquals(1, start.size)
        assertTrue(start[0].timeSec == 0.0)
    }
}
