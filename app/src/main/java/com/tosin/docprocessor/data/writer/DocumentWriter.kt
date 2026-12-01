package com.tosin.docprocessor.data.writer

import com.tosin.docprocessor.domain.document.model.ParsedDocument
import java.io.OutputStream

/** Writes and finalizes an archive without taking ownership of the supplied stream. */
interface DocumentWriter {
    /**
     * Non-fatal simplifications/losses applied during the most recent
     * [write] call (WF-S13). Empty when the output is expected to be faithful.
     */
    val warnings: List<String> get() = emptyList()

    suspend fun write(document: ParsedDocument, outputStream: OutputStream)
}
