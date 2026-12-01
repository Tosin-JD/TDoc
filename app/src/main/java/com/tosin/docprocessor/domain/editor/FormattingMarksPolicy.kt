package com.tosin.docprocessor.domain.editor

/**
 * Show/hide formatting marks policy (WF-B27). The MVP surfaces paragraph
 * marks (pilcrow) per block; space/tab glyphs inside text are tracked by
 * later rendering work. Kept pure for JVM tests.
 */
object FormattingMarksPolicy {

    const val PARAGRAPH_MARK = "¶"
    const val SPACE_MARK = "·"
    const val TAB_MARK = "→"

    /** Suffix appended to a block's visible text when marks are shown. */
    fun paragraphSuffix(enabled: Boolean): String = if (enabled) PARAGRAPH_MARK else ""

    /** Replaces visible whitespace with mark glyphs for preview surfaces. */
    fun markWhitespace(text: String, enabled: Boolean): String {
        if (!enabled) return text
        return text
            .replace("\t", TAB_MARK)
            .replace(" ", " $SPACE_MARK")
    }
}
