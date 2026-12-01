package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.LineSpacingRule
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.formatting.BidiPolicy
import com.tosin.docprocessor.domain.model.DocumentElement

/** Effective paragraph formatting for the active selection/caret (WF-E14/E18). */
data class ParagraphFormatState(
    val alignment: FormatTriState = FormatTriState.OFF,
    val alignmentValue: ParagraphAlignment? = null,
    val indentLeft: FormatTriState = FormatTriState.OFF,
    val indentLeftTwips: Int? = null,
    val indentRight: FormatTriState = FormatTriState.OFF,
    val indentRightTwips: Int? = null,
    val indentFirstLine: FormatTriState = FormatTriState.OFF,
    val indentFirstLineTwips: Int? = null,
    val indentHanging: FormatTriState = FormatTriState.OFF,
    val indentHangingTwips: Int? = null,
    val spaceBefore: FormatTriState = FormatTriState.OFF,
    val spaceBeforeTwips: Int? = null,
    val spaceAfter: FormatTriState = FormatTriState.OFF,
    val spaceAfterTwips: Int? = null,
    val lineSpacing: FormatTriState = FormatTriState.OFF,
    val lineSpacingLine: Int? = null,
    val lineSpacingRule: LineSpacingRule? = null,
    val keepNext: FormatTriState = FormatTriState.OFF,
    val keepLines: FormatTriState = FormatTriState.OFF,
    val pageBreakBefore: FormatTriState = FormatTriState.OFF,
    val widowControl: FormatTriState = FormatTriState.OFF,
    val contextualSpacing: FormatTriState = FormatTriState.OFF,
    val direction: FormatTriState = FormatTriState.OFF,
    val directionValue: BidiPolicy.TextDirection? = null,
    val outlineLevel: FormatTriState = FormatTriState.OFF,
    val outlineLevelValue: Int? = null,
    val styleId: String? = null,
    val isMixed: Boolean = false,
    val hasSelection: Boolean = false,
    /** True when every affected paragraph can still be outdented (WF-E17). */
    val canIndentOut: Boolean = false
)

object ParagraphFormatStatePolicy {

    fun effective(
        elements: List<DocumentElement>,
        indices: Set<Int>
    ): ParagraphFormatState {
        if (indices.isEmpty()) return ParagraphFormatState()
        val styles = indices.mapNotNull { elements.getOrNull(it) }
            .mapNotNull(ParagraphSelectionPolicy::styleOf)
        if (styles.isEmpty()) return ParagraphFormatState()

        fun <T> tri(get: (ParagraphStyle) -> T, isOn: (T) -> Boolean): FormatTriState {
            val on = styles.count { isOn(get(it)) }
            return when {
                on == 0 -> FormatTriState.OFF
                on == styles.size -> FormatTriState.ON
                else -> FormatTriState.MIXED
            }
        }

        fun <T> uniform(get: (ParagraphStyle) -> T): T? {
            val values = styles.map(get).distinct()
            return values.singleOrNull()
        }

        val indentOut = indices.all { index ->
            val element = elements.getOrNull(index) ?: return@all false
            val style = ParagraphSelectionPolicy.styleOf(element) ?: return@all false
            val text = when (element) {
                is DocumentElement.Paragraph -> TextSpanPolicy.text(element.spans)
                is DocumentElement.SectionHeader -> element.text
                else -> ""
            }
            val direction = BidiPolicy.resolve(style.direction, text)
            val startIndent = if (direction == BidiPolicy.TextDirection.RTL) {
                style.indentation.right
            } else {
                style.indentation.left
            }
            (startIndent ?: 0) <= 0
        }

        return ParagraphFormatState(
            alignment = tri({ it.alignment }, { true }),
            alignmentValue = uniform { it.alignment },
            indentLeft = tri({ it.indentation.left ?: 0 }, { it > 0 }),
            indentLeftTwips = uniform { it.indentation.left },
            indentRight = tri({ it.indentation.right ?: 0 }, { it > 0 }),
            indentRightTwips = uniform { it.indentation.right },
            indentFirstLine = tri({ it.indentation.firstLine ?: 0 }, { it > 0 }),
            indentFirstLineTwips = uniform { it.indentation.firstLine },
            indentHanging = tri({ it.indentation.hanging ?: 0 }, { it > 0 }),
            indentHangingTwips = uniform { it.indentation.hanging },
            spaceBefore = tri({ it.spacing.before ?: 0 }, { it > 0 }),
            spaceBeforeTwips = uniform { it.spacing.before },
            spaceAfter = tri({ it.spacing.after ?: 0 }, { it > 0 }),
            spaceAfterTwips = uniform { it.spacing.after },
            lineSpacing = tri({ it.spacing.line ?: 0 }, { it > 0 }),
            lineSpacingLine = uniform { it.spacing.line },
            lineSpacingRule = uniform { it.spacing.lineRule },
            keepNext = tri({ it.keepWithNext }, { it }),
            keepLines = tri({ it.keepLinesTogether }, { it }),
            pageBreakBefore = tri({ it.pageBreakBefore }, { it }),
            widowControl = tri({ it.widowControl }, { it }),
            contextualSpacing = tri({ it.contextualSpacing }, { it }),
            direction = tri({ it.direction }, { it != null }),
            directionValue = uniform { it.direction },
            outlineLevel = tri({ it.outlineLevel ?: -1 }, { it >= 0 }),
            outlineLevelValue = uniform { it.outlineLevel },
            styleId = uniform { it.styleId },
            isMixed = styles.distinct().size > 1,
            hasSelection = indices.size > 1,
            canIndentOut = indentOut
        )
    }
}
