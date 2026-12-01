package com.tosin.docprocessor.domain.formatting

/**
 * Hyperlink appearance policy (WF-D20).
 *
 * Link *metadata* (target/anchor/tooltip) lives on [TextSpan.hyperlink] and is
 * independent of visual styling. This policy decides the visual defaults so
 * every render surface agrees:
 *
 * - a link without an authored colour takes the themed link colour;
 * - links are underlined unless the run already carries an authored
 *   underline kind (authored styling wins; `NONE` still shows the default
 *   link underline because a link must remain recognisable);
 * - authored colour/highlight/shading resolve through the normal
 *   [com.tosin.docprocessor.core.color.DocumentTextColorResolver] pipeline.
 */
object LinkAppearancePolicy {

    /**
     * Whether the run should be painted with the themed link colour.
     * Authored colours (including explicit black) always win.
     */
    fun useThemeLinkColor(hasHyperlink: Boolean, hasAuthoredColor: Boolean): Boolean =
        hasHyperlink && !hasAuthoredColor

    /** Whether the run should render an underline decoration. */
    fun showUnderline(hasHyperlink: Boolean, hasAuthoredUnderline: Boolean): Boolean =
        hasHyperlink || hasAuthoredUnderline

    /**
     * Whether the span's underline decoration is "authored" (vs the implicit
     * link underline) — used when mapping display styles back to the model so
     * a link's automatic underline is not persisted as `isUnderline`.
     */
    fun isAuthoredUnderlineDecoration(
        hasUnderlineDecoration: Boolean,
        hyperlink: Boolean,
        authoredUnderline: Boolean
    ): Boolean = hasUnderlineDecoration && (!hyperlink || authoredUnderline)
}
