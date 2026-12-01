package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.OpaquePackagePart
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * WF-A29: unrecognized ODT parts must survive parse → write → parse → write.
 */
class OdtOpaquePartRoundTripTest {

    private val customBytes = byteArrayOf(0x01, 0x02, 0x03, 0x7F.toByte())

    private fun documentWithOpaqueParts() = ParsedDocument(
        blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Body")))),
        opaqueParts = listOf(
            OpaquePackagePart(
                path = "custom/data.bin",
                mimeType = "application/x-custom",
                bytes = customBytes
            ),
            OpaquePackagePart(
                path = "Thumbnails/thumbnail.png",
                mimeType = "image/png",
                bytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
            )
        )
    )

    private suspend fun write(document: ParsedDocument): ByteArray =
        ByteArrayOutputStream().also { OdtDocumentWriter().write(document, it) }.toByteArray()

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

    @Test
    fun `roundTrip preserves unrecognized part`() = runBlocking {
        val first = write(documentWithOpaqueParts())
        val entries = unzip(first)
        assertTrue(entries.containsKey("custom/data.bin"))
        assertTrue(customBytes.contentEquals(entries.getValue("custom/data.bin")))

        val reparsed = OdtDocumentParser(entries).parseEntries(entries)
        val preserved = reparsed.document.opaqueParts.map { it.path }
        assertTrue("custom/data.bin" in preserved)

        val second = write(reparsed.document)
        assertTrue(unzip(second).containsKey("custom/data.bin"))
    }

    @Test
    fun `roundTrip preserves thumbnail part`() = runBlocking {
        val first = write(documentWithOpaqueParts())
        val entries = unzip(first)
        assertTrue(entries.containsKey("Thumbnails/thumbnail.png"))

        val reparsed = OdtDocumentParser(entries).parseEntries(entries)
        val preserved = reparsed.document.opaqueParts.map { it.path }
        assertTrue("Thumbnails/thumbnail.png" in preserved)

        val second = write(reparsed.document)
        assertTrue(unzip(second).containsKey("Thumbnails/thumbnail.png"))
    }

    @Test
    fun `build adds manifest entries for opaque parts`() = runBlocking {
        val bytes = write(documentWithOpaqueParts())
        val manifest = unzip(bytes).getValue("META-INF/manifest.xml").toString(Charsets.UTF_8)
        assertTrue(manifest.contains("custom/data.bin"))
        assertTrue(manifest.contains("application/x-custom"))
        assertTrue(manifest.contains("Thumbnails/thumbnail.png"))
    }

    @Test
    fun `roundTrip excludes active content`() = runBlocking {
        val document = documentWithOpaqueParts().copy(
            opaqueParts = documentWithOpaqueParts().opaqueParts + OpaquePackagePart(
                path = "Scripts/evil.xba",
                mimeType = "application/vnd.sun.star.script",
                bytes = byteArrayOf(1)
            )
        )
        val entries = unzip(write(document))
        assertFalse(entries.keys.any { it == "Scripts/evil.xba" })
    }

    @Test
    fun `build handles path conflicts deterministically`() = runBlocking {
        val document = ParsedDocument(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Body")))),
            opaqueParts = listOf(
                OpaquePackagePart(
                    path = "content.xml",
                    mimeType = "text/xml",
                    bytes = "<conflict/>".toByteArray()
                )
            )
        )
        val entries = unzip(write(document))
        assertEquals(1, entries.keys.count { it == "content.xml" })
        assertTrue(entries.getValue("content.xml").toString(Charsets.UTF_8).contains("office:document-content"))
    }
}
