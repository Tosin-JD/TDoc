package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.common.PackageBuildResult
import com.tosin.docprocessor.data.writer.common.PackageEntry
import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.data.writer.common.XmlSerializerSupport
import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.packaging.OpaquePartPolicy

internal class OdtPackageBuilder(
    private val serializer: OdtXmlSerializer = OdtXmlSerializer()
) {
    fun build(document: ParsedDocument): PackageBuildResult {
        val diagnostics = mutableListOf<PackageIssue>()
        val imagePaths = linkedMapOf<String, String>()
        referencedResources(document.blocks).forEach { id ->
            val resource = document.resources[id] ?: return@forEach
            if (resource.isExternal || resource.bytes == null) return@forEach
            val ext = when (resource.mimeType?.lowercase()) {
                "image/png" -> "png"
                "image/jpeg", "image/jpg" -> "jpg"
                "image/gif" -> "gif"
                "image/svg+xml" -> "svg"
                "image/webp" -> "webp"
                else -> "bin"
            }
            imagePaths[id] = "Pictures/image${imagePaths.size + 1}.$ext"
        }
        val content = serializer.content(document, imagePaths)
        diagnostics += serializer.issues
        val styles = serializer.styles(document, imagePaths)
        val meta = serializer.metadata(document)
        val settings = serializer.settings(document)

        val generatedPaths = mutableSetOf(
            "mimetype", "content.xml", "styles.xml", "meta.xml",
            "META-INF/manifest.xml"
        )
        if (settings != null) generatedPaths += "settings.xml"
        imagePaths.values.forEach { generatedPaths += it }

        // Opaque parts (WF-A29): safe unrecognized parts are re-emitted with
        // manifest entries; active content is excluded with a diagnostic.
        val opaqueEntries = mutableListOf<PackageEntry>()
        val opaqueManifestEntries = mutableListOf<Pair<String, String>>()
        document.opaqueParts.forEach { part ->
            when (val decision = OpaquePartPolicy.decide(part)) {
                is OpaquePartPolicy.Decision.Exclude -> diagnostics += PackageIssue.warning(
                    "OPAQUE_PART_EXCLUDED",
                    "Package part '${part.path}' was not preserved: ${decision.reason}"
                )

                OpaquePartPolicy.Decision.Preserve -> {
                    if (isUnsafeEntryName(part.path)) {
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
                        opaqueManifestEntries += part.path to
                                (part.mimeType ?: "application/octet-stream")
                        diagnostics += PackageIssue.warning(
                            "OPAQUE_PART_PRESERVED",
                            "Preserved unsupported package part '${part.path}'."
                        )
                    }
                }
            }
        }

        val manifest = manifest(document, imagePaths, settings != null, opaqueManifestEntries)
        val entries = mutableListOf(
            PackageEntry("mimetype", OdtPackageConstants.MIME_TYPE.toByteArray(Charsets.UTF_8), stored = true),
            PackageEntry("content.xml", content.validated()),
            PackageEntry("styles.xml", styles.validated()),
            PackageEntry("meta.xml", meta.validated()),
            PackageEntry("META-INF/manifest.xml", manifest.validated())
        )
        if (settings != null) entries += PackageEntry("settings.xml", settings.validated())
        imagePaths.forEach { (id, path) ->
            val bytes = document.resources[id]?.bytes ?: return@forEach
            entries += PackageEntry(path, bytes)
        }
        entries += opaqueEntries
        return PackageBuildResult(entries, diagnostics)
    }

    private fun manifest(
        document: ParsedDocument,
        imagePaths: Map<String, String>,
        hasSettings: Boolean,
        opaqueEntries: List<Pair<String, String>>
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">""")
        append("""<manifest:file-entry manifest:full-path="/" manifest:media-type="${OdtPackageConstants.MIME_TYPE}"/>""")
        append("""<manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>""")
        append("""<manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>""")
        append("""<manifest:file-entry manifest:full-path="meta.xml" manifest:media-type="text/xml"/>""")
        if (hasSettings) {
            append("""<manifest:file-entry manifest:full-path="settings.xml" manifest:media-type="text/xml"/>""")
        }
        imagePaths.forEach { (id, path) ->
            val type = document.resources[id]?.mimeType ?: "application/octet-stream"
            append(
                """<manifest:file-entry manifest:full-path="$path" manifest:media-type="${
                    XmlTextSanitizer.escapeAttribute(
                        type
                    )
                }"/>"""
            )
        }
        opaqueEntries.forEach { (path, type) ->
            append(
                """<manifest:file-entry manifest:full-path="$path" manifest:media-type="${
                    XmlTextSanitizer.escapeAttribute(
                        type
                    )
                }"/>"""
            )
        }
        append("</manifest:manifest>")
    }

    private fun isUnsafeEntryName(path: String): Boolean =
        path.isBlank() || path.startsWith('/') ||
                path.split('/').any { it == ".." || it.isEmpty() }

    private fun referencedResources(blocks: List<BlockNode>): Set<String> = buildSet {
        lateinit var visitInline: (InlineNode) -> Unit
        lateinit var visitBlock: (BlockNode) -> Unit
        visitInline = { node ->
            when (node) {
                is InlineNode.Drawing -> node.resourceId?.let(::add)
                is InlineNode.Span -> node.children.forEach(visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(visitInline)
                is InlineNode.Revision -> node.children.forEach(visitInline)
                is InlineNode.ContentControl -> node.children.forEach(visitInline)
                is InlineNode.Field -> node.result.forEach(visitInline)
                is InlineNode.Ruby -> (node.base + node.rubyText).forEach(visitInline)
                is InlineNode.TextBox -> node.blocks.forEach(visitBlock)
                else -> Unit
            }
        }
        visitBlock = { node ->
            when (node) {
                is BlockNode.Figure -> node.resourceId?.let(::add)
                is BlockNode.Paragraph -> node.inlines.forEach(visitInline)
                is BlockNode.Heading -> node.inlines.forEach(visitInline)
                is BlockNode.ListBlock -> node.items.forEach { it.blocks.forEach(visitBlock) }
                is BlockNode.ListItem -> node.blocks.forEach(visitBlock)
                is BlockNode.Table -> node.rows.forEach { row -> row.cells.forEach { it.blocks.forEach(visitBlock) } }
                is BlockNode.TextBox -> node.blocks.forEach(visitBlock)
                is BlockNode.NoteBody -> node.blocks.forEach(visitBlock)
                is BlockNode.RevisionBlock -> node.blocks.forEach(visitBlock)
                else -> Unit
            }
        }
        blocks.forEach(visitBlock)
    }

    private fun String.validated(): ByteArray {
        XmlSerializerSupport.validate(this)
        return toByteArray(Charsets.UTF_8)
    }
}
