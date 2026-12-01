package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Bounded undo/redo stack for document element snapshots (WF-C19/C20/C21).
 *
 * Call [recordBefore] with the state *before* a mutation. Matching
 * [coalesceKey] values within [coalesceWindowMs] skip additional pushes so a
 * typing burst remains one undo step (the pre-burst snapshot stays on top).
 * Any new [recordBefore] clears the redo branch.
 */
class EditHistory(
    private val maxSteps: Int = 100,
    private val coalesceWindowMs: Long = HistoryCoalescePolicy.DEFAULT_WINDOW_MS,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    data class Entry(
        val elements: List<DocumentElement>,
        val label: String,
        val timestamp: Long,
        val coalesceKey: String?
    )

    private val undoStack = ArrayDeque<Entry>()
    private val redoStack = ArrayDeque<Entry>()

    private var lastCoalesceKey: String? = null
    private var lastRecordedAt: Long = 0L

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /**
     * Records state before a mutation. If [coalesceKey] matches the last
     * recorded key and is still inside [coalesceWindowMs], skips pushing —
     * the pre-burst snapshot is already on the undo stack. Always clears redo
     * so a new edit after undo starts a fresh branch.
     */
    fun recordBefore(
        current: List<DocumentElement>,
        label: String,
        coalesceKey: String? = null
    ) {
        val timestamp = now()
        redoStack.clear()

        if (HistoryCoalescePolicy.shouldCoalesce(
                previousKey = lastCoalesceKey,
                nextKey = coalesceKey,
                previousAt = lastRecordedAt,
                now = timestamp,
                windowMs = coalesceWindowMs
            )
        ) {
            lastRecordedAt = timestamp
            return
        }

        undoStack.addLast(
            Entry(
                elements = current.toList(),
                label = label,
                timestamp = timestamp,
                coalesceKey = coalesceKey
            )
        )
        trimUndo()
        lastCoalesceKey = coalesceKey
        lastRecordedAt = timestamp
    }

    /** Pushes [current] onto redo, pops undo, returns restored elements or null. */
    fun undo(current: List<DocumentElement>): List<DocumentElement>? {
        val entry = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(
            Entry(
                elements = current.toList(),
                label = entry.label,
                timestamp = now(),
                coalesceKey = null
            )
        )
        clearCoalesce()
        return entry.elements
    }

    /** Pushes [current] onto undo, pops redo, returns restored elements or null. */
    fun redo(current: List<DocumentElement>): List<DocumentElement>? {
        val entry = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(
            Entry(
                elements = current.toList(),
                label = entry.label,
                timestamp = now(),
                coalesceKey = null
            )
        )
        trimUndo()
        clearCoalesce()
        return entry.elements
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        clearCoalesce()
    }

    private fun trimUndo() {
        while (undoStack.size > maxSteps) {
            undoStack.removeFirst()
        }
    }

    private fun clearCoalesce() {
        lastCoalesceKey = null
        lastRecordedAt = 0L
    }
}
