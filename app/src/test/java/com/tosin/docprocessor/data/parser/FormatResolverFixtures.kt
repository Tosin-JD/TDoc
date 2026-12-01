package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.domain.model.MimeTypes
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Shared magic bytes and ZIP builders for DocumentFormatResolver suites. */
internal val resolverDocxMime = MimeTypes.DOCX
internal val resolverOdtMime = MimeTypes.ODT
internal val resolverZipMagic = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)
internal val resolverTextBytes = "hello".toByteArray()
internal val resolverCfbMagic = byteArrayOf(
    0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
    0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
)
internal val resolverPdfMagic = "%PDF-1.7\n".toByteArray()
internal val resolverHtmlBytes = "<!DOCTYPE html><html><body><p>x</p></body></html>"
    .toByteArray()

internal fun resolverZipBytes(vararg names: String): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        names.forEach { name ->
            zip.putNextEntry(ZipEntry(name))
            zip.write("x".toByteArray())
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

internal fun resolverZipPairs(vararg pairs: Pair<String, ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        pairs.forEach { (name, bytes) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

internal fun resolverEntriesOf(bytes: ByteArray): Set<String> =
    DocumentFormatResolver.sniffZipEntries(bytes)

internal fun resolverZipWithStoredMimetype(mime: String): ByteArray {
    val payload = mime.toByteArray()
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        val entry = ZipEntry("mimetype")
        entry.method = ZipEntry.STORED
        entry.size = payload.size.toLong()
        entry.compressedSize = payload.size.toLong()
        entry.crc = java.util.zip.CRC32().apply { update(payload) }.value
        zip.putNextEntry(entry)
        zip.write(payload)
        zip.closeEntry()
        zip.putNextEntry(ZipEntry("content.xml"))
        zip.write("x".toByteArray())
        zip.closeEntry()
    }
    return out.toByteArray()
}
