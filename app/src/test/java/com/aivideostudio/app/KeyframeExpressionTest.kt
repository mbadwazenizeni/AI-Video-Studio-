package com.aivideostudio.app

import com.aivideostudio.app.core.model.Easing
import com.aivideostudio.app.core.model.Keyframe
import com.aivideostudio.app.core.model.KeyframeExpression
import com.aivideostudio.app.core.model.KeyframeInterpolator
import com.aivideostudio.app.core.model.KeyframeProperty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P1.6 volume-automation expressions and interpolation. */
class KeyframeExpressionTest {

    private val ramp = listOf(
        Keyframe(0.0, KeyframeProperty.VOLUME, 0.0),
        Keyframe(2.0, KeyframeProperty.VOLUME, 1.0),
    )

    @Test fun emptyKeyframesYieldEmptyExpression() {
        assertEquals("", KeyframeExpression.build(emptyList(), KeyframeProperty.VOLUME))
        assertNull(KeyframeExpression.volumeFilter(emptyList()))
    }

    @Test fun singleKeyframeHoldsValue() {
        val expr = KeyframeExpression.build(listOf(Keyframe(0.0, KeyframeProperty.VOLUME, 2.0)), KeyframeProperty.VOLUME)
        assertTrue(expr.startsWith("if(lt(t,"))
        assertTrue(expr.contains("2.0000"))
    }

    @Test fun twoKeyframesBuildNestedIf() {
        val expr = KeyframeExpression.build(ramp, KeyframeProperty.VOLUME)
        assertTrue(expr.contains("if(lt(t,0.0000),0.0000,"))
        assertTrue(expr.contains("if(lt(t,2.0000),"))
        assertTrue(expr.contains("1.0000"))
    }

    @Test fun timeOffsetShiftsKeyframeTimes() {
        val expr = KeyframeExpression.build(ramp, KeyframeProperty.VOLUME, timeOffsetSec = 5.0)
        assertTrue(expr.contains("if(lt(t,5.0000),0.0000,"))
        assertTrue(expr.contains("if(lt(t,7.0000),"))
    }

    @Test fun easeInEmitsPow() {
        val kfs = listOf(
            Keyframe(0.0, KeyframeProperty.VOLUME, 0.0, Easing.EASE_IN),
            Keyframe(2.0, KeyframeProperty.VOLUME, 1.0),
        )
        assertTrue(KeyframeExpression.build(kfs, KeyframeProperty.VOLUME).contains("pow("))
    }

    @Test fun volumeFilterWrapsExpression() {
        val filter = KeyframeExpression.volumeFilter(ramp)!!
        assertTrue(filter.startsWith("volume='"))
        assertTrue(filter.endsWith("':eval=frame"))
    }

    @Test fun interpolatorVolumeBaseAndRamp() {
        assertEquals(0.5, KeyframeInterpolator.valueAt(emptyList(), KeyframeProperty.VOLUME, 1.0, baseVolume = 0.5), 1e-9)
        assertEquals(0.5, KeyframeInterpolator.valueAt(ramp, KeyframeProperty.VOLUME, 1.0, baseVolume = 1.0), 1e-9)
        assertEquals(0.0, KeyframeInterpolator.valueAt(ramp, KeyframeProperty.VOLUME, -1.0, baseVolume = 1.0), 1e-9)
        assertEquals(1.0, KeyframeInterpolator.valueAt(ramp, KeyframeProperty.VOLUME, 5.0, baseVolume = 1.0), 1e-9)
    }
}
