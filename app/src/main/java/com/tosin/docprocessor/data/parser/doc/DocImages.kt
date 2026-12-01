package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocBinary.u16
import com.tosin.docprocessor.data.parser.doc.DocBinary.u32
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

/**
 * Extracts embedded images. A CHPX `sprmCPicLocation` points into the `Data`
 * stream at a PICF structure: `lcb` (u32), `cbHeader` (u16), header bytes,
 * then OfficeArt records containing blips (PNG/JPEG/EMF/WMF).
 */
object DocImages {

    data class Blip(
        val mediaType: String,
        val extension: String,
        val bytes: ByteArray
    )

    /** First supported blip found in an OfficeArt record run. */
    fun firstBlip(data: ByteArray, maxBytes: Int = 32 * 1024 * 1024): Blip? {
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to data.size)
        var visited = 0
        while (stack.isNotEmpty()) {
            val (cursor, end) = stack.removeLast()
            if (cursor >= end) continue
            val (verInst, recType, bodyStart, bodyLen) = recordAt(data, cursor, end) ?: continue
            stack.addLast(bodyStart + bodyLen to end)
            if (++visited > 10_000 || stack.size > 16) return null
            decodeBlip(verInst, recType, data, bodyStart, bodyLen, maxBytes)?.let { return it }
            if (recType == 0xF007) {
                // FBSE: embedded blip record inside the entry body.
                val nameLen = data.getOrNull(bodyStart + 33)?.toInt()?.and(0xFF) ?: 0
                val inner = bodyStart + 36 + nameLen
                if (inner < bodyStart + bodyLen) stack.addLast(inner to bodyStart + bodyLen)
                continue
            }
            if (recType == 0xF000) stack.addLast(bodyStart to bodyStart + bodyLen)
        }
        return null
    }

    /** (verAndInstance, recType, bodyStart, bodyLen) of the record at [off]. */
    private fun recordAt(data: ByteArray, off: Int, end: Int): Quad? {
        if (off + 8 > end) return null
        val verInst = u16(data, off) ?: return null
        val recType = u16(data, off + 2) ?: return null
        val len = (u32(data, off + 4) ?: 0).toInt()
        if (len < 0 || off + 8 + len > end) return null
        return Quad(verInst, recType, off + 8, len)
    }

    private data class Quad(val a: Int, val b: Int, val c: Int, val d: Int)

    private fun decodeBlip(
        verInst: Int, recType: Int, data: ByteArray,
        bodyStart: Int, bodyLen: Int, maxBytes: Int
    ): Blip? {
        val instance = verInst ushr 4
        val bodyEnd = bodyStart + bodyLen
        return when (recType) {
            0xF01D, 0xF01E -> { // JPEG / PNG bitmap blips
                val doubled = instance == 0x46B || instance == 0x6E3 || instance == 0x6E1
                val start = bodyStart + (if (doubled) 32 else 16) + 1
                if (start >= bodyEnd) return null
                val bytes = data.copyOfRange(start, bodyEnd)
                if (bytes.size > maxBytes) return null
                if (recType == 0xF01D) Blip("image/jpeg", "jpg", bytes)
                else Blip("image/png", "png", bytes)
            }
            0xF01A, 0xF01B -> { // EMF / WMF metafile blips
                val doubled = instance == 0x3D5 || instance == 0x217
                val header = if (doubled) 32 else 16
                val hEnd = bodyStart + header
                if (hEnd + 34 > bodyEnd) return null
                val cbSize = (u32(data, hEnd) ?: 0).toInt()
                val compression = data[hEnd + 32].toInt() and 0xFF
                val payload = bodyStart + header + 34
                if (payload > bodyEnd) return null
                val raw = data.copyOfRange(payload, bodyEnd)
                val bytes = if (compression == 0x00) inflate(raw, minOf(cbSize, maxBytes)) else raw
                if (bytes == null || bytes.size > maxBytes) return null
                if (recType == 0xF01A) Blip("image/emf", "emf", bytes)
                else Blip("image/wmf", "wmf", bytes)
            }
            else -> null
        }
    }

    private fun inflate(data: ByteArray, limit: Int): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(data)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (!inflater.finished() && out.size() < limit) {
                val n = inflater.inflate(buf)
                if (n <= 0) break
                out.write(buf, 0, minOf(n, limit - out.size()))
            }
            inflater.end()
            out.toByteArray()
        } catch (e: Exception) {
            inflater.end()
            null
        }
    }

    /**
     * Resolves a PICF at [offset] in the Data stream to a [Blip], or null.
     * PICF: lcb u32, cbHeader u16, cbHeader bytes of header, then art.
     */
    fun picfAt(dataStream: ByteArray, offset: Int): Blip? {
        val lcb = u32(dataStream, offset)?.toInt() ?: return null
        val cbHeader = u16(dataStream, offset + 4)?.toInt() ?: return null
        if (lcb <= 0 || offset + lcb > dataStream.size) return null
        // PICF = lcb(4) + cbHeader(2) + header[cbHeader] + OfficeArt records.
        val artStart = offset + 6 + minOf(cbHeader, lcb - 6)
        if (artStart >= offset + lcb) return null
        return firstBlip(dataStream.copyOfRange(artStart, offset + lcb))
    }
}
