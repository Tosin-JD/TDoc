package com.tosin.docprocessor.domain.document.model

import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle

enum class IndexKind {
    TABLE_OF_CONTENTS, ALPHABETICAL, ILLUSTRATION, TABLE_INDEX, OBJECT, USER, BIBLIOGRAPHY,
    TABLE_OF_FIGURES, TABLE_OF_TABLES, TABLE_OF_EQUATIONS
}

data class ListMarker(
    val text: String?,
    val level: Int,
    val ordered: Boolean,
    /** Numbering identity (DOCX `w:numId`, ODF list style name); null when unknown. */
    val numId: String? = null,
    /** Raw numbering format token (`decimal`, `lowerLetter`, `bullet`, …). */
    val format: String? = null,
    /** Level template with `%n` placeholders. */
    val levelText: String? = null,
    /** Authored first value of this list level. */
    val startOverride: Int? = null,
    val bulletFont: String? = null,
    val bulletSizePoints: Float? = null,
    val templateId: String? = null,
    val isLegal: Boolean = false,
    val isCheckbox: Boolean = false,
    val isChecked: Boolean = false,
    val restart: Boolean = false,
    val continueFromListId: String? = null,
    val suffix: String = ".",
    /** `w:lvl/w:pPr/w:ind` resolved indent in points (WF-S1). */
    val indentPoints: Double? = null,
    val indentHangingPoints: Double? = null,
    /** `w:lvl/w:rPr` marker styling (WF-S2). */
    val markerColor: String? = null,
    val markerBold: Boolean? = null,
    val markerItalic: Boolean? = null
)

/** Block-level content. Order is significant and preserved. */
sealed interface BlockNode {
    val anchor: SourceAnchor?

    data class Paragraph(
        val inlines: List<InlineNode>,
        val style: ParagraphStyle = ParagraphStyle(),
        val listMarker: ListMarker? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class Heading(
        val inlines: List<InlineNode>,
        val level: Int,
        val style: ParagraphStyle = ParagraphStyle(),
        /** Bookmark/outline anchor name used by TOC entries and cross-references (WF-L8/L12). */
        val anchorName: String? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class ListBlock(
        val kind: ListKind,
        val style: ListStyle = ListStyle(),
        val items: List<ListItem>,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class ListItem(
        val blocks: List<BlockNode>,
        val marker: ListMarker? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class Table(
        val style: TableStyle = TableStyle(),
        val gridColumns: List<Double?> = emptyList(),
        val rows: List<TableRow>,
        /** Caption attached by [com.tosin.docprocessor.data.parser.common.CaptionAttacher] (WF-L9/L11). */
        val caption: List<InlineNode> = emptyList(),
        /** Bookmark/anchor name for cross-references (WF-L12). */
        val anchorName: String? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class TableRow(
        val cells: List<TableCell>,
        val isHeader: Boolean = false,
        val heightPoints: Double? = null,
        /** `w:trHeight@w:hRule`: `auto` / `atLeast` / `exact` (WF-T4). */
        val heightRule: String? = null,
        /** `w:cantSplit`: row must not break across pages (WF-T6). */
        val cantSplit: Boolean = false,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class TableCell(
        val blocks: List<BlockNode>,
        val style: CellStyle = CellStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class Figure(
        val frameStyle: FrameStyle = FrameStyle(),
        val resourceId: String? = null,
        val caption: List<InlineNode> = emptyList(),
        val altText: String? = null,
        val title: String? = null,
        /** Bookmark/anchor name for cross-references (WF-L12). */
        val anchorName: String? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** A vector shape with optional text (WF-I15/I16). */
    data class Shape(
        val shapeType: ShapeType,
        val frameStyle: FrameStyle = FrameStyle(),
        val text: String? = null,
        val points: List<Pair<Float, Float>> = emptyList(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class TextBox(
        val blocks: List<BlockNode>,
        val frameStyle: FrameStyle = FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** Stylised WordArt text (WF-I18). */
    data class WordArt(
        val text: String,
        val textStyle: TextStyle = TextStyle(),
        val frameStyle: FrameStyle = FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** Chart content and its editable series (WF-I19). */
    data class Chart(
        val chartType: ChartType,
        val title: String? = null,
        val categories: List<String> = emptyList(),
        val series: List<ChartSeries> = emptyList(),
        val frameStyle: FrameStyle = FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** Diagram nodes and connectors preserved from SmartArt (WF-I20). */
    data class SmartArt(
        val layout: String? = null,
        val nodes: List<DiagramNode> = emptyList(),
        val connectors: List<DiagramConnector> = emptyList(),
        val frameStyle: FrameStyle = FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** Icon or stock media substitution (WF-I21). */
    data class Icon(
        val iconName: String,
        val sourceUri: String? = null,
        val frameStyle: FrameStyle = FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** OLE/embedded object payload (WF-I22). */
    data class OleObject(
        val info: OleObjectInfo,
        val frameStyle: FrameStyle = FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** Equation payload: linear/LaTeX/OMML representations (WF-I23, P1-P7). */
    data class Equation(
        val latex: String? = null,
        val linear: String? = null,
        val omml: String? = null,
        val sourceUri: String? = null,
        val frameStyle: FrameStyle = FrameStyle(),
        /** Caption attached by [com.tosin.docprocessor.data.parser.common.CaptionAttacher] (WF-L11). */
        val caption: List<InlineNode> = emptyList(),
        /** Bookmark/anchor name for cross-references (WF-L12). */
        val anchorName: String? = null,
        /** WF-P6: participates in automatic equation numbering. */
        val numbered: Boolean = false,
        /** Cached display number (e.g. "(1)") assigned by numbering policy. */
        val number: String? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** Audio/video placeholder (WF-I24). */
    data class Media(
        val sourceUri: String,
        val mimeType: String? = null,
        val caption: String? = null,
        val frameStyle: FrameStyle = FrameStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class SectionBreak(
        val style: SectionStyle,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class PageBreak(override val anchor: SourceAnchor? = null) : BlockNode

    /** Authored horizontal rule / divider (WF-O4). */
    data class HorizontalRule(
        val style: com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle =
            com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle(),
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class IndexBlock(
        val kind: IndexKind,
        val title: String? = null,
        /** Structured entries for TOC/TOF/index blocks (WF-L6–L10). */
        val entries: List<TocEntry> = emptyList(),
        /** Legacy plain-text entries (kept for formats that only store strings). */
        val textEntries: List<String> = emptyList(),
        /** Field code emitted on export so consumers can regenerate the index (e.g. `TOC \o "1-3"`). */
        val fieldInstruction: String? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /**
     * Visual separator between body text and the notes area (WF-L15).
     * Rendered as a horizontal rule; exported as `w:separator`/`text:note-sep`.
     */
    data class NoteSeparator(
        val kind: NoteKind,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    /** "Continued" header shown when a note resumes on a later page (WF-L15). */
    data class NoteContinuationHeader(
        val noteId: String,
        val pageNumber: Int? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class NoteBody(
        val kind: NoteKind,
        val noteId: String,
        val blocks: List<BlockNode>,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class RevisionBlock(
        val kind: RevisionKind,
        val author: String? = null,
        val date: String? = null,
        val blocks: List<BlockNode>,
        val details: RevisionDetails? = null,
        override val anchor: SourceAnchor? = null
    ) : BlockNode

    data class Opaque(val node: OpaqueNode) : BlockNode {
        override val anchor: SourceAnchor? get() = node.anchor
    }
}

/** Preferred human-readable equation text for display/fallback. */
fun BlockNode.Equation.displayText(): String =
    linear?.trim()?.takeIf { it.isNotEmpty() }
        ?: latex?.trim()?.takeIf { it.isNotEmpty() }
        ?: omml?.replace(Regex("<[^>]+>"), "")?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }
        ?: "Equation"
