package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.typography.LetterSpacingPolicy

/** Tri-state for toolbar/sheet indicators. */
enum class FormatTriState { OFF, ON, MIXED }

/**
 * Effective character formatting over a selection or caret (WF-D21).
 * Each field reports [FormatTriState]: ON when every covered span has the
 * property, OFF when none do, MIXED otherwise. Collapsed selections report
 * the style that newly typed text would inherit.
 */
data class CharacterFormatState(
    val bold: FormatTriState = FormatTriState.OFF,
    val italic: FormatTriState = FormatTriState.OFF,
    val underline: FormatTriState = FormatTriState.OFF,
    val strikethrough: FormatTriState = FormatTriState.OFF,
    val superscript: FormatTriState = FormatTriState.OFF,
    val subscript: FormatTriState = FormatTriState.OFF,
    val hidden: FormatTriState = FormatTriState.OFF,
    val smallCaps: FormatTriState = FormatTriState.OFF,
    val allCaps: FormatTriState = FormatTriState.OFF,
    /** Uniform authored values when not mixed; null when mixed/absent. */
    val color: String? = null,
    val highlightColor: String? = null,
    val fontFamily: String? = null,
    val fontSizePoints: Float? = null,
    val letterSpacingPoints: Float? = null,
    val kerningPoints: Float? = null,
    val positionPoints: Float? = null,
    val language: String? = null,
    val underlineKind: UnderlineKind? = null,
    val underlineColor: String? = null,
    /** Uniform attached character-style id (WF-D30); null when mixed/absent. */
    val characterStyleId: String? = null,
    val hasSelection: Boolean = false
)

object CharacterFormatStatePolicy {

    fun effective(
        spans: List<TextSpan>,
        start: Int,
        end: Int
    ): CharacterFormatState {
        val from = start.coerceIn(0, TextSpanPolicy.length(spans))
        val to = end.coerceIn(from, TextSpanPolicy.length(spans))
        val covered = if (from == to) {
            listOf(CaretStylePolicy.typingSpan(spans, from))
        } else {
            spansOverlapping(spans, from, to)
        }
        if (covered.isEmpty()) return CharacterFormatState()

        fun tri(get: (TextSpan) -> Boolean): FormatTriState {
            val on = covered.count(get)
            return when {
                on == 0 -> FormatTriState.OFF
                on == covered.size -> FormatTriState.ON
                else -> FormatTriState.MIXED
            }
        }

        fun uniform(get: (TextSpan) -> String?): String? {
            val values = covered.map(get).distinct()
            return if (values.size == 1) values.single() else null
        }

        fun uniformFloat(get: (TextSpan) -> Float?): Float? {
            val values = covered.map(get).distinct()
            return if (values.size == 1) values.single() else null
        }

        val underlineKinds = covered.map { it.effectiveUnderlineKind() }.distinct()
        return CharacterFormatState(
            bold = tri { it.isBold },
            italic = tri { it.isItalic },
            underline = tri { it.hasAuthoredUnderline() },
            strikethrough = tri { it.isStrikethrough },
            superscript = tri { it.isSuperscript },
            subscript = tri { it.isSubscript },
            hidden = tri { it.isHidden },
            smallCaps = tri { it.isSmallCaps },
            allCaps = tri { it.isAllCaps },
            color = uniform { it.color },
            highlightColor = uniform { it.highlightColor },
            fontFamily = uniform { it.fontFamily ?: it.fontHAnsi },
            fontSizePoints = uniformFloat { it.fontSize },
            letterSpacingPoints = uniformFloat {
                it.characterSpacing?.let { twips -> LetterSpacingPolicy.pointsFromTwips(twips) }
            },
            kerningPoints = uniformFloat { it.kerningPoints },
            positionPoints = uniformFloat { it.positionPoints },
            language = uniform { it.language },
            underlineKind = underlineKinds.singleOrNull()?.takeIf {
                it != UnderlineKind.NONE
            },
            underlineColor = uniform { it.underlineColor },
            characterStyleId = uniform { it.characterStyleId },
            hasSelection = from != to
        )
    }

    /** Builds a patch that reproduces [state]'s uniform values (for painter). */
    fun toPatch(state: CharacterFormatState): CharacterFormat = CharacterFormat(
        bold = state.bold.takeIf { it != FormatTriState.MIXED }?.let { it == FormatTriState.ON },
        italic = state.italic.takeIf { it != FormatTriState.MIXED }?.let { it == FormatTriState.ON },
        isStrikethrough = state.strikethrough.takeIf { it != FormatTriState.MIXED }
            ?.let { it == FormatTriState.ON },
        isSuperscript = state.superscript.takeIf { it != FormatTriState.MIXED }
            ?.let { it == FormatTriState.ON },
        isSubscript = state.subscript.takeIf { it != FormatTriState.MIXED }
            ?.let { it == FormatTriState.ON },
        isHidden = state.hidden.takeIf { it != FormatTriState.MIXED }?.let { it == FormatTriState.ON },
        isSmallCaps = state.smallCaps.takeIf { it != FormatTriState.MIXED }
            ?.let { it == FormatTriState.ON },
        isAllCaps = state.allCaps.takeIf { it != FormatTriState.MIXED }
            ?.let { it == FormatTriState.ON },
        color = state.color?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        highlightColor = state.highlightColor?.let { CharacterValue.Set(it) }
            ?: CharacterValue.Keep,
        fontFamily = state.fontFamily?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        fontSizePoints = state.fontSizePoints?.let { CharacterValue.Set(it) }
            ?: CharacterValue.Keep,
        letterSpacingPoints = state.letterSpacingPoints?.let { CharacterValue.Set(it) }
            ?: CharacterValue.Keep,
        kerningPoints = state.kerningPoints?.let { CharacterValue.Set(it) }
            ?: CharacterValue.Keep,
        positionPoints = state.positionPoints?.let { CharacterValue.Set(it) }
            ?: CharacterValue.Keep,
        language = state.language?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep
    )

    private fun spansOverlapping(
        spans: List<TextSpan>,
        start: Int,
        end: Int
    ): List<TextSpan> {
        val result = mutableListOf<TextSpan>()
        var offset = 0
        spans.forEach { span ->
            val spanStart = offset
            val spanEnd = offset + span.text.length
            offset = spanEnd
            if (spanEnd > start && spanStart < end && span.text.isNotEmpty()) result += span
        }
        return result.ifEmpty { listOfNotNull(TextSpanPolicy.spanAt(spans, start)) }
    }
}
