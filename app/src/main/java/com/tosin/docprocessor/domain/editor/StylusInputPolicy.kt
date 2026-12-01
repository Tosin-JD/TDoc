package com.tosin.docprocessor.domain.editor

/**
 * Stylus/handwriting input helpers (WF-B31). Android delivers stylus contact
 * through the normal pointer pipeline, so most editing surfaces already work;
 * this policy centralizes the decisions that differ for pens: barrel-button
 * eraser gestures and palm-rejection hints.
 */
object StylusInputPolicy {

    /** True when a MotionEvent tool type denotes a stylus/pen. */
    const val TOOL_TYPE_STYLUS = 2 // MotionEvent.TOOL_TYPE_STYLUS
    const val TOOL_TYPE_ERASER = 3 // MotionEvent.TOOL_TYPE_ERASER

    fun isStylus(toolType: Int): Boolean = toolType == TOOL_TYPE_STYLUS

    fun isEraser(toolType: Int): Boolean = toolType == TOOL_TYPE_ERASER

    /**
     * Whether a stylus tap should be treated as an edit activation. Stylus
     * taps are precise (no palm ambiguity), so single-tap editing is allowed
     * where finger input would require double-tap.
     */
    fun singleTapActivatesEdit(isStylus: Boolean, isEditable: Boolean): Boolean =
        isStylus && isEditable
}
