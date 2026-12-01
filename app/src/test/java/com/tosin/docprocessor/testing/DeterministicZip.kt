package com.tosin.docprocessor.testing

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Test-only ZIP helpers with a fixed DOS timestamp so generated corpus packages
 * have stable SHA-256 hashes. Production writers are free to stamp entries with
 * wall-clock time; only the generated *fixtures* need byte determinism.
 */
object DeterministicZip {
    private val FIXED_TIME = LocalDateTime.of(1980, 1, 1, 0, 0, 0)

    /**
     * @param storedNames entries that must use STORED (ODF requires `mimetype`
     *   to be first and uncompressed); all others use DEFLATED.
     */
    fun write(entries: Map<String, ByteArray>, storedNames: Set<String> = emptySet()): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                val entry = ZipEntry(name)
                entry.timeLocal = FIXED_TIME
                if (name in storedNames) {
                    val crc = CRC32()
                    crc.update(bytes)
                    entry.method = ZipEntry.STORED
                    entry.size = bytes.size.toLong()
                    entry.compressedSize = bytes.size.toLong()
                    entry.crc = crc.value
                }
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    fun read(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }
}
