package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.data.parser.odt.resolve.OdfListProperties
import com.tosin.docprocessor.data.parser.recovery.GracefulDegradationStrategy
import com.tosin.docprocessor.data.parser.recovery.RecoveryStrategy
import com.tosin.docprocessor.data.parser.util.SecureXml
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListNumberingTemplates
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File

class OdtXmlParser(
    private val cacheDir: File,
    private val zipEntries: Map<String, ByteArray>,
    private val stylesXmlBytes: ByteArray? = null,
    private val recoveryStrategy: RecoveryStrategy = GracefulDegradationStrategy()
) {

    private val officeNs = "urn:oasis:names:tc:opendocument:xmlns:office:1.0"
    private val textNs = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"
    private val styleNs = "urn:oasis:names:tc:opendocument:xmlns:style:1.0"
    private val tableNs = "urn:oasis:names:tc:opendocument:xmlns:table:1.0"
    private val drawNs = "urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"

    private lateinit var styleParser: OdtStyleParser
    private lateinit var paragraphParser: OdtParagraphParser
    private lateinit var tableParser: OdtTableParser
    private lateinit var imageParser: OdtImageParser

    fun parse(contentXmlBytes: ByteArray): List<DocumentElement> {
        val doc = SecureXml.parse(contentXmlBytes)
        val root = doc.documentElement

        styleParser = OdtStyleParser()
        imageParser = OdtImageParser(cacheDir, zipEntries)
        val styleRoots = buildList {
            stylesXmlBytes?.let { add(SecureXml.parse(it).documentElement) }
            add(root)
        }
        val styles = styleParser.parseStyles(styleRoots)
        val listStyles = parseListStyles(styleRoots)

        paragraphParser = OdtParagraphParser(styles, imageParser)
        tableParser = OdtTableParser(styles)

        val elements = mutableListOf<DocumentElement>()

        // Find office:body/office:text
        val bodyNodes = root.getElementsByTagNameNS(officeNs, "body")
        if (bodyNodes.length > 0) {
            val body = bodyNodes.item(0) as Element
            val textNodes = body.getElementsByTagNameNS(officeNs, "text")
            if (textNodes.length > 0) {
                traverse(textNodes.item(0), elements, ListContext(), listStyles)
            }
        }

        return elements
    }

    /** All metadata the flat legacy projection needs for one list level. */
    private data class ListContext(
        val depth: Int = 0,
        val styleName: String? = null,
        val listId: String? = null,
        val ordered: Boolean = false,
        val format: String? = null,
        val levelText: String? = null,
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
        /** Index of the next `text:list-item` in this list (per-list counter). */
        val itemIndex: Int = 0
    )

    /** Automatic styles in content.xml win over common styles in styles.xml. */
    private fun parseListStyles(roots: List<Element>): Map<String, ListStyle> {
        val result = linkedMapOf<String, ListStyle>()
        roots.forEach { root ->
            val nodes = root.getElementsByTagNameNS(textNs, "list-style")
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as? Element ?: continue
                val name = element.getAttributeNS(styleNs, "name").takeIf { it.isNotEmpty() } ?: continue
                result[name] = OdfListProperties.parse(element)
            }
        }
        return result
    }

    private fun traverse(
        node: Node,
        output: MutableList<DocumentElement>,
        listContext: ListContext,
        listStyles: Map<String, ListStyle>
    ) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE) {
                val element = child as Element
                try {
                    when {
                        element.namespaceURI == textNs && element.localName == "h" ->
                            output += paragraphParser.parseHeader(element)

                        element.namespaceURI == textNs && element.localName == "p" -> {
                            val listInfo = if (listContext.depth > 0) {
                                ListInfo(
                                    level = listContext.depth - 1,
                                    format = listContext.format
                                        ?: if (listContext.ordered) "decimal" else "bullet",
                                    levelText = listContext.levelText,
                                    startOverride = listContext.startOverride,
                                    bulletFont = listContext.bulletFont,
                                    listId = listContext.listId ?: listContext.styleName,
                                    templateId = listContext.templateId,
                                    isLegal = listContext.isLegal,
                                    isCheckbox = listContext.isCheckbox,
                                    isChecked = listContext.isChecked,
                                    restart = listContext.restart,
                                    continueFromListId = listContext.continueFromListId,
                                    suffix = listContext.suffix,
                                    bulletSizePoints = listContext.bulletSizePoints
                                )
                            } else null
                            output += paragraphParser.parseParagraph(element, listInfo)
                        }

                        element.namespaceURI == tableNs && element.localName == "table" ->
                            output += tableParser.parseTable(element)

                        element.namespaceURI == textNs && element.localName == "list" -> {
                            val styleName = element.getAttributeNS(textNs, "style-name")
                                .takeIf { it.isNotEmpty() } ?: listContext.styleName
                            val listStyle = styleName?.let(listStyles::get)
                            val depth = listContext.depth + 1
                            val levelDef = listStyle?.levels?.get(depth)
                                ?: listStyle?.levels?.values?.firstOrNull()
                            val authoredStart = element.getAttributeNS(textNs, "start").toIntOrNull()
                                ?: element.getAttributeNS(textNs, "start-value").toIntOrNull()
                            val authoredRestart = booleanAttr(element, "restart")
                            val continueNumbering = booleanAttr(element, "continue-numbering")
                            val startOverride = authoredStart ?: levelDef?.start
                            val glyph = levelDef?.bulletChar ?: levelDef?.levelText
                            val checkbox = ListNumberingTemplates.checkboxState(glyph)
                            val isLegal = levelDef?.isLegal == true ||
                                    ListNumberingTemplates.isLegalText(levelDef?.levelText)
                            val ordered = listStyle?.kind == ListKind.ORDERED
                            val format = levelDef?.format
                                ?: if (ordered) "decimal" else "bullet"
                            val newListContext = listContext.copy(
                                depth = depth,
                                styleName = styleName,
                                listId = styleName ?: listContext.listId,
                                ordered = ordered,
                                format = format,
                                levelText = levelDef?.levelText,
                                startOverride = startOverride,
                                bulletFont = levelDef?.bulletFont,
                                bulletSizePoints = levelDef?.bulletSizePoints?.toFloat(),
                                templateId = ListNumberingTemplates.templateId(
                                    format, isLegal, checkbox?.first == true
                                ),
                                isLegal = isLegal,
                                isCheckbox = checkbox?.first == true,
                                isChecked = checkbox?.second == true,
                                restart = authoredRestart || authoredStart != null,
                                continueFromListId = if (continueNumbering) listContext.listId else null,
                                suffix = levelDef?.suffix
                                    ?: ListNumberingTemplates.suffix(levelDef?.levelText, format),
                                itemIndex = 0
                            )
                            traverse(child, output, newListContext, listStyles)
                        }

                        element.namespaceURI == textNs && element.localName == "list-item" -> {
                            // An authored `text:start-value` on the item restarts
                            // counting from that item. A list-level start/restart
                            // applies only to the first item; later items must
                            // keep `restart = false` so editing does not reset
                            // every item to the same number.
                            val itemStart = element.getAttributeNS(textNs, "start-value").toIntOrNull()
                            val itemContext = listContext.copy(
                                startOverride = itemStart ?: listContext.startOverride,
                                restart = (listContext.restart && listContext.itemIndex == 0) ||
                                    itemStart != null,
                                itemIndex = listContext.itemIndex + 1
                            )
                            traverse(child, output, itemContext, listStyles)
                        }

                        element.namespaceURI == drawNs && element.localName == "frame" ->
                            imageParser.parseImage(element)?.let { output += it }

                        else -> traverse(child, output, listContext, listStyles)
                    }
                } catch (e: Exception) {
                    recoveryStrategy.handleFailure("ODT Element: ${element.localName}", e) {
                        // Skip this element
                    }
                }
            }
        }
    }

    private fun booleanAttr(element: Element, local: String): Boolean {
        val raw = element.getAttributeNS(textNs, local)
        return raw.equals("true", ignoreCase = true) || raw == "1"
    }
}
