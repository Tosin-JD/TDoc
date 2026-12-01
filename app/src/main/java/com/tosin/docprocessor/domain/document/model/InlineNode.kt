package com.tosin.docprocessor.domain.document.model

import com.tosin.docprocessor.domain.document.model.style.ShapeType
import com.tosin.docprocessor.domain.document.model.style.TextStyle

enum class BreakKind { LINE, PAGE, COLUMN, SOFT_PAGE, CARRIAGE, CACHED_PAGE }

enum class NoteKind { FOOTNOTE, ENDNOTE }

enum class RevisionKind { INSERTION, DELETION, MOVE_FROM, MOVE_TO, FORMAT_CHANGE }

/** Target kind for [InlineNode.CrossReference] (WF-L12). */
enum class CrossReferenceKind { HEADING, FIGURE, TABLE, EQUATION, BOOKMARK }

/**
 * Inline content. Children of container nodes preserve source order exactly;
 * mappers never flatten runs.
 */
sealed interface InlineNode {
    val anchor: SourceAnchor?

    data class Text(
        val text: String,
        val style: TextStyle = TextStyle(),
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class Span(
        val children: List<InlineNode>,
        val style: TextStyle = TextStyle(),
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class Break(val kind: BreakKind, override val anchor: SourceAnchor? = null) : InlineNode

    data class Tab(override val anchor: SourceAnchor? = null) : InlineNode

    /** A table-cell formula (WF-H14); [result] is the cached display text. */
    data class Formula(
        val expression: String,
        val result: String,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class NoBreakHyphen(override val anchor: SourceAnchor? = null) : InlineNode

    data class SoftHyphen(override val anchor: SourceAnchor? = null) : InlineNode

    data class Symbol(
        val characterCode: String?,
        val font: String? = null,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class Hyperlink(
        val children: List<InlineNode>,
        val target: String? = null,
        val anchorName: String? = null,
        val tooltip: String? = null,
        val docLocation: String? = null,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class BookmarkBoundary(
        val bookmarkId: String,
        val name: String? = null,
        val isStart: Boolean = true,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class NoteReference(
        val kind: NoteKind,
        val referenceId: String,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class CommentBoundary(
        val commentId: String,
        val isStart: Boolean = true,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class CommentReference(
        val commentId: String,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class Field(
        val kind: String?,
        val instruction: String,
        val result: List<InlineNode> = emptyList(),
        val isSimple: Boolean = false,
        /**
         * Parsed field arguments keyed by switch name without the leading `\`
         * (WF-L1). DOCX `w:instrText` switches (`\o "1-3"` → `o="1-3"`, `\h` →
         * `h="true"`), ODT `text:ref-name` and RTF `\*` tokens all map here.
         */
        val arguments: Map<String, String> = emptyMap(),
        /** Word `w:fldChar fldCharType="locked"` / RTF `\ Locked` (WF-L5). */
        val locked: Boolean = false,
        /** Authored field background colour (hex/`rgb()`/named) when declared (WF-L5). */
        val shading: String? = null,
        override val anchor: SourceAnchor? = null
    ) : InlineNode {
        /**
         * Editable field code view (WF-L1/WF-L4): the instruction string plus
         * any non-flag arguments, e.g. `TOC \o "1-3" \h`.
         */
        val fieldCode: String
            get() = instruction.trim().ifEmpty { kind?.trim().orEmpty() }
    }

    /**
     * A cross-reference to a heading/figure/table/equation/bookmark (WF-L12).
     * Rendered as the target's display text plus an optional page number.
     */
    data class CrossReference(
        val referenceKind: CrossReferenceKind,
        val targetAnchor: String,
        val text: String? = null,
        val includesPageNumber: Boolean = true,
        val includeHyperlink: Boolean = true,
        val instruction: String? = null,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    /** An in-text citation to a bibliographic source (WF-L16). */
    data class Citation(
        val sourceId: String,
        val sourceKey: String,
        val text: String? = null,
        val pageNumber: String? = null,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    /** A mail-merge placeholder such as `«FirstName»` (WF-L17). */
    data class MailMergeField(
        val fieldName: String,
        val displayText: String? = null,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class Revision(
        val kind: RevisionKind,
        val author: String? = null,
        val date: String? = null,
        val children: List<InlineNode> = emptyList(),
        val details: RevisionDetails? = null,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class ContentControl(
        val tag: String? = null,
        val alias: String? = null,
        val binding: String? = null,
        val children: List<InlineNode> = emptyList(),
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class Ruby(
        val base: List<InlineNode>,
        val rubyText: List<InlineNode>,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    /** Inline-positioned text frame (ODF inline `draw:text-box`, DOCX shape text). */
    data class TextBox(
        val blocks: List<BlockNode>,
        val frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle =
            com.tosin.docprocessor.domain.document.model.style.FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    /** A vector shape with optional text (WF-I15/I16). */
    data class Shape(
        val shapeType: ShapeType,
        val frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle =
            com.tosin.docprocessor.domain.document.model.style.FrameStyle(),
        val text: String? = null,
        val points: List<Pair<Float, Float>> = emptyList(),
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    /** Chart content and editable series imported from a chart part (WF-I19). */
    data class Chart(
        val chartType: ChartType,
        val title: String? = null,
        val categories: List<String> = emptyList(),
        val series: List<ChartSeries> = emptyList(),
        val frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle =
            com.tosin.docprocessor.domain.document.model.style.FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    /** Diagram nodes/connectors imported from a SmartArt data model (WF-I20). */
    data class SmartArt(
        val layout: String? = null,
        val nodes: List<DiagramNode> = emptyList(),
        val connectors: List<DiagramConnector> = emptyList(),
        val frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle =
            com.tosin.docprocessor.domain.document.model.style.FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class Drawing(
        val frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle =
            com.tosin.docprocessor.domain.document.model.style.FrameStyle(),
        val resourceId: String? = null,
        val altText: String? = null,
        val title: String? = null,
        override val anchor: SourceAnchor? = null
    ) : InlineNode

    data class Opaque(val node: OpaqueNode) : InlineNode {
        override val anchor: SourceAnchor? get() = node.anchor
    }
}
