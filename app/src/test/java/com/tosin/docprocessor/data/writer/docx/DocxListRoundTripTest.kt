package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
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

/** WF-F1–F15 fidelity through the DOCX writer/parser round trip. */
class DocxListRoundTripTest {

    @Test
    fun `numbering metadata survives a DOCX round trip`() = runBlocking {
        val document = ParsedDocument(
            blocks = listOf(
                legalList(),
                BlockNode.Paragraph(listOf(InlineNode.Text("between lists"))),
                numberedList(),
                checkboxList()
            )
        )
        val output = ByteArrayOutputStream()
        DocxDocumentWriter().write(document, output)
        val entries = unzip(output.toByteArray())

        val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val numbering = parseXml(entries.getValue("word/numbering.xml"))
        assertTrue(numbering.getElementsByTagNameNS(w, "isLgl").length > 0)
        assertTrue(numbering.getElementsByTagNameNS(w, "startOverride").length > 0)
        assertTrue(numbering.getElementsByTagNameNS(w, "rFonts").length > 0)
        assertTrue(numbering.getElementsByTagNameNS(w, "sz").length > 0)
        val formats = numbering.getElementsByTagNameNS(w, "numFmt")
        assertTrue((0 until formats.length).any {
            (formats.item(it) as org.w3c.dom.Element).getAttributeNS(w, "val") == "lowerRoman"
        })
        val levels = numbering.getElementsByTagNameNS(w, "lvl")
        assertTrue(levels.length >= 3)
        assertTrue((0 until levels.length).any {
            (levels.item(it) as org.w3c.dom.Element).getAttributeNS(w, "ilvl") == "1"
        })

        val parsed = DocxDocumentParser(entries).parseEntries(entries)
        val markers = parsed.document.blocks.flatMap(::markersOf)

        val legalParent = markers.first { it.isLegal && it.level == 0 }
        assertEquals("legal-list", legalParent.numId)
        assertEquals(3, legalParent.startOverride)
        assertTrue(legalParent.restart)
        assertEquals("decimal", legalParent.format)
        val legalChild = markers.first { it.isLegal && it.level == 1 }
        assertEquals("%1.%2.", legalChild.levelText)

        val numbered = markers.first { it.format == "lowerRoman" }
        assertEquals("num-list", numbered.numId)
        assertEquals("legal-list", numbered.continueFromListId)

        val checkbox = markers.first { it.isCheckbox }
        assertEquals("check-list", checkbox.numId)
        assertTrue(checkbox.isChecked)
        assertEquals("☑", checkbox.levelText)

        assertNotNull(parsed.document.blocks.filterIsInstance<BlockNode.ListBlock>().firstOrNull())
    }

    private fun legalList() = BlockNode.ListBlock(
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
                    isLegal = true, suffix = ".", bulletFont = "Arial", bulletSizePoints = 12f
                )
            )
        )
    )

    private fun numberedList() = BlockNode.ListBlock(
        kind = ListKind.ORDERED,
        style = ListStyle(kind = ListKind.ORDERED),
        items = listOf(
            BlockNode.ListItem(
                blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("roman")))),
                marker = ListMarker(
                    text = "IV.", level = 0, ordered = true, numId = "num-list",
                    format = "lowerRoman", levelText = "%1.", startOverride = 4,
                    continueFromListId = "legal-list", templateId = "builtin:numbers", suffix = "."
                )
            )
        )
    )

    private fun checkboxList() = BlockNode.ListBlock(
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
