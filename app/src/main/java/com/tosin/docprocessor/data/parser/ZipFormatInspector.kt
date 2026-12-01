package com.tosin.docprocessor.data.parser

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * Bounded reads of ZIP package metadata used by [DocumentFormatResolver].
 * Entry payloads are never decompressed except for the tiny `mimetype` entry.
 */
internal object ZipFormatInspector {

    /**
     * Lists entry names in a ZIP package without decompressing entry data.
     * Returns an empty set for non-ZIP or unreadable input.
     */
    fun sniffZipEntries(bytes: ByteArray): Set<String> {
        if (!FormatSignatures.isZipPackage(bytes)) return emptySet()
        return runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                generateSequence { zip.nextEntry }
                    .onEach { zip.closeEntry() }
                    .map { it.name }
                    .toSet()
            }
        }.getOrDefault(emptySet())
    }

    /**
     * Reads the payload of the `mimetype` entry (the ODF media-type declaration).
     * Returns null for non-ZIP input, packages without the entry, or unreadable
     * archives. Only a bounded prefix is read so a hostile entry cannot stall
     * detection.
     */
    fun sniffMimetypeValue(bytes: ByteArray): String? {
        if (!FormatSignatures.isZipPackage(bytes)) return null
        return runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory &&
                        entry.name.equals(FormatMimeTable.ODF_MIMETYPE_ENTRY, ignoreCase = true)
                    ) {
                        val buffer = ByteArray(FormatMimeTable.MIMETYPE_MAX_BYTES)
                        var read = 0
                        while (read < buffer.size) {
                            val count = zip.read(buffer, read, buffer.size - read)
                            if (count < 0) break
                            read += count
                        }
                        return@use String(buffer, 0, read, Charsets.UTF_8)
                    }
                    entry = zip.nextEntry
                }
                null
            }
        }.getOrNull()
    }
}
