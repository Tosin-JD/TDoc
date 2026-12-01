package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** WF-F1–F15 fidelity through the ODT writer/parser round trip. */
class OdtListRoundTripTest {

    @Test
    fun `multilevel and checkbox metadata survives an ODT round trip`() = runBlocking {
        val document = ParsedDocument(
            blocks = listOf(
                BlockNode.ListBlock(
                    kind = ListKind.ORDERED,
                    style = ListStyle(kind = ListKind.ORDERED),
                    items = listOf(
                        BlockNode.ListItem(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("chapter")))),
                            marker = ListMarker(
                                text = "3.", level = 0, ordered = true, numId = "legal-list",
                                format = "decimal", levelText = "%1.", startOverride = 3,
                                templateId = "builtin:legal", isLegal = true, restart = true,
                                suffix = ".", bulletFont = "Arial", bulletSizePoints = 12f
                            )
                        ),
                        BlockNode.ListItem(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("section")))),
                            marker = ListMarker(
                                text = "3.1.", level = 1, ordered = true, numId = "legal-list",
                                format = "decimal", levelText = "%1.%2.", templateId = "builtin:legal",
                                isLegal = true, bulletFont = "Arial", bulletSizePoints = 12f
                            )
                        )
                    )
                ),
                BlockNode.ListBlock(
                    kind = ListKind.UNORDERED,
                    style = ListStyle(kind = ListKind.UNORDERED),
                    items = listOf(
                        BlockNode.ListItem(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("done")))),
                            marker = ListMarker(
                                text = "☑", level = 0, ordered = false, numId = "check-list",
                                format = "bullet", levelText = "☑", templateId = "builtin:checkboxes",
                                isCheckbox = true, isChecked = true, bulletFont = "Segoe UI Symbol",
                                bulletSizePoints = 14f
                            )
                        )
                    )
                )
            )
        )
        val output = ByteArrayOutputStream()
        OdtDocumentWriter().write(document, output)
        val entries = unzip(output.toByteArray())
        val contentXml = entries.getValue("content.xml").toString(Charsets.UTF_8)

        val content = parseXml(entries.getValue("content.xml"))
        assertTrue(
            content.getElementsByTagNameNS(OdtPackageConstants.TEXT_NS, "list-style").length >= 2
        )
        assertTrue(
            content.getElementsByTagNameNS(OdtPackageConstants.TEXT_NS, "list-level-style-number")
                .length >= 2
        )
        assertTrue(
            content.getElementsByTagNameNS(OdtPackageConstants.TEXT_NS, "list-level-style-bullet")
                .length >= 1
        )
        assertTrue(contentXml.contains("text:start-value=\"3\""))
        assertTrue(contentXml.contains("text:restart=\"true\""))
        assertTrue(contentXml.contains("☑"))
        assertTrue(
            content.getElementsByTagNameNS(OdtPackageConstants.TEXT_NS, "list").length >= 2
        )

        val parsed = OdtDocumentParser(entries).parseEntries(entries)
        val markers = parsed.document.blocks.flatMap(::markersOf)
        val legalParent = markers.first { it.isLegal && it.level == 0 }
        assertEquals(3, legalParent.startOverride)
        assertTrue(legalParent.restart)
        val legal = markers.first { it.isLegal && it.level == 1 }
        assertEquals(1, legal.level)
        assertEquals("%1.%2.", legal.levelText)
        assertTrue(legal.restart || markers.any { it.restart && it.numId == legal.numId })
        val checkbox = markers.first { it.isCheckbox }
        assertTrue(checkbox.isChecked)
        assertEquals("☑", checkbox.levelText)
        assertNotNull(parsed.document.blocks.filterIsInstance<BlockNode.ListBlock>().firstOrNull())
    }

    private fun markersOf(node: BlockNode): List<ListMarker> = when (node) {
        is BlockNode.ListBlock -> node.items.flatMap { item ->
            listOfNotNull(item.marker) + item.blocks.flatMap(::markersOf)
        }
        is BlockNode.Paragraph -> listOfNotNull(node.listMarker)
        else -> emptyList()
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }

    private fun parseXml(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
}
