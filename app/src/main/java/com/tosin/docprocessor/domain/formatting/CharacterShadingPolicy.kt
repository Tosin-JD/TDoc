package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.Shading

/**
 * Run-level character shading policy (WF-D11).
 *
 * Character shading (`w:shd` on run properties, ODT run background) is distinct
 * from a highlight marker and from paragraph/table shading. Precedence is:
 *
 * ```text
 * highlight > run shading > paragraph shading > table/page background
 * ```
 *
 * [Shading] stays pattern-aware in the model; renderers approximate patterned
 * fills with the solid [Shading.fill] colour, which is the deterministic
 * fallback every target can draw.
 */
object CharacterShadingPolicy {

    /** True when the shading declares a non-solid pattern worth preserving. */
    fun isPatterned(shading: Shading?): Boolean {
        val pattern = shading?.pattern?.trim()?.lowercase() ?: return false
        return pattern.isNotEmpty() && pattern != "clear" && pattern != "solid"
    }

    /**
     * The colour a renderer should paint for [shading]. Solid and patterned
     * shadings both resolve through [Shading.fill]; when only a pattern colour
     * is authored the pattern colour is used as the approximation.
     */
    fun renderFill(shading: Shading?): String? =
        shading?.fill?.takeIf { it.isNotBlank() }
            ?: shading?.color?.takeIf { it.isNotBlank() && isPatterned(shading) }

    /**
     * Resolves the effective run background ARGB for a span, honouring the
     * precedence chain. [paragraphShading] is the containing paragraph fill,
     * [fallbackArgb] the table-cell/page background.
     *
     * Returns null when nothing should be painted (callers then paint the
     * page/cell background themselves).
     */
    fun resolveRunBackgroundArgb(
        highlightColor: String?,
        shading: Shading?,
        paragraphShading: Shading?,
        tokens: com.tosin.docprocessor.core.color.DocumentColorTokens,
        darkMode: Boolean,
        fallbackArgb: Int
    ): Int? {
        DocumentTextColorResolver.resolveHighlightColor(
            highlightColor, tokens, darkMode, fallbackArgb
        )?.let { return it }
        DocumentTextColorResolver.resolveBackgroundColor(
            renderFill(shading), tokens, darkMode, fallbackArgb
        )?.let { return it }
        DocumentTextColorResolver.resolveBackgroundColor(
            renderFill(paragraphShading), tokens, darkMode, fallbackArgb
        )?.let { return it }
        return null
    }

    /**
     * Precedence kind for diagnostics/tests; mirrors
     * [CharacterHighlightPolicy.precedence].
     */
    fun kind(
        hasHighlight: Boolean,
        hasRunShading: Boolean,
        hasParagraphShading: Boolean
    ): CharacterHighlightPolicy.BackgroundKind = CharacterHighlightPolicy.precedence(
        hasHighlight = hasHighlight,
        hasRunShading = hasRunShading,
        hasParagraphShading = hasParagraphShading
    )
}
