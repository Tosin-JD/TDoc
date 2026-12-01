package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.data.parser.DocumentParser
import com.tosin.docprocessor.data.parser.common.CaptionAttacher
import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.PackageInventoryBuilder
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.exception.EncryptedDocumentException
import com.tosin.docprocessor.data.parser.exception.ParseErrorContext
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.data.parser.odt.mapper.OdfBlockMapper
import com.tosin.docprocessor.data.parser.odt.mapper.OdfChangeRegistry
import com.tosin.docprocessor.data.parser.odt.mapper.OdfFrameMapper
import com.tosin.docprocessor.data.parser.odt.mapper.OdfInlineMapper
import com.tosin.docprocessor.data.parser.odt.mapper.OdfMapContext
import com.tosin.docprocessor.data.parser.odt.mapper.OdfMetadataMapper
import com.tosin.docprocessor.data.parser.odt.mapper.OdfSectionMapper
import com.tosin.docprocessor.data.parser.odt.mapper.OdfTableMapper
import com.tosin.docprocessor.data.parser.odt.opc.OdfPackage
import com.tosin.docprocessor.data.parser.odt.resolve.OdfStyleResolver
import com.tosin.docprocessor.data.parser.util.DefaultZipExtractor
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.OpaquePackagePart
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Rich OpenDocument Text parser. Produces a [ParsedDocument] plus the temporary
 * legacy projection. Parsing only.
 */
class OdtDocumentParser(
    private val entries: Map<String, ByteArray>,
    private val cacheDir: File? = null,
    private val diagnostics: DiagnosticsCollector = DiagnosticsCollector(),
    private val resources: ResourceCollector = ResourceCollector()
) : DocumentParser {

    override suspend fun parse(inputStream: InputStream): Result<List<DocumentElement>> =
        parseWithReport(inputStream).map { it.content }

    override suspend fun parseWithReport(inputStream: InputStream): Result<ParseResult> =
        withContext(Dispatchers.IO) {
            runCatching { parseEntries(entries) }
        }

    fun parseEntries(entries: Map<String, ByteArray>): ParseResult {
        var stage = "Package"
        try {
            val opc = OdfPackage.parse(entries)
            stage = "Manifest"
            if (opc.manifest.encryptedPaths.contains("content.xml")) {
                throw EncryptedDocumentException(
                    "This document is password-protected and cannot be opened"
                )
            }
            stage = "ContentXml"
            val contentRoot = opc.document("content.xml")?.documentElement
                ?: throw IllegalArgumentException("Not a valid ODT: unable to read content.xml")
            val stylesRoot = opc.document("styles.xml")?.documentElement
            val partDiagnostics = DiagnosticsCollector("content.xml")

            stage = "Styles"
            val styleResolver = OdfStyleResolver.parse(listOfNotNull(stylesRoot), contentRoot)
            // Index canonical change regions before body parsing so inline
            // markers can resolve kind/author/date (WF-M2).
            val changeRegistry = OdfChangeRegistry.build(contentRoot)
            val context = OdfMapContext(
                "content.xml", styleResolver, resources, partDiagnostics, entries,
                changes = changeRegistry
            )

            val frameMapper = OdfFrameMapper(context)
            val inlineMapper = OdfInlineMapper(context, frameMapper)
            val tableMapper = OdfTableMapper(context)
            val blockMapper = OdfBlockMapper(context, inlineMapper, tableMapper, frameMapper)
            inlineMapper.attach(blockMapper)
            tableMapper.attach(blockMapper)
            frameMapper.attach(blockMapper)

            stage = "Body"
            val body = contentRoot.firstNs(Ns.OFFICE, "body")
            val text = body?.firstNs(Ns.OFFICE, "text")
                ?: throw IllegalArgumentException("Not a valid ODT: missing office:text body")
            val blocks = CaptionAttacher.attach(blockMapper.parseBlocks(text))

            stage = "Sections"
            val sectionMapper = OdfSectionMapper(context, blockMapper)
            val sections = sectionMapper.collectSections(stylesRoot)
            val boundBlocks = sectionMapper.bindBlocks(blocks, sections)
            val metadata = OdfMetadataMapper().parse(opc.document("meta.xml")?.documentElement)
            val settings = sectionMapper.parseSettings(opc.document("settings.xml")?.documentElement)
            diagnostics.merge(partDiagnostics)

            stage = "Model"
            val parsed = ParsedDocument(
                blocks = boundBlocks,
                metadata = metadata,
                styles = styleResolver.catalogue(),
                resources = resources.resources(),
                sections = sections,
                headerFooters = sectionMapper.collectHeaderFooters(stylesRoot),
                comments = inlineMapper.collectedComments(),
                notes = inlineMapper.collectedNotes(),
                settings = settings,
                sourceFormat = SourceFormat.ODT,
                diagnostics = diagnostics.diagnostics,
                compatibility = diagnostics.compatibilityLevel(),
                opaqueParts = preservedParts(opc, resources.resources().keys),
                outline = ParsedDocument.outlineOf(boundBlocks)
            )

            return ParseResult(
                document = parsed,
                content = LegacyElementAdapter().adapt(parsed),
                diagnostics = diagnostics.diagnostics,
                compatibility = parsed.compatibility,
                packageInventory = PackageInventoryBuilder.fromEntries(entries, recognizedPaths(opc)),
                preservedParts = parsed.opaqueParts
            )
        } catch (e: EncryptedDocumentException) {
            throw e
        } catch (e: ParseException) {
            throw e
        } catch (e: Exception) {
            throw ParseException(
                "Failed to parse ODT document: ${e.message}",
                ParseErrorContext(currentElement = stage),
                e
            )
        }
    }

    private fun recognizedPaths(opc: OdfPackage): Set<String> = entries.keys.filter { path ->
        path == "mimetype" || path == "META-INF/manifest.xml" || opc.manifest.mediaTypes.containsKey(path)
    }.toSet()

    /**
     * Package parts the parser does not consume (WF-A29). Manifest membership
     * alone does not make a part "recognised": only the core ODF parts and
     * media referenced from the content are consumed, so manifest-listed but
     * unreferenced files still round-trip as opaque parts.
     */
    private fun preservedParts(
        opc: OdfPackage,
        consumedPaths: Set<String>
    ): List<OpaquePackagePart> {
        val coreParts = setOf(
            "mimetype", "META-INF/manifest.xml",
            "content.xml", "styles.xml", "meta.xml", "settings.xml"
        )
        return entries
            .filterKeys { path ->
                path !in coreParts &&
                        path !in consumedPaths &&
                        path !in opc.manifest.encryptedPaths
            }
            .map { (path, bytes) ->
                OpaquePackagePart(
                    path = path,
                    mimeType = opc.manifest.mediaTypes[path],
                    bytes = bytes,
                    role = "unrecognised"
                )
            }
    }

    companion object {
        fun fromBytes(bytes: ByteArray, cacheDir: File? = null): OdtDocumentParser =
            OdtDocumentParser(DefaultZipExtractor().extract(ByteArrayInputStream(bytes)), cacheDir)

        fun read(inputStream: InputStream, cacheDir: File? = null): OdtDocumentParser =
            fromBytes(inputStream.readBytes(), cacheDir)
    }
}
