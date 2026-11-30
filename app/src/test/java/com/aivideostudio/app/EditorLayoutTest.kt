package com.aivideostudio.app

import com.aivideostudio.app.core.model.EditorLayout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P2.6 adaptive layout breakpoint. */
class EditorLayoutTest {

    @Test fun landscapeTabletIsSideBySide() {
        assertTrue(EditorLayout.sideBySide(800, 400))
        assertTrue(EditorLayout.sideBySide(1280, 800))
    }

    @Test fun portraitStacks() {
        assertFalse(EditorLayout.sideBySide(400, 800))
        assertFalse(EditorLayout.sideBySide(1080, 1920))
    }

    @Test fun landscapePhoneBelowBreakpointStacks() {
        assertFalse(EditorLayout.sideBySide(500, 400))
        assertFalse(EditorLayout.sideBySide(599, 300))
    }

    @Test fun squareStacks() {
        assertFalse(EditorLayout.sideBySide(600, 600))
    }

    @Test fun breakpointBoundary() {
        assertTrue(EditorLayout.sideBySide(600, 500))
        assertFalse(EditorLayout.sideBySide(599, 500))
    }
}
