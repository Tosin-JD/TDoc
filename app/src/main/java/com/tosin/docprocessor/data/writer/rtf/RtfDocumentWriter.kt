package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.data.writer.DocumentWriter
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import javax.inject.Inject

/**
 * Writes a [ParsedDocument] back to RTF 1.5 (UTF-8 declared via `\ansicpg65001`).
 *
 * Only the subset the importer models is emitted: paragraphs/headings, bold,
 * italic, underline, strike, super/subscript, font family/size, colours,
 * highlights, alignment, indents, spacing, simple tables, inline images
 * (PNG/JPEG), headers/footers, fields and hyperlinks. Anything richer is
 * flattened to text and recorded in [warnings].
 */
class RtfDocumentWriter @Inject constructor() : DocumentWriter {

    private val session = RtfWriteSession()
    private val assembler = RtfDocumentAssembler(session)

    /** Non-fatal simplifications applied during the last [write] call. */
    override val warnings: List<String> get() = session.warnings

    override suspend fun write(document: ParsedDocument, outputStream: OutputStream) {
        withContext(Dispatchers.IO) {
            session.reset()
            outputStream.write(assembler.build(document))
        }
    }
}
