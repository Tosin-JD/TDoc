package com.tosin.docprocessor.ui.editor.selection

/**
 * TODO10E E.1/E.2/E.3 — conformance tolerances for measurement parity
 * between painted and editing text layouts.
 *
 * Units are root-space pixels (same space as [SelectionSurfaceRegistry]
 * bounds and `TextLayoutResult` coordinates). Values are calibrated
 * conservatively for device density/font noise; tighten only with
 * measurement-report evidence (TODO10E reports).
 */
object SelectionGeometryTolerance {

    /** Max acceptable total-height delta between painted and field layout. */
    const val MAX_HEIGHT_DELTA_PX = 2f

    /** Max acceptable per-line top/bottom delta. */
    const val MAX_LINE_DELTA_PX = 1f

    /** Max acceptable horizontal drift for offset→x mapping. */
    const val MAX_OFFSET_X_DRIFT_PX = 1.5f

    /** Max acceptable caret/selection rect misalignment. */
    const val MAX_CARET_DRIFT_PX = 2f

    /** True when two heights agree within [MAX_HEIGHT_DELTA_PX]. */
    fun heightMatches(a: Float, b: Float): Boolean = kotlin.math.abs(a - b) <= MAX_HEIGHT_DELTA_PX

    /** True when two offsets' x positions agree within [MAX_OFFSET_X_DRIFT_PX]. */
    fun xMatches(a: Float, b: Float): Boolean =
        kotlin.math.abs(a - b) <= MAX_OFFSET_X_DRIFT_PX
}
