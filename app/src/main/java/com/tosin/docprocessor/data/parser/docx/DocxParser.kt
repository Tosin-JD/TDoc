package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.DocumentParser
import com.tosin.docprocessor.data.parser.exception.ParseErrorContext
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.data.parser.internal.models.NoteKind
import com.tosin.docprocessor.data.parser.recovery.GracefulDegradationStrategy
import com.tosin.docprocessor.data.parser.recovery.RecoveryStrategy
import com.tosin.docprocessor.data.parser.util.DefaultZipExtractor
import com.tosin.docprocessor.data.parser.util.TDocLogger
import com.tosin.docprocessor.data.parser.util.ZipExtractor
import com.tosin.docprocessor.data.parser.validation.DocumentValidator
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * Legacy DOCX parser. Reads a package through [ZipExtractor] and produces the
 * flat [DocumentElement] tree used by older renderers and writers, recovering
 * per body element through the supplied [RecoveryStrategy].
 */
class DocxParser(
    private val cacheDir: File,
    private val zipExtractor: ZipExtractor = DefaultZipExtractor(),
    private val validator: DocumentValidator = DocumentValidator(),
    private val recoveryStrategy: RecoveryStrategy = GracefulDegradationStrategy(),
    private val numberingParser: DocxNumberingParser = DocxNumberingParser()
) : DocumentParser {

    private val styleParser = DocxStyleParser()
    private val metadataParser = DocxMetadataParser()
    private val paragraphParser = DocxParagraphParser(cacheDir, numberingParser)
    private val tableParser = DocxTableParser()
    private val sectionParser = DocxSectionParser()

    override suspend fun parse(inputStream: InputStream): Result<List<DocumentElement>> =
        withContext(Dispatchers.IO) {
            var currentElement: String? = null
            try {
                TDocLogger.info("Starting DOCX parsing")
                val entries = zipExtractor.extract(inputStream)
                val docxPackage = DocxPackage.from(entries)
                val documentXml = docxPackage.xml("word/document.xml")
                    ?: throw IllegalArgumentException("Not a valid DOCX file: missing word/document.xml")
                val styles = styleParser.parseStyles(docxPackage.xml("word/styles.xml"))
                numberingParser.parse(docxPackage.xml("word/numbering.xml"))
                val relationships = docxPackage.relationshipsFor("word/document.xml")
                val relationshipDetails = docxPackage.relationshipDetailsFor("word/document.xml")
                val body = documentXml.documentElement?.firstChild("body")
                    ?: throw IllegalArgumentException("DOCX document is missing body")

                val elements = mutableListOf<DocumentElement>()
                metadataParser.parseMetadata(docxPackage)?.let(elements::add)

                // Parse footnotes and endnotes
                elements += metadataParser.parseNotes(docxPackage.xml("word/footnotes.xml"), NoteKind.FOOTNOTE)
                elements += metadataParser.parseNotes(docxPackage.xml("word/endnotes.xml"), NoteKind.ENDNOTE)

                // Parse comments
                elements += metadataParser.parseComments(docxPackage.xml("word/comments.xml"))

                var sectionIndex = 0
                body.children().forEachIndexed { index, child ->
                    currentElement = "BodyElement[$index]: ${child.nodeName}"
                    try {
                        when {
                            child.matches("p") -> {
                                elements += paragraphParser.parseParagraph(
                                    child, styles, relationships, relationshipDetails, docxPackage
                                )
                                child.firstChild("pPr")?.firstChild("sectPr")?.let { sectionProperties ->
                                    sectionIndex += 1
                                    elements += DocumentElement.Section(
                                        properties = sectionParser.parseSectionProperties(sectionProperties, sectionIndex)
                                    )
                                    elements += sectionParser.parseSectionHeadersFooters(
                                        sectionProperties, relationships, docxPackage
                                    )
                                }
                            }
                            child.matches("tbl") -> tableParser.parseTable(child)?.let { elements += it }
                            child.matches("sectPr") -> {
                                sectionIndex += 1
                                elements += DocumentElement.Section(
                                    properties = sectionParser.parseSectionProperties(child, sectionIndex)
                                )
                                elements += sectionParser.parseSectionHeadersFooters(child, relationships, docxPackage)
                            }
                        }
                    } catch (error: Exception) {
                        recoveryStrategy.handleFailure(currentElement!!, error) { Unit }
                    }
                }

                val validationResult = validator.validate(elements)
                if (!validationResult.isValid) {
                    TDocLogger.warn("Document validation failed: ${validationResult.errors}")
                }

                TDocLogger.info("Successfully parsed DOCX with ${elements.size} elements")
                Result.success(elements)
            } catch (e: Exception) {
                val context = ParseErrorContext(currentElement = currentElement)
                TDocLogger.error("Failed to parse DOCX", e, mapOf("lastElement" to currentElement))
                Result.failure(ParseException("Failed to parse DOCX: ${e.message}", context, e))
            }
        }
}
