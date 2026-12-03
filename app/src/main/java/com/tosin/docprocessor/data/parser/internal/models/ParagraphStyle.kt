package com.tosin.docprocessor.data.parser.internal.models

import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.DropCap
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.formatting.BidiPolicy

data class ParagraphStyle(
    val styleId: String? = null,
    val styleName: String? = null,
    val alignment: ParagraphAlignment = ParagraphAlignment.START,
    val indentation: ParagraphIndentation = ParagraphIndentation(),
    val spacing: ParagraphSpacing = ParagraphSpacing(),
    val outlineLevel: Int? = null,
    val isHeading: Boolean = false,
    val headingLevel: Int? = null,
    val pageBreakBefore: Boolean = false,
    val keepWithNext: Boolean = false,
    val keepLinesTogether: Boolean = false,
    /** Paragraph direction (WF-D18); null = resolve via [BidiPolicy]. */
    val direction: BidiPolicy.TextDirection? = null,
    /** Word-compatible default is ON when unspecified. */
    val widowControl: Boolean = true,
    /** Suppress repeated space before/after between same-style paragraphs. */
    val contextualSpacing: Boolean = false,
    val beforeAutospacing: Boolean = false,
    val afterAutospacing: Boolean = false,
    val tabs: List<ParagraphTabStop> = emptyList(),
    val borders: List<Border> = emptyList(),
    val shading: Shading? = null,
    /** Automatic hyphenation opt-in; document defaults remain parser-owned. */
    val autoHyphenate: Boolean = false,
    /** Suppression zone at line end, in twips. */
    val hyphenationZone: Int? = null,
    /** `w:snapToGrid` — null/true snaps to the doc grid, false opts out (P-05). */
    val snapToGrid: Boolean? = null,
    val dropCap: DropCap? = null
)

data class ParagraphTabStop(
    /** Position from the paragraph's start edge, in twips. */
    val position: Int,
    /** OOXML alignment token: left/start/center/right/end/decimal/bar. */
    val alignment: String? = null,
    /** OOXML leader token: none/dot/hyphen/underscore/heavy/middleDot. */
    val leader: String? = null
)

enum class ParagraphAlignment {
    START,
    END,
    CENTER,
    JUSTIFIED,
    DISTRIBUTED
}

/**
 * How [ParagraphSpacing.line] is interpreted.
 *
 * - [AUTO]: a multiple of the line, expressed in 240ths of a line (matches
 *   OOXML `w:line` with `w:lineRule="auto"`).
 * - [EXACT] / [AT_LEAST]: an absolute length in twips.
 */
enum class LineSpacingRule {
    AUTO,
    EXACT,
    AT_LEAST
}

data class ParagraphIndentation(
    val left: Int? = null,
    val right: Int? = null,
    val firstLine: Int? = null,
    val hanging: Int? = null
)

data class ParagraphSpacing(
    val before: Int? = null,
    val after: Int? = null,
    /**
     * Line spacing in OOXML units: 240ths of a line when [lineRule] is
     * [LineSpacingRule.AUTO], otherwise twips.
     */
    val line: Int? = null,
    val lineRule: LineSpacingRule? = null,
    val contextualSpacing: Boolean? = null,
    val beforeAutospacing: Boolean? = null,
    val afterAutospacing: Boolean? = null
)
