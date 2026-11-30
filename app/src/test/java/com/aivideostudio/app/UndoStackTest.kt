package com.aivideostudio.app

import com.aivideostudio.app.core.model.UndoStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P3.3 editor undo/redo history semantics. */
class UndoStackTest {

    @Test fun emptyStackCannotUndoOrRedo() {
        val stack = UndoStack<String>()
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)
        assertNull(stack.undo("current"))
        assertNull(stack.redo("current"))
    }

    @Test fun pushThenUndoRestoresPrevious() {
        val stack = UndoStack<String>()
        stack.push("A")
        assertTrue(stack.canUndo)
        assertEquals("A", stack.undo("B"))
        assertFalse(stack.canUndo)
        assertTrue(stack.canRedo)
    }

    @Test fun undoThenRedoRestoresCurrent() {
        val stack = UndoStack<String>()
        stack.push("A")
        stack.undo("B")
        assertEquals("B", stack.redo("A"))
        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)
    }

    @Test fun newEditClearsRedoBranch() {
        val stack = UndoStack<String>()
        stack.push("A")
        stack.undo("B")
        assertTrue(stack.canRedo)
        stack.push("C")
        assertFalse(stack.canRedo)
    }

    @Test fun multipleUndoRedoSteps() {
        val stack = UndoStack<String>()
        stack.push("A")
        stack.push("B")
        stack.push("C")
        assertEquals("C", stack.undo("D"))
        assertEquals("B", stack.undo("C"))
        assertEquals("A", stack.undo("B"))
        assertFalse(stack.canUndo)
        assertEquals("B", stack.redo("A"))
        assertEquals("C", stack.redo("B"))
        assertEquals("D", stack.redo("C"))
        assertFalse(stack.canRedo)
    }

    @Test fun capacityDropsOldest() {
        val stack = UndoStack<Int>(capacity = 3)
        stack.push(1); stack.push(2); stack.push(3); stack.push(4)
        // Oldest (1) dropped; undo walks 4, 3, 2 then stops.
        assertEquals(4, stack.undo(99))
        assertEquals(3, stack.undo(4))
        assertEquals(2, stack.undo(3))
        assertNull(stack.undo(2))
    }

    @Test fun clearResetsBothBranches() {
        val stack = UndoStack<String>()
        stack.push("A")
        stack.undo("B")
        stack.clear()
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)
    }
}
