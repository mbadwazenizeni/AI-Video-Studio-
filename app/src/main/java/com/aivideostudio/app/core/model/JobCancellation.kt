package com.aivideostudio.app.core.model

/**
 * Rule for cancelling offline jobs: only the job that currently owns the active FFmpeg
 * session may interrupt it. Cancelling a *queued* job must never kill the *running* render.
 */
object JobCancellation {

    fun shouldCancelActiveSession(targetId: String, activeId: String?, targetStatus: JobStatus): Boolean =
        !targetStatus.isTerminal && activeId != null && targetId == activeId
}
