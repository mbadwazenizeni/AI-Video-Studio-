package com.aivideostudio.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Debounced autosave with an explicit [flush] for exit paths.
 *
 * [schedule] coalesces rapid edits into a single save after [debounceMillis]. [flush]
 * cancels any pending debounce and persists the latest value immediately, so navigating
 * away right after an edit cannot lose it. The actual save runs in a [NonCancellable]
 * context so an in-flight write completes even if the calling scope is being torn down.
 */
class AutosaveScheduler<T>(
    private val scope: CoroutineScope,
    private val debounceMillis: Long,
    private val save: suspend (T) -> Unit,
    private val onError: (Throwable) -> Unit = {},
) {
    private var pending: Job? = null

    @Volatile
    private var latest: T? = null

    fun schedule(value: T) {
        latest = value
        pending?.cancel()
        pending = scope.launch {
            delay(debounceMillis)
            saveLatest()
        }
    }

    /** Persist the latest scheduled value now, cancelling any pending debounce. */
    suspend fun flush() {
        pending?.cancel()
        pending = null
        saveLatest()
    }

    private suspend fun saveLatest() {
        val value = latest ?: return
        latest = null
        withContext(NonCancellable) {
            runCatching { save(value) }.onFailure(onError)
        }
    }
}
