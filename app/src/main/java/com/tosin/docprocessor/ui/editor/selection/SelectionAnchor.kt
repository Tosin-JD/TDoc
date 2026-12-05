package com.tosin.docprocessor.ui.editor.selection

/**
 * TODO10C C.5 — platform-neutral selection hit.
 *
 * Both platform adapters reduce a pointer position to this shape: the
 * logical element id plus a content offset (list label excluded, matching
 * [com.tosin.docprocessor.domain.editor.DocumentSelection.Range]). The
 * [DocumentSelectionController] and [DocumentSelectionDragEvent] pipeline
 * only ever sees this interface, so mobile (`TextLayoutResult` root px)
 * and print (`StaticLayout` fragments) produce interchangeable hits.
 */
interface SelectionAnchor {
    /** Logical element id (fragments of one paragraph share it). */
    val elementId: String

    /** Content offset inside the element's logical text (label excluded). */
    val contentOffset: Int
}
