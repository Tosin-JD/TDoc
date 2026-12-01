package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.domain.model.layout.ElementIndentation

/**
 * Converts [ParagraphIndentation] (twips) plus an optional [ListInfo] nesting
 * level into resolved [ElementIndentation] values in points.
 */
class IndentationResolver {
    private fun twipsToPt(twips: Int): Float = twips * (72f / 1440f)

    /** Default list indent per level in points (0.5 inch per level). */
    private val listIndentPerLevelPt = 36f

    fun resolve(
        indentation: ParagraphIndentation,
        listInfo: ListInfo? = null
    ): ElementIndentation {
        // WF-S1: prefer the authored `w:lvl/w:pPr/w:ind` value over the
        // level-count heuristic when the numbering level provides one.
        val listIndentPt = listInfo?.let {
            it.indentPoints?.toFloat()
                ?: it.level.coerceAtLeast(0) * listIndentPerLevelPt
        } ?: 0f
        val listHangingPt = listInfo?.indentHangingPoints?.toFloat() ?: 0f

        // P-02: negative start/firstLine values are legal (outdent / Word's
        // negative-firstLine hanging indent); only the hanging component is
        // clamped because a negative hanging value is meaningless. Sub-point
        // magnitudes (< 20 twips, e.g. the -1 "unset" sentinel) still resolve
        // to zero.
        fun indentPt(twips: Int?): Float = twips
            ?.takeIf { kotlin.math.abs(it) >= 20 }
            ?.let { twipsToPt(it) } ?: 0f

        val authoredFirstLine = indentPt(indentation.firstLine)
        val negativeFirstLineAsHanging = (-authoredFirstLine).coerceAtLeast(0f)
        val effectiveFirstLine = if (authoredFirstLine < 0f) 0f else authoredFirstLine
        return ElementIndentation(
            leftPt = indentPt(indentation.left) + listIndentPt,
            rightPt = indentPt(indentation.right),
            firstLinePt = effectiveFirstLine,
            hangingPt = (indentation.hanging?.coerceAtLeast(0)?.let { twipsToPt(it) } ?: 0f) +
                    listHangingPt + negativeFirstLineAsHanging
        )
    }
}
