package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.PackageBuildResult
import com.tosin.docprocessor.data.writer.common.PackageEntry
import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.packaging.OpaquePartPolicy
import com.tosin.docprocessor.domain.theme.BuiltInThemes

/** Identity of one generated header/footer part and its relationship id. */
internal data class HfPart(
    val path: String,
    val rId: String,
    val story: HeaderFooterStory
) {
    val isHeader: Boolean
        get() = story.kind == HeaderFooterKind.HEADER
}

/** Builds the OPC package (content types, relationships and XML parts) for DOCX output. */
internal class DocxPackageBuilder(
    private val serializer: DocxXmlSerializer = DocxXmlSerializer()
) {
    /**
     * Builds all package entries and diagnostics for [document].
     *
     * Unsupported package parts are decided by [OpaquePartPolicy] before any
     * generated entry is emitted, so conflicts and exclusions are reported in
     * the same order the parts appear in the source document.
     */
    fun build(document: ParsedDocument): PackageBuildResult {
        val diagnostics = mutableListOf<PackageIssue>()
        val referencedIds = DocxPackageResources.referencedResources(document.blocks)
        val media = linkedMapOf<String, Pair<String, ByteArray>>()
        referencedIds.forEach { id ->
            val resource = document.resources[id] ?: return@forEach
            val bytes = resource.bytes ?: return@forEach
            if (resource.isExternal) return@forEach
            val extension = DocxPackageResources.extensionFor(resource.mimeType)
            val path = "word/media/image${media.size + 1}.$extension"
            media[id] = path to bytes
        }
        // Centralized rId allocation (WF-A27): styles/numbering keep fixed ids,
        // media ids are assigned sequentially from a single counter so multiple
        // images can never collide.
        val imageRelationshipIds = linkedMapOf<String, String>()
        var nextRelationshipId = if (document.blocks.any(DocxPackageResources::containsList)) 3 else 2
        media.keys.forEach { id ->
            imageRelationshipIds[id] = "rId${nextRelationshipId++}"
        }

        // Header/footer parts (WF-J10/J18): one part per story; each section's
        // sectPr references the parts covering its section index. Scoped
        // stories win over unscoped ("linked to previous") stories per
        // (kind, variant).
        val hfParts = mutableListOf<HfPart>()
        document.headerFooters.forEach { story ->
            val seq = hfParts.count { it.story.kind == story.kind } + 1
            hfParts += HfPart(
                "word/${if (story.kind == HeaderFooterKind.HEADER) "header" else "footer"}$seq.xml",
                "rId${nextRelationshipId++}",
                story
            )
        }
        val sectionRefs = mutableMapOf<Int, List<DocxHeaderFooterRef>>()
        document.sections.map { it.index }.distinct().forEach { index ->
            val scoped = hfParts.filter {
                it.story.sectionIndices.isNotEmpty() && index in it.story.sectionIndices
            }
            val unscoped = hfParts.filter { it.story.sectionIndices.isEmpty() }
            val keys = (scoped + unscoped)
                .map { it.story.kind to it.story.variant }.distinct()
            sectionRefs[index] = keys.mapNotNull { (kind, variant) ->
                val part = scoped.firstOrNull {
                    it.story.kind == kind && it.story.variant == variant
                } ?: unscoped.firstOrNull {
                    it.story.kind == kind && it.story.variant == variant
                }
                part?.let { DocxHeaderFooterRef(kind, variant, it.rId) }
            }
        }
        val settingsXml = serializer.settings(document)

        // WF-L13–L15: footnote/endnote parts with stable w:id assignments shared
        // between document.xml references and the note parts.
        val noteIds = serializer.noteReferenceIds(document)
        val footnotesXml = serializer.notesPart(
            document,
            NoteKind.FOOTNOTE,
            imageRelationshipIds,
            noteIds
        )
        val endnotesXml = serializer.notesPart(
            document,
            NoteKind.ENDNOTE,
            imageRelationshipIds,
            noteIds
        )

        val hasNumbering = document.blocks.any(DocxPackageResources::containsList)
        val hasAppProperties = document.metadata.application != null ||
                document.metadata.company != null || document.metadata.template != null ||
                document.metadata.words != null || document.metadata.pages != null ||
                document.metadata.characters != null || document.metadata.paragraphs != null
        val hasCustomProperties = document.metadata.userDefined.isNotEmpty()

        val generatedPaths = mutableSetOf(
            "[Content_Types].xml", "_rels/.rels",
            "word/document.xml", "word/styles.xml", "word/_rels/document.xml.rels",
            "docProps/core.xml"
        )
        if (hasNumbering) generatedPaths += "word/numbering.xml"
        if (hasAppProperties) generatedPaths += "docProps/app.xml"
        if (hasCustomProperties) generatedPaths += "docProps/custom.xml"
        hfParts.forEach { generatedPaths += it.path }
        if (settingsXml != null) generatedPaths += "word/settings.xml"
        if (footnotesXml != null) generatedPaths += "word/footnotes.xml"
        if (endnotesXml != null) generatedPaths += "word/endnotes.xml"

        val opaqueEntries = mutableListOf<PackageEntry>()
        val opaqueContentTypes = mutableListOf<String>()
        val coveredExtensions = linkedSetOf("rels", "xml") +
                media.values.map { it.first.substringAfterLast('.') }
        val opaqueDefaultExtensions = linkedSetOf<String>()
        document.opaqueParts.forEach { part ->
            when (val decision = OpaquePartPolicy.decide(part)) {
                is OpaquePartPolicy.Decision.Exclude -> diagnostics += PackageIssue.warning(
                    "OPAQUE_PART_EXCLUDED",
                    "Package part '${part.path}' was not preserved: ${decision.reason}"
                )

                OpaquePartPolicy.Decision.Preserve -> {
                    if (DocxPackageResources.isUnsafeEntryName(part.path)) {
                        diagnostics += PackageIssue.warning(
                            "OPAQUE_PART_UNSAFE_PATH",
                            "Package part '${part.path}' has an unsafe entry name and was skipped."
                        )
                    } else if (part.path in generatedPaths ||
                        opaqueEntries.any { it.name == part.path }
                    ) {
                        diagnostics += PackageIssue.warning(
                            "OPAQUE_PART_CONFLICT",
                            "Package part '${part.path}' conflicts with generated content and was skipped."
                        )
                    } else {
                        generatedPaths += part.path
                        opaqueEntries += PackageEntry(part.path, part.bytes)
                        diagnostics += PackageIssue.warning(
                            "OPAQUE_PART_PRESERVED",
                            "Preserved unsupported package part '${part.path}'."
                        )
                        if (part.mimeType != null) {
                            opaqueContentTypes += """<Override PartName="/${part.path}" ContentType="${
                                XmlTextSanitizer.escapeAttribute(
                                    part.mimeType
                                )
                            }"/>"""
                        } else {
                            val extension = part.path.substringAfterLast('.', "")
                            if (extension.isNotEmpty() && extension.lowercase() !in coveredExtensions.map { it.lowercase() }) {
                                opaqueDefaultExtensions += extension.lowercase()
                            }
                        }
                    }
                }
            }
        }

        val entries = mutableListOf(
            PackageEntry(
                "[Content_Types].xml",
                DocxPackageMetadata.contentTypes(
                    media.values.map { it.first },
                    hasNumbering,
                    hasAppProperties,
                    hasCustomProperties,
                    opaqueContentTypes,
                    opaqueDefaultExtensions.toList(),
                    hfParts.map { it.path },
                    settingsXml != null,
                    footnotesXml != null,
                    endnotesXml != null
                ).validated()
            ),
            PackageEntry(
                "_rels/.rels",
                DocxPackageMetadata.rootRelationships(hasAppProperties, hasCustomProperties).validated()
            ),
            PackageEntry(
                "word/document.xml",
                serializer.document(document, imageRelationshipIds, sectionRefs, noteIds).validated()
            ),
            PackageEntry("word/styles.xml", serializer.styles(document).validated()),
            PackageEntry(
                "word/theme/theme1.xml",
                DocxThemeSerializer.serializeTheme(BuiltInThemes.OFFICE).validated()
            ),
            PackageEntry("docProps/core.xml", DocxPackageMetadata.coreProperties(document).validated()),
            PackageEntry(
                "word/_rels/document.xml.rels",
                DocxPackageMetadata.documentRelationships(
                    media,
                    imageRelationshipIds,
                    hasNumbering,
                    hfParts,
                    settingsXml != null,
                    footnotesXml != null,
                    endnotesXml != null
                ).validated()
            )
        )
        if (hasNumbering) entries += PackageEntry("word/numbering.xml", serializer.numbering(document).validated())
        hfParts.forEach { part ->
            entries += PackageEntry(part.path, serializer.headerFooter(part.story, imageRelationshipIds).validated())
        }
        settingsXml?.let { entries += PackageEntry("word/settings.xml", it.validated()) }
        footnotesXml?.let { entries += PackageEntry("word/footnotes.xml", it.validated()) }
        endnotesXml?.let { entries += PackageEntry("word/endnotes.xml", it.validated()) }
        if (hasAppProperties) entries += PackageEntry("docProps/app.xml", DocxPackageMetadata.appProperties(document).validated())
        if (hasCustomProperties) entries += PackageEntry("docProps/custom.xml", DocxPackageMetadata.customProperties(document).validated())
        media.forEach { (_, pair) -> entries += PackageEntry(pair.first, pair.second) }
        entries += opaqueEntries
        return PackageBuildResult(entries, diagnostics)
    }
}
