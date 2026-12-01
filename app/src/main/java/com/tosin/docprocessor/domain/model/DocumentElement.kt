package com.tosin.docprocessor.domain.model

import com.tosin.docprocessor.data.parser.internal.models.*
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import java.util.UUID

enum class DocumentBreakType { PAGE, COLUMN }

sealed class DocumentElement : DocumentBlock {
    abstract override val id: String

    data class Paragraph(
        override val id: String = UUID.randomUUID().toString(),
        val spans: List<TextSpan>,
        val listLabel: String? = null,
        val style: ParagraphStyle = ParagraphStyle(),
        val hyperlink: HyperlinkInfo? = null,
        val listInfo: ListInfo? = null,
        /**
         * Rich block payload for block kinds the flat model cannot express
         * (index blocks, note separators, continuation headers). When set the
         * export adapter emits this block instead of a plain paragraph
         * (WF-L6–L15).
         */
        val richBlock: BlockNode? = null,
        /**
         * When true the element is display-only projection of [richBlock]
         * content (e.g. generated index entry lines) and is skipped on export
         * so the rich block is not serialized twice (WF-L6–L10).
         */
        val exportSuppressed: Boolean = false
    ) : DocumentElement()

    data class Table(
        override val id: String = UUID.randomUUID().toString(),
        val rows: List<List<String>>,
        val hasHeader: Boolean = false,
        val metadata: TableMetadata = TableMetadata(),
        /** Rich per-cell content carrying styled spans. Populated by [LegacyElementAdapter]. */
        val richRows: List<List<com.tosin.docprocessor.data.parser.internal.models.RichTableCell>> = emptyList(),
        /** Parsed column grid widths in points (from `w:tblGrid`). Empty = use heuristic. */
        val gridColumnWidthsPt: List<Float> = emptyList(),
        /** Explicit row heights in points (from `w:trHeight`); 0 = unspecified. */
        val rowHeightsPt: List<Float> = emptyList(),
        /**
         * `w:trHeight@w:hRule` per row (`auto` / `atLeast` / `exact`), parallel
         * to [rowHeightsPt]; empty = all `atLeast`-style (grow with content).
         */
        val rowHeightRules: List<String> = emptyList(),
        /**
         * `w:cantSplit` per row, parallel to [rowHeightsPt]. Rows are already
         * atomic at row boundaries; the flag is preserved for fidelity and
         * oversized-row policy.
         */
        val rowCantSplit: List<Boolean> = emptyList(),
        /**
         * Number of leading rows repeated when the table splits across pages
         * (`w:tblHeader` run). 0 = derive from [hasHeader] (single header row).
         */
        val repeatHeaderRows: Int = 0,
        /**
         * Fully resolved document-authored table presentation produced by
         * [com.tosin.docprocessor.domain.rendering.table.TablePresentationResolver].
         * Null for tables built without the rich document model (legacy paths);
         * renderers must then fall back to transparent/no-style output rather
         * than application theme styling.
         */
        val presentation: com.tosin.docprocessor.domain.rendering.table.TablePresentation? = null,
        /** Caption text and anchor name preserved from the rich model (WF-L9/L11/L12). */
        val caption: String? = null,
        val anchorName: String? = null
    ) : DocumentElement() {
        /** Leading rows repeated on continuation pages (WF-T5). */
        val headerRowCount: Int
            get() = repeatHeaderRows.takeIf { it > 0 } ?: if (hasHeader) 1 else 0
    }


    data class Image(
        override val id: String = UUID.randomUUID().toString(),
        val sourceUri: String,
        val altText: String?,
        val caption: String? = null,
        /**
         * Authored frame geometry/style carried over from the rich model
         * (WF-I10/I11/I14). Defaults keep all existing constructors valid.
         */
        val frameStyle: FrameStyle = FrameStyle(),
        /** Typed wrap mode; kept in sync with [frameStyle] by the edit policies. */
        val wrapKind: PictureWrapKind = PictureWrapKind.fromString(frameStyle.wrapStyle),
        /** Anchor name preserved from the rich figure model (WF-L9/L12). */
        val anchorName: String? = null
    ) : DocumentElement() {

        /** Effective anchor, derived from the frame geometry. */
        val anchor: FrameAnchor get() = frameStyle.anchor
    }

    data class SectionHeader(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        val level: Int = 1,
        val style: ParagraphStyle = ParagraphStyle(),
        /**
         * Run-level formatting projected from the source document. Empty for
         * headings created without styled runs; [contentSpans] synthesizes a
         * single unstyled span from [text] in that case.
         */
        val spans: List<TextSpan> = emptyList(),
        /** Bookmark/anchor name carried through the flat round trip (WF-L8/L12). */
        val anchorName: String? = null
    ) : DocumentElement() {
        /** Styled runs backing [text]; concatenated text equals [text]. */
        fun contentSpans(): List<TextSpan> =
            spans.ifEmpty { listOf(TextSpan(text = text)) }
    }

    data class Section(
        override val id: String = UUID.randomUUID().toString(),
        val properties: SectionProperties
    ) : DocumentElement()

    data class HeaderFooter(
        override val id: String = UUID.randomUUID().toString(),
        val content: HeaderFooterContent
    ) : DocumentElement()

    data class Note(
        override val id: String = UUID.randomUUID().toString(),
        val info: NoteInfo
    ) : DocumentElement()

    data class Comment(
        override val id: String = UUID.randomUUID().toString(),
        val info: CommentInfo
    ) : DocumentElement()

    data class Bookmark(
        override val id: String = UUID.randomUUID().toString(),
        val info: BookmarkInfo
    ) : DocumentElement()

    data class Field(
        override val id: String = UUID.randomUUID().toString(),
        val info: FieldInfo
    ) : DocumentElement()

    data class Metadata(
        override val id: String = UUID.randomUUID().toString(),
        val info: MetadataInfo
    ) : DocumentElement()

    data class Drawing(
        override val id: String = UUID.randomUUID().toString(),
        val info: DrawingInfo
    ) : DocumentElement()

    data class EmbeddedObject(
        override val id: String = UUID.randomUUID().toString(),
        val info: EmbeddedObjectInfo,
        val frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle =
            com.tosin.docprocessor.domain.document.model.style.FrameStyle()
    ) : DocumentElement()

    data class PageBreak(
        override val id: String = UUID.randomUUID().toString(),
        val kind: DocumentBreakType = DocumentBreakType.PAGE
    ) : DocumentElement()

    /** Authored horizontal rule / divider (WF-O4). */
    data class HorizontalRule(
        override val id: String = UUID.randomUUID().toString(),
        val style: com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle =
            com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle()
    ) : DocumentElement()

    // --- Editable object elements (WF-I15–I24) ---------------------------------------------

    /** A vector shape with optional text (WF-I15/I16). */
    data class Shape(
        override val id: String = UUID.randomUUID().toString(),
        val shapeType: ShapeType,
        val frameStyle: FrameStyle = FrameStyle(),
        val text: String? = null,
        val points: List<Pair<Float, Float>> = emptyList()
    ) : DocumentElement()

    /** A text box with editable rich spans (WF-I17). */
    data class TextBox(
        override val id: String = UUID.randomUUID().toString(),
        val spans: List<TextSpan>,
        val frameStyle: FrameStyle = FrameStyle(),
        val style: ParagraphStyle = ParagraphStyle()
    ) : DocumentElement()

    /** Stylised WordArt text (WF-I18). */
    data class WordArt(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        val frameStyle: FrameStyle = FrameStyle(),
        val textStyle: TextStyle = TextStyle()
    ) : DocumentElement()

    /** Chart data and title (WF-I19). */
    data class Chart(
        override val id: String = UUID.randomUUID().toString(),
        val chartType: ChartType,
        val title: String? = null,
        val categories: List<String> = emptyList(),
        val series: List<ChartSeries> = emptyList(),
        val frameStyle: FrameStyle = FrameStyle()
    ) : DocumentElement()

    /** Diagram nodes and connectors preserved from SmartArt (WF-I20). */
    data class SmartArt(
        override val id: String = UUID.randomUUID().toString(),
        val layout: String? = null,
        val nodes: List<DiagramNode> = emptyList(),
        val connectors: List<DiagramConnector> = emptyList(),
        val frameStyle: FrameStyle = FrameStyle()
    ) : DocumentElement()

    /** Icon / stock media substitution (WF-I21). */
    data class Icon(
        override val id: String = UUID.randomUUID().toString(),
        val iconName: String,
        val sourceUri: String? = null,
        val frameStyle: FrameStyle = FrameStyle()
    ) : DocumentElement()

    /** Equation payload: linear/LaTeX/OMML representations (WF-I23, P1-P7). */
    data class Equation(
        override val id: String = UUID.randomUUID().toString(),
        val latex: String? = null,
        val linear: String? = null,
        val omml: String? = null,
        val sourceUri: String? = null,
        val frameStyle: FrameStyle = FrameStyle(),
        /** Caption text and anchor name preserved from the rich model (WF-L11/L12). */
        val caption: String? = null,
        val anchorName: String? = null,
        /** WF-P6: participates in automatic equation numbering. */
        val numbered: Boolean = false,
        /** Cached display number (e.g. "(1)") assigned by numbering policy. */
        val number: String? = null
    ) : DocumentElement()

    /** Audio/video placeholder with playback controls (WF-I24). */
    data class Media(
        override val id: String = UUID.randomUUID().toString(),
        val sourceUri: String,
        val mimeType: String? = null,
        val caption: String? = null,
        val frameStyle: FrameStyle = FrameStyle()
    ) : DocumentElement()
}
