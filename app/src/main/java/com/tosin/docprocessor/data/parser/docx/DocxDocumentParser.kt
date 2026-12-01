package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.DocumentParser
import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.common.ListBlockGrouper
import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.PackageInventoryBuilder
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.rAttr
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.data.parser.docx.mapper.DocxBlockMapper
import com.tosin.docprocessor.data.parser.docx.mapper.DocxChangeMarkers
import com.tosin.docprocessor.data.parser.docx.mapper.DocxMapContext
import com.tosin.docprocessor.data.parser.docx.mapper.DocxMetadataMapper
import com.tosin.docprocessor.data.parser.docx.mapper.DocxSectionMapper
import com.tosin.docprocessor.data.parser.docx.mapper.DocxTableMapper
import com.tosin.docprocessor.data.parser.docx.opc.OpcPackage
import com.tosin.docprocessor.data.parser.docx.opc.ContentTypes
import com.tosin.docprocessor.data.parser.exception.ParseErrorContext
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.data.parser.docx.resolve.DocxNumberingResolver
import com.tosin.docprocessor.data.parser.docx.resolve.DocxSectionProperties
import com.tosin.docprocessor.data.parser.docx.resolve.DocxStyleResolver
import com.tosin.docprocessor.data.parser.docx.resolve.DocxThemeResolver
import com.tosin.docprocessor.data.parser.util.DefaultZipExtractor
import com.tosin.docprocessor.domain.document.BlankParagraphPolicy
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.OpaquePackagePart
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Rich WordprocessingML parser. Produces a [ParsedDocument] plus the temporary
 * legacy [DocumentElement] projection. Never writes to disk while parsing.
 */
class DocxDocumentParser(
    private val entries: Map<String, ByteArray>,
    private val cacheDir: File? = null,
    private val diagnostics: DiagnosticsCollector = DiagnosticsCollector(),
    private val resources: ResourceCollector = ResourceCollector()
) : DocumentParser {

    override suspend fun parse(inputStream: InputStream): Result<List<DocumentElement>> =
        parseWithReport(inputStream).map { it.content }

    override suspend fun parseWithReport(inputStream: InputStream): Result<ParseResult> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(parseEntries(entries))
            } catch (failure: ParseException) {
                Result.failure(failure)
            } catch (failure: Exception) {
                // Keep the original failure as the cause and attach whatever
                // package context is already known so fallback paths can
                // report *why* rich parsing failed instead of swallowing it.
                Result.failure(
                    ParseException(
                        message = failure.message ?: "Failed to parse DOCX document",
                        context = ParseErrorContext(
                            fileName = entries.keys.firstOrNull { it.endsWith("document.xml") },
                            bytesParsed = entries.values.sumOf { it.size.toLong() },
                            extra = mapOf(
                                "diagnostics" to diagnostics.diagnostics.size.toString()
                            )
                        ),
                        cause = failure
                    )
                )
            }
        }

    fun parseEntries(entries: Map<String, ByteArray>): ParseResult {
        val encryptedContentType = ContentTypes.parse(entries["[Content_Types].xml"])
            .let { types -> (types.defaults.values + types.overrides.values) }
            .any { it.contains("encryptedPackage", ignoreCase = true) }
        if (entries.keys.any { it.equals("EncryptedPackage", true) || it.equals("EncryptionInfo", true) } ||
            encryptedContentType
        ) {
            throw ParseException(
                "Encrypted DOCX documents are not supported",
                ParseErrorContext(fileName = "EncryptedPackage")
            )
        }
        val opc = OpcPackage.parse(entries, diagnostics)
        val mainPart = opc.mainDocumentPart()
            ?: throw IllegalArgumentException("Not a valid DOCX: no main document part found")

        // Macro safety: never execute or re-emit active content, but surface it.
        if (entries.keys.any { it.equals("word/vbaProject.bin", true) }) {
            diagnostics.warning(
                "package",
                "This document contains macros (vbaProject.bin). " +
                        "Macros are not executed or preserved when saving."
            )
        }
        if (opc.contentTypes.contentTypeFor(mainPart).orEmpty().lowercase().contains("template")) {
            diagnostics.info(
                "package",
                "Opened as a template; saving will produce a regular document."
            )
        }

        val document = opc.document(mainPart)
            ?: throw IllegalArgumentException("Unable to parse main document part: $mainPart")
        val body = document.documentElement?.firstNs(Ns.W, "body")
            ?: throw IllegalArgumentException("DOCX document is missing w:body")

        val styleResolver = DocxStyleResolver.parse(
            (opc.partByRelationshipType(mainPart, "styles") ?: "word/styles.xml").let(opc::document)
        )
        val numbering = DocxNumberingResolver.parse(
            (opc.partByRelationshipType(mainPart, "numbering") ?: "word/numbering.xml").let(opc::document)
        ).withStyleLinks(styleResolver.styleLinks())

        val theme = DocxThemeResolver.parse(
            (opc.partByRelationshipType(mainPart, "theme") ?: "word/theme/theme1.xml").let(opc::document)
        )
        val sectionMapper = DocxSectionMapper(opc, mainPart, styleResolver, numbering, resources, diagnostics)
        val settings = sectionMapper.parseSettings(sectionMapper.settingsDocument())

        val partDiagnostics = DiagnosticsCollector(mainPart)
        val context = DocxMapContext(
            mainPart, opc, styleResolver, numbering, resources, partDiagnostics,
            theme = theme, evenAndOddHeaders = settings.evenAndOddHeaders
        )
        val blockMapper = DocxBlockMapper(context).also { it.attach(DocxTableMapper(context, it)) }

        val bodyBlocks = blockMapper.parseBlocks(body)
        val normalizedBodyBlocks = BlankParagraphPolicy.normalize(bodyBlocks)
        val removedBlanks = bodyBlocks.size - normalizedBodyBlocks.size
        if (removedBlanks > 0) {
            diagnostics.info(
                "blank-paragraphs",
                "Collapsed $removedBlanks redundant empty paragraph(s) during DOCX import"
            )
        }
        val grouped = ListBlockGrouper.group(normalizedBodyBlocks) { numId ->
            numbering.asListStyle(styleId = null, numId = numId)
        }
        val background = document.documentElement?.wFirst("background")
        val backgroundColor = background?.wAttr("fill")?.takeIf { it.isNotBlank() }
        val backgroundRelationshipId = background?.rAttr("id")
            ?: background?.descendantsNs(Ns.VML, "fill")?.firstOrNull()?.rAttr("id")
        val backgroundImage = backgroundRelationshipId?.let { relationshipId ->
            opc.relationshipsFor(mainPart)[relationshipId]
        }?.let { relationship ->
            if (relationship.isExternal) {
                resources.add(relationship.target, isExternal = true)
            } else {
                resources.add(relationship.target, bytes = opc.part(relationship.target))
            }
        }
        // The document-level sectPr closes the final section in flow.
        val blocks = body.wFirst("sectPr")?.let { sectPr ->
            DocxChangeMarkers.warnUnhandled(sectPr, diagnostics, "w:sectPr")
            grouped + BlockNode.SectionBreak(
                style = DocxSectionProperties.parse(
                    sectPr, blockMapper.sectionBreakCount + 1, settings.evenAndOddHeaders
                ),
                anchor = SourceAnchor(mainPart, "w:sectPr")
            )
        } ?: grouped
        val blocksWithBackground = blocks.map { block ->
            if (block is BlockNode.SectionBreak && (backgroundColor != null || backgroundImage != null)) {
                block.copy(
                    style = block.style.copy(
                        page = block.style.page.copy(
                            background = backgroundColor ?: block.style.page.background,
                            backgroundImageResourceId = backgroundImage ?: block.style.page.backgroundImageResourceId
                        )
                    )
                )
            } else block
        }

        val sections = sectionMapper.collectSections(body, settings).map { section ->
            section.copy(
                page = section.page.copy(
                    background = backgroundColor ?: section.page.background,
                    backgroundImageResourceId = backgroundImage ?: section.page.backgroundImageResourceId
                )
            )
        }
        val headerFooters = sectionMapper.parseHeaderFooters(body, settings)
        val commentsPart = sectionMapper.commentsPart()
        val comments = sectionMapper.parseComments(opc.document(commentsPart), commentsPart)
        val footnotesPart = sectionMapper.footnotesPart()
        val endnotesPart = sectionMapper.endnotesPart()
        val notes = sectionMapper.parseNotes(
            opc.document(footnotesPart), NoteKind.FOOTNOTE, footnotesPart
        ) + sectionMapper.parseNotes(
            opc.document(endnotesPart), NoteKind.ENDNOTE, endnotesPart
        )

        val metadata = DocxMetadataMapper(opc).parse()
        diagnostics.merge(partDiagnostics)

        val parsed = ParsedDocument(
            blocks = blocksWithBackground,
            metadata = metadata,
            styles = styleResolver.catalogue(),
            resources = resources.resources(),
            sections = sections,
            headerFooters = headerFooters,
            comments = comments,
            notes = notes,
            settings = settings,
            sourceFormat = SourceFormat.DOCX,
            diagnostics = diagnostics.diagnostics,
            compatibility = diagnostics.compatibilityLevel(),
            opaqueParts = preservedParts(opc, mainPart),
            outline = ParsedDocument.outlineOf(blocksWithBackground)
        )

        return ParseResult(
            document = parsed,
            content = LegacyElementAdapter().adapt(parsed),
            diagnostics = diagnostics.diagnostics,
            compatibility = parsed.compatibility,
            packageInventory = PackageInventoryBuilder.fromEntries(entries, recognizedPaths(opc)),
            preservedParts = parsed.opaqueParts
        )
    }

    private fun recognizedPaths(opc: OpcPackage): Set<String> = entries.keys.filter { path ->
        path == "[Content_Types].xml" || path.endsWith(".rels") || opc.contentTypes.contentTypeFor(path) != null
    }.toSet()

    /**
     * Package parts the parser does not consume: everything unreachable from
     * the relationship graph (plus glossary parts, which are preserved as a
     * unit). Reachability — not content-type presence — decides "unrecognised"
     * so parts re-emitted by the writer with generated content types still
     * round-trip as opaque parts (WF-A29).
     */
    private fun preservedParts(opc: OpcPackage, mainPart: String): List<OpaquePackagePart> {
        val reachable = reachableParts(opc, mainPart)
        return entries
            .filterKeys { path ->
                // Active content is never preserved into saves.
                if (path.equals("word/vbaProject.bin", ignoreCase = true)) return@filterKeys false
                if (path == "[Content_Types].xml" || path.endsWith(".rels")) return@filterKeys false
                if (path.startsWith("word/glossary/")) return@filterKeys true
                path !in reachable
            }
            .map { (path, bytes) ->
                OpaquePackagePart(
                    path = path,
                    mimeType = opc.contentTypes.contentTypeFor(path),
                    bytes = bytes,
                    role = if (path.startsWith("word/glossary/")) "glossary" else "unrecognised"
                )
            }
    }

    /** Transitive closure of relationship targets seeded from the package root. */
    private fun reachableParts(opc: OpcPackage, mainPart: String): Set<String> {
        val reachable = linkedSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(mainPart)
        queue.addAll(
            opc.relationshipsFor("").values
                .filter { !it.isExternal }
                .map { it.target }
        )
        while (queue.isNotEmpty()) {
            val part = queue.removeFirst()
            if (!reachable.add(part)) continue
            opc.relationshipsFor(part).values
                .filter { !it.isExternal && it.target in entries }
                .forEach { queue.add(it.target) }
        }
        return reachable
    }

    companion object {
        fun fromBytes(bytes: ByteArray, cacheDir: File? = null): DocxDocumentParser =
            DocxDocumentParser(DefaultZipExtractor().extract(ByteArrayInputStream(bytes)), cacheDir)

        fun read(inputStream: InputStream, cacheDir: File? = null): DocxDocumentParser =
            fromBytes(inputStream.readBytes(), cacheDir)
    }
}
