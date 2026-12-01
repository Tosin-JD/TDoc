package com.tosin.docprocessor.data.parser.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocImagesTest {

    private fun le16(v: Int) = byteArrayOf((v and 0xFF).toByte(), (v ushr 8 and 0xFF).toByte())
    private fun le32(v: Int) = byteArrayOf(
        (v and 0xFF).toByte(), (v ushr 8 and 0xFF).toByte(),
        (v ushr 16 and 0xFF).toByte(), (v ushr 24 and 0xFF).toByte()
    )

    /** OfficeArt record: verInst, recType, len, body. */
    private fun record(verInst: Int, recType: Int, body: ByteArray): ByteArray =
        le16(verInst) + le16(recType) + le32(body.size) + body

    @Test
    fun `png blip extracts payload`() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3)
        // Blip body: 16-byte header (non-doubled instance) + 1 flag byte + payload.
        val body = ByteArray(17) + png
        val art = record(0xF010, 0xF01E, body)
        val blip = DocImages.firstBlip(art)!!
        assertEquals("image/png", blip.mediaType)
        assertEquals("png", blip.extension)
        assertTrue(blip.bytes.contentEquals(png))
    }

    @Test
    fun `jpeg blip extracts payload`() {
        val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 9, 9)
        val body = ByteArray(17) + jpg
        val art = record(0xF010, 0xF01D, body)
        val blip = DocImages.firstBlip(art)!!
        assertEquals("image/jpeg", blip.mediaType)
    }

    @Test
    fun `nested container records are walked`() {
        val png = byteArrayOf(1, 2, 3, 4)
        val inner = record(0xF010, 0xF01E, ByteArray(17) + png)
        // DGG container (0xF000) wrapping the blip record.
        val outer = record(0xF000, 0xF000, inner)
        val blip = DocImages.firstBlip(outer)!!
        assertEquals("image/png", blip.mediaType)
    }

    @Test
    fun `picf resolves blip from data stream`() {
        val png = byteArrayOf(9, 8, 7, 6)
        val art = record(0xF010, 0xF01E, ByteArray(17) + png)
        // PICF: lcb, cbHeader=0, then art.
        val picf = le32(6 + art.size) + le16(0) + art
        val data = ByteArray(64) + picf
        val blip = DocImages.picfAt(data, 64)!!
        assertEquals("image/png", blip.mediaType)
        assertTrue(blip.bytes.contentEquals(png))
    }

    @Test
    fun `non blip data returns null`() {
        assertNull(DocImages.firstBlip(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)))
        assertNull(DocImages.picfAt(ByteArray(32), 0))
    }
}
