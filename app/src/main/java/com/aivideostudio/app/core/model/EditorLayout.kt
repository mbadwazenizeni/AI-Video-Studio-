package com.aivideostudio.app.core.model

/**
 * Adaptive editor layout decision (P2.6). On wide landscape screens the preview
 * and timeline sit side-by-side; on phones / portrait they stack. Pure and
 * JVM-testable so the breakpoint logic is covered without an emulator.
 */
object EditorLayout {
    /** Minimum width (dp) before the two-pane landscape layout engages. */
    const val EXPANDED_WIDTH_DP = 600

    /** True when the preview + timeline should render side-by-side. */
    fun sideBySide(widthDp: Int, heightDp: Int): Boolean =
        widthDp >= EXPANDED_WIDTH_DP && widthDp > heightDp
}
