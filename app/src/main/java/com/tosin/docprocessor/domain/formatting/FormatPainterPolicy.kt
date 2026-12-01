package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Format Painter payload (WF-D28): a formatting-only snapshot of a selection.
 * Text, hyperlinks and revisions are never copied — only the uniform
 * character-format fields shared by every covered span.
 */
data class CharacterFormatSnapshot(
    val patch: CharacterFormat
) {
    val isEmpty: Boolean get() = patch.isEmpty
}

object FormatPainterPolicy {

    /** Captures uniform formatting across [spans] in [start, end). */
    fun capture(
        spans: List<TextSpan>,
        start: Int,
        end: Int
    ): CharacterFormatSnapshot {
        val state = com.tosin.docprocessor.domain.editor.CharacterFormatStatePolicy
            .effective(spans, start, end)
        return CharacterFormatSnapshot(
            patch = com.tosin.docprocessor.domain.editor.CharacterFormatStatePolicy.toPatch(state)
        )
    }

    /** True when [snapshot] carries at least one applicable field. */
    fun isApplicable(snapshot: CharacterFormatSnapshot?): Boolean =
        snapshot != null && !snapshot.isEmpty
}
