package com.tosin.docprocessor.domain.editor

/**
 * Window-size policy for adaptive editor layouts (WF-B32). Pure width
 * classification so phone/tablet/landscape behavior is unit-testable.
 */
object AdaptiveLayoutPolicy {

    enum class EditorLayout { COMPACT, MEDIUM, EXPANDED }

    /** Material window-size-class breakpoints in dp. */
    fun resolve(widthDp: Float): EditorLayout = when {
        widthDp >= 1200f -> EditorLayout.EXPANDED
        widthDp >= 840f -> EditorLayout.MEDIUM
        else -> EditorLayout.COMPACT
    }

    /** Whether the navigation/outline pane should be permanently visible. */
    fun showsPersistentPane(layout: EditorLayout): Boolean =
        layout == EditorLayout.EXPANDED
}
