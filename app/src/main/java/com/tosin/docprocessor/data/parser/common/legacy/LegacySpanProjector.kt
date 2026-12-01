package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.internal.models.BookmarkBoundary
import com.tosin.docprocessor.data.parser.internal.models.BookmarkInfo
import com.tosin.docprocessor.data.parser.internal.models.FieldInfo
import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextRevision
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.model.DocumentElement

/** A drawing/object element plus the span index it was encountered at (D-01). */
internal data class PlacedDrawing(val spanIndex: Int, val element: DocumentElement)

internal data class LegacySpanResult(
    val spans: List<TextSpan>,
    val hyperlink: HyperlinkInfo?,
    val bookmarks: List<DocumentElement.Bookmark>,
    val fields: List<DocumentElement.Field>,
    val drawings: List<PlacedDrawing>
)

/** Inline walker producing flat spans, bookmarks, fields and drawing elements. */
internal class LegacySpanProjector(
    private val drawings: LegacyDrawingProjector,
    private val text: LegacyTextExtractor,
    private val context: LegacyProjectionContext
) {

    fun spans(nodes: List<InlineNode>): LegacySpanResult {
        val spans = mutableListOf<TextSpan>()
        val bookmarks = mutableListOf<DocumentElement.Bookmark>()
        val fields = mutableListOf<DocumentElement.Field>()
        val drawingsOut = mutableListOf<PlacedDrawing>()
        var hyperlink: HyperlinkInfo? = null

        fun walk(
            inlines: List<InlineNode>,
            inherited: HyperlinkInfo?,
            textStyle: TextStyle
        ) {
            inlines.forEach { inline ->
                when (inline) {
                    is InlineNode.Text -> spans += drawings.toSpan(
                        inline, textStyle.mergedWith(inline.style), inherited
                    )
                    // WF-H14: formulas contribute their cached result text.
                    is InlineNode.Formula -> spans += TextSpan(inline.result)

                    is InlineNode.Span -> walk(inline.children, inherited, textStyle.mergedWith(inline.style))
                    is InlineNode.Hyperlink -> {
                        val link = HyperlinkInfo(
                            address = inline.target,
                            anchor = inline.anchorName,
                            tooltip = inline.tooltip,
                            docLocation = inline.docLocation
                        )
                        if (hyperlink == null) hyperlink = link
                        walk(inline.children, link, textStyle)
                    }

                    is InlineNode.Break -> when (inline.kind) {
                        // R-09: `w:cr` is a hard line break, same visual result
                        // as `w:br` without a type.
                        BreakKind.LINE, BreakKind.CARRIAGE -> spans += TextSpan(
                            text = "\n",
                            color = textStyle.color?.removePrefix("#")
                        )

                        BreakKind.PAGE,
                        BreakKind.COLUMN,
                        BreakKind.SOFT_PAGE -> {
                            // Page/column breaks are handled at paragraph level
                        }

                        else -> Unit
                    }

                    is InlineNode.Tab -> spans += TextSpan(text = "\t")
                    is InlineNode.NoBreakHyphen -> spans += TextSpan(text = "\u2011")
                    is InlineNode.SoftHyphen -> spans += TextSpan(text = "\u00AD")
                    is InlineNode.Symbol -> spans += TextSpan(text = inline.characterCode ?: "")
                    is InlineNode.BookmarkBoundary -> if (inline.isStart && !inline.name.isNullOrBlank()) {
                        bookmarks += DocumentElement.Bookmark(
                            info = BookmarkInfo(
                                id = inline.bookmarkId,
                                name = inline.name,
                                boundary = BookmarkBoundary.START,
                                source = "document"
                            )
                        )
                    }

                    is InlineNode.Field -> {
                        fields += DocumentElement.Field(
                            info = FieldInfo(
                                type = inline.kind ?: "field",
                                instruction = inline.instruction,
                                value = text.inlineText(inline.result),
                                isSimpleField = inline.isSimple
                            )
                        )
                        // WF-L3–L5: the cached result renders as text (or the
                        // instruction when field codes are shown, WF-L4); the
                        // whole field rides on richInline so it survives export.
                        val fieldShading = inline.shading?.let {
                            Shading(fill = it)
                        } ?: textStyle.shading
                        val displayText = if (context.showFieldCodes) {
                            "{ ${inline.instruction.ifBlank { inline.kind ?: "field" }} }"
                        } else {
                            text.inlineText(inline.result)
                        }
                        spans += TextSpan(
                            text = displayText,
                            isBold = textStyle.bold == true,
                            isItalic = textStyle.italic == true,
                            fontFamily = textStyle.fontAscii ?: textStyle.fontHAnsi,
                            fontSize = textStyle.fontSizePoints?.toFloat(),
                            color = textStyle.color?.removePrefix("#"),
                            shading = fieldShading,
                            hyperlink = inherited,
                            richInline = inline
                        )
                    }

                    is InlineNode.Revision -> {
                        // WF-C30/R-03: revision markup rides on the produced
                        // spans so deletions/move-from render Word-style
                        // (struck through) instead of as normal body text and
                        // the markup survives the export round trip.
                        val mark = revisionMark(inline)
                        val markFrom = spans.size
                        walk(inline.children, inherited, textStyle)
                        for (i in markFrom until spans.size) {
                            spans[i] = spans[i].copy(revision = spans[i].revision ?: mark)
                        }
                    }

                    is InlineNode.ContentControl -> walk(inline.children, inherited, textStyle)
                    is InlineNode.Ruby -> {
                        // R-08: render the base text, then the annotation as a
                        // superscript parenthesised run (Word floats it above
                        // the base; the flat model approximates with super).
                        walk(inline.base, inherited, textStyle)
                        if (inline.rubyText.isNotEmpty()) {
                            val annotationStyle = textStyle.copy(
                                fontSizePoints = textStyle.fontSizePoints?.times(0.6)
                            )
                            spans += TextSpan(
                                text = "(",
                                isSuperscript = true,
                                hyperlink = inherited
                            )
                            val annotationFrom = spans.size
                            walk(inline.rubyText, inherited, annotationStyle)
                            for (i in annotationFrom until spans.size) {
                                spans[i] = spans[i].copy(isSuperscript = true)
                            }
                            spans += TextSpan(
                                text = ")",
                                isSuperscript = true,
                                hyperlink = inherited
                            )
                        }
                    }

                    is InlineNode.NoteReference -> {
                        // WF-L13/L14: superscript note number; the reference
                        // node rides on richInline for lossless export.
                        val number = context.noteDisplayNumbers[
                            inline.kind to inline.referenceId
                        ] ?: "?"
                        spans += TextSpan(
                            text = number,
                            isSuperscript = true,
                            hyperlink = inherited,
                            richInline = inline
                        )
                    }

                    is InlineNode.CommentBoundary, is InlineNode.CommentReference -> Unit
                    // WF-L12/L16/L17: cached display text keeps flat projections readable.
                    is InlineNode.CrossReference -> spans += TextSpan(
                        text = inline.text.orEmpty(),
                        hyperlink = if (inline.includeHyperlink) {
                            HyperlinkInfo(anchor = inline.targetAnchor)
                        } else inherited,
                        richInline = inline
                    )

                    is InlineNode.Citation -> spans += TextSpan(
                        text = inline.text ?: inline.sourceKey,
                        hyperlink = inherited,
                        richInline = inline
                    )

                    is InlineNode.MailMergeField -> spans += TextSpan(
                        text = inline.displayText ?: inline.fieldName,
                        hyperlink = inherited,
                        richInline = inline
                    )

                    is InlineNode.Drawing -> drawingsOut += PlacedDrawing(spans.size, drawings.drawingElement(inline))
                    is InlineNode.Shape -> drawingsOut += PlacedDrawing(
                        spans.size, DocumentElement.Shape(
                            shapeType = inline.shapeType,
                            frameStyle = inline.frameStyle,
                            text = inline.text
                        )
                    )

                    is InlineNode.TextBox -> drawingsOut += PlacedDrawing(
                        spans.size, DocumentElement.TextBox(
                            spans = inline.blocks.filterIsInstance<BlockNode.Paragraph>()
                                .flatMap { paragraph -> paragraph.inlines.filterIsInstance<InlineNode.Text>() }
                                .map { drawings.toSpan(it, textStyle, inherited) },
                            frameStyle = inline.frameStyle
                        )
                    )

                    is InlineNode.Chart -> drawingsOut += PlacedDrawing(
                        spans.size, DocumentElement.Chart(
                            chartType = inline.chartType,
                            title = inline.title,
                            categories = inline.categories,
                            series = inline.series,
                            frameStyle = inline.frameStyle
                        )
                    )

                    is InlineNode.SmartArt -> drawingsOut += PlacedDrawing(
                        spans.size, DocumentElement.SmartArt(
                            layout = inline.layout,
                            nodes = inline.nodes,
                            connectors = inline.connectors,
                            frameStyle = inline.frameStyle
                        )
                    )

                    is InlineNode.Opaque -> drawingsOut += PlacedDrawing(spans.size, drawings.unsupported(inline.node))
                }
            }
        }

        walk(nodes, null, TextStyle())
        return LegacySpanResult(spans, hyperlink, bookmarks, fields, drawingsOut)
    }

    /** Maps a rich [InlineNode.Revision] onto the flat [TextRevision] marker. */
    internal fun revisionMark(node: InlineNode.Revision): TextRevision =
        revisionMark(node.kind, node.author, node.date, node.details)

    /** Maps revision provenance onto the flat [TextRevision] marker. */
    internal fun revisionMark(
        kind: RevisionKind,
        author: String?,
        date: String?,
        details: com.tosin.docprocessor.domain.document.model.RevisionDetails?
    ): TextRevision {
        val flatKind = when (kind) {
            RevisionKind.INSERTION -> TextRevision.Kind.INSERTION
            RevisionKind.DELETION -> TextRevision.Kind.DELETION
            RevisionKind.MOVE_FROM -> TextRevision.Kind.MOVE_FROM
            RevisionKind.MOVE_TO -> TextRevision.Kind.MOVE_TO
            RevisionKind.FORMAT_CHANGE -> TextRevision.Kind.FORMAT_CHANGE
        }
        return TextRevision(
            kind = flatKind,
            author = author,
            date = date,
            changeId = details?.changeId,
            rsid = details?.rsid,
            details = details
        )
    }
}
