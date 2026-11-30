package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TextAnimation
import com.aivideostudio.app.core.model.TextStyles

/** Inputs describing a project's render-relevant content (counts only). */
data class RenderPlanInputs(
    val clipCount: Int,
    val hasTransitions: Boolean,
    val staticTextCount: Int,
    val animatedTextCount: Int,
    val overlayCount: Int,
)

/**
 * Models the editor's render pass structure (P3.1) so the encode-reduction strategy
 * is explicit and JVM-testable. The join is a stream copy (no re-encode) unless
 * transitions require an xfade pass; the audio mix copies video. Static drawtext
 * titles, animated ASS titles and picture/video overlays all ride in ONE
 * filter_complex re-encode ("Rendering texts & overlays"), so any combination of
 * them costs exactly one extra encode instead of one per title plus one for overlays.
 */
object RenderPlan {

    /** Derive the render inputs from a project (static vs animated titles, transitions, …). */
    fun inputsFor(project: Project): RenderPlanInputs {
        val static = project.texts.count { TextCommands.effectiveAnimation(it, TextStyles.byId(it.styleId)) == TextAnimation.NONE }
        return RenderPlanInputs(
            clipCount = project.clips.size,
            hasTransitions = project.clips.drop(1).any { it.transitionIn != "none" },
            staticTextCount = static,
            animatedTextCount = project.texts.size - static,
            overlayCount = project.overlays.size,
        )
    }

    /**
     * Static titles ride along in the texts/overlays pass when both exist.
     * Kept for the export-ETA wiring; superseded by [needsUnifiedTextOverlayPass]
     * for pass-count modeling.
     */
    fun foldStaticTextIntoOverlays(inputs: RenderPlanInputs): Boolean =
        inputs.staticTextCount > 0 && inputs.overlayCount > 0

    /** True when any title or overlay needs the shared single-pass re-encode. */
    fun needsUnifiedTextOverlayPass(inputs: RenderPlanInputs): Boolean =
        inputs.staticTextCount > 0 || inputs.animatedTextCount > 0 || inputs.overlayCount > 0

    /** Estimated number of video re-encodes for the project. */
    fun videoEncodes(inputs: RenderPlanInputs): Int {
        var encodes = inputs.clipCount.coerceAtLeast(0) // normalize each clip
        if (inputs.hasTransitions && inputs.clipCount > 1) encodes += 1 // xfade join
        if (needsUnifiedTextOverlayPass(inputs)) encodes += 1 // one fused texts+overlays pass
        return encodes
    }
}
