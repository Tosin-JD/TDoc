package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.DocumentWriter
import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.data.writer.common.ZipPackageWriter
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import javax.inject.Inject

class DocxDocumentWriter @Inject constructor(
) : DocumentWriter {
    private val packageBuilder = DocxPackageBuilder()

    /** Package-assembly warnings from the last [write] call (WF-S1/S13). */
    override val warnings: List<String> get() = warningList.toList()
    private val warningList = mutableListOf<String>()

    override suspend fun write(document: ParsedDocument, outputStream: OutputStream) {
        withContext(Dispatchers.IO) {
            val result = packageBuilder.build(document)
            warningList.clear()
            warningList += result.diagnostics
                .filter { it.severity == PackageIssue.Severity.WARNING }
                .map { it.message }
            // Buffer once so the finished package can be validated before it is
            // committed to the destination stream (WF-A27).
            val buffer = ByteArrayOutputStream()
            ZipPackageWriter.write(result.entries, buffer)
            val bytes = buffer.toByteArray()
            val issues = DocxPackageValidator.validate(bytes)
            val critical = issues.filter { it.severity == PackageIssue.Severity.ERROR }
            if (critical.isNotEmpty()) {
                throw IllegalStateException(
                    "Generated DOCX package failed validation: " +
                            critical.joinToString("; ") { it.message }
                )
            }
            outputStream.write(bytes)
            outputStream.flush()
        }
    }
}
