package com.tosin.docprocessor.domain.document.model.style

/**
 * Cohesive picture style (WF-I14): border, effects and colour corrections.
 *
 * The style is stored on [FrameStyle.pictureStyle] and is also flattened into
 * [FrameStyle.border]/[FrameStyle.effects]/[FrameStyle.corrections] for the
 * renderers and writers. Kept pure for JVM tests.
 */
data class PictureStyle(
    val border: BorderStyle? = null,
    val effects: ShapeEffects? = null,
    val corrections: Correction? = null
) {
    val isEmpty: Boolean get() = border == null && effects == null && corrections == null

    companion object {
        val EMPTY = PictureStyle()
    }
}

/**
 * A partial update to a [PictureStyle]. A `null` field means “leave unchanged”;
 * the three `clear*` flags allow removing a component. ViewModel handlers take
 * this patch so one sheet save is exactly one undo step (TOOL-I).
 */
data class PictureStylePatch(
    val border: BorderStyle? = null,
    val effects: ShapeEffects? = null,
    val corrections: Correction? = null,
    val clearBorder: Boolean = false,
    val clearEffects: Boolean = false,
    val clearCorrections: Boolean = false
) {
    val isEmpty: Boolean get() = !clearBorder && !clearEffects && !clearCorrections &&
        border == null && effects == null && corrections == null
}
