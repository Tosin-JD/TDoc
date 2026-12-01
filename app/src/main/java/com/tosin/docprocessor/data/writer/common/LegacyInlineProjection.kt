package com.tosin.docprocessor.data.writer.common

import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterContent
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign
import com.tosin.docprocessor.domain.editor.RevisionEditPolicy
import com.tosin.docprocessor.domain.typography.LetterSpacingPolicy

/**
 * Projects legacy flat text spans and header/footer stories into rich [InlineNode]s.
 *
 * `\n` inside a span is the soft-break encoding; block boundaries are separate
 * [BlockNode]s and never appear here.
 */
internal class LegacyInlineProjection {

    /**
     * Splits flat textbox spans on `\n` into real paragraph blocks so
     * multi-paragraph box content survives export (WF-O8). Consecutive breaks
     * produce empty paragraphs.
     */
    fun textBoxParagraphs(spans: List<TextSpan>): List<BlockNode> {
        if (spans.isEmpty()) {
            return listOf(
                BlockNode.Paragraph(
                    inlines = listOf(InlineNode.Text(""))
                )
            )
        }
        val paragraphs = mutableListOf<MutableList<TextSpan>>()
        var current = mutableListOf<TextSpan>()
        spans.forEach { span ->
            span.text.split('\n').forEachIndexed { index, part ->
                if (index > 0) {
                    paragraphs += current
                    current = mutableListOf()
                }
                current += span.copy(text = part)
            }
        }
        paragraphs += current
        return paragraphs.map { parts ->
            BlockNode.Paragraph(
                inlines = parts.flatMap(::inline)
            )
        }
    }

    /** Converts one legacy span, preserving rich payloads, revisions and links. */
    fun inline(span: TextSpan): List<InlineNode> {
        // WF-L3–L17: rich inline payloads (fields, references, note refs,
        // citations, merge fields) round-trip verbatim through the flat model.
        span.richInline?.let { return listOf(it) }
        val normalized = span.normalized()
        val textStyle = TextStyle(
            fontAscii = normalized.fontFamily,
            fontHAnsi = normalized.fontHAnsi ?: normalized.fontFamily,
            fontEastAsia = normalized.fontEastAsia,
            fontComplexScript = normalized.fontComplexScript,
            fontSizePoints = normalized.fontSize?.toDouble(),
            bold = normalized.isBold,
            italic = normalized.isItalic,
            underline = normalized.underlineKind
                ?: if (normalized.isUnderline) UnderlineKind.SINGLE else UnderlineKind.NONE,
            underlineColor = normalized.underlineColor,
            strike = normalized.isStrikethrough,
            strikeKind = normalized.strikeKind,
            strikeColor = normalized.strikeColor,
            verticalAlign = when (normalized.normalizedVerticalAlignment()) {
                VerticalAlign.SUPERSCRIPT -> VerticalAlign.SUPERSCRIPT
                VerticalAlign.SUBSCRIPT -> VerticalAlign.SUBSCRIPT
                else -> null
            },
            color = normalized.color,
            colorTheme = normalized.colorTheme,
            colorThemeTint = normalized.colorThemeTint,
            colorThemeShade = normalized.colorThemeShade,
            highlight = normalized.highlightColor,
            shading = normalized.shading,
            caps = span.isAllCaps,
            smallCaps = span.isSmallCaps,
            hidden = span.isHidden,
            language = span.language,
            letterSpacingPoints = normalized.characterSpacing
                ?.let { LetterSpacingPolicy.pointsFromTwips(it)?.toDouble() },
            kerningPoints = normalized.kerningPoints?.toDouble(),
            positionPoints = normalized.positionPoints?.toDouble(),
            rightToLeft = normalized.isRtl.takeIf { it },
            direction = if (normalized.isRtl) "rtl" else null,
            characterStyleId = normalized.characterStyleId,
            characterStyleName = normalized.characterStyleName
        )
        val children = mutableListOf<InlineNode>()
        var start = 0
        span.text.forEachIndexed { index, char ->
            if (char == '\n') {
                if (index > start) children += InlineNode.Text(span.text.substring(start, index), textStyle)
                children += InlineNode.Break(BreakKind.LINE)
                start = index + 1
            }
        }
        if (start < span.text.length) children += InlineNode.Text(span.text.substring(start), textStyle)
        if (children.isEmpty()) children += InlineNode.Text("", textStyle)
        // WF-C30: revisioned spans export as tracked-change markup.
        span.revision?.let { rev ->
            return listOf(
                InlineNode.Revision(
                    kind = RevisionEditPolicy.toRichKind(rev.kind),
                    author = rev.author,
                    date = rev.date,
                    children = children
                )
            )
        }
        val hyperlink = span.hyperlink
        return if (hyperlink == null) children else listOf(
            InlineNode.Hyperlink(
                children = children,
                target = hyperlink.address,
                anchorName = hyperlink.anchor,
                tooltip = hyperlink.tooltip,
                docLocation = hyperlink.docLocation
            )
        )
    }

    /** Converts plain story text, turning `\n` into soft line breaks. */
    fun textInlines(text: String, style: TextStyle = TextStyle()): List<InlineNode> {
        val children = mutableListOf<InlineNode>()
        var start = 0
        text.forEachIndexed { index, char ->
            if (char == '\n') {
                if (index > start) children += InlineNode.Text(text.substring(start, index), style)
                children += InlineNode.Break(BreakKind.LINE)
                start = index + 1
            }
        }
        if (start < text.length) children += InlineNode.Text(text.substring(start), style)
        return children.ifEmpty { listOf(InlineNode.Text("", style)) }
    }

    /**
     * Rebuilds paragraph inlines for a text-only story, inserting
     * [InlineNode.Field] nodes at each recorded field occurrence (WF-K3).
     * Occurrence offsets index into the story's flattened text; the covering
     * [TextSpan]'s style is applied to text and field-result nodes.
     */
    fun inlinesWithFields(content: HeaderFooterContent): List<InlineNode> {
        val spans = content.spans.ifEmpty {
            if (content.text.isEmpty()) emptyList() else listOf(TextSpan(content.text))
        }
        val flat = content.text.ifEmpty { spans.joinToString("") { it.text } }
        val occurrences = content.fieldOccurrences.sortedBy { it.startOffset }
        if (occurrences.isEmpty()) {
            return spans.flatMap(::inline).ifEmpty { textInlines(flat) }
        }

        // Cumulative span ranges for style lookup.
        val ranges = mutableListOf<Triple<Int, Int, TextSpan>>()
        var cursor = 0
        spans.forEach { span ->
            ranges += Triple(cursor, cursor + span.text.length, span)
            cursor += span.text.length
        }
        fun styleAt(offset: Int): TextSpan =
            ranges.firstOrNull { offset in it.first until it.second }?.third
                ?: ranges.lastOrNull()?.third ?: TextSpan("")

        val inlines = mutableListOf<InlineNode>()
        var pos = 0
        occurrences.forEach { occurrence ->
            val start = occurrence.startOffset.coerceIn(pos, flat.length)
            val end = occurrence.endOffset.coerceIn(start, flat.length)
            if (start > pos) {
                inlines += InlineNode.Text(flat.substring(pos, start))
            }
            val fieldStyle = styleAt(start)
            inlines += InlineNode.Field(
                kind = occurrence.kind.name,
                instruction = occurrence.instruction,
                result = listOf(
                    InlineNode.Text(flat.substring(start, end).ifEmpty { occurrence.cachedText })
                ),
                isSimple = occurrence.isSimple
            )
            pos = end
        }
        if (pos < flat.length) inlines += InlineNode.Text(flat.substring(pos))
        return inlines.ifEmpty { listOf(InlineNode.Text(flat)) }
    }
}
