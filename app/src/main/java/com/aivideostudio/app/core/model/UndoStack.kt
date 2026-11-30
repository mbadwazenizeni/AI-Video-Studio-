package com.aivideostudio.app.core.model

/**
 * A bounded undo/redo history (P3.3), extracted from the editor ViewModel so the
 * branching semantics are JVM-testable. Recording a new edit clears the redo
 * branch; undo/redo move the current state to the opposite stack. History is
 * capped, dropping the oldest entries first.
 */
class UndoStack<T>(private val capacity: Int = 40) {
    private val undo = ArrayDeque<T>()
    private val redo = ArrayDeque<T>()

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    /** Record a new edit snapshot; clears the redo branch and caps the history. */
    fun push(snapshot: T) {
        undo.addLast(snapshot)
        while (undo.size > capacity) undo.removeFirst()
        redo.clear()
    }

    /** Step back: returns the previous state, pushing [current] onto redo; null if empty. */
    fun undo(current: T): T? {
        val previous = undo.removeLastOrNull() ?: return null
        redo.addLast(current)
        return previous
    }

    /** Step forward: returns the next state, pushing [current] onto undo; null if empty. */
    fun redo(current: T): T? {
        val next = redo.removeLastOrNull() ?: return null
        undo.addLast(current)
        return next
    }

    fun clear() {
        undo.clear()
        redo.clear()
    }
}
