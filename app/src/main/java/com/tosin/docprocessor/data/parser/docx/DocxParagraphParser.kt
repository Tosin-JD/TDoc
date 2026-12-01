package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.internal.models.BookmarkBoundary
import com.tosin.docprocessor.data.parser.internal.models.BookmarkInfo
import com.tosin.docprocessor.data.parser.internal.models.FieldInfo
import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.w3c.dom.Element
import java.io.File

/**
 * Maps legacy DOCX paragraphs: runs, hyperlinks, bookmarks, simple fields,
 * page/image breaks, headings and list numbering.
 *
 * Unlike the rich parsers this legacy path materialises embedded images as
 * temporary files in the supplied [cacheDir] so the legacy element model can
 * point at a real path.
 */
internal class DocxParagraphParser(
    private val cacheDir: File,
    private val numberingParser: DocxNumberingParser
) {
    private val styleParser = DocxStyleParser()
    private val metadataParser = DocxMetadataParser()

    /** Expands one `w:p` into paragraphs, headings, bookmarks, fields and images. */
    fun parseParagraph(
        paragraph: Element,
        styles: Map<String, ParagraphStyle>,
        relationships: Map<String, String>,
        relationshipDetails: Map<String, DocxPackage.Relationship>,
        docxPackage: DocxPackage
    ): List<DocumentElement> {
        val paragraphStyle = resolveParagraphStyle(paragraph, styles)
        val elements = mutableListOf<DocumentElement>()
        val spans = mutableListOf<TextSpan>()

        fun flushParagraph() {
            if (spans.isEmpty()) return
            val paragraphText = spans.joinToString("") { it.text }
            val snapshot = spans.toList()
            spans.clear()

            val numPr = paragraph.firstChild("pPr")?.firstChild("numPr")
            val listInfo = numberingParser.getListInfo(
                numPr?.firstChild("numId")?.attribute("val"),
                numPr?.firstChild("ilvl")?.attribute("val")
            )

            if (paragraphStyle.headingLevel != null && paragraphText.isNotBlank()) {
                val headingSpans = TextSpan.trimEdgeWhitespace(snapshot)
                elements += DocumentElement.SectionHeader(
                    text = headingSpans.joinToString("") { it.text },
                    level = paragraphStyle.headingLevel,
                    style = paragraphStyle,
                    spans = headingSpans
                )
            } else {
                elements += DocumentElement.Paragraph(
                    spans = snapshot,
                    style = paragraphStyle,
                    listInfo = listInfo
                )
            }
        }

        paragraph.children().forEach { child ->
            when {
                child.matches("r") -> {
                    val runContent = parseRun(child)
                    if (runContent.pageBreak) {
                        flushParagraph()
                        elements += DocumentElement.PageBreak()
                    }
                    runContent.image?.let {
                        flushParagraph()
                        parseImage(it, relationships, docxPackage)?.let(elements::add)
                    }
                    spans += runContent.spans
                }

                child.matches("hyperlink") -> {
                    val link = metadataParser.resolveHyperlink(child, relationshipDetails)
                    child.children("r").forEach { run ->
                        val runContent = parseRun(run, link)
                        if (runContent.pageBreak) {
                            flushParagraph()
                            elements += DocumentElement.PageBreak()
                        }
                        runContent.image?.let {
                            flushParagraph()
                            parseImage(it, relationships, docxPackage)?.let(elements::add)
                        }
                        spans += runContent.spans
                    }
                }

                child.matches("bookmarkStart") -> {
                    child.attribute("name")?.takeIf { it.isNotBlank() }?.let { name ->
                        elements += DocumentElement.Bookmark(
                            info = BookmarkInfo(
                                id = child.attribute("id").orEmpty(),
                                name = name,
                                boundary = BookmarkBoundary.START,
                                source = "word/document.xml"
                            )
                        )
                    }
                }

                child.matches("bookmarkEnd") -> {
                    elements += DocumentElement.Bookmark(
                        info = BookmarkInfo(
                            id = child.attribute("id").orEmpty(),
                            name = child.attribute("name").orEmpty(),
                            boundary = BookmarkBoundary.END,
                            source = "word/document.xml"
                        )
                    )
                }

                child.matches("fldSimple") -> {
                    val instruction = child.attribute("instr").orEmpty()
                    elements += DocumentElement.Field(
                        info = FieldInfo(
                            type = instruction.substringBefore(' ').ifBlank { "simple" },
                            instruction = instruction,
                            value = child.descendants("t").joinToString("") { it.textContent.orEmpty() },
                            isSimpleField = true,
                            source = "word/document.xml"
                        )
                    )
                }
            }
        }

        flushParagraph()
        // Empty paragraphs are layout-significant in Word documents. Do not
        // turn a blank line into missing content simply because it has no run.
        if (elements.isEmpty() && spans.isEmpty()) {
            elements += DocumentElement.Paragraph(spans = emptyList(), style = paragraphStyle)
        }
        return elements
    }

    private fun resolveParagraphStyle(
        paragraph: Element,
        styles: Map<String, ParagraphStyle>
    ): ParagraphStyle = styleParser.resolveParagraphStyle(paragraph, styles)

    /** Collects text spans, formatting and break/image markers from one `w:r`. */
    fun parseRun(run: Element, hyperlink: HyperlinkInfo? = null): RunContent {
        val runProperties = run.firstChild("rPr")
        val spans = mutableListOf<TextSpan>()
        val builder = StringBuilder()
        var pageBreak = false

        run.children().forEach { child ->
            when {
                child.matches("t") -> builder.append(child.textContent.orEmpty())
                child.matches("tab") -> builder.append('\t')
                child.matches("br") -> {
                    val breakType = child.attribute("type")
                    if (breakType == "page") {
                        pageBreak = true
                    } else {
                        builder.append('\n')
                    }
                }
            }
        }

        val drawing = run.descendants("drawing").firstOrNull()
        val text = builder.toString()
        if (text.isNotEmpty()) {
            spans += TextSpan(
                text = text,
                isBold = runProperties?.firstChild("b") != null,
                isItalic = runProperties?.firstChild("i") != null,
                isUnderline = runProperties?.firstChild("u") != null,
                isStrikethrough = runProperties?.firstChild("strike") != null || runProperties?.firstChild("dstrike") != null,
                isSuperscript = runProperties?.descendants("vertAlign")?.firstOrNull()
                    ?.attribute("val") == "superscript",
                isSubscript = runProperties?.descendants("vertAlign")?.firstOrNull()?.attribute("val") == "subscript",
                fontFamily = runProperties?.descendants("rFonts")?.firstOrNull()?.attribute("ascii"),
                fontSize = runProperties?.descendants("sz")?.firstOrNull()?.attribute("val")?.toIntOrNull()?.div(2)
                    ?.toFloat(),
                color = runProperties?.descendants("color")?.firstOrNull()?.attribute("val")
                    ?.takeUnless { it.equals("auto", true) },
                highlightColor = runProperties?.firstChild("highlight")?.attribute("val"),
                language = runProperties?.firstChild("lang")?.attribute("val"),
                characterSpacing = runProperties?.firstChild("spacing")?.attribute("val")?.toIntOrNull(),
                hyperlink = hyperlink
            )
        }

        return RunContent(
            spans = spans,
            image = drawing,
            pageBreak = pageBreak
        )
    }

    /**
     * Materialises a drawing's image bytes into [cacheDir]. The legacy parser
     * writes images here, unlike the rich parsers which keep them in-memory.
     */
    fun parseImage(
        drawing: Element,
        relationships: Map<String, String>,
        docxPackage: DocxPackage
    ): DocumentElement.Image? {
        val blip = drawing.descendants("blip").firstOrNull() ?: return null
        val relId = blip.attribute("embed") ?: return null
        val target = relationships[relId] ?: return null
        val bytes = docxPackage.bytes(target) ?: return null
        val fileName = target.substringAfterLast('/')
        val safeName = fileName.ifBlank { "image.bin" }
        val suffix = safeName.substringAfterLast('.', "bin").let { ".${it.take(16)}" }
        val cachedFile = File.createTempFile("docx_", suffix, cacheDir)
        cachedFile.writeBytes(bytes)
        val docPr = drawing.descendants("docPr").firstOrNull()
        return DocumentElement.Image(
            sourceUri = cachedFile.absolutePath,
            altText = docPr?.attribute("descr") ?: docPr?.attribute("title"),
            caption = null
        )
    }
}

/** Text, drawing and page-break contributions of a single DOCX run. */
internal data class RunContent(
    val spans: List<TextSpan>,
    val image: Element? = null,
    val pageBreak: Boolean = false
)
