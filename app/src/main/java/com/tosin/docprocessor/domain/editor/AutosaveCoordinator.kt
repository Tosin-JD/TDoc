package com.tosin.docprocessor.domain.editor

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Debounced autosave scheduler (WF-A30). Each document key gets at most one
 * pending save: scheduling again cancels the previous timer, and [flush]
 * runs the pending save immediately (used on lifecycle pause/stop).
 *
 * The coordinator owns no scope — callers pass one so tests can drive virtual
 * time and the ViewModel controls the lifetime.
 */
class AutosaveCoordinator(
    private val scope: CoroutineScope,
    private val debounceMs: Long = AutosavePolicy.DEFAULT_DEBOUNCE_MS
) {
    private class Pending(val job: Job, val block: suspend () -> Unit)

    private val pending = ConcurrentHashMap<String, Pending>()

    /** Schedule [block] to run [debounceMs] after the last call for [key]. */
    fun schedule(key: String, block: suspend () -> Unit) {
        cancel(key)
        val job = scope.launch {
            delay(debounceMs)
            pending.remove(key)
            block()
        }
        pending[key] = Pending(job, block)
    }

    /** Drop any pending autosave for [key] without running it. */
    fun cancel(key: String) {
        pending.remove(key)?.job?.cancel()
    }

    /**
     * Run the pending autosave for [key] immediately. Does nothing when no
     * save is scheduled. Safe to call from any thread.
     */
    fun flush(key: String) {
        val entry = pending.remove(key) ?: return
        entry.job.cancel()
        scope.launch { entry.block() }
    }

    /** Flush every pending autosave (e.g. when the editor is closing). */
    fun flushAll() {
        pending.keys.toList().forEach(::flush)
    }

    fun hasPending(key: String): Boolean = pending.containsKey(key)
}
