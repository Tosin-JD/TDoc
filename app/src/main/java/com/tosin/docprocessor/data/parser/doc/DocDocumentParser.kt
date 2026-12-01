package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.DocumentParser
import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.data.parser.exception.EncryptedDocumentException
import com.tosin.docprocessor.data.parser.exception.ParseErrorContext
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Word 97–2003 binary `.doc` parser (OLE2/CFB container). Pure-Kotlin,
 * dependency-free implementation of the MS-DOC read path: CFB container →
 * FIB → CLX piece table → character stream → FKP CHPX/PAPX runs → STSHF
 * stylesheet → [DocAssembler] block tree.
 *
 * Import is read-oriented: binary `.doc` is never written back.
 */
class DocDocumentParser(
    private val diagnostics: DiagnosticsCollector = DiagnosticsCollector(),
    private val resources: ResourceCollector = ResourceCollector()
) : DocumentParser {

    override suspend fun parse(inputStream: InputStream): Result<List<DocumentElement>> =
        parseWithReport(inputStream).map { it.content }

    override suspend fun parseWithReport(inputStream: InputStream): Result<ParseResult> =
        withContext(Dispatchers.IO) {
            runCatching { parseDoc(inputStream.readBytes()) }
        }

    fun parseDoc(bytes: ByteArray): ParseResult {
        var stage = "Container"
        try {
            if (!CfbReader.isCfb(bytes)) {
                throw ParseException(
                    "Not a compound document (missing OLE2 signature)",
                    ParseErrorContext(currentElement = stage)
                )
            }
            stage = "Cfb"
            val cfb = CfbReader.parse(bytes)
                ?: throw ParseException(
                    "Unable to read OLE2 compound file structure",
                    ParseErrorContext(currentElement = stage)
                )
            stage = "Streams"
            val wordDoc = cfb.stream("WordDocument")
                ?: throw ParseException(
                    "Not a Word document: CFB container has no WordDocument stream",
                    ParseErrorContext(currentElement = stage)
                )
            val fib = FibReader.fromWordDocument(wordDoc)
                ?: throw ParseException(
                    "Not a Word 97-2003 document: missing or invalid FIB",
                    ParseErrorContext(currentElement = stage)
                )
            if (fib.encrypted) {
                throw EncryptedDocumentException(
                    "This .doc is password-protected and cannot be opened"
                )
            }
            val tableName = if (fib.whichTableStream) "1Table" else "0Table"
            val tableStream = cfb.stream(tableName)
                ?: cfb.stream(if (fib.whichTableStream) "0Table" else "1Table")
                ?: ByteArray(0)
            val dataStream = cfb.stream("Data") ?: ByteArray(0)

            stage = "PieceTable"
            val clxBytes = DocBinary.slice(tableStream, fib.fcClx, fib.lcbClx)
                ?: throw ParseException(
                    "Malformed document: missing CLX piece table",
                    ParseErrorContext(currentElement = stage)
                )
            val clx = try {
                DocPieceTable.parse(clxBytes)
            } catch (e: DocFormatException) {
                throw ParseException(
                    "Malformed document: ${e.message}",
                    ParseErrorContext(currentElement = stage),
                    e
                )
            }

            stage = "Text"
            val text = DocTextStream.build(wordDoc, clx.pieces, fib.ccpText)
            if (text.length == 0) {
                diagnostics.warning("Document", "Document contains no extractable text")
            }

            stage = "Properties"
            val chpxRuns = DocFkp.parse(
                wordDoc, tableStream,
                fib.fcPlcfBteChpx, fib.lcbPlcfBteChpx,
                dataStream, DocFkp.FkpKind.CHPX
            )
            val papxRuns = DocFkp.parse(
                wordDoc, tableStream,
                fib.fcPlcfBtePapx, fib.lcbPlcfBtePapx,
                dataStream, DocFkp.FkpKind.PAPX
            )
            val stylesheet = DocStyleSheet.parse(wordDoc, tableStream, fib.fcStshf, fib.lcbStshf)
            val piecePrcs = clx.pieces.map { it.prmPrc }

            stage = "Model"
            val blocks = DocAssembler(
                text = text,
                chpxRuns = chpxRuns,
                papxRuns = papxRuns,
                stylesheet = stylesheet,
                prcs = clx.prcs,
                piecePrcs = piecePrcs,
                dataStream = dataStream,
                resources = resources,
                diagnostics = diagnostics
            ).buildBlocks(0, text.length)

            val parsed = ParsedDocument(
                blocks = blocks,
                resources = resources.resources(),
                sourceFormat = SourceFormat.DOC,
                diagnostics = diagnostics.diagnostics,
                compatibility = diagnostics.compatibilityLevel(),
                outline = ParsedDocument.outlineOf(blocks)
            )
            return ParseResult(
                document = parsed,
                content = LegacyElementAdapter().adapt(parsed),
                diagnostics = diagnostics.diagnostics,
                compatibility = parsed.compatibility
            )
        } catch (e: EncryptedDocumentException) {
            throw e
        } catch (e: ParseException) {
            throw e
        } catch (e: Exception) {
            throw ParseException(
                "Failed to parse .doc document: ${e.message}",
                ParseErrorContext(currentElement = stage),
                e
            )
        }
    }

    companion object {
        fun read(inputStream: InputStream): DocDocumentParser = DocDocumentParser()
    }
}
