package com.tosin.docprocessor.domain.formatting

/**
 * Run-background precedence shared by renderers and tests (WF-D10).
 *
 * A character highlight is a marker behind the glyphs; it wins over run
 * shading, which wins over paragraph/table/page backgrounds.
 */
object CharacterHighlightPolicy {

    enum class BackgroundKind { HIGHLIGHT, RUN_SHADING, PARAGRAPH_SHADING, TABLE_OR_PAGE }

    fun precedence(
        hasHighlight: Boolean,
        hasRunShading: Boolean,
        hasParagraphShading: Boolean
    ): BackgroundKind = when {
        hasHighlight -> BackgroundKind.HIGHLIGHT
        hasRunShading -> BackgroundKind.RUN_SHADING
        hasParagraphShading -> BackgroundKind.PARAGRAPH_SHADING
        else -> BackgroundKind.TABLE_OR_PAGE
    }

    fun <T> select(
        highlight: T?,
        runShading: T?,
        paragraphShading: T?,
        fallback: T
    ): Pair<T, BackgroundKind> {
        val kind = precedence(
            hasHighlight = highlight != null,
            hasRunShading = runShading != null,
            hasParagraphShading = paragraphShading != null
        )
        val value = when (kind) {
            BackgroundKind.HIGHLIGHT -> highlight
            BackgroundKind.RUN_SHADING -> runShading
            BackgroundKind.PARAGRAPH_SHADING -> paragraphShading
            BackgroundKind.TABLE_OR_PAGE -> fallback
        } ?: fallback
        return value to kind
    }
}
