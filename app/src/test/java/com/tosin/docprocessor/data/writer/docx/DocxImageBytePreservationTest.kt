package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.core.rendering.ImageDecodePolicy
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.Resource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Decode downscaling affects only Bitmaps; exported DOCX media stays byte-identical. */
class DocxImageBytePreservationTest {

    @Test
    fun smallImageBytesAreCopiedVerbatim() = runBlocking {
        val raw = pattern(11, 64)
        val entries = unzip(write(document(listOf("img-1" to raw))))

        assertArrayEquals(raw, entries.getValue("word/media/image1.png"))
    }

    @Test
    fun multipleImagesKeepRawHashesIncludingLargeImage() = runBlocking {
        val large = pattern(31, ImageDecodePolicy.FULL_RESOLUTION_MAX_PIXELS + 1)
        val images = listOf("img-a" to pattern(7, 32), "img-b" to pattern(19, 48), "img-large" to large)
        assertTrue(large.size > ImageDecodePolicy.FULL_RESOLUTION_MAX_PIXELS)

        val saved = unzip(write(document(images)))
        val savedHashes = saved.filterKeys { it.startsWith("word/media/") }
            .values.map(::sha256).toSet()

        assertEquals(images.map { sha256(it.second) }.toSet(), savedHashes)
    }

    @Test
    fun twoHopSaveKeepsMediaHashes() = runBlocking {
        val originals = listOf("img-1" to pattern(3, 128), "img-2" to pattern(5, 256))
        val firstEntries = unzip(write(document(originals)))

        val parsed = DocxDocumentParser(firstEntries).parseEntries(firstEntries).document
        val reexported = LegacyDocumentExportAdapter().adapt(LegacyElementAdapter().adapt(parsed), parsed)
        val secondEntries = unzip(write(reexported))

        val savedHashes = secondEntries.filterKeys { it.startsWith("word/media/") }
            .values.map(::sha256).toSet()
        assertEquals(originals.map { sha256(it.second) }.toSet(), savedHashes)
    }

    private fun document(images: List<Pair<String, ByteArray>>): ParsedDocument = ParsedDocument(
        blocks = images.map { (id, _) -> BlockNode.Figure(resourceId = id) },
        resources = images.associate { (id, bytes) ->
            id to Resource(
                id = id,
                logicalUri = "word/media/$id.png",
                mimeType = "image/png",
                contentHash = sha256(bytes),
                bytes = bytes
            )
        }
    )

    private suspend fun write(document: ParsedDocument): ByteArray {
        val output = ByteArrayOutputStream()
        DocxDocumentWriter().write(document, output)
        return output.toByteArray()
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

    private fun pattern(seed: Int, size: Int): ByteArray =
        ByteArray(size) { ((it + seed) % 251).toByte() }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
