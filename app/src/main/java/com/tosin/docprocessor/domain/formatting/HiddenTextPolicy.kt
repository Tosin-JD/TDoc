package com.tosin.docprocessor.domain.formatting

/**
 * Display policy for hidden text (WF-D16).
 *
 * Hidden text (`w:vanish`/`w:webHidden`, ODT hidden attributes) is real
 * document content: it is always preserved in the model, clipboard payloads
 * and exports. Visibility is a view concern driven by the user's
 * `showHiddenText` preference.
 *
 * Word-compatible behaviour:
 * - hidden display OFF → hidden runs are excluded from layout entirely
 *   (they occupy no space and do not affect pagination);
 * - hidden display ON → hidden runs render like normal text with a dotted
 *   underline marker so they remain distinguishable;
 * - hidden runs are always editable/copyable through the normal selection
 *   machinery when revealed — there is no separate hidden-text selection mode.
 */
object HiddenTextPolicy {

    enum class RenderMode { EXCLUDED, MARKED, NORMAL }

    /**
     * How a run flagged [isHidden] should render.
     * [editing] does not change visibility — hidden text is hidden in the
     * editor exactly as in preview until the user enables the preference.
     */
    fun renderMode(isHidden: Boolean, showHiddenText: Boolean): RenderMode = when {
        !isHidden -> RenderMode.NORMAL
        showHiddenText -> RenderMode.MARKED
        else -> RenderMode.EXCLUDED
    }

    /** True when the run contributes glyphs to layout/measurement. */
    fun occupiesLayout(isHidden: Boolean, showHiddenText: Boolean): Boolean =
        renderMode(isHidden, showHiddenText) != RenderMode.EXCLUDED

    /** True when hidden runs should be visually marked (dotted underline). */
    fun isMarked(isHidden: Boolean, showHiddenText: Boolean): Boolean =
        renderMode(isHidden, showHiddenText) == RenderMode.MARKED
}
