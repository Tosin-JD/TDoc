package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.data.parser.internal.models.LineSpacingRule
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphTabStop
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.formatting.BidiPolicy
import com.tosin.docprocessor.domain.document.model.style.TabStop

/**
 * Tri-state paragraph-format patch (WF-E14). [CharacterValue.Set] applies a
 * value, [CharacterValue.Reset] restores the paragraph default/inherited
 * value, and [CharacterValue.Keep]/null leaves the field untouched.
 */
data class ParagraphFormat(
    val alignment: CharacterValue<ParagraphAlignment> = CharacterValue.Keep,
    val indentLeft: CharacterValue<Int> = CharacterValue.Keep,
    val indentRight: CharacterValue<Int> = CharacterValue.Keep,
    val indentFirstLine: CharacterValue<Int> = CharacterValue.Keep,
    val indentHanging: CharacterValue<Int> = CharacterValue.Keep,
    val spaceBefore: CharacterValue<Int> = CharacterValue.Keep,
    val spaceAfter: CharacterValue<Int> = CharacterValue.Keep,
    /** OOXML line units: 240ths of a line for AUTO, twips for EXACT/AT_LEAST. */
    val lineSpacing: CharacterValue<Int> = CharacterValue.Keep,
    val lineSpacingRule: CharacterValue<LineSpacingRule> = CharacterValue.Keep,
    val keepNext: CharacterValue<Boolean> = CharacterValue.Keep,
    val keepLines: CharacterValue<Boolean> = CharacterValue.Keep,
    val pageBreakBefore: CharacterValue<Boolean> = CharacterValue.Keep,
    val widowControl: CharacterValue<Boolean> = CharacterValue.Keep,
    val contextualSpacing: CharacterValue<Boolean> = CharacterValue.Keep,
    val direction: CharacterValue<BidiPolicy.TextDirection> = CharacterValue.Keep,
    val outlineLevel: CharacterValue<Int> = CharacterValue.Keep,
    val tabs: CharacterValue<List<ParagraphTabStop>> = CharacterValue.Keep,
    val borders: CharacterValue<List<Border>> = CharacterValue.Keep,
    val shading: CharacterValue<Shading> = CharacterValue.Keep,
    val autoHyphenate: CharacterValue<Boolean> = CharacterValue.Keep,
    val hyphenationZone: CharacterValue<Int> = CharacterValue.Keep,
    val styleId: CharacterValue<String> = CharacterValue.Keep,
    val styleName: CharacterValue<String> = CharacterValue.Keep
) {
    val isEmpty: Boolean
        get() = alignment is CharacterValue.Keep && indentLeft is CharacterValue.Keep &&
                indentRight is CharacterValue.Keep && indentFirstLine is CharacterValue.Keep &&
                indentHanging is CharacterValue.Keep && spaceBefore is CharacterValue.Keep &&
                spaceAfter is CharacterValue.Keep && lineSpacing is CharacterValue.Keep &&
                lineSpacingRule is CharacterValue.Keep && keepNext is CharacterValue.Keep &&
                keepLines is CharacterValue.Keep && pageBreakBefore is CharacterValue.Keep &&
                widowControl is CharacterValue.Keep && contextualSpacing is CharacterValue.Keep &&
                direction is CharacterValue.Keep && outlineLevel is CharacterValue.Keep &&
                tabs is CharacterValue.Keep && borders is CharacterValue.Keep &&
                shading is CharacterValue.Keep && autoHyphenate is CharacterValue.Keep &&
                hyphenationZone is CharacterValue.Keep && styleId is CharacterValue.Keep &&
                styleName is CharacterValue.Keep

    companion object {
        val EMPTY = ParagraphFormat()

        /** Convenience constructor for the common scalar patch fields. */
        fun of(
            alignment: ParagraphAlignment? = null,
            indentLeft: Int? = null,
            indentRight: Int? = null,
            indentFirstLine: Int? = null,
            indentHanging: Int? = null,
            spaceBefore: Int? = null,
            spaceAfter: Int? = null,
            lineSpacing: Int? = null,
            lineSpacingRule: LineSpacingRule? = null,
            keepNext: Boolean? = null,
            keepLines: Boolean? = null,
            pageBreakBefore: Boolean? = null,
            widowControl: Boolean? = null,
            contextualSpacing: Boolean? = null,
            direction: BidiPolicy.TextDirection? = null,
            outlineLevel: Int? = null
        ): ParagraphFormat = ParagraphFormat(
            alignment = alignment?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            indentLeft = indentLeft?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            indentRight = indentRight?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            indentFirstLine = indentFirstLine?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            indentHanging = indentHanging?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            spaceBefore = spaceBefore?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            spaceAfter = spaceAfter?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            lineSpacing = lineSpacing?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            lineSpacingRule = lineSpacingRule?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            keepNext = keepNext?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            keepLines = keepLines?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            pageBreakBefore = pageBreakBefore?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            widowControl = widowControl?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            contextualSpacing = contextualSpacing?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            direction = direction?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
            outlineLevel = outlineLevel?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep
        )

        /** Reset patch restoring paragraph defaults for every supported field. */
        fun clear(): ParagraphFormat = ParagraphFormat(
            alignment = CharacterValue.Reset,
            indentLeft = CharacterValue.Reset,
            indentRight = CharacterValue.Reset,
            indentFirstLine = CharacterValue.Reset,
            indentHanging = CharacterValue.Reset,
            spaceBefore = CharacterValue.Reset,
            spaceAfter = CharacterValue.Reset,
            lineSpacing = CharacterValue.Reset,
            lineSpacingRule = CharacterValue.Reset,
            keepNext = CharacterValue.Reset,
            keepLines = CharacterValue.Reset,
            pageBreakBefore = CharacterValue.Reset,
            widowControl = CharacterValue.Reset,
            contextualSpacing = CharacterValue.Reset,
            direction = CharacterValue.Reset,
            outlineLevel = CharacterValue.Reset,
            tabs = CharacterValue.Reset,
            borders = CharacterValue.Reset,
            shading = CharacterValue.Reset,
            autoHyphenate = CharacterValue.Reset,
            hyphenationZone = CharacterValue.Reset,
            styleId = CharacterValue.Reset,
            styleName = CharacterValue.Reset
        )
    }
}

/** UI-facing unit helpers for paragraph formatting (WF-E15/E18). */
object ParagraphFormatUnits {
    const val TWIPS_PER_POINT = 20
    const val POINTS_PER_INCH = 72
    const val TWIPS_PER_INCH = TWIPS_PER_POINT * POINTS_PER_INCH

    fun pointsToTwips(points: Double): Int = Math.round(points * TWIPS_PER_POINT).toInt()
    fun twipsToPoints(twips: Int): Double = twips / TWIPS_PER_POINT.toDouble()
    fun inchesToTwips(inches: Double): Int = Math.round(inches * TWIPS_PER_INCH).toInt()
    fun twipsToInches(twips: Int): Double = twips / TWIPS_PER_INCH.toDouble()

    /** Default indent step: 0.25in = 18pt = 360 twips (WF-E17). */
    const val INDENT_STEP_TWIPS = 360

    data class LineSpacingPreset(val label: String, val line: Int, val rule: LineSpacingRule)

    val LINE_SPACING_PRESETS = listOf(
        LineSpacingPreset("Single", 240, LineSpacingRule.AUTO),
        LineSpacingPreset("1.15", 276, LineSpacingRule.AUTO),
        LineSpacingPreset("1.5", 360, LineSpacingRule.AUTO),
        LineSpacingPreset("Double", 480, LineSpacingRule.AUTO),
        LineSpacingPreset("Exact 12pt", pointsToTwips(12.0), LineSpacingRule.EXACT),
        LineSpacingPreset("At least 12pt", pointsToTwips(12.0), LineSpacingRule.AT_LEAST)
    )

    val SPACE_STEPS_TWIPS = listOf(0, 120, 240, 360, 480)
}
