package com.tosin.docprocessor.data.writer.txt

import com.tosin.docprocessor.data.writer.DocumentWriter
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import javax.inject.Inject

class TxtDocumentWriter @Inject constructor() : DocumentWriter {

    override suspend fun write(document: ParsedDocument, outputStream: OutputStream) {
        withContext(Dispatchers.IO) {
            outputStream.write(PlainTextExporter.export(document).toByteArray(Charsets.UTF_8))
        }
    }
}
