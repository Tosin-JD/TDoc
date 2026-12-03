package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.internal.models.LineSpacingRule
import com.tosin.docprocessor.data.parser.internal.models.NoteKind
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphSpacing
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.ParagraphTabStop
import com.tosin.docprocessor.domain.document.model.NoteKind as DomainNoteKind
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle as DomainParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.formatting.BidiPolicy

/** Rich style/enum → legacy internal model conversions. */
internal object LegacyStyleMapper {

    fun paragraphStyle(style: DomainParagraphStyle): ParagraphStyle = ParagraphStyle(
        styleId = style.styleId,
        styleName = style.styleName,
        alignment = style.alignment?.let { alignment(it) } ?: ParagraphAlignment.START,
        indentation = ParagraphIndentation(
            left = style.indentationStartPoints?.times(20)?.toInt(),
            right = style.indentationEndPoints?.times(20)?.toInt(),
            firstLine = style.firstLineIndentPoints?.times(20)?.toInt(),
            hanging = style.hangingIndentPoints?.times(20)?.toInt()
        ),
        spacing = ParagraphSpacing(
            before = style.spaceBeforePoints?.times(20)?.toInt(),
            after = style.spaceAfterPoints?.times(20)?.toInt(),
            line = spacingLine(style),
            lineRule = spacingRule(style),
            contextualSpacing = style.contextualSpacing,
            beforeAutospacing = style.beforeAutospacing,
            afterAutospacing = style.afterAutospacing
        ),
        tabs = style.tabs.map { tab ->
            ParagraphTabStop(
                position = (tab.positionPoints * 20).toInt(),
                alignment = tab.alignment,
                leader = tab.leader
            )
        },
        borders = style.borders,
        shading = style.shading,
        outlineLevel = style.outlineLevel,
        isHeading = false,
        headingLevel = null,
        pageBreakBefore = style.pageBreakBefore == true,
        keepWithNext = style.keepNext == true,
        keepLinesTogether = style.keepLines == true,
        widowControl = style.widowControl ?: true,
        contextualSpacing = style.contextualSpacing == true,
        beforeAutospacing = style.beforeAutospacing == true,
        afterAutospacing = style.afterAutospacing == true,
        direction = BidiPolicy.parse(style.direction),
        autoHyphenate = style.autoHyphenate == true,
        hyphenationZone = style.hyphenationZonePoints?.times(20)?.toInt(),
        snapToGrid = style.snapToGrid,
        dropCap = style.dropCap
    )

    fun alignment(value: TextAlignment): ParagraphAlignment = when (value) {
        TextAlignment.START -> ParagraphAlignment.START
        TextAlignment.END -> ParagraphAlignment.END
        TextAlignment.CENTER -> ParagraphAlignment.CENTER
        TextAlignment.JUSTIFIED -> ParagraphAlignment.JUSTIFIED
        TextAlignment.DISTRIBUTED -> ParagraphAlignment.DISTRIBUTED
    }

    fun spacingRule(style: DomainParagraphStyle): LineSpacingRule? {
        if (style.lineSpacing == null) return null
        return when (style.lineSpacingRule?.lowercase()) {
            // OOXML default for w:lineRule is "auto" when the attribute is absent.
            null, "auto" -> LineSpacingRule.AUTO
            "atleast" -> LineSpacingRule.AT_LEAST
            else -> LineSpacingRule.EXACT
        }
    }

    fun spacingLine(style: DomainParagraphStyle): Int? {
        val value = style.lineSpacing ?: return null
        return when (spacingRule(style)) {
            LineSpacingRule.AUTO -> Math.round(value * 240.0).toInt()
            else -> Math.round(value * 20.0).toInt()
        }
    }

    /** Domain → internal note kind, mapped only at the flat-model boundary. */
    fun noteKind(kind: DomainNoteKind): NoteKind =
        if (kind == DomainNoteKind.FOOTNOTE) NoteKind.FOOTNOTE else NoteKind.ENDNOTE
}
